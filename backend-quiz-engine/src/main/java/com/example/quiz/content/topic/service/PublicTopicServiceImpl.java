package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.topic.dto.PublicTopicTreeNode;
import com.example.quiz.content.topic.query.TopicListView;
import com.example.quiz.content.topic.repository.PublicTopicQueryRepository;
import com.example.quiz.content.topic.tree.TopicTreeBuilder;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Публичный сервис тем.
 */
@Service
public class PublicTopicServiceImpl implements PublicTopicService {

    /**
     * Репозиторий для чтения тем
     */
    private final PublicTopicQueryRepository publicTopicQueryRepository;

    /**
     * Строитель дерева тем
     */
    private final TopicTreeBuilder<TopicListView, PublicTopicTreeNode> topicTreeBuilder;

    public PublicTopicServiceImpl(PublicTopicQueryRepository publicTopicQueryRepository,
                                  TopicTreeBuilder<TopicListView, PublicTopicTreeNode> topicTreeBuilder) {
        this.publicTopicQueryRepository = publicTopicQueryRepository;
        this.topicTreeBuilder = topicTreeBuilder;
    }

    @Override
    public List<TopicListView> findPublished() {
        return publicTopicQueryRepository.findPublished();
    }

    @Override
    public TopicListView findPublishedBySlug(String slug) {
        return publicTopicQueryRepository.findPublishedBySlug(slug)
                .orElseThrow(() -> new TopicNotFoundException(slug));
    }

    @Override
    @Cacheable(value = "topicTree", key = "'public:PUBLISHED'", sync = true)
    public List<PublicTopicTreeNode> getTree() {
        List<TopicListView> allTopics = publicTopicQueryRepository.findPublished();

        if (allTopics.isEmpty()) {
            return List.of();
        }

        return topicTreeBuilder.buildTree(allTopics, (topic, depth, children) ->
                PublicTopicTreeNode.of(
                        topic.uuid().toString(),
                        topic.slug(),
                        topic.name(),
                        topic.sortOrder(),
                        topic.questionCount(),
                        children
                ));
    }
}
