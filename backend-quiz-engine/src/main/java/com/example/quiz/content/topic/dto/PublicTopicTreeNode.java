package com.example.quiz.content.topic.dto;

import java.util.List;

/**
 * DTO узла дерева тем для публичного API
 *
 * <p>Используется для навигации по темам на фронтенде.
 * Содержит минимальный набор полей: идентификатор, название, порядок сортировки,
 * количество вопросов и дочерние темы.
 *
 * @param uuid          UUID темы
 * @param slug          слаг
 * @param name          название
 * @param sortOrder     порядок сортировки на уровне
 * @param questionCount количество опубликованных вопросов непосредственно в теме
 * @param children      дочерние темы
 */
public record PublicTopicTreeNode(
        String uuid,
        String slug,
        String name,
        Integer sortOrder,
        long questionCount,
        List<PublicTopicTreeNode> children
) {

    /**
     * Создать новый узел дерева с immutable children
     *
     * @param uuid          UUID темы
     * @param slug          слаг
     * @param name          название
     * @param sortOrder     порядок сортировки
     * @param questionCount количество опубликованных вопросов
     * @param children      список дочерних тем
     * @return новый узел дерева с immutable children
     */
    public static PublicTopicTreeNode of(String uuid, String slug, String name, Integer sortOrder,
                                         long questionCount, List<PublicTopicTreeNode> children) {
        return new PublicTopicTreeNode(uuid, slug, name, sortOrder, questionCount, List.copyOf(children));
    }
}
