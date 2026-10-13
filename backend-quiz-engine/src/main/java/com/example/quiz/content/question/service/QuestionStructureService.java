package com.example.quiz.content.question.service;

import com.example.quiz.content.question.dto.AdminQuestionCreateRequest;
import com.example.quiz.content.question.dto.AdminQuestionUpdateRequest;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.structure.QuestionStructureData;

import java.util.List;
import java.util.UUID;

/**
 * Сервис управления структурой ответа вопроса
 */
public interface QuestionStructureService {

    /**
     * Сохранить структуру ответа при создании вопроса через админский API
     *
     * @param questionUuid UUID созданного вопроса
     * @param request      запрос на создание вопроса
     */
    void save(UUID questionUuid, AdminQuestionCreateRequest request);

    /**
     * Сохранить структуру ответа импортируемого вопроса
     *
     * @param questionUuid UUID вопроса
     * @param structure    структура ответа
     */
    void save(UUID questionUuid, QuestionStructureData structure);

    /**
     * Сохранить структуру ответа при обновлении вопроса через админский API
     *
     * @param questionUuid UUID вопроса
     * @param request      запрос на обновление вопроса
     */
    void save(UUID questionUuid, AdminQuestionUpdateRequest request);

    /**
     * Заменить структуру ответа при обновлении вопроса через админский API
     *
     * @param questionUuid UUID вопроса
     * @param request      запрос на обновление вопроса
     */
    void replace(UUID questionUuid, AdminQuestionUpdateRequest request);

    /**
     * Удалить структуру ответа вопроса
     *
     * @param questionUuid UUID вопроса
     */
    void delete(UUID questionUuid);

    /**
     * Заменить структуру ответа импортируемого вопроса
     *
     * @param questionUuid UUID вопроса
     * @param structure    новая структура ответа
     */
    void replace(UUID questionUuid, QuestionStructureData structure);

    /**
     * Сохранить структуры ответа для списка новых вопросов.
     *
     * <p>Используется при пакетном импорте для создания структур ответов
     * сразу для всех вопросов одного листа.
     *
     * @param questions    список вопросов со сгенерированными UUID
     * @param structures   структуры ответов в том же порядке
     */
    void saveAllQuestions(List<Question> questions, List<QuestionStructureData> structures);

    /**
     * Заменить структуры ответа для списка обновляемых вопросов.
     *
     * <p>Используется при пакетном импорте для обновления структур ответов
     * сразу для всех вопросов одного листа.
     *
     * @param questions    список вопросов с обновлёнными данными
     * @param structures   новые структуры ответов в том же порядке
     */
    void replaceAllQuestions(List<Question> questions, List<QuestionStructureData> structures);
}
