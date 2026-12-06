package com.example.quiz.content.question.service;

import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.validation.QuestionContent;

import java.util.List;
import java.util.UUID;

/**
 * Сервис управления структурой ответа вопроса
 *
 * <p>Единственная модель входа — {@link QuestionContent}. Это позволяет
 * admin API и импорту использовать один и тот же путь сохранения структуры.
 */
public interface QuestionStructureService {

    /**
     * Сохранить структуру ответа вопроса
     *
     * @param questionUuid UUID вопроса
     * @param content      нормализованное содержимое вопроса
     */
    void save(UUID questionUuid, QuestionContent content);

    /**
     * Заменить структуру ответа вопроса
     *
     * @param questionUuid UUID вопроса
     * @param content      новое содержимое вопроса
     */
    void replace(UUID questionUuid, QuestionContent content);

    /**
     * Удалить структуру ответа вопроса
     *
     * @param questionUuid UUID вопроса
     */
    void delete(UUID questionUuid);

    /**
     * Сохранить структуры ответов для списка новых вопросов
     *
     * @param questions список вопросов со сгенерированными UUID
     * @param contents  структуры ответов в том же порядке
     */
    void saveAll(List<Question> questions, List<QuestionContent> contents);

    /**
     * Заменить структуры ответов для списка обновляемых вопросов
     *
     * @param questions список вопросов с обновлёнными данными
     * @param contents  новые структуры ответов в том же порядке
     */
    void replaceAll(List<Question> questions, List<QuestionContent> contents);
}
