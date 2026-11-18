package com.example.quiz.content.topic.tree;

import java.util.UUID;

/**
 * Минимальный контракт элемента, из которого строится дерево тем.
 *
 * <p>Реализуется сущностью {@code Topic} и read-моделью {@code TopicListView},
 * чтобы строитель дерева не зависел от конкретного типа и не использовал
 * {@code instanceof} и приведения типов.
 */
public interface TopicTreeSource {

    /**
     * UUID темы.
     *
     * @return UUID темы
     */
    UUID uuid();

    /**
     * UUID родительской темы или {@code null} для корня.
     *
     * @return UUID родителя или {@code null}
     */
    UUID parentUuid();

    /**
     * Порядок сортировки среди соседних тем.
     *
     * @return порядок сортировки
     */
    int sortOrder();
}
