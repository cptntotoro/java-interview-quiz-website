package com.example.quiz.content.imports.question.service.validation.data;

import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.imports.question.service.validation.structure.QuestionImportValidator;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Сервис валидации строк импорта вопросов
 *
 * <p>Фильтрует строки, оставляя только валидные. Проверяет:
 * <ul>
 *   <li>Наличие и существование темы</li>
 *   <li>Наличие и активность уровня</li>
 *   <li>Корректность структуры ответа через {@code QuestionImportValidator}</li>
 * </ul>
 */
@Slf4j
@Service
public class RowValidationService {

    /**
     * Валидатор импортируемого вопроса
     */
    private final QuestionImportValidator validator;

    public RowValidationService(QuestionImportValidator validator) {
        this.validator = validator;
    }

    /**
     * Валидирует строки и возвращает только корректные
     *
     * <p>Для каждой строки проверяет:
     * <ol>
     *   <li>Тема существует (по topicSlug)</li>
     *   <li>Уровень активен (по levelCode)</li>
     *   <li>Структура ответа корректна (через validator)</li>
     * </ol>
     *
     * @param rows       строки импорта
     * @param topicUuids карта slug → UUID существующих тем
     * @param levelIds   карта code → ID активных уровней
     * @param errors     список для добавления ошибок
     * @return список валидных строк
     */
    public List<QuestionImportRow> validateRows(Iterable<QuestionImportRow> rows,
                                                Map<String, UUID> topicUuids,
                                                Map<String, Short> levelIds,
                                                List<ImportError> errors) {
        List<QuestionImportRow> validRows = new ArrayList<>();
        int skipped = 0;

        for (QuestionImportRow row : rows) {
            if (!isTopicAndLevelValid(row, topicUuids, levelIds)) {
                skipped++;
                continue;
            }

            try {
                validator.validate(row);
                validRows.add(row);
            } catch (IllegalArgumentException exception) {
                log.debug("RowValidationService: строка {} не прошла валидацию: {}", row.rowNumber(), exception.getMessage());
                errors.add(buildError(row, exception.getMessage()));
            }
        }

        log.debug("RowValidationService: валидировано {} строк, пропущено {}", validRows.size(), skipped);
        return validRows;
    }

    /**
     * Проверяет, что тема и уровень строки валидны
     */
    private boolean isTopicAndLevelValid(QuestionImportRow row,
                                         Map<String, UUID> topicUuids,
                                         Map<String, Short> levelIds) {
        String topicSlug = row.topicSlug();
        boolean topicValid = topicSlug != null && topicUuids.containsKey(topicSlug);

        boolean levelValid = row.levelCode() != null && levelIds.containsKey(row.levelCode());

        return topicValid && levelValid;
    }

    /**
     * Создаёт ошибку с данными исходной строки
     */
    private ImportError buildError(QuestionImportRow row, String message) {
        return ImportError.builder()
                .sheet(row.topicSlug())
                .row(row.rowNumber())
                .slug(row.slug())
                .message(message)
                .build();
    }
}
