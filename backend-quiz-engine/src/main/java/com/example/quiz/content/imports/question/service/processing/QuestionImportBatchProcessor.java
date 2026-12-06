package com.example.quiz.content.imports.question.service.processing;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.imports.question.service.validation.structure.QuestionImportValidator;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.repository.QuestionLookupData;
import com.example.quiz.content.question.repository.QuestionRepository;
import com.example.quiz.content.question.service.QuestionStructureService;
import com.example.quiz.content.question.validation.QuestionContent;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Пакетный процессор для импорта вопросов по листам
 *
 * <p>Группирует вопросы по темам (листам Excel) и сохраняет их batch-операциями.
 * Существующий вопрос обновляется только если он принадлежит той же теме и не
 * архивирован: импорт не переносит вопросы между темами и не «воскрешает»
 * архивные записи.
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
     * Валидатор импортируемого вопроса: отдаёт нормализованное содержимое
     */
    private final QuestionImportValidator questionImportValidator;

    /**
     * Публикатор событий: количество вопросов входит в дерево тем
     */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Источник времени
     */
    private final Clock clock;

    public QuestionImportBatchProcessor(QuestionRepository questionRepository,
                                        QuestionStructureService questionStructureService,
                                        QuestionImportValidator questionImportValidator,
                                        ApplicationEventPublisher eventPublisher,
                                        Clock clock) {
        this.questionRepository = questionRepository;
        this.questionStructureService = questionStructureService;
        this.questionImportValidator = questionImportValidator;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Пакетно обрабатывает вопросы одного листа (темы)
     *
     * @param rows           строки импорта одного листа
     * @param topicUuid      UUID темы
     * @param levelIds       маппинг кода уровня в ID
     * @param existingBySlug маппинг slug в данные существующих вопросов
     * @param errors         список ошибок, дополняется при обработке
     * @return количество успешно обработанных строк
     */
    @Transactional
    public int processSheet(List<QuestionImportRow> rows, UUID topicUuid,
                            Map<String, Short> levelIds,
                            Map<String, QuestionLookupData> existingBySlug,
                            List<ImportError> errors) {
        List<QuestionImportRow> newRows = new ArrayList<>();
        List<QuestionImportRow> updateRows = new ArrayList<>();

        for (QuestionImportRow row : rows) {
            QuestionLookupData existing = existingBySlug.get(row.slug());

            if (existing == null) {
                newRows.add(row);
                continue;
            }

            if (!topicUuid.equals(existing.topicUuid())) {
                errors.add(buildError(row,
                        "Вопрос с slug '" + row.slug() + "' уже существует в другой теме и не может быть перенесён импортом"));
                continue;
            }

            if (existing.status() == ContentStatus.ARCHIVED) {
                errors.add(buildError(row,
                        "Вопрос с slug '" + row.slug() + "' архивирован; сначала восстановите его"));
                continue;
            }

            updateRows.add(row);
        }

        int success = 0;

        if (!newRows.isEmpty()) {
            success += saveNewQuestions(newRows, topicUuid, levelIds, errors);
        }

        if (!updateRows.isEmpty()) {
            success += saveUpdatedQuestions(updateRows, topicUuid, levelIds, existingBySlug, errors);
        }

        return success;
    }

    private int saveNewQuestions(List<QuestionImportRow> rows, UUID topicUuid,
                                 Map<String, Short> levelIds, List<ImportError> errors) {
        Instant now = Instant.now(clock);
        List<Question> questions = new ArrayList<>();
        List<QuestionContent> structures = new ArrayList<>();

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
            questionStructureService.saveAll(questions, structures);
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
        }

        return questions.size();
    }

    private int saveUpdatedQuestions(List<QuestionImportRow> rows, UUID topicUuid,
                                     Map<String, Short> levelIds,
                                     Map<String, QuestionLookupData> existingBySlug,
                                     List<ImportError> errors) {
        Instant now = Instant.now(clock);
        List<Question> questions = new ArrayList<>();
        List<QuestionContent> structures = new ArrayList<>();

        for (QuestionImportRow row : rows) {
            try {
                QuestionLookupData existing = existingBySlug.get(row.slug());

                questions.add(updateQuestion(existing.uuid(), row, topicUuid, levelIds.get(row.levelCode()), now));
                structures.add(prepareStructure(row));
            } catch (IllegalArgumentException | IllegalStateException e) {
                errors.add(buildError(row, e.getMessage()));
            }
        }

        if (!questions.isEmpty()) {
            questionRepository.saveAll(questions);
            questionStructureService.replaceAll(questions, structures);
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
        }

        return questions.size();
    }

    private Question createQuestion(QuestionImportRow row, UUID topicUuid, Short levelId, Instant now) {
        return Question.createDraft(
                topicUuid,
                row.slug(),
                row.question(),
                row.referenceAnswer(),
                row.explanation(),
                row.type(),
                levelId,
                now
        );
    }

    private Question updateQuestion(UUID uuid, QuestionImportRow row, UUID topicUuid,
                                    Short levelId, Instant now) {
        Question question = questionRepository.findByUuidForUpdate(uuid)
                .orElseThrow(() -> new IllegalStateException("Вопрос не найден: " + uuid));

        // updateContent сам переводит PUBLISHED в DRAFT: опубликованный контент
        // нельзя менять на месте без прохождения публикации заново.
        question.updateContent(
                row.question(),
                row.referenceAnswer(),
                row.explanation(),
                row.type(),
                levelId,
                now
        );
        question.moveToTopic(topicUuid, now);

        return question;
    }

    private QuestionContent prepareStructure(QuestionImportRow row) {
        return questionImportValidator.toContent(row);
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
