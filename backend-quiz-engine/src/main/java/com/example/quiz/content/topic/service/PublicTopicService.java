package com.example.quiz.content.topic.service;

import com.example.quiz.content.topic.dto.PublicTopicTreeNode;
import com.example.quiz.content.topic.query.TopicListView;

import java.util.List;

/**
 * Публичный сервис тем
 */
public interface PublicTopicService {

    /**
     * Получить опубликованные темы
     *
     * @return список моделей из БД для списка тем
     */
    List<TopicListView> findPublished();

    /**
     * Найти опубликованную тему по слагу
     *
     * @param slug слаг
     * @return модель опубликованной темы
     */
    TopicListView findPublishedBySlug(String slug);

    /**
     * Получить опубликованные темы в виде дерева
     *
     * @return корневые узлы дерева опубликованных тем
     */
    List<PublicTopicTreeNode> getTree();
}
