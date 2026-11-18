package com.example.quiz.content.topic.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.OrphanReason;
import com.example.quiz.content.topic.dto.TopicTreeNode;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.tree.TopicTreeBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Построение админского дерева тем и диагностика отфильтрованных веток.
 */
@Slf4j
@Service
public class AdminTopicTreeService {

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Строитель дерева тем
     */
    private final TopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder;

    public AdminTopicTreeService(JpaTopicRepository jpaTopicRepository,
                                 TopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.topicTreeBuilder = topicTreeBuilder;
    }

    /**
     * Получить дерево тем с фильтрацией по статусу.
     *
     * <p>Возвращает темы в виде дерева с иерархической структурой.
     * Используется для отображения дерева тем в админке и на фронтенде.
     *
     * @param status фильтр по статусу (по умолчанию PUBLISHED)
     * @return список корневых узлов дерева (содержит все дочерние темы)
     */
    @Cacheable(value = "topicTree", key = "'admin:' + #status.name()", sync = true)
    public List<TopicTreeNode> getTopicTree(ContentStatus status) {
        List<Topic> allTopics = jpaTopicRepository.findAllByStatusOrderBySortOrderAscUuidAsc(status);

        if (allTopics.isEmpty()) {
            return List.of();
        }

        Map<UUID, Topic> byUuid = allTopics.stream()
                .collect(Collectors.toMap(Topic::getUuid, topic -> topic));

        Set<UUID> parentUuids = allTopics.stream()
                .map(Topic::getParentUuid)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        Map<UUID, ContentStatus> parentStatuses = new HashMap<>();
        if (!parentUuids.isEmpty()) {
            jpaTopicRepository.findAllById(parentUuids)
                    .forEach(parent -> parentStatuses.put(parent.getUuid(), parent.getStatus()));
        }

        Map<UUID, ContentStatus> nodeParentStatus = new HashMap<>();
        Map<UUID, OrphanReason> orphanReasons = new HashMap<>();
        List<String> anomalies = new ArrayList<>();

        for (Topic topic : allTopics) {
            UUID parentUuid = topic.getParentUuid();
            ContentStatus parentStatus = null;
            OrphanReason reason = OrphanReason.NONE;

            if (parentUuid != null) {
                Topic parentInTree = byUuid.get(parentUuid);

                if (parentInTree != null) {
                    parentStatus = parentInTree.getStatus();
                } else {
                    parentStatus = parentStatuses.get(parentUuid);

                    if (parentStatus == null) {
                        reason = OrphanReason.PARENT_MISSING;
                    } else if (parentStatus == ContentStatus.ARCHIVED) {
                        reason = OrphanReason.PARENT_ARCHIVED;
                    } else {
                        reason = OrphanReason.PARENT_FILTERED;
                    }
                }
            }

            nodeParentStatus.put(topic.getUuid(), parentStatus);
            orphanReasons.put(topic.getUuid(), reason);

            if (reason == OrphanReason.PARENT_ARCHIVED || reason == OrphanReason.PARENT_MISSING) {
                anomalies.add(topic.getSlug() + " (" + reason + ", parent=" + parentUuid + ")");
            }
        }

        if (!anomalies.isEmpty()) {
            log.warn("Admin topic tree contains detached topics for status {}: {}", status, anomalies);
        }

        Collection<UUID> topicUuids = allTopics.stream()
                .map(Topic::getUuid)
                .toList();
        Map<UUID, Long> questionCounts = jpaTopicRepository.countQuestionsByTopicUuids(topicUuids);

        List<TopicTreeNode> tree = topicTreeBuilder.buildTree(allTopics, (topic, depth, children) -> {
            long count = questionCounts.getOrDefault(topic.getUuid(), 0L);
            return TopicTreeNode.of(
                    topic.getUuid().toString(),
                    topic.getSlug(),
                    topic.getName(),
                    topic.getDescription(),
                    depth,
                    topic.getStatus(),
                    nodeParentStatus.get(topic.getUuid()),
                    orphanReasons.get(topic.getUuid()),
                    topic.getSortOrder(),
                    (int) count,
                    children
            );
        });

        List<TopicTreeNode> result = new ArrayList<>(tree.size());
        for (TopicTreeNode node : tree) {
            result.add(accumulateQuestionCount(node));
        }

        return result;
    }

    /**
     * Рекурсивно накопить questionCount для каждого узла.
     *
     * <p>questionCount = количество вопросов в теме + все вопросы дочерних тем.
     *
     * @param node узел дерева
     * @return новый узел с накопленным questionCount
     */
    private TopicTreeNode accumulateQuestionCount(TopicTreeNode node) {
        int count = node.questionCount();
        List<TopicTreeNode> children = new ArrayList<>(node.children().size());

        for (TopicTreeNode child : node.children()) {
            TopicTreeNode accumulatedChild = accumulateQuestionCount(child);
            count += accumulatedChild.questionCount();
            children.add(accumulatedChild);
        }

        return TopicTreeNode.of(
                node.uuid(),
                node.slug(),
                node.name(),
                node.description(),
                node.depth(),
                node.status(),
                node.parentStatus(),
                node.orphanReason(),
                node.sortOrder(),
                count,
                children
        );
    }
}
