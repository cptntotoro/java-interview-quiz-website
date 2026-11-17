package com.example.quiz.content.topic.service;

import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.query.TopicListView;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Строит иерархическое дерево из плоского списка элементов
 *
 * <p>Алгоритм O(n):
 * <ol>
 *   <li>Собирает metadata (uuid, parentUuid, item) для каждого элемента</li>
 *   <li>Связывает детей с родителями по parentUuid</li>
 *   <li>Сортирует корни и детей по sortOrder + uuid</li>
 *   <li>Рекурсивно создаёт финальные DTO, вычисляя depth по цепочке родителей</li>
 * </ol>
 *
 * <p>Узел, чей родитель отсутствует в выборке (например, родитель в другом статусе),
 * поднимается в корень — так опубликованная тема не теряется из публичного дерева.
 *
 * @param <V> тип входного элемента (Topic или TopicListView)
 * @param <R> тип результата (TopicTreeNode или PublicTopicTreeNode)
 */
@Service
public class DefaultTopicTreeBuilder<V, R> {

    /**
     * Построить дерево тем из списка элементов
     *
     * @param items   список элементов
     * @param factory фабрика для создания узлов
     * @return список корневых узлов дерева, отсортированных по sortOrder
     */
    public List<R> buildTree(List<V> items, TopicNodeFactory<R> factory) {
        if (items.isEmpty()) {
            return List.of();
        }

        // Проход 1: собираем metadata
        Map<String, TreeNode> nodeMap = new HashMap<>(items.size() * 2);
        for (V item : items) {
            TreeNode treeNode = collectNode(item);
            nodeMap.put(treeNode.uuid, treeNode);
        }

        // Проход 2: связываем детей с родителями; «потерянные» узлы становятся корнями
        List<TreeNode> rootNodes = new ArrayList<>();
        for (TreeNode treeNode : nodeMap.values()) {
            if (treeNode.parentUuid == null) {
                rootNodes.add(treeNode);
                continue;
            }

            TreeNode parent = nodeMap.get(treeNode.parentUuid.toString());
            if (parent == null) {
                rootNodes.add(treeNode);
            } else {
                parent.children.add(treeNode);
            }
        }

        Comparator<TreeNode> order = Comparator
                .comparingInt(this::getSortOrderFromNode)
                .thenComparing(node -> node.uuid);

        rootNodes.sort(order);
        for (TreeNode node : nodeMap.values()) {
            node.children.sort(order);
        }

        // Проход 3: создаём финальные DTO, depth считается по цепочке родителей
        List<R> roots = new ArrayList<>(rootNodes.size());
        for (TreeNode rootNode : rootNodes) {
            roots.add(createNode(rootNode, factory, 0));
        }

        return roots;
    }

    /**
     * Собрать metadata из элемента
     *
     * @param item входной элемент
     * @return TreeNode с metadata
     */
    private TreeNode collectNode(V item) {
        String uuid;
        UUID parentUuid;

        if (item instanceof Topic topic) {
            uuid = topic.getUuid().toString();
            parentUuid = topic.getParentUuid();
        } else if (item instanceof TopicListView listView) {
            uuid = listView.uuid().toString();
            parentUuid = listView.parentUuid();
        } else {
            throw new IllegalArgumentException("Неподдерживаемый тип элемента: " + item.getClass());
        }

        return new TreeNode(uuid, parentUuid, item);
    }

    /**
     * Рекурсивно создать узел с готовыми children
     *
     * @param treeNode промежуточный узел дерева
     * @param factory  фабрика для создания узлов
     * @param depth    глубина узла (0 = корень)
     * @return созданный узел
     */
    private R createNode(TreeNode treeNode, TopicNodeFactory<R> factory, int depth) {
        List<R> children = new ArrayList<>(treeNode.children.size());
        for (TreeNode child : treeNode.children) {
            children.add(createNode(child, factory, depth + 1));
        }
        return factory.create(treeNode.item, depth, children);
    }

    /**
     * Получить sortOrder из TreeNode
     *
     * @param treeNode узел дерева
     * @return sortOrder
     */
    private int getSortOrderFromNode(TreeNode treeNode) {
        V item = treeNode.item;
        if (item instanceof Topic topic) {
            return topic.getSortOrder();
        } else if (item instanceof TopicListView listView) {
            return listView.sortOrder() != null ? listView.sortOrder() : 0;
        }
        return 0;
    }

    /**
     * Промежуточный узел дерева для связывания
     */
    private class TreeNode {
        final String uuid;
        final UUID parentUuid;
        final V item;
        final List<TreeNode> children;

        TreeNode(String uuid, UUID parentUuid, V item) {
            this.uuid = uuid;
            this.parentUuid = parentUuid;
            this.item = item;
            this.children = new ArrayList<>();
        }
    }
}
