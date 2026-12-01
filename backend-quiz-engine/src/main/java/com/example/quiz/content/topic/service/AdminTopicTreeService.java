package com.example.quiz.content.topic.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.TopicTreeNode;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicQuestionStatsRepository;
import com.example.quiz.content.topic.tree.TopicTreeBuilder;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Сервис построения админского дерева тем
 */
@Service
public class AdminTopicTreeService {

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Статистика вопросов по темам
     */
    private final TopicQuestionStatsRepository questionStatsRepository;

    /**
     * Диагностика отфильтрованных веток
     */
    private final TopicTreeDiagnostics diagnostics;

    /**
     * Строитель дерева тем
     */
    private final TopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder;

    public AdminTopicTreeService(JpaTopicRepository jpaTopicRepository,
                                 TopicQuestionStatsRepository questionStatsRepository,
                                 TopicTreeDiagnostics diagnostics,
                                 TopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.questionStatsRepository = questionStatsRepository;
        this.diagnostics = diagnostics;
        this.topicTreeBuilder = topicTreeBuilder;
    }

    /**
     * Получить дерево тем с фильтрацией по статусу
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

        TopicTreeDiagnostics.Diagnostics treeDiagnostics = diagnostics.analyze(
                allTopics,
                loadParentStatuses(allTopics),
                status
        );

        Collection<UUID> topicUuids = allTopics.stream()
                .map(Topic::getUuid)
                .toList();
        Map<UUID, Long> questionCounts = questionStatsRepository.countByTopicUuids(topicUuids);

        List<TopicTreeNode> tree = topicTreeBuilder.buildTree(allTopics, (topic, depth, children) -> {
            long count = questionCounts.getOrDefault(topic.getUuid(), 0L);
            return TopicTreeNode.of(
                    topic.getUuid().toString(),
                    topic.getSlug(),
                    topic.getName(),
                    topic.getDescription(),
                    depth,
                    topic.getStatus(),
                    treeDiagnostics.parentStatusByTopic().get(topic.getUuid()),
                    treeDiagnostics.orphanReasonByTopic().get(topic.getUuid()),
                    topic.getSortOrder(),
                    count,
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
     * Загрузить статусы родителей, которые не попали в выборку
     *
     * @param topics темы выборки
     * @return мапа UUID родителя - статус
     */
    private Map<UUID, ContentStatus> loadParentStatuses(List<Topic> topics) {
        Set<UUID> parentUuids = topics.stream()
                .map(Topic::getParentUuid)
                .filter(Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet());

        if (parentUuids.isEmpty()) {
            return Map.of();
        }

        Map<UUID, ContentStatus> parentStatuses = new HashMap<>(parentUuids.size() * 2);
        jpaTopicRepository.findAllById(parentUuids)
                .forEach(parent -> parentStatuses.put(parent.getUuid(), parent.getStatus()));
        return parentStatuses;
    }

    /**
     * Рекурсивно накопить questionCount для каждого узла
     *
     * <p>questionCount = количество вопросов в теме + все вопросы дочерних тем
     *
     * @param node узел дерева
     * @return новый узел с накопленным questionCount
     */
    private TopicTreeNode accumulateQuestionCount(TopicTreeNode node) {
        long count = node.questionCount();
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
