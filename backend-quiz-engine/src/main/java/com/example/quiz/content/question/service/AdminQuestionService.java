package com.example.quiz.content.question.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.dto.admin.*;
import com.example.quiz.content.question.query.AdminQuestionDetailsView;
import com.example.quiz.content.question.query.AdminQuestionListView;
import com.example.quiz.content.question.query.QuestionSortField;

import java.util.List;
import java.util.UUID;

/**
 * Административный сервис вопросов
 *
 * <p>Граница веб-слоя: возвращает DTO, чтобы JPA-сущность не покидала
 * сервисный слой.
 */
public interface AdminQuestionService {

    /**
     * Получить вопросы с фильтрами
     *
     * @param topicUuid          UUID темы
     * @param includeDescendants включать вопросы подтем
     * @param levelId            идентификатор уровня
     * @param status             фильтр по статусу
     * @param page               номер страницы (0-based)
     * @param size               размер страницы
     * @param sort               параметр сортировки
     * @param direction          направление сортировки
     * @return страница вопросов
     */
    PageResponse<AdminQuestionListView> find(UUID topicUuid, boolean includeDescendants, Short levelId,
                                             ContentStatus status, int page, int size,
                                             QuestionSortField sort, SortDirection direction);

    /**
     * Создать вопрос
     *
     * @param request данные вопроса
     * @return созданный вопрос
     */
    AdminQuestionResponse create(AdminQuestionCreateRequest request);

    /**
     * Массово создать вопросы
     *
     * @param request данные вопросов
     * @return созданные вопросы
     */
    List<AdminQuestionResponse> createBatch(AdminQuestionBatchCreateRequest request);

    /**
     * Обновить вопрос
     *
     * @param uuid    UUID вопроса
     * @param request новые данные
     * @return обновлённый вопрос
     */
    AdminQuestionResponse update(UUID uuid, AdminQuestionUpdateRequest request);

    /**
     * Опубликовать вопрос
     *
     * @param uuid UUID вопроса
     * @return опубликованный вопрос
     */
    AdminQuestionResponse publish(UUID uuid);

    /**
     * Массово опубликовать вопросы
     *
     * @param request UUID вопросов
     * @return опубликованные вопросы
     */
    List<AdminQuestionResponse> publishBatch(AdminQuestionBatchPublishRequest request);

    /**
     * Архивировать вопрос
     *
     * @param uuid UUID вопроса
     * @return архивированный вопрос
     */
    AdminQuestionResponse archive(UUID uuid);

    /**
     * Восстановить вопрос после архивации
     *
     * @param uuid UUID вопроса
     * @return восстановленный вопрос
     */
    AdminQuestionResponse restore(UUID uuid);

    /**
     * Получить вопрос по UUID
     *
     * @param uuid UUID вопроса
     * @return вопрос
     */
    AdminQuestionDetailsView findByUuid(UUID uuid);
}
