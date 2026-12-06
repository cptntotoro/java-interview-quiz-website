package com.example.quiz.content.question.policy;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.service.TopicHierarchyPolicy;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * Правила взаимодействия вопросов и тем
 *
 * <p>Единая точка проверок для admin API и импорта: нельзя создавать и
 * редактировать вопросы под архивной темой, нельзя публиковать вопрос, пока
 * не опубликована вся цепочка темы
 */
@Component
public class QuestionTopicPolicy {

    /**
     * Правила видимости и целостности иерархии тем
     */
    private final TopicHierarchyPolicy hierarchyPolicy;

    public QuestionTopicPolicy(TopicHierarchyPolicy hierarchyPolicy) {
        this.hierarchyPolicy = hierarchyPolicy;
    }

    /**
     * Проверить, что тема и все её предки не архивны
     *
     * @param topicUuid UUID темы
     * @throws com.example.quiz.common.exception.TopicNotFoundException если тема не найдена
     * @throws IllegalStateException если тема или предок архивны
     */
    public void validateAcceptsContent(UUID topicUuid) {
        Topic topic = hierarchyPolicy.requireTopic(topicUuid);

        if (topic.getStatus() == ContentStatus.ARCHIVED) {
            throw new IllegalStateException("Нельзя создавать или изменять вопросы в архивной теме: " + topic.getSlug());
        }

        List<String> archivedAncestors = hierarchyPolicy.findArchivedAncestorSlugs(topicUuid);

        if (!archivedAncestors.isEmpty()) {
            throw new IllegalStateException("Нельзя создавать или изменять вопросы: архивны предки темы " + archivedAncestors);
        }
    }

    /**
     * Проверить, что тема и все её предки опубликованы
     *
     * @param topicUuid UUID темы
     * @throws com.example.quiz.common.exception.TopicNotFoundException если тема не найдена
     * @throws IllegalStateException если цепочка не опубликована
     */
    public void validatePublishedChain(UUID topicUuid) {
        Topic topic = hierarchyPolicy.requireTopic(topicUuid);

        if (topic.getStatus() != ContentStatus.PUBLISHED) {
            throw new IllegalStateException(
                    "Нельзя опубликовать вопрос, пока тема не опубликована: " + topic.getSlug()
                            + " (" + topic.getStatus() + ")");
        }

        hierarchyPolicy.validateAncestorsPublished(topicUuid);
    }

    /**
     * Проверить, что тема не архивна (для восстановления вопроса)
     *
     * @param topicUuid UUID темы
     * @throws com.example.quiz.common.exception.TopicNotFoundException если тема не найдена
     * @throws IllegalStateException если тема архивна
     */
    public void validateNotArchived(UUID topicUuid) {
        Topic topic = hierarchyPolicy.requireTopic(topicUuid);

        if (topic.getStatus() == ContentStatus.ARCHIVED) {
            throw new IllegalStateException("Сначала восстановите тему: " + topic.getSlug());
        }
    }

    /**
     * Проверить, опубликована ли вся цепочка темы
     *
     * @param topicUuid UUID темы
     * @return true, если тема и все предки PUBLISHED
     */
    public boolean isPublishedChain(UUID topicUuid) {
        Topic topic = hierarchyPolicy.requireTopic(topicUuid);
        return topic.getStatus() == ContentStatus.PUBLISHED && hierarchyPolicy.ancestorsPublished(topicUuid);
    }
}
