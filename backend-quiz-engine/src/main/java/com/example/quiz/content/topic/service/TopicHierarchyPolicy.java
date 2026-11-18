package com.example.quiz.content.topic.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicPathMapRepository;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Правила видимости и целостности иерархии тем.
 *
 * <p>Вынесены из сервисов, чтобы одинаково применяться при обновлении,
 * публикации, архивации и восстановлении тем.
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

    public TopicHierarchyPolicy(JpaTopicRepository jpaTopicRepository,
                                TopicPathMapRepository pathMapRepository) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.pathMapRepository = pathMapRepository;
    }

    /**
     * Проверить, что все предки темы опубликованы.
     *
     * @param uuid UUID темы
     * @throws IllegalStateException если хотя бы один предок не опубликован
     */
    public void validateAncestorsPublished(UUID uuid) {
        List<UUID> ancestorUuids = pathMapRepository.findAncestorUuids(uuid);
        if (ancestorUuids.isEmpty()) {
            return;
        }

        List<String> unpublished = jpaTopicRepository.findAllById(ancestorUuids).stream()
                .filter(ancestor -> ancestor.getStatus() != ContentStatus.PUBLISHED)
                .map(Topic::getSlug)
                .sorted()
                .toList();

        if (!unpublished.isEmpty()) {
            throw new IllegalStateException(
                    "Нельзя опубликовать тему, пока не опубликованы все её предки: " + unpublished);
        }
    }

    /**
     * Проверить, что все предки темы опубликованы, без формирования исключения.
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
     * Проверить, есть ли в поддереве темы опубликованные темы.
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
     * Подсчитать опубликованные вопросы в указанных темах.
     *
     * @param topicUuids UUID тем
     * @return количество опубликованных вопросов
     */
    public long countPublishedQuestions(Collection<UUID> topicUuids) {
        if (topicUuids.isEmpty()) {
            return 0L;
        }

        return jpaTopicRepository.countQuestionsByTopicUuidsAndStatus(
                topicUuids, ContentStatus.PUBLISHED);
    }
}
