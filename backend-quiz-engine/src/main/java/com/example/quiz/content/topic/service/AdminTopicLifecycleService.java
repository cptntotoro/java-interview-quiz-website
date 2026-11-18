package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.TopicArchiveImpactResponse;
import com.example.quiz.content.topic.dto.TopicArchiveResponse;
import com.example.quiz.content.topic.dto.TopicRestoreResponse;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicPathMapRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Жизненный цикл темы: публикация, каскадная архивация и восстановление.
 */
@Service
public class AdminTopicLifecycleService {

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Репозиторий Closure Table
     */
    private final TopicPathMapRepository pathMapRepository;

    /**
     * Правила видимости и целостности иерархии
     */
    private final TopicHierarchyPolicy hierarchyPolicy;

    /**
     * Публикатор событий изменения дерева тем
     */
    private final ApplicationEventPublisher eventPublisher;

    public AdminTopicLifecycleService(JpaTopicRepository jpaTopicRepository,
                                      TopicPathMapRepository pathMapRepository,
                                      TopicHierarchyPolicy hierarchyPolicy,
                                      ApplicationEventPublisher eventPublisher) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.pathMapRepository = pathMapRepository;
        this.hierarchyPolicy = hierarchyPolicy;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Опубликовать тему.
     *
     * <p>Публикация разрешена только при полностью опубликованной цепочке предков.
     *
     * @param uuid UUID темы
     * @return опубликованная тема
     */
    @Transactional
    public Topic publish(UUID uuid) {
        Topic topic = lockTopic(uuid);

        if (!topic.getStatus().canPublish()) {
            throw new IllegalStateException("Только темы из черновика могут быть опубликованы");
        }

        hierarchyPolicy.validateAncestorsPublished(uuid);

        topic.publish(Instant.now());

        Topic saved = jpaTopicRepository.save(topic);
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    /**
     * Архивировать тему и всех её опубликованных потомков одной операцией.
     *
     * <p>DRAFT-потомки не меняются: они и так не видны публично. Операцию можно
     * откатить через {@link #restore(UUID)}.
     *
     * @param uuid UUID темы
     * @return результат архивации с идентификатором операции
     */
    @Transactional
    public TopicArchiveResponse archive(UUID uuid) {
        Topic target = lockTopic(uuid);

        if (!target.getStatus().canArchive()) {
            throw new IllegalStateException("Архивированные темы не могут быть архивированы");
        }

        List<UUID> descendantUuids = pathMapRepository.findDescendantUuids(uuid);
        List<Topic> descendants = descendantUuids.isEmpty()
                ? List.of()
                : jpaTopicRepository.findAllByUuidInForUpdate(descendantUuids);

        List<Topic> affected = new ArrayList<>();
        affected.add(target);

        for (Topic descendant : descendants) {
            // DRAFT-потомки не трогаем: они и так не видны публично.
            if (descendant.getStatus() == ContentStatus.PUBLISHED) {
                affected.add(descendant);
            }
        }

        List<UUID> affectedUuids = affected.stream()
                .filter(topic -> topic.getStatus() == ContentStatus.PUBLISHED)
                .map(Topic::getUuid)
                .toList();
        long hiddenPublishedQuestions = hierarchyPolicy.countPublishedQuestions(affectedUuids);

        UUID operationId = UUID.randomUUID();
        Instant now = Instant.now();

        for (Topic topic : affected) {
            topic.archive(now, operationId);
        }

        jpaTopicRepository.flush();
        eventPublisher.publishEvent(new TopicTreeChangedEvent());

        return new TopicArchiveResponse(operationId, affected.size(), hiddenPublishedQuestions);
    }

    /**
     * Восстановить все темы операции архивации, в которую входила указанная тема.
     *
     * @param uuid UUID любой темы из операции
     * @return результат восстановления
     */
    @Transactional
    public TopicRestoreResponse restore(UUID uuid) {
        Topic target = lockTopic(uuid);

        if (!target.getStatus().canRestore()) {
            throw new IllegalStateException("Восстановить можно только архивную тему");
        }

        UUID operationId = target.getArchiveOperationUuid();
        Instant now = Instant.now();

        // Legacy-запись: архивирована до появления операций.
        if (operationId == null) {
            target.restore(now);
            jpaTopicRepository.flush();
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
            return new TopicRestoreResponse(1, target.getStatus() == ContentStatus.DRAFT ? 1 : 0);
        }

        List<Topic> operationTopics = jpaTopicRepository.findAllByArchiveOperationUuidForUpdate(operationId);
        if (operationTopics.isEmpty()) {
            throw new IllegalStateException("Операция архивации не найдена");
        }

        for (Topic topic : operationTopics) {
            topic.restore(now);
        }

        // flush нужен, чтобы проверка предков увидела восстановленные статусы всей операции.
        jpaTopicRepository.flush();

        int demotedToDraft = 0;
        for (Topic topic : operationTopics) {
            if (topic.getStatus() == ContentStatus.PUBLISHED
                    && !hierarchyPolicy.ancestorsPublished(topic.getUuid())) {
                topic.demoteToDraft(now);
                demotedToDraft++;
            }
        }

        if (demotedToDraft > 0) {
            jpaTopicRepository.flush();
        }

        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return new TopicRestoreResponse(operationTopics.size(), demotedToDraft);
    }

    /**
     * Оценить, сколько опубликованных тем и вопросов будет скрыто при архивации.
     *
     * @param uuid UUID темы
     * @return влияние архивации на публичный каталог
     */
    @Transactional(readOnly = true)
    public TopicArchiveImpactResponse getArchiveImpact(UUID uuid) {
        Topic target = jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));

        if (!target.getStatus().canArchive()) {
            throw new IllegalStateException("Архивированные темы не могут быть архивированы");
        }

        List<UUID> descendantUuids = pathMapRepository.findDescendantUuids(uuid);
        List<Topic> descendants = descendantUuids.isEmpty()
                ? List.of()
                : jpaTopicRepository.findAllById(descendantUuids);

        long publishedTopics = target.getStatus() == ContentStatus.PUBLISHED ? 1 : 0;
        List<UUID> affectedUuids = new ArrayList<>();
        if (publishedTopics == 1) {
            affectedUuids.add(uuid);
        }

        for (Topic descendant : descendants) {
            if (descendant.getStatus() == ContentStatus.PUBLISHED) {
                publishedTopics++;
                affectedUuids.add(descendant.getUuid());
            }
        }

        return new TopicArchiveImpactResponse(
                publishedTopics,
                hierarchyPolicy.countPublishedQuestions(affectedUuids)
        );
    }

    private Topic lockTopic(UUID uuid) {
        return jpaTopicRepository.findByUuidForUpdate(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));
    }
}
