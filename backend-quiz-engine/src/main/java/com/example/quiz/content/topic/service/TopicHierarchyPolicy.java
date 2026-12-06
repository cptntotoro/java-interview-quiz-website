package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicPathMapRepository;
import com.example.quiz.content.topic.repository.TopicQuestionStatsRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Правила видимости и целостности иерархии тем
 */
@Component
public class TopicHierarchyPolicy {

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Репозиторий Closure Table
     */
    private final TopicPathMapRepository pathMapRepository;

    /**
     * Статистика вопросов по темам
     */
    private final TopicQuestionStatsRepository questionStatsRepository;

    public TopicHierarchyPolicy(JpaTopicRepository jpaTopicRepository,
                                TopicPathMapRepository pathMapRepository,
                                TopicQuestionStatsRepository questionStatsRepository) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.pathMapRepository = pathMapRepository;
        this.questionStatsRepository = questionStatsRepository;
    }

    /**
     * Проверить, что все предки темы опубликованы
     *
     * @param uuid UUID темы
     * @throws IllegalStateException если хотя бы один предок не опубликован
     */
    public void validateAncestorsPublished(UUID uuid) {        List<UUID> ancestorUuids = pathMapRepository.findAncestorUuids(uuid);
        if (ancestorUuids.isEmpty()) {
            return;
        }

        List<String> unpublished = jpaTopicRepository.findAllById(ancestorUuids).stream()
                .filter(ancestor -> ancestor.getStatus() != ContentStatus.PUBLISHED)
                .map(Topic::getSlug)
                .sorted()
                .toList();

        if (!unpublished.isEmpty()) {
            throw new IllegalStateException("Нельзя опубликовать тему, пока не опубликованы все её предки: " + unpublished);
        }
    }

    /**
     * Проверить, что все предки темы опубликованы, без формирования исключения
     *
     * @param uuid UUID темы
     * @return true, если цепочка предков полностью опубликована
     */
    public boolean ancestorsPublished(UUID uuid) {
        List<UUID> ancestorUuids = pathMapRepository.findAncestorUuids(uuid);
        if (ancestorUuids.isEmpty()) {
            return true;
        }

        return jpaTopicRepository.findAllById(ancestorUuids).stream()
                .allMatch(ancestor -> ancestor.getStatus() == ContentStatus.PUBLISHED);
    }

    /**
     * Проверить, есть ли в поддереве темы опубликованные темы
     *
     * @param uuid UUID корня поддерева
     * @return true, если хотя бы один потомок опубликован
     */
    public boolean subtreeHasPublishedTopic(UUID uuid) {
        List<UUID> descendantUuids = pathMapRepository.findDescendantUuids(uuid);
        if (descendantUuids.isEmpty()) {
            return false;
        }

        return jpaTopicRepository.findAllById(descendantUuids).stream()
                .anyMatch(descendant -> descendant.getStatus() == ContentStatus.PUBLISHED);
    }

    /**
     * Проверить, что тему можно переместить под указанного родителя
     *
     * <p>Единая точка правил перемещения: используется и админским обновлением,
     * и импортом тем, чтобы оба входа подчинялись одним инвариантам.
     *
     * @param topic     перемещаемая тема
     * @param newParent новый родитель или {@code null} для переноса в корень
     * @throws IllegalStateException если перемещение нарушает видимость иерархии
     */
    public void validateMove(Topic topic, Topic newParent) {
        if (newParent == null) {
            return;
        }

        if (newParent.getStatus() == ContentStatus.ARCHIVED) {
            throw new IllegalStateException("Нельзя переместить тему под архивного родителя");
        }

        if (topic.getStatus() == ContentStatus.PUBLISHED
                && newParent.getStatus() != ContentStatus.PUBLISHED) {
            throw new IllegalStateException("Опубликованную тему нельзя переместить под неопубликованного родителя");
        }

        // Если сама тема черновик, но в её поддереве есть опубликованные потомки,
        // перенос под неопубликованного родителя создаст недопустимую цепочку предков
        if (newParent.getStatus() != ContentStatus.PUBLISHED
                && subtreeHasPublishedTopic(topic.getUuid())) {
            throw new IllegalStateException("Нельзя переместить поддерево с опубликованными темами под неопубликованного родителя");
        }
    }

    /**
     * Проверить, что под родителя можно создать новую тему
     *
     * <p>Новая тема всегда создаётся в статусе {@code DRAFT}, поэтому
     * единственное ограничение — родитель не должен быть архивным.
     *
     * @param parent родительская тема
     * @throws IllegalStateException если родитель архивирован
     */
    public void validateParentAllowsNewTopic(Topic parent) {
        if (parent.getStatus() == ContentStatus.ARCHIVED) {
            throw new IllegalStateException("Нельзя создать тему под архивной темой: " + parent.getSlug());
        }
    }

    /**
     * Проверить, что новый родитель не является потомком перемещаемой темы
     *
     * @param topic         перемещаемая тема
     * @param newParentUuid UUID нового родителя
     * @throws IllegalArgumentException если перемещение создаст цикл
     */
    public void validateNotOwnDescendant(Topic topic, UUID newParentUuid) {
        if (pathMapRepository.isDescendant(topic.getUuid(), newParentUuid)) {
            throw new IllegalArgumentException("Нельзя переместить тему внутрь собственного поддерева");
        }
    }

    /**
     * Подсчитать опубликованные вопросы в указанных темах
     *
     * @param topicUuids UUID тем
     * @return количество опубликованных вопросов
     */
    public long countPublishedQuestions(Collection<UUID> topicUuids) {
        if (topicUuids.isEmpty()) {
            return 0L;
        }

        return questionStatsRepository.countByTopicUuidsAndStatus(topicUuids, ContentStatus.PUBLISHED);
    }

    /**
     * Загрузить тему или бросить 404
     *
     * @param uuid UUID темы
     * @return тема
     * @throws TopicNotFoundException если тема не найдена
     */
    public Topic requireTopic(UUID uuid) {
        return jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));
    }

    /**
     * Получить слаги архивных предков темы
     *
     * @param uuid UUID темы
     * @return отсортированные слаги архивных предков
     */
    public List<String> findArchivedAncestorSlugs(UUID uuid) {
        List<UUID> ancestorUuids = pathMapRepository.findAncestorUuids(uuid);

        if (ancestorUuids.isEmpty()) {
            return List.of();
        }

        return jpaTopicRepository.findAllById(ancestorUuids).stream()
                .filter(ancestor -> ancestor.getStatus() == ContentStatus.ARCHIVED)
                .map(Topic::getSlug)
                .sorted()
                .toList();
    }
}
