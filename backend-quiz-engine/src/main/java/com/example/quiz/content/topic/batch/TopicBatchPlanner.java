package com.example.quiz.content.topic.batch;

import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.content.topic.dto.AdminTopicBatchItemRequest;

import java.util.*;

/**
 * Планировщик массового создания тем
 *
 * <p>Чистый алгоритм без Spring и без обращения к БД: по списку элементов батча
 * вычисляет порядок вставки, при котором родители сохраняются раньше детей.
 * Это требование триггера {@code topic_path_map}: при вставке ребёнка родитель
 * уже должен существовать, иначе ветка останется без предков
 *
 * <p>Алгоритм — сортировка Кана, {@code O(n + e)}, где {@code e} — число связей
 * родитель-ребёнок внутри батча. Порядок элементов внутри одного уровня
 * сохраняется таким же, как в запросе
 */
public final class TopicBatchPlanner {

    private TopicBatchPlanner() {
    }

    /**
     * План вставки батча
     *
     * @param levels     элементы, сгруппированные по уровню вставки: уровень 0 — корни
     *                   и темы с внешним родителем, дальше — их потомки
     * @param batchSlugs слаги всех элементов батча
     */
    public record Plan(List<List<AdminTopicBatchItemRequest>> levels, Set<String> batchSlugs) {

        public Plan {
            levels = levels.stream().map(List::copyOf).toList();
            batchSlugs = Collections.unmodifiableSet(new LinkedHashSet<>(batchSlugs));
        }
    }

    /**
     * Построить план вставки батча
     *
     * @param items элементы батча в порядке запроса
     * @return план вставки по уровням
     * @throws DuplicateSlugException   если внутри батча повторяется slug
     * @throws IllegalArgumentException если тема ссылается сама на себя или связи образуют цикл
     */
    public static Plan plan(List<AdminTopicBatchItemRequest> items) {
        Set<String> batchSlugs = collectSlugs(items);
        List<AdminTopicBatchItemRequest> ordered = topologicalOrder(items, batchSlugs);
        Map<String, Integer> levelBySlug = buildInsertionLevels(ordered, batchSlugs);

        int maxLevel = levelBySlug.values().stream()
                .mapToInt(Integer::intValue)
                .max()
                .orElse(0);

        List<List<AdminTopicBatchItemRequest>> levels = new ArrayList<>(maxLevel + 1);
        for (int level = 0; level <= maxLevel; level++) {
            levels.add(new ArrayList<>());
        }

        for (AdminTopicBatchItemRequest item : ordered) {
            levels.get(levelBySlug.get(item.slug())).add(item);
        }

        return new Plan(levels, batchSlugs);
    }

    private static Set<String> collectSlugs(List<AdminTopicBatchItemRequest> items) {
        Set<String> slugs = items.stream()
                .map(AdminTopicBatchItemRequest::slug)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

        if (slugs.size() != items.size()) {
            throw new DuplicateSlugException("В запросе присутствуют одинаковые слаги");
        }

        return slugs;
    }

    /**
     * Упорядочить элементы так, чтобы родители шли раньше детей
     *
     * <p>Используется алгоритм Кана. Порядок элементов внутри одного уровня
     * сохраняется таким же, как в запросе
     *
     * @param items      элементы батча
     * @param batchSlugs слаги всех элементов батча
     * @return элементы в топологическом порядке
     * @throws IllegalArgumentException при ссылке темы на саму себя или цикле
     */
    private static List<AdminTopicBatchItemRequest> topologicalOrder(List<AdminTopicBatchItemRequest> items,
                                                                     Set<String> batchSlugs) {
        Map<String, AdminTopicBatchItemRequest> bySlug = new LinkedHashMap<>(items.size() * 2);
        Map<String, Integer> indegree = new LinkedHashMap<>(items.size() * 2);
        Map<String, List<String>> childrenByParent = new HashMap<>(items.size() * 2);

        for (AdminTopicBatchItemRequest item : items) {
            bySlug.put(item.slug(), item);
            indegree.put(item.slug(), 0);
        }

        for (AdminTopicBatchItemRequest item : items) {
            String parentSlug = item.parentSlug();

            if (parentSlug == null) {
                continue;
            }

            if (parentSlug.equals(item.slug())) {
                throw new IllegalArgumentException("Тема не может быть собственным родителем: " + item.slug());
            }

            if (!batchSlugs.contains(parentSlug)) {
                continue;
            }

            childrenByParent.computeIfAbsent(parentSlug, key -> new ArrayList<>()).add(item.slug());
            indegree.merge(item.slug(), 1, Integer::sum);
        }

        Deque<String> queue = new ArrayDeque<>();
        for (AdminTopicBatchItemRequest item : items) {
            if (indegree.get(item.slug()) == 0) {
                queue.add(item.slug());
            }
        }

        List<AdminTopicBatchItemRequest> ordered = new ArrayList<>(items.size());
        while (!queue.isEmpty()) {
            String slug = queue.poll();
            ordered.add(bySlug.get(slug));

            for (String childSlug : childrenByParent.getOrDefault(slug, List.of())) {
                int remaining = indegree.merge(childSlug, -1, Integer::sum);
                if (remaining == 0) {
                    queue.add(childSlug);
                }
            }
        }

        if (ordered.size() != items.size()) {
            List<String> cyclic = items.stream()
                    .map(AdminTopicBatchItemRequest::slug)
                    .filter(slug -> indegree.get(slug) > 0)
                    .toList();

            throw new IllegalArgumentException("Обнаружен цикл в иерархии тем: " + cyclic);
        }

        return ordered;
    }

    /**
     * Вычислить уровень вставки для каждого элемента батча
     *
     * <p>Уровень 0 — корневые темы и темы с внешним родителем. Уровень ребёнка
     * всегда больше уровня родителя из этого же батча. Благодаря топологическому
     * порядку уровень родителя уже известен к моменту обработки ребёнка.
     *
     * @param ordered    элементы в топологическом порядке
     * @param batchSlugs слаги всех элементов батча
     * @return мапа slug - уровень вставки
     */
    private static Map<String, Integer> buildInsertionLevels(List<AdminTopicBatchItemRequest> ordered,
                                                             Set<String> batchSlugs) {
        Map<String, Integer> levels = new HashMap<>(ordered.size() * 2);

        for (AdminTopicBatchItemRequest item : ordered) {
            String parentSlug = item.parentSlug();
            int level = parentSlug != null && batchSlugs.contains(parentSlug)
                    ? levels.get(parentSlug) + 1
                    : 0;

            levels.put(item.slug(), level);
        }

        return levels;
    }
}
