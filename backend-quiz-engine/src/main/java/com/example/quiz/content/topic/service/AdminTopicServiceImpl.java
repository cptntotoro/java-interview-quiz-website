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
 * Фасад сервиса управления темами для контроллера.
 *
 * <p>Операции разделены по ответственности:
 * <ul>
 *   <li>{@link AdminTopicQueryService} — чтение списка, темы и детей;</li>
 *   <li>{@link AdminTopicCreateService} — создание и batch create;</li>
 *   <li>{@link AdminTopicUpdateService} — обновление и перемещение;</li>
 *   <li>{@link AdminTopicLifecycleService} — публикация, архивация, restore, impact;</li>
 *   <li>{@link AdminTopicTreeService} — дерево и диагностика.</li>
 * </ul>
 */
@Service
public class AdminTopicServiceImpl implements AdminTopicService {

    private final AdminTopicQueryService queryService;
    private final AdminTopicCreateService createService;
    private final AdminTopicUpdateService updateService;
    private final AdminTopicLifecycleService lifecycleService;
    private final AdminTopicTreeService treeService;

    public AdminTopicServiceImpl(AdminTopicQueryService queryService,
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

    @Override
    public PageResponse<AdminTopicListView> find(ContentStatus status, int page, int size,
                                                 SortDirection direction) {
        return queryService.find(status, page, size, direction);
    }

    @Override
    public Topic create(TopicCreateRequest request) {
        return createService.create(request);
    }

    @Override
    public List<Topic> createBatch(AdminTopicBatchCreateRequest request) {
        return createService.createBatch(request);
    }

    @Override
    public Topic update(UUID uuid, TopicUpdateRequest request) {
        return updateService.update(uuid, request);
    }

    @Override
    public Topic publish(UUID uuid) {
        return lifecycleService.publish(uuid);
    }

    @Override
    public TopicArchiveResponse archive(UUID uuid) {
        return lifecycleService.archive(uuid);
    }

    @Override
    public TopicRestoreResponse restore(UUID uuid) {
        return lifecycleService.restore(uuid);
    }

    @Override
    public TopicArchiveImpactResponse getArchiveImpact(UUID uuid) {
        return lifecycleService.getArchiveImpact(uuid);
    }

    @Override
    public Topic findByUuid(UUID uuid) {
        return queryService.findByUuid(uuid);
    }

    @Override
    public List<Topic> findChildren(UUID parentUuid) {
        return queryService.findChildren(parentUuid);
    }

    @Override
    public List<TopicTreeNode> getTopicTree(ContentStatus status) {
        return treeService.getTopicTree(status);
    }
}
