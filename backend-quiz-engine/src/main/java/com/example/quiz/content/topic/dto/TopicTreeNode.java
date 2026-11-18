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
 * @param depth       глубина в дереве (0 = корень)
 * @param status        статус
 * @param parentStatus  статус родителя, если он известен (для диагностики отфильтрованных веток)
 * @param orphanReason  причина, по которой узел показан в корне
 * @param sortOrder     порядок сортировки
 * @param questionCount количество вопросов в теме и всех дочерних темах
 * @param children      дочерние темы (immutable list, создается через List.copyOf())
 */
public record TopicTreeNode(
        String uuid,
        String slug,
        String name,
        String description,
        Integer depth,
        ContentStatus status,
        ContentStatus parentStatus,
        OrphanReason orphanReason,
        Integer sortOrder,
        Integer questionCount,
        List<TopicTreeNode> children
) {

    /**
     * Создать новый узел дерева с immutable children
     *
     * @param uuid         UUID темы
     * @param slug         слаг
     * @param name         название
     * @param description  описание
     * @param depth        глубина
     * @param status       статус
     * @param parentStatus статус родителя или {@code null}, если родителя нет
     * @param orphanReason причина показа в корне
     * @param sortOrder    порядок сортировки
     * @param questionCount количество вопросов
     * @param children     список дочерних тем
     * @return новый узел дерева с immutable children
     */
    public static TopicTreeNode of(String uuid, String slug, String name, String description,
                                    Integer depth, ContentStatus status, ContentStatus parentStatus,
                                    OrphanReason orphanReason, Integer sortOrder,
                                    Integer questionCount, List<TopicTreeNode> children) {
        return new TopicTreeNode(uuid, slug, name, description, depth, status, parentStatus, orphanReason,
                sortOrder, questionCount, List.copyOf(children));
    }
}
