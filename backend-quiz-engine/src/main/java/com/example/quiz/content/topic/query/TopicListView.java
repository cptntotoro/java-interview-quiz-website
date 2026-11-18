package com.example.quiz.content.topic.query;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.tree.TopicTreeSource;

import java.util.UUID;

/**
 * Модель темы из БД для списка, деталей и построения дерева.
 *
 * <p>Единая read-модель вместо дублирующих {@code TopicDetailsView} и
 * {@code TopicListView}: набор полей у них совпадал.
 *
 * @param uuid          UUID темы
 * @param slug          слаг
 * @param name          название
 * @param description   описание
 * @param parentUuid    UUID родителя
 * @param status        статус темы
 * @param sortOrder     сортировка
 * @param questionCount количество опубликованных вопросов непосредственно в теме
 */
public record TopicListView(
        UUID uuid,
        String slug,
        String name,
        String description,
        UUID parentUuid,
        ContentStatus status,
        int sortOrder,
        long questionCount
) implements TopicTreeSource {
}
