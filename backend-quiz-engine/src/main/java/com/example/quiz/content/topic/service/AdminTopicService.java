package com.example.quiz.content.topic.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.*;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.query.AdminTopicListView;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Фасад сервиса управления темами для контроллера
 */
@Service
public class AdminTopicService {

    /**
     * Сервис чтения тем в админке
     */
    private final AdminTopicQueryService queryService;

    /**
     * Сервис создания тем: одиночное и пакетное
     */
    private final AdminTopicCreateService createService;

    /**
     * Сервис обновления темы и перемещение по иерархии
     */
    private final AdminTopicUpdateService updateService;

    /**
     * Сервис жизненного цикла темы: публикация, каскадная архивация и восстановление
     */
    private final AdminTopicLifecycleService lifecycleService;

    /**
     * Сервис построения админского дерева тем
     */
    private final AdminTopicTreeService treeService;

    public AdminTopicService(AdminTopicQueryService queryService,
                             AdminTopicCreateService createService,
                             AdminTopicUpdateService updateService,
                             AdminTopicLifecycleService lifecycleService,
                             AdminTopicTreeService treeService) {
        this.queryService = queryService;
        this.createService = createService;
        this.updateService = updateService;
        this.lifecycleService = lifecycleService;
        this.treeService = treeService;
    }

    public PageResponse<AdminTopicListView> find(ContentStatus status, int page, int size,
                                                 SortDirection direction) {
        return queryService.find(status, page, size, direction);
    }

    public Topic create(TopicCreateRequest request) {
        return createService.create(request);
    }

    public List<Topic> createBatch(AdminTopicBatchCreateRequest request) {
        return createService.createBatch(request);
    }

    public Topic update(UUID uuid, TopicUpdateRequest request) {
        return updateService.update(uuid, request);
    }

    public Topic publish(UUID uuid) {
        return lifecycleService.publish(uuid);
    }

    public TopicArchiveResponse archive(UUID uuid) {
        return lifecycleService.archive(uuid);
    }

    public TopicRestoreResponse restore(UUID uuid) {
        return lifecycleService.restore(uuid);
    }

    public TopicArchiveImpactResponse getArchiveImpact(UUID uuid) {
        return lifecycleService.getArchiveImpact(uuid);
    }

    public Topic findByUuid(UUID uuid) {
        return queryService.findByUuid(uuid);
    }

    public List<Topic> findChildren(UUID parentUuid) {
        return queryService.findChildren(parentUuid);
    }

    public List<TopicTreeNode> getTopicTree(ContentStatus status) {
        return treeService.getTopicTree(status);
    }
}
