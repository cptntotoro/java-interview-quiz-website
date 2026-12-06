package com.example.quiz.content.question.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.dto.admin.*;
import com.example.quiz.content.question.mapper.AdminQuestionMapper;
import com.example.quiz.content.question.query.AdminQuestionDetailsView;
import com.example.quiz.content.question.query.AdminQuestionListView;
import com.example.quiz.content.question.query.QuestionSortField;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Фасад административного сервиса вопросов
 *
 * <p>Делегирует чтение, команды и жизненный цикл профильным сервисам, чтобы
 * не смешивать в одном классе разные причины изменения. На границе с web
 * слоем сущности маппятся в DTO.
 */
@Service
public class AdminQuestionServiceImpl implements AdminQuestionService {

    /**
     * Сервис чтения вопросов
     */
    private final AdminQuestionQueryService queryService;

    /**
     * Сервис создания и редактирования вопросов
     */
    private final AdminQuestionCommandService commandService;

    /**
     * Сервис жизненного цикла вопросов
     */
    private final AdminQuestionLifecycleService lifecycleService;

    /**
     * Маппер сущности вопроса в DTO
     */
    private final AdminQuestionMapper adminQuestionMapper;

    public AdminQuestionServiceImpl(AdminQuestionQueryService queryService,
                                    AdminQuestionCommandService commandService,
                                    AdminQuestionLifecycleService lifecycleService,
                                    AdminQuestionMapper adminQuestionMapper) {
        this.queryService = queryService;
        this.commandService = commandService;
        this.lifecycleService = lifecycleService;
        this.adminQuestionMapper = adminQuestionMapper;
    }

    @Override
    public PageResponse<AdminQuestionListView> find(UUID topicUuid, boolean includeDescendants, Short levelId,
                                                    ContentStatus status, int page, int size,
                                                    QuestionSortField sort, SortDirection direction) {
        return queryService.find(topicUuid, includeDescendants, levelId, status, page, size, sort, direction);
    }

    @Override
    public AdminQuestionResponse create(AdminQuestionCreateRequest request) {
        return adminQuestionMapper.toResponse(commandService.create(request));
    }

    @Override
    public List<AdminQuestionResponse> createBatch(AdminQuestionBatchCreateRequest request) {
        return commandService.createBatch(request).stream()
                .map(adminQuestionMapper::toResponse)
                .toList();
    }

    @Override
    public AdminQuestionResponse update(UUID uuid, AdminQuestionUpdateRequest request) {
        return adminQuestionMapper.toResponse(commandService.update(uuid, request));
    }

    @Override
    public AdminQuestionResponse publish(UUID uuid) {
        return adminQuestionMapper.toResponse(lifecycleService.publish(uuid));
    }

    @Override
    public List<AdminQuestionResponse> publishBatch(AdminQuestionBatchPublishRequest request) {
        return lifecycleService.publishBatch(request).stream()
                .map(adminQuestionMapper::toResponse)
                .toList();
    }

    @Override
    public AdminQuestionResponse archive(UUID uuid) {
        return adminQuestionMapper.toResponse(lifecycleService.archive(uuid));
    }

    @Override
    public AdminQuestionResponse restore(UUID uuid) {
        return adminQuestionMapper.toResponse(lifecycleService.restore(uuid));
    }

    @Override
    public AdminQuestionDetailsView findByUuid(UUID uuid) {
        return queryService.findByUuid(uuid);
    }
}
