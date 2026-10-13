package com.example.quiz.content.topic.dto;

import com.example.quiz.content.common.ContentStatus;

import java.util.List;

/**
 * DTO темы для дерева
 *
 * <p>Включает все темы (включая дочерние) с иерархической структурой.
 * Используется для отображения дерева тем в админке и на фронтенде
 *
 * @param uuid        UUID темы
 * @param slug        слаг
 * @param name        название
 * @param description описание
 * @param path        путь в дереве тем (materialized path)
 * @param depth       глубина в дереве (0 = корень)
 * @param status      статус
 * @param sortOrder   порядок сортировки
 * @param questionCount количество вопросов в теме и всех дочерних темах
 * @param children    дочерние темы (immutable list, создается через List.copyOf())
 */
public record TopicTreeNode(
        String uuid,
        String slug,
        String name,
        String description,
        String path,
        Integer depth,
        ContentStatus status,
        Integer sortOrder,
        Integer questionCount,
        List<TopicTreeNode> children
) {

    /**
     * Создать новый узел дерева с immutable children
     *
     * @param uuid        UUID темы
     * @param slug        слаг
     * @param name        название
     * @param description описание
     * @param path        путь в дереве тем
     * @param depth       глубина
     * @param status      статус
     * @param sortOrder   порядок сортировки
     * @param questionCount количество вопросов
     * @param children    список дочерних тем
     * @return новый узел дерева с immutable children
     */
    public static TopicTreeNode of(String uuid, String slug, String name, String description, String path,
                                    Integer depth, ContentStatus status, Integer sortOrder,
                                    Integer questionCount, List<TopicTreeNode> children) {
        return new TopicTreeNode(uuid, slug, name, description, path, depth, status, sortOrder, questionCount,
                List.copyOf(children));
    }
}
