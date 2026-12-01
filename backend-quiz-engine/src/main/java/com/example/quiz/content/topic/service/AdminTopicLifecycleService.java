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

import java.time.Clock;
import java.time.Instant;
import java.util.*;

/**
 * Сервис жизненного цикла темы: публикация, каскадная архивация и восстановление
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

    /**
     * Источник времени
     */
    private final Clock clock;

    public AdminTopicLifecycleService(JpaTopicRepository jpaTopicRepository,
                                      TopicPathMapRepository pathMapRepository,
                                      TopicHierarchyPolicy hierarchyPolicy,
                                      ApplicationEventPublisher eventPublisher,
                                      Clock clock) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.pathMapRepository = pathMapRepository;
        this.hierarchyPolicy = hierarchyPolicy;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Опубликовать тему
     *
     * <p>Публикация разрешена только при полностью опубликованной цепочке предков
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

        topic.publish(Instant.now(clock));

        Topic saved = jpaTopicRepository.save(topic);
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    /**
     * Архивировать тему и всех её неархивных потомков одной операцией
     *
     * <p>В архив переводятся и {@code DRAFT}, и {@code PUBLISHED} потомки:
     * иначе неархивная ветка осталась бы под архивным родителем и в дереве
     * выглядела бы «сиротой» в корне. Уже архивные потомки не меняются —
     * они принадлежат другим операциям. Операцию можно откатить через {@link #restore(UUID)}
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

        List<Topic> affected = collectAffectedTopics(target, true);
        long hiddenPublishedQuestions = hierarchyPolicy.countPublishedQuestions(publishedUuids(affected));

        UUID operationId = UUID.randomUUID();
        Instant now = Instant.now(clock);

        for (Topic topic : affected) {
            topic.archive(now, operationId);
        }

        jpaTopicRepository.flush();
        eventPublisher.publishEvent(new TopicTreeChangedEvent());

        return new TopicArchiveResponse(operationId, affected.size(), hiddenPublishedQuestions);
    }

    /**
     * Восстановить все темы операции архивации, в которую входила указанная тема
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
        Instant now = Instant.now(clock);

        // Legacy-запись: архивирована до появления операций
        if (operationId == null) {
            validateNoArchivedAncestors(List.of(target));
            target.restore(now);
            jpaTopicRepository.flush();
            eventPublisher.publishEvent(new TopicTreeChangedEvent());
            return new TopicRestoreResponse(1, target.getStatus() == ContentStatus.DRAFT ? 1 : 0);
        }

        List<Topic> operationTopics = jpaTopicRepository.findAllByArchiveOperationUuidForUpdate(operationId);
        if (operationTopics.isEmpty()) {
            throw new IllegalStateException("Операция архивации не найдена");
        }

        // Восстановление не должно вернуть тему под архивного предка из другой операции
        validateNoArchivedAncestors(operationTopics);

        for (Topic topic : operationTopics) {
            topic.restore(now);
        }

        // flush нужен, чтобы проверка предков увидела восстановленные статусы всей операции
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
     * Оценить, сколько опубликованных тем и вопросов будет скрыто при архивации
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

        List<UUID> affectedUuids = publishedUuids(collectAffectedTopics(target, false));

        return new TopicArchiveImpactResponse(
                affectedUuids.size(),
                hierarchyPolicy.countPublishedQuestions(affectedUuids)
        );
    }

    /**
     * Собрать тему и её неархивных потомков — всё, что уйдёт в архив
     *
     * <p>DRAFT-потомки тоже попадают в выборку: иначе они остались бы
     * неархивными под архивным родителем. Уже архивные потомки пропускаются,
     * чтобы не перепривязывать их к новой операции архивации.
     *
     * @param target          тема, с которой начинается операция
     * @param lockDescendants блокировать ли потомков на время операции
     * @return тема и её неархивные потомки
     */
    private List<Topic> collectAffectedTopics(Topic target, boolean lockDescendants) {
        List<UUID> descendantUuids = pathMapRepository.findDescendantUuids(target.getUuid());

        if (descendantUuids.isEmpty()) {
            return List.of(target);
        }

        List<Topic> descendants = lockDescendants
                ? jpaTopicRepository.findAllByUuidInForUpdate(descendantUuids)
                : jpaTopicRepository.findAllById(descendantUuids);

        List<Topic> affected = new ArrayList<>(descendants.size() + 1);
        affected.add(target);

        for (Topic descendant : descendants) {
            if (descendant.getStatus() != ContentStatus.ARCHIVED) {
                affected.add(descendant);
            }
        }

        return affected;
    }

    /**
     * Проверить, что вне восстанавливаемой операции нет архивных предков
     *
     * <p>Иначе после восстановления неархивная тема оказалась бы под архивным
     * родителем и снова «всплыла» бы в корень дерева
     *
     * @param operationTopics темы восстанавливаемой операции
     * @throws IllegalStateException если хотя бы один внешний предок архивирован
     */
    private void validateNoArchivedAncestors(List<Topic> operationTopics) {
        Set<UUID> operationUuids = new HashSet<>(operationTopics.size() * 2);
        for (Topic topic : operationTopics) {
            operationUuids.add(topic.getUuid());
        }

        Set<UUID> ancestorUuids = new HashSet<>();
        for (Topic topic : operationTopics) {
            for (UUID ancestorUuid : pathMapRepository.findAncestorUuids(topic.getUuid())) {
                if (!operationUuids.contains(ancestorUuid)) {
                    ancestorUuids.add(ancestorUuid);
                }
            }
        }

        if (ancestorUuids.isEmpty()) {
            return;
        }

        List<String> archived = jpaTopicRepository.findAllById(ancestorUuids).stream()
                .filter(ancestor -> ancestor.getStatus() == ContentStatus.ARCHIVED)
                .map(Topic::getSlug)
                .sorted()
                .toList();

        if (!archived.isEmpty()) {
            throw new IllegalStateException("Нельзя восстановить тему, пока архивны её предки: " + archived);
        }
    }

    private static List<UUID> publishedUuids(List<Topic> topics) {
        return topics.stream()
                .filter(topic -> topic.getStatus() == ContentStatus.PUBLISHED)
                .map(Topic::getUuid)
                .toList();
    }

    private Topic lockTopic(UUID uuid) {
        return jpaTopicRepository.findByUuidForUpdate(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));
    }
}
