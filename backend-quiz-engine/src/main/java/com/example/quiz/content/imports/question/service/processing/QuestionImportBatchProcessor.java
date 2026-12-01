package com.example.quiz.content.imports.question.service.processing;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.repository.QuestionRepository;
import com.example.quiz.content.question.service.QuestionStructureService;
import com.example.quiz.content.question.structure.QuestionStructureData;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Пакетный процессор для импорта вопросов по листам
 *
 * <p>Группирует вопросы по темам (листам Excel) и сохраняет их batch-операциями
 */
@Slf4j
@Service
public class QuestionImportBatchProcessor {

    /**
     * Репозиторий вопросов
     */
    private final QuestionRepository questionRepository;

    /**
     * Сервис структуры ответа
     */
    private final QuestionStructureService questionStructureService;

    /**
     * Публикатор событий: количество вопросов входит в дерево тем
     */
    private final ApplicationEventPublisher eventPublisher;

    public QuestionImportBatchProcessor(QuestionRepository questionRepository,
                                        QuestionStructureService questionStructureService,
                                        ApplicationEventPublisher eventPublisher) {
        this.questionRepository = questionRepository;
        this.questionStructureService = questionStructureService;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Пакетно обрабатывает вопросы одного листа (темы)
     *
     * <p>Алгоритм:
     * <ol>
     *   <li>Разделение на новые и существующие вопросы</li>
     *   <li>Batch save всех вопросов</li>
     *   <li>Batch save структур ответов</li>
     * </ol>
     *
     * @param rows           строки импорта одного листа
     * @param topicUuid      UUID темы
     * @param levelIds       маппинг кода уровня в ID
     * @param existingBySlug маппинг slug в UUID существующих вопросов
     * @param errors         список ошибок, дополняется при обработке
     * @return количество успешно обработанных строк
     */
    @Transactional
    public int processSheet(List<QuestionImportRow> rows, UUID topicUuid,
                            Map<String, Short> levelIds,
                            Map<String, UUID> existingBySlug,
                            List<ImportError> errors) {
        int success = 0;

        List<QuestionImportRow> newRows = new ArrayList<>();
        List<QuestionImportRow> updateRows = new ArrayList<>();

        for (QuestionImportRow row : rows) {
            UUID existingUuid = existingBySlug.get(row.slug());
            if (existingUuid != null) {
                updateRows.add(row);
            } else {
                newRows.add(row);
            }
        }

        if (!newRows.isEmpty()) {
            success += saveNewQuestions(newRows, topicUuid, levelIds, errors);
        }

        if (!updateRows.isEmpty()) {
            success += saveUpdatedQuestions(updateRows, topicUuid, levelIds, errors);
        }

        return success;
    }

    private int saveNewQuestions(List<QuestionImportRow> rows, UUID topicUuid,
                                 Map<String, Short> levelIds, List<ImportError> errors) {
        Instant now = Instant.now();
        List<Question> questions = new ArrayList<>();
        List<QuestionStructureData> structures = new ArrayList<>();

        for (QuestionImportRow row : rows) {
            try {
                Question question = createQuestion(row, topicUuid, levelIds.get(row.levelCode()), now);
                questions.add(question);
                structures.add(prepareStructure(row));
            } catch (IllegalArgumentException e) {
                errors.add(buildError(row, e.getMessage()));
            }
        }

        if (!questions.isEmpty()) {
            questionRepository.saveAll(questions);
            questionStructureService.saveAllQuestions(questions, structures);
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
        }

        return questions.size();
    }

    private int saveUpdatedQuestions(List<QuestionImportRow> rows, UUID topicUuid,
                                     Map<String, Short> levelIds, List<ImportError> errors) {
        Instant now = Instant.now();
        List<Question> questions = new ArrayList<>();
        List<QuestionStructureData> structures = new ArrayList<>();

        for (QuestionImportRow row : rows) {
            try {
                UUID existingUuid = row.existingUuid();
                if (existingUuid != null) {
                    questions.add(updateQuestion(existingUuid, row, topicUuid, levelIds.get(row.levelCode()), now));
                    structures.add(prepareStructure(row));
                }
            } catch (IllegalArgumentException e) {
                errors.add(buildError(row, e.getMessage()));
            }
        }

        if (!questions.isEmpty()) {
            questionRepository.saveAll(questions);
            questionStructureService.replaceAllQuestions(questions, structures);
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
        }

        return questions.size();
    }

    private Question createQuestion(QuestionImportRow row, UUID topicUuid, Short levelId, Instant now) {
        return Question.builder()
                .topicUuid(topicUuid)
                .slug(row.slug())
                .question(row.question())
                .referenceAnswer(row.referenceAnswer())
                .explanation(row.explanation())
                .type(row.type())
                .levelId(levelId)
                .status(ContentStatus.DRAFT)
                .createdAt(now)
                .updatedAt(now)
                .build();
    }

    private Question updateQuestion(UUID uuid, QuestionImportRow row, UUID topicUuid,
                                    Short levelId, Instant now) {
        Question question = questionRepository.findById(uuid)
                .orElseThrow(() -> new IllegalStateException("Вопрос не найден: " + uuid));

        question.setTopicUuid(topicUuid);
        question.setQuestion(row.question());
        question.setReferenceAnswer(row.referenceAnswer());
        question.setExplanation(row.explanation());
        question.setType(row.type());
        question.setLevelId(levelId);
        question.setUpdatedAt(now);

        return question;
    }

    private QuestionStructureData prepareStructure(QuestionImportRow row) {
        return QuestionStructureData.builder()
                .type(row.type())
                .options(row.options())
                .correctOptions(row.correctOptions())
                .matchingPairs(row.matchingPairs())
                .orderingItems(row.orderingItems())
                .build();
    }

    private ImportError buildError(QuestionImportRow row, String message) {
        return ImportError.builder()
                .sheet(row.getSheetName())
                .row(row.getRowNumber())
                .slug(row.slug())
                .message(message)
                .build();
    }
}
