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
     * <p>Родитель задаётся через {@code parentSlug}. Родитель может быть создан
     * в этом же батче (в том числе позже ребёнка в списке) или уже существовать
     * в БД. Вставка выполняется в топологическом порядке: родители раньше детей.
     *
     * @param request DTO запроса на массовое создание тем
     * @return созданные темы в порядке запроса
     */
    List<Topic> createBatch(AdminTopicBatchCreateRequest request);

    /**
     * Обновить тему
     *
     * <p>Полная замена: {@code parentUuid = null} делает тему корневой,
     * {@code sortOrder = null} означает 0.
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
     * Получить прямые дочерние темы
     *
     * @param parentUuid UUID родительской темы
     * @return дочерние темы, отсортированные по sortOrder и UUID
     */
    List<Topic> findChildren(UUID parentUuid);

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
