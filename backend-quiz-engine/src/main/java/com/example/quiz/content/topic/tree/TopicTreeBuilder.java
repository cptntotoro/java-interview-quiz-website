package com.example.quiz.content.topic.tree;

import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Строит иерархическое дерево из плоского списка элементов.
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
 * поднимается в корень — так тема не теряется из дерева.
 *
 * <p>Тип входного элемента задаётся контрактом {@link TopicTreeSource},
 * поэтому {@code instanceof}, приведения типов и фабрика на {@code Object} не нужны.
 *
 * @param <S> тип входного элемента
 * @param <R> тип результата
 */
@Service
public class TopicTreeBuilder<S extends TopicTreeSource, R> {

    /**
     * Построить дерево тем из списка элементов.
     *
     * @param items   список элементов
     * @param factory фабрика для создания узлов
     * @return список корневых узлов дерева, отсортированных по sortOrder
     */
    public List<R> buildTree(List<S> items, TopicNodeFactory<S, R> factory) {
        if (items.isEmpty()) {
            return List.of();
        }

        // Проход 1: собираем metadata
        Map<UUID, TreeNode> nodeMap = new HashMap<>(items.size() * 2);
        for (S item : items) {
            nodeMap.put(item.uuid(), new TreeNode(item));
        }

        // Проход 2: связываем детей с родителями; «потерянные» узлы становятся корнями
        List<TreeNode> rootNodes = new ArrayList<>();
        for (TreeNode treeNode : nodeMap.values()) {
            UUID parentUuid = treeNode.item.parentUuid();

            if (parentUuid == null) {
                rootNodes.add(treeNode);
                continue;
            }

            TreeNode parent = nodeMap.get(parentUuid);
            if (parent == null) {
                rootNodes.add(treeNode);
            } else {
                parent.children.add(treeNode);
            }
        }

        Comparator<TreeNode> order = Comparator
                .comparingInt((TreeNode node) -> node.item.sortOrder())
                .thenComparing(node -> node.item.uuid());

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
     * Рекурсивно создать узел с готовыми children.
     *
     * @param treeNode промежуточный узел дерева
     * @param factory  фабрика для создания узлов
     * @param depth    глубина узла (0 = корень)
     * @return созданный узел
     */
    private R createNode(TreeNode treeNode, TopicNodeFactory<S, R> factory, int depth) {
        List<R> children = new ArrayList<>(treeNode.children.size());
        for (TreeNode child : treeNode.children) {
            children.add(createNode(child, factory, depth + 1));
        }
        return factory.create(treeNode.item, depth, List.copyOf(children));
    }

    /**
     * Промежуточный узел дерева для связывания.
     */
    private final class TreeNode {

        private final S item;
        private final List<TreeNode> children = new ArrayList<>();

        private TreeNode(S item) {
            this.item = item;
        }
    }
}
