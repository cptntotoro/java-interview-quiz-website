package com.example.quiz.content.topic.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.OrphanReason;
import com.example.quiz.content.topic.entity.Topic;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Диагностика дерева тем: определяет, какие ветки отфильтрованы по статусу и почему узел оказался в корне
 *
 * <p>{@link OrphanReason#PARENT_ARCHIVED} и {@link OrphanReason#PARENT_MISSING} штатным API
 * не создаются: архивация каскадно переводит в {@code ARCHIVED} всех неархивных потомков,
 * а внешний ключ гарантирует существование родителя. Такие узлы — признак legacy или
 * повреждённых данных
 */
@Slf4j
@Component
public class TopicTreeDiagnostics {

    /**
     * Результат диагностики
     *
     * @param parentStatusByTopic статус родителя для каждой темы ({@code null}, если родителя нет)
     * @param orphanReasonByTopic причина, по которой тема показана в корне
     * @param anomalies           темы с потерянным или архивным родителем
     */
    public record Diagnostics(Map<UUID, ContentStatus> parentStatusByTopic,
                              Map<UUID, OrphanReason> orphanReasonByTopic,
                              List<String> anomalies) {

        public Diagnostics {
            parentStatusByTopic = Collections.unmodifiableMap(new HashMap<>(parentStatusByTopic));
            orphanReasonByTopic = Collections.unmodifiableMap(new HashMap<>(orphanReasonByTopic));
            anomalies = List.copyOf(anomalies);
        }
    }

    /**
     * Проанализировать выборку тем
     *
     * @param visibleTopics  темы, попавшие в дерево
     * @param parentStatuses статусы родителей, не попавших в выборку (по UUID)
     * @param status         статус, по которому отфильтровано дерево (для лога)
     * @return диагностика отфильтрованных веток
     */
    public Diagnostics analyze(List<Topic> visibleTopics,
                               Map<UUID, ContentStatus> parentStatuses,
                               ContentStatus status) {
        Map<UUID, ContentStatus> visibleStatuses = new HashMap<>(visibleTopics.size() * 2);
        for (Topic topic : visibleTopics) {
            visibleStatuses.put(topic.getUuid(), topic.getStatus());
        }

        Map<UUID, ContentStatus> parentStatusByTopic = new HashMap<>(visibleTopics.size() * 2);
        Map<UUID, OrphanReason> orphanReasonByTopic = new HashMap<>(visibleTopics.size() * 2);
        List<String> anomalies = new ArrayList<>();

        for (Topic topic : visibleTopics) {
            UUID parentUuid = topic.getParentUuid();

            if (parentUuid == null) {
                parentStatusByTopic.put(topic.getUuid(), null);
                orphanReasonByTopic.put(topic.getUuid(), OrphanReason.NONE);
                continue;
            }

            ContentStatus parentStatus;
            OrphanReason reason;

            if (visibleStatuses.containsKey(parentUuid)) {
                parentStatus = visibleStatuses.get(parentUuid);
                reason = OrphanReason.NONE;
            } else {
                parentStatus = parentStatuses.get(parentUuid);
                reason = resolveOrphanReason(parentStatus);
            }

            parentStatusByTopic.put(topic.getUuid(), parentStatus);
            orphanReasonByTopic.put(topic.getUuid(), reason);

            if (reason == OrphanReason.PARENT_ARCHIVED || reason == OrphanReason.PARENT_MISSING) {
                anomalies.add(topic.getSlug() + " (" + reason + ", parent=" + parentUuid + ")");
            }
        }

        if (!anomalies.isEmpty()) {
            log.warn("Admin topic tree contains detached topics for status {}: {}", status, anomalies);
        }

        return new Diagnostics(parentStatusByTopic, orphanReasonByTopic, anomalies);
    }

    private static OrphanReason resolveOrphanReason(ContentStatus parentStatus) {
        if (parentStatus == null) {
            return OrphanReason.PARENT_MISSING;
        }

        if (parentStatus == ContentStatus.ARCHIVED) {
            return OrphanReason.PARENT_ARCHIVED;
        }

        return OrphanReason.PARENT_FILTERED;
    }
}
