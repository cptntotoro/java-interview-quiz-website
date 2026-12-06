package com.example.quiz.content.imports.question.service.preparation;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.question.model.PreparedQuestionImport;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.imports.question.service.resolution.LevelResolutionService;
import com.example.quiz.content.imports.question.service.validation.data.LevelValidationService;
import com.example.quiz.content.imports.question.service.validation.data.RowValidationService;
import com.example.quiz.content.imports.question.service.validation.data.TopicValidationService;
import com.example.quiz.content.imports.topic.service.TopicResolutionService;
import com.example.quiz.content.question.repository.QuestionLookupData;
import com.example.quiz.content.question.repository.QuestionLookupRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.*;

@Slf4j
@Service
public class QuestionImportPreparationServiceImpl implements QuestionImportPreparationService {

    /**
     * Репозиторий поиска вопросов
     */
    private final QuestionLookupRepository questionLookupRepository;

    /**
     * Сервис получения соответствий "slug темы - UUID"
     */
    private final TopicResolutionService topicResolutionService;

    /**
     * Сервис получения соответствий "коды уровней из строк импорта - ID"
     */
    private final LevelResolutionService levelResolutionService;

    /**
     * Сервис валидации тем для импорта вопросов
     */
    private final TopicValidationService topicValidationService;

    /**
     * Сервис валидации уровней для импорта вопросов
     */
    private final LevelValidationService levelValidationService;

    /**
     * Сервис валидации строк импорта вопросов
     */
    private final RowValidationService rowValidationService;

    public QuestionImportPreparationServiceImpl(
            QuestionLookupRepository questionLookupRepository,
            TopicResolutionService topicResolutionService,
            LevelResolutionService levelResolutionService,
            TopicValidationService topicValidationService,
            LevelValidationService levelValidationService,
            RowValidationService rowValidationService) {
        this.questionLookupRepository = questionLookupRepository;
        this.topicResolutionService = topicResolutionService;
        this.levelResolutionService = levelResolutionService;
        this.topicValidationService = topicValidationService;
        this.levelValidationService = levelValidationService;
        this.rowValidationService = rowValidationService;
    }

    /**
     * Подготовить данные импорта перед обработкой
     *
     * <p>Алгоритм:
     * <ol>
     *   <li>Разрешение slug тем в UUID</li>
     *   <li>Разрешение кодов уровней в ID</li>
     *   <li>Валидация тем (листы + строки)</li>
     *   <li>Валидация уровней</li>
     *   <li>Валидация строк (структура ответа)</li>
     *   <li>Поиск существующих вопросов по slug</li>
     *   <li>Поиск вопросов в импортируемых темах</li>
     * </ol>
     *
     * @param readResult результат чтения Excel
     * @param errors     список ошибок импорта, дополняется при валидации
     * @return подготовленные данные для обработки
     */
    @Override
    public PreparedQuestionImport prepare(ExcelReadResult<QuestionImportRow> readResult, List<ImportError> errors) {
        log.debug("Подготовка {} строк из {} валидных листов", readResult.rows().size(), readResult.validSheets().size());

        // 1. Разрешение тем
        Map<String, UUID> topicUuids = topicResolutionService.resolveTopicUuids(readResult);
        log.debug("Найдено {} тем", topicUuids.size());

        // 2. Разрешение уровней
        Map<String, Short> levelIds = levelResolutionService.resolveLevelIds(readResult.rows());
        log.debug("Найдено {} уровней", levelIds.size());

        // 3-5. Валидация
        topicValidationService.validateSheets(readResult, topicUuids, errors);
        topicValidationService.validateRows(readResult.rows(), topicUuids, errors);
        levelValidationService.validateLevels(readResult.rows(), levelIds, errors);

        // 6. Валидация строк (структура ответа)
        List<QuestionImportRow> validRows = rowValidationService.validateRows(
                readResult.rows(), topicUuids, levelIds, errors);
        log.debug("Валидировано {} строк из {}", validRows.size(), readResult.rows().size());

        // 7. Удаление повторяющихся slug внутри файла
        List<QuestionImportRow> uniqueRows = removeDuplicateSlugs(validRows, errors);

        // 8. Поиск существующих вопросов по slug
        List<QuestionLookupData> existingQuestions = findExistingBySlugs(uniqueRows);
        log.debug("Найдено {} существующих вопросов по slug", existingQuestions.size());

        return PreparedQuestionImport.builder()
                .rows(uniqueRows)
                .topicUuids(topicUuids)
                .existingQuestions(existingQuestions)
                .levelIds(levelIds)
                .build();
    }

    /**
     * Оставить только первое вхождение каждого slug.
     *
     * <p>Один slug не может описывать два разных вопроса: при повторении
     * невозможно однозначно определить, какую строку применять. Оставляем
     * первую строку, а остальные помечаем ошибкой.
     */
    private List<QuestionImportRow> removeDuplicateSlugs(List<QuestionImportRow> rows, List<ImportError> errors) {
        Set<String> seen = new HashSet<>();
        List<QuestionImportRow> uniqueRows = new ArrayList<>(rows.size());

        for (QuestionImportRow row : rows) {
            if (seen.add(row.slug())) {
                uniqueRows.add(row);
                continue;
            }

            errors.add(ImportError.builder()
                    .sheet(row.getSheetName())
                    .row(row.getRowNumber())
                    .slug(row.slug())
                    .message("Дублирующийся slug в файле импорта: " + row.slug())
                    .build());
        }

        return uniqueRows;
    }

    /**
     * Найти существующие вопросы по slug из строк импорта
     */
    private List<QuestionLookupData> findExistingBySlugs(List<QuestionImportRow> rows) {
        Set<String> slugs = new HashSet<>();

        for (QuestionImportRow row : rows) {
            String slug = row.slug();
            if (slug != null && !slug.isBlank()) {
                slugs.add(slug);
            }
        }

        if (slugs.isEmpty()) {
            return List.of();
        }

        return questionLookupRepository.findBySlugs(slugs);
    }
}
