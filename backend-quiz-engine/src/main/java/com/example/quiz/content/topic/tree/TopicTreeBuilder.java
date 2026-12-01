package com.example.quiz.content.topic.tree;

import org.springframework.stereotype.Service;

import java.util.*;

/**
 * Строит иерархическое дерево из плоского списка элементов
 *
 * <p>Сложность: {@code O(n log n)} по времени (доминирует сортировка соседей)
 * и {@code O(n)} по памяти. Линейными являются только сборка индекса по UUID
 * и связывание детей с родителями
 *
 * <ol>
 *   <li>Собирает индекс {@code uuid -> элемент}</li>
 *   <li>Связывает детей с родителями по {@code parentUuid}</li>
 *   <li>Сортирует корни и детей каждого узла по {@code sortOrder}, затем по {@code uuid}</li>
 *   <li>Рекурсивно создаёт финальные узлы, передавая {@code depth} вниз по дереву</li>
 * </ol>
 *
 * <p>Узел, чей родитель отсутствует в выборке (например, родитель в другом статусе),
 * поднимается в корень — так тема не теряется из дерева
 *
 * <p>Ограничения входных данных:
 * <ul>
 *   <li>при дубликате {@code uuid} в списке остаётся последний элемент;</li>
 *   <li>узлы, замкнутые в цикл, недостижимы из корней и в результат не попадают.
 *       Для тем циклы запрещены триггером {@code topic_path_map}, поэтому это
 *       признак повреждённых данных, а не штатный сценарий.</li>
 * </ul>
 *
 * <p>Тип входного элемента задаётся контрактом {@link TopicTreeSource},
 * поэтому {@code instanceof}, приведения типов и фабрика на {@code Object} не нужны
 *
 * @param <S> тип входного элемента
 * @param <R> тип результата
 */
@Service
public class TopicTreeBuilder<S extends TopicTreeSource, R> {

    /**
     * Построить дерево тем из списка элементов
     *
     * @param items   список элементов
     * @param factory фабрика для создания узлов
     * @return список корневых узлов дерева, отсортированных по sortOrder
     */
    public List<R> buildTree(List<S> items, TopicNodeFactory<S, R> factory) {
        if (items.isEmpty()) {
            return List.of();
        }

        // Проход 1: собираем индекс uuid -> узел
        Map<UUID, TreeNode<S>> nodeMap = new HashMap<>(items.size() * 2);
        for (S item : items) {
            nodeMap.put(item.uuid(), new TreeNode<>(item));
        }

        // Проход 2: связываем детей с родителями; «потерянные» узлы становятся корнями
        List<TreeNode<S>> rootNodes = new ArrayList<>();
        for (TreeNode<S> treeNode : nodeMap.values()) {
            UUID parentUuid = treeNode.item.parentUuid();

            if (parentUuid == null) {
                rootNodes.add(treeNode);
                continue;
            }

            TreeNode<S> parent = nodeMap.get(parentUuid);
            if (parent == null) {
                rootNodes.add(treeNode);
            } else {
                parent.children.add(treeNode);
            }
        }

        Comparator<TreeNode<S>> order = Comparator
                .comparingInt((TreeNode<S> node) -> node.item.sortOrder())
                .thenComparing(node -> node.item.uuid());

        rootNodes.sort(order);
        for (TreeNode<S> node : nodeMap.values()) {
            node.children.sort(order);
        }

        // Проход 3: создаём финальные узлы, depth растёт при спуске по дереву
        List<R> roots = new ArrayList<>(rootNodes.size());
        for (TreeNode<S> rootNode : rootNodes) {
            roots.add(createNode(rootNode, factory, 0));
        }

        return roots;
    }

    /**
     * Рекурсивно создать узел с готовыми children
     *
     * @param treeNode промежуточный узел дерева
     * @param factory  фабрика для создания узлов
     * @param depth    глубина узла (0 = корень)
     * @return созданный узел
     */
    private R createNode(TreeNode<S> treeNode, TopicNodeFactory<S, R> factory, int depth) {
        List<R> children = new ArrayList<>(treeNode.children.size());
        for (TreeNode<S> child : treeNode.children) {
            children.add(createNode(child, factory, depth + 1));
        }
        return factory.create(treeNode.item, depth, List.copyOf(children));
    }

    /**
     * Промежуточный узел дерева для связывания
     */
    private static final class TreeNode<S extends TopicTreeSource> {

        private final S item;
        private final List<TreeNode<S>> children = new ArrayList<>();

        private TreeNode(S item) {
            this.item = item;
        }
    }
}
