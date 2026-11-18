package com.example.quiz.content.topic.tree;

import java.util.List;

/**
 * Фабрика для создания узлов дерева тем.
 *
 * @param <S> тип входного элемента, реализующий {@link TopicTreeSource}
 * @param <R> тип результирующего узла дерева
 */
@FunctionalInterface
public interface TopicNodeFactory<S extends TopicTreeSource, R> {

    /**
     * Создать узел дерева.
     *
     * @param item     входной элемент
     * @param depth    глубина в дереве
     * @param children список дочерних узлов
     * @return узел дерева
     */
    R create(S item, int depth, List<R> children);
}
