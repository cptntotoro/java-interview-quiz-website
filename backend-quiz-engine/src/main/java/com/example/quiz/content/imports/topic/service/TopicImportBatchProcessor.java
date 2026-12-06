package com.example.quiz.content.imports.topic.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.topic.model.TopicImportRow;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.service.TopicHierarchyPolicy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Пакетный процессор для импорта тем
 *
 * <p>Обрабатывает темы в порядке, подготовленном {@link TopicImportServiceImpl}:
 * родитель всегда создаётся раньше потомка. Архивные темы импортом не меняются.
 */
@Slf4j
@Service
public class TopicImportBatchProcessor {

    /**
     * Репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Правила видимости и целостности иерархии
     */
    private final TopicHierarchyPolicy hierarchyPolicy;

    /**
     * Публикатор событий изменения дерева тем
     */
    private final ApplicationEventPublisher eventPublisher;

    public TopicImportBatchProcessor(JpaTopicRepository jpaTopicRepository,
                                     TopicHierarchyPolicy hierarchyPolicy,
                                     ApplicationEventPublisher eventPublisher) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.hierarchyPolicy = hierarchyPolicy;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Обработать темы одного прохода импорта
     *
     * @param rows        строки импорта в топологическом порядке
     * @param parentUuids маппинг slug родителя в UUID; пополняется новыми темами
     * @param errors      список ошибок, дополняется при обработке
     * @return количество успешно обработанных строк
     */
    @Transactional
    public int processSheet(List<TopicImportRow> rows, Map<String, UUID> parentUuids,
                            List<ImportError> errors) {
        Instant now = Instant.now();
        int success = 0;
        boolean changed = false;

        for (TopicImportRow row : rows) {
            try {
                UUID parentUuid = resolveParentUuid(row, parentUuids);

                Optional<Topic> existing = jpaTopicRepository.findBySlug(row.slug());

                if (existing.isPresent()) {
                    updateTopic(existing.get(), row, parentUuid, now);
                } else {
                    Topic created = createTopic(row, parentUuid, now);
                    jpaTopicRepository.save(created);
                    parentUuids.put(row.slug(), created.getUuid());
                }

                success++;
                changed = true;
            } catch (IllegalArgumentException | IllegalStateException e) {
                errors.add(buildError(row, e.getMessage()));
            }
        }

        if (changed) {
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
        }

        return success;
    }

    private Topic createTopic(TopicImportRow row, UUID parentUuid, Instant now) {
        if (parentUuid != null) {
            Topic parent = jpaTopicRepository.findById(parentUuid)
                    .orElseThrow(() -> new IllegalArgumentException("Родительская тема не найдена: " + parentUuid));
            hierarchyPolicy.validateParentAllowsNewTopic(parent);
        }

        return Topic.createDraft(
                row.slug(),
                row.name(),
                row.description(),
                parentUuid,
                row.sortOrder() != null ? row.sortOrder() : 0,
                now
        );
    }

    private void updateTopic(Topic topic, TopicImportRow row, UUID parentUuid, Instant now) {
        if (topic.getStatus() == ContentStatus.ARCHIVED) {
            throw new IllegalStateException("Архивную тему нельзя изменить импортом: сначала восстановите её");
        }

        int sortOrder = row.sortOrder() != null ? row.sortOrder() : topic.getSortOrder();

        if (!Objects.equals(topic.getParentUuid(), parentUuid)) {
            validateMove(topic, parentUuid);
            topic.moveTo(parentUuid, now);
        }

        topic.updateDetails(row.name(), row.description(), sortOrder, now);
    }

    /**
     * Применить те же правила перемещения, что и админское обновление темы
     *
     * @param topic      перемещаемая тема
     * @param parentUuid UUID нового родителя или {@code null} для корня
     * @throws IllegalArgumentException если родитель не найден или перемещение создаёт цикл
     * @throws IllegalStateException    если перемещение нарушает видимость иерархии
     */
    private void validateMove(Topic topic, UUID parentUuid) {
        if (parentUuid == null) {
            return;
        }

        hierarchyPolicy.validateNotOwnDescendant(topic, parentUuid);

        Topic parent = jpaTopicRepository.findById(parentUuid)
                .orElseThrow(() -> new IllegalArgumentException("Родительская тема не найдена: " + parentUuid));

        hierarchyPolicy.validateMove(topic, parent);
    }

    private UUID resolveParentUuid(TopicImportRow row, Map<String, UUID> parentUuids) {
        if (row.parentSlug() == null || row.parentSlug().isBlank()) {
            return null;
        }

        UUID parentUuid = parentUuids.get(row.parentSlug());

        if (parentUuid == null) {
            throw new IllegalArgumentException("Родительская тема не найдена: " + row.parentSlug());
        }

        return parentUuid;
    }

    private ImportError buildError(TopicImportRow row, String message) {
        return ImportError.builder()
                .sheet(row.getSheetName())
                .row(row.getRowNumber())
                .slug(row.slug())
                .message(message)
                .build();
    }
}
