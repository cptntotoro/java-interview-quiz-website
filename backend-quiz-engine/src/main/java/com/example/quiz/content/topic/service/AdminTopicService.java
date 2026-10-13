package com.example.quiz.content.topic.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.AdminTopicBatchCreateRequest;
import com.example.quiz.content.topic.dto.TopicCreateRequest;
import com.example.quiz.content.topic.dto.TopicTreeNode;
import com.example.quiz.content.topic.dto.TopicUpdateRequest;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.query.AdminTopicListView;

import java.util.List;
import java.util.UUID;

/**
 * Сервис управления темами
 */
public interface AdminTopicService {

    /**
     * Получить темы с фильтром по статусу
     *
     * @param status    фильтр по статусу
     * @param page      номер страницы (0-based)
     * @param size      размер страницы
     * @param direction направление сортировки
     * @return страница тем
     */
    PageResponse<AdminTopicListView> find(ContentStatus status, int page, int size, SortDirection direction);

    /**
     * Создать тему
     *
     * @param request DTO запроса на создание темы
     * @return тема
     */
    Topic create(TopicCreateRequest request);

    /**
     * Массово создать темы
     *
     * @param request DTO запроса на массовое создание тем
     * @return созданные темы
     */
    List<Topic> createBatch(AdminTopicBatchCreateRequest request);

    /**
     * Обновить тему
     *
     * @param uuid UUID темы
     * @param request DTO запроса на обновление темы
     * @return тема
     */
    Topic update(UUID uuid, TopicUpdateRequest request);

    /**
     * Опубликовать тему
     *
     * @param uuid UUID темы
     * @return тема
     */
    Topic publish(UUID uuid);

    /**
     * Архивировать тему
     *
     * @param uuid UUID темы
     * @return тема
     */
    Topic archive(UUID uuid);

    /**
     * Получить тему по UUID
     *
     * @param uuid UUID темы
     * @return тема
     */
    Topic findByUuid(UUID uuid);

    /**
     * Найти тему по пути в дереве
     *
     * @param path путь к теме (например, '/java/collections')
     * @return тема
     */
    Topic findByPath(String path);

    /**
     * Найти все дочерние темы (включая вложенные)
     *
     * @param path путь к родительской теме (например, '/java')
     * @return дочерние темы
     */
    List<Topic> findChildrenByPath(String path);

    /**
     * Получить дерево тем с фильтрацией по статусу
     *
     * <p>Возвращает темы в виде дерева с иерархической структурой.
     * Используется для отображения дерева тем в админке и на фронтенде.
     *
     * @param status фильтр по статусу (по умолчанию PUBLISHED)
     * @return список корневых узлов дерева (содержит все дочерние темы)
     */
    List<TopicTreeNode> getTopicTree(ContentStatus status);
}