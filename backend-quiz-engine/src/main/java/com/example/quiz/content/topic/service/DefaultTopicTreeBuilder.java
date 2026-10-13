package com.example.quiz.content.topic.service;

import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.query.TopicListView;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Строит иерархическое дерево из плоского списка элементов
 *
 * <p>Алгоритм O(n) за два прохода:
 * <ol>
 *   <li>Собирает metadata (uuid, parentUuid, depth, item) для каждого элемента</li>
 *   <li>Связывает детей с родителями по parentUuid</li>
 *   <li>Рекурсивно создаёт финальные DTO с готовыми children через factory</li>
 * </ol>
 *
 * <p>Оптимизации:
 * <ul>
 *   <li>Один проход для сбора metadata — минимум instanceof checks</li>
 *   <li>depth вычисляется один раз и хранится в TreeNode</li>
 *   <li>Корни сортируются по sortOrder через pre-computed map</li>
 * </ul>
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

        // Проход 1: собираем metadata и создаём TreeNode
        Map<String, TreeNode> nodeMap = new HashMap<>(items.size() * 2);
        for (V item : items) {
            TreeNode treeNode = collectNode(item);
            nodeMap.put(treeNode.uuid, treeNode);
        }

        // Проход 2: связываем детей с родителями
        for (TreeNode treeNode : nodeMap.values()) {
            if (treeNode.parentUuid != null && nodeMap.containsKey(treeNode.parentUuid.toString())) {
                TreeNode parent = nodeMap.get(treeNode.parentUuid.toString());
                parent.children.add(treeNode);
            }
        }

        // Собираем корни (parentUuid == null)
        List<TreeNode> rootNodes = new ArrayList<>();
        for (TreeNode treeNode : nodeMap.values()) {
            if (treeNode.parentUuid == null) {
                rootNodes.add(treeNode);
            }
        }

        // Сортируем корни по sortOrder
        rootNodes.sort(Comparator.comparingInt(this::getSortOrderFromNode)
                .thenComparing(node -> node.uuid));

        // Создаём финальные DTO
        List<R> roots = new ArrayList<>(rootNodes.size());
        for (TreeNode treeNode : rootNodes) {
            R root = createNode(treeNode, factory);
            roots.add(root);
        }

        return roots;
    }

    /**
     * Собрать metadata из элемента в один проход
     *
     * @param item входной элемент
     * @return TreeNode с metadata
     */
    private TreeNode collectNode(V item) {
        String uuid;
        UUID parentUuid;
        int depth;

        if (item instanceof Topic topic) {
            uuid = topic.getUuid().toString();
            parentUuid = topic.getParentUuid();
            depth = calculateDepth(topic.getPath());
        } else if (item instanceof TopicListView listView) {
            uuid = listView.uuid().toString();
            parentUuid = listView.parentUuid();
            depth = calculateDepth(listView.path());
        } else {
            throw new IllegalArgumentException("Неподдерживаемый тип элемента: " + item.getClass());
        }

        return new TreeNode(uuid, parentUuid, depth, item);
    }

    /**
     * Рекурсивно создать узел с готовыми children
     *
     * @param treeNode промежуточный узел дерева
     * @param factory  фабрика для создания узлов
     * @return созданный узел
     */
    private R createNode(TreeNode treeNode, TopicNodeFactory<R> factory) {
        List<R> children = new ArrayList<>(treeNode.children.size());
        for (TreeNode child : treeNode.children) {
            R childNode = createNode(child, factory);
            children.add(childNode);
        }
        return factory.create(treeNode.item, treeNode.depth, children);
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
     * Рассчитать глубину темы на основе path
     *
     * @param path путь в дереве тем (например, '/java/collections')
     * @return глубина (0 = корень)
     */
    private int calculateDepth(String path) {
        if (path == null || path.isBlank()) {
            return 0;
        }
        return path.split("/").length - 1;
    }

    /**
     * Промежуточный узел дерева для связывания
     */
    private class TreeNode {
        final String uuid;
        final UUID parentUuid;
        final int depth;
        final V item;
        final List<TreeNode> children;

        TreeNode(String uuid, UUID parentUuid, int depth, V item) {
            this.uuid = uuid;
            this.parentUuid = parentUuid;
            this.depth = depth;
            this.item = item;
            this.children = new ArrayList<>();
        }
    }
}
