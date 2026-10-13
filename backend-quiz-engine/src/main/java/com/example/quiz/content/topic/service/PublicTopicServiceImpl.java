package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.topic.dto.PublicTopicTreeNode;
import com.example.quiz.content.topic.query.TopicDetailsView;
import com.example.quiz.content.topic.query.TopicListView;
import com.example.quiz.content.topic.repository.PublicTopicQueryRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Публичный сервис тем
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
    private final DefaultTopicTreeBuilder<TopicListView, PublicTopicTreeNode> topicTreeBuilder;

    public PublicTopicServiceImpl(PublicTopicQueryRepository publicTopicQueryRepository,
                                  DefaultTopicTreeBuilder<TopicListView, PublicTopicTreeNode> topicTreeBuilder) {
        this.publicTopicQueryRepository = publicTopicQueryRepository;
        this.topicTreeBuilder = topicTreeBuilder;
    }

    @Override
    public List<TopicListView> findPublished() {
        return publicTopicQueryRepository.findPublished();
    }

    @Override
    public TopicDetailsView findPublishedBySlug(String slug) {
        return publicTopicQueryRepository.findPublishedBySlug(slug)
                .orElseThrow(() -> new TopicNotFoundException(slug));
    }

    @Override
    @Cacheable(value = "topicTree", key = "'public:PUBLISHED'")
    public List<PublicTopicTreeNode> getTree() {
        List<TopicListView> allTopics = publicTopicQueryRepository.findPublished();

        if (allTopics.isEmpty()) {
            return List.of();
        }

        // Строим дерево с PublicTopicTreeNode
        return topicTreeBuilder.buildTree(allTopics, (item, depth, children) -> {
            TopicListView topic = (TopicListView) item;
            return PublicTopicTreeNode.of(
                    topic.uuid().toString(),
                    topic.slug(),
                    topic.name(),
                    topic.sortOrder(),
                    children
            );
        });
    }

    @Override
    @CacheEvict(value = "topicTree", allEntries = true)
    public void invalidateTreeCache() {
    }
}
