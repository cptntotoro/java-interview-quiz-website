package com.example.quiz.content.topic.service;

import java.util.List;

/**
 * Фабрика для создания узлов дерева тем
 *
 * @param <R> тип результирующего узла дерева
 */
@FunctionalInterface
public interface TopicNodeFactory<R> {

    /**
     * Создать узел дерева
     *
     * @param item     входной элемент (Topic или TopicListView)
     * @param depth    глубина в дереве
     * @param children список дочерних тем
     * @return узел дерева
     */
    R create(Object item, int depth, List<R> children);
}
