package com.example.quiz.content.imports.question.service.archive;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.question.model.PreparedQuestionImport;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.repository.QuestionArchiveRepository;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Реализация сервиса архивации вопросов
 *
 * <p>Архивирует вопросы темы, отсутствующие в импортированном снимке.
 * Архивация выполняется только для листов без ошибок
 */
@Slf4j
@Service
public class QuestionImportArchiveServiceImpl implements QuestionImportArchiveService {

    private final QuestionArchiveRepository archiveRepository;

    /**
     * Публикатор событий: количество вопросов входит в дерево тем
     */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Источник времени
     */
    private final Clock clock;

    /**
     * Конструирует сервис архивации.
     *
     * @param archiveRepository репозиторий для архивации вопросов
     * @param eventPublisher    публикатор событий изменения дерева тем
     * @param clock             источник времени
     */
    public QuestionImportArchiveServiceImpl(QuestionArchiveRepository archiveRepository,
                                            ApplicationEventPublisher eventPublisher,
                                            Clock clock) {
        this.archiveRepository = archiveRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Архивирует отсутствующие вопросы только в листах без ошибок.
     *
     * <p>Алгоритм:
     * <ol>
     *   <li>Для каждого валидного листа без ошибок</li>
     *   <li>Собирает slug вопросов из импорта</li>
     *   <li>Архивирует вопросы темы, отсутствующие в этом списке</li>
     * </ol>
     *
     * @param readResult       результат чтения Excel
     * @param prepared         подготовленные данные импорта
     * @param sheetsWithErrors листы, содержащие ошибки (исключаются из архивации)
     */
    @Override
    public void archiveMissingQuestions(ExcelReadResult<QuestionImportRow> readResult,
                                        PreparedQuestionImport prepared,
                                        Set<String> sheetsWithErrors) {
        int totalArchived = 0;

        for (String topicSlug : readResult.validSheets()) {
            if (sheetsWithErrors.contains(topicSlug)) {
                log.debug("Пропущена архивация для темы '{}': есть ошибки", topicSlug);
                continue;
            }

            UUID topicUuid = prepared.topicUuids().get(topicSlug);

            if (topicUuid == null) {
                continue;
            }

            List<String> importedSlugs = prepared.rows().stream()
                    .filter(row -> topicSlug.equals(row.topicSlug()))
                    .map(QuestionImportRow::slug)
                    .distinct()
                    .toList();

            int archived = archiveRepository.archiveMissingQuestions(
                    topicUuid, importedSlugs, UUID.randomUUID(), Instant.now(clock));
            totalArchived += archived;
            log.info("Архивировано {} вопросов в теме '{}' (slug '{}')", archived, topicSlug, topicSlug);
        }

        log.info("Архивация завершена: всего архивировано {} вопросов", totalArchived);

        if (totalArchived > 0) {
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
        }
    }
}
