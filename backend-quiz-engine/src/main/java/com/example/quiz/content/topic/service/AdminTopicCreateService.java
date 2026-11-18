package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.topic.dto.AdminTopicBatchCreateRequest;
import com.example.quiz.content.topic.dto.AdminTopicBatchItemRequest;
import com.example.quiz.content.topic.dto.TopicCreateRequest;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicSlugRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Создание тем: одиночное и пакетное.
 */
@Service
public class AdminTopicCreateService {

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Репозиторий для поиска UUID тем по slug
     */
    private final TopicSlugRepository topicSlugRepository;

    /**
     * Публикатор событий изменения дерева тем
     */
    private final ApplicationEventPublisher eventPublisher;

    public AdminTopicCreateService(JpaTopicRepository jpaTopicRepository,
                                   TopicSlugRepository topicSlugRepository,
                                   ApplicationEventPublisher eventPublisher) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.topicSlugRepository = topicSlugRepository;
        this.eventPublisher = eventPublisher;
    }

    /**
     * Создать тему.
     *
     * @param request DTO запроса на создание темы
     * @return созданная тема
     */
    @Transactional
    public Topic create(TopicCreateRequest request) {
        if (jpaTopicRepository.existsBySlug(request.slug())) {
            throw new DuplicateSlugException(request.slug());
        }

        if (request.parentUuid() != null && !jpaTopicRepository.existsById(request.parentUuid())) {
            throw new TopicNotFoundException(request.parentUuid());
        }

        Topic topic = Topic.createDraft(
                request.slug(),
                request.name(),
                request.description(),
                request.parentUuid(),
                0,
                Instant.now()
        );

        Topic saved = jpaTopicRepository.save(topic);
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    /**
     * Массово создать темы.
     *
     * <p>Родитель задаётся через {@code parentSlug}. Родитель может быть создан
     * в этом же батче (в том числе позже ребёнка в списке) или уже существовать
     * в БД. Вставка выполняется в топологическом порядке: родители раньше детей.
     *
     * @param request DTO запроса на массовое создание тем
     * @return созданные темы в порядке запроса
     */
    @Transactional
    public List<Topic> createBatch(AdminTopicBatchCreateRequest request) {
        List<AdminTopicBatchItemRequest> items = request.topics();

        validateBatchSlugs(items);
        validateExistingSlugs(items);

        Set<String> batchSlugs = items.stream()
                .map(AdminTopicBatchItemRequest::slug)
                .collect(Collectors.toCollection(LinkedHashSet::new));

        // один bulk-запрос на всех внешних (уже существующих) родителей
        Map<String, UUID> externalParentUuids = resolveExternalParents(items, batchSlugs);

        // родители должны вставляться раньше детей, иначе триггер closure-таблицы
        // не увидит связи родителя и ребёнок останется без предков
        List<AdminTopicBatchItemRequest> ordered = topologicalOrder(items, batchSlugs);
        Map<String, Integer> levelBySlug = buildInsertionLevels(ordered, batchSlugs);

        Instant now = Instant.now();
        Map<String, UUID> createdBySlug = new HashMap<>(items.size() * 2);
        Map<String, Topic> savedBySlug = new LinkedHashMap<>(items.size() * 2);

        int maxLevel = levelBySlug.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        for (int level = 0; level <= maxLevel; level++) {
            List<Topic> levelTopics = new ArrayList<>();

            for (AdminTopicBatchItemRequest item : ordered) {
                if (levelBySlug.get(item.slug()) != level) {
                    continue;
                }

                UUID parentUuid = resolveParentUuid(item, batchSlugs, createdBySlug, externalParentUuids);
                levelTopics.add(Topic.createDraft(
                        item.slug(),
                        item.name(),
                        item.description(),
                        parentUuid,
                        0,
                        now
                ));
            }

            if (levelTopics.isEmpty()) {
                continue;
            }

            // flush на каждом уровне гарантирует, что родители уже в БД
            List<Topic> savedLevel = jpaTopicRepository.saveAll(levelTopics);
            jpaTopicRepository.flush();

            for (Topic topic : savedLevel) {
                createdBySlug.put(topic.getSlug(), topic.getUuid());
                savedBySlug.put(topic.getSlug(), topic);
            }
        }

        eventPublisher.publishEvent(new TopicTreeChangedEvent());

        // возвращаем темы в порядке запроса, а не в порядке топологической сортировки
        return items.stream()
                .map(item -> savedBySlug.get(item.slug()))
                .toList();
    }

    /**
     * Проверить, что все слаги внутри запроса уникальны.
     *
     * @param items список DTO запросов на создание тем
     */
    private void validateBatchSlugs(List<AdminTopicBatchItemRequest> items) {
        Set<String> slugs = items.stream()
                .map(AdminTopicBatchItemRequest::slug)
                .collect(Collectors.toSet());

        if (slugs.size() != items.size()) {
            throw new DuplicateSlugException("В запросе присутствуют одинаковые слаги");
        }
    }

    private void validateExistingSlugs(List<AdminTopicBatchItemRequest> items) {
        Set<String> slugs = items.stream()
                .map(AdminTopicBatchItemRequest::slug)
                .collect(Collectors.toSet());

        Set<String> existingSlugs = jpaTopicRepository.findExistingSlugs(slugs);

        if (!existingSlugs.isEmpty()) {
            throw new DuplicateSlugException(
                    "Темы с такими слагами уже существуют: " + existingSlugs
            );
        }
    }

    /**
     * Разрешить родителей, которые уже существуют в БД, одним bulk-запросом.
     *
     * <p>Родители, объявленные в этом же батче, здесь не запрашиваются: их UUID
     * ещё не известны, они будут созданы в порядке топологической сортировки.
     *
     * @param items      элементы батча
     * @param batchSlugs слаги всех элементов батча
     * @return мапа slug - UUID для внешних родителей
     * @throws TopicNotFoundException если внешний родитель не найден
     */
    private Map<String, UUID> resolveExternalParents(List<AdminTopicBatchItemRequest> items,
                                                     Set<String> batchSlugs) {
        Set<String> externalSlugs = items.stream()
                .map(AdminTopicBatchItemRequest::parentSlug)
                .filter(Objects::nonNull)
                .filter(slug -> !batchSlugs.contains(slug))
                .collect(Collectors.toCollection(LinkedHashSet::new));

        if (externalSlugs.isEmpty()) {
            return Map.of();
        }

        Map<String, UUID> resolved = topicSlugRepository.findUuidsBySlug(externalSlugs);

        Set<String> missing = new LinkedHashSet<>(externalSlugs);
        missing.removeAll(resolved.keySet());

        if (!missing.isEmpty()) {
            throw new TopicNotFoundException(missing.iterator().next());
        }

        return resolved;
    }

    /**
     * Упорядочить элементы батча так, чтобы родители шли раньше детей.
     *
     * <p>Используется алгоритм Кана. Порядок элементов внутри одного уровня
     * сохраняется таким же, как в запросе.
     *
     * @param items      элементы батча
     * @param batchSlugs слаги всех элементов батча
     * @return элементы в топологическом порядке
     * @throws IllegalArgumentException при ссылке темы на саму себя или цикле
     */
    private List<AdminTopicBatchItemRequest> topologicalOrder(List<AdminTopicBatchItemRequest> items,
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
                throw new IllegalArgumentException(
                        "Тема не может быть собственным родителем: " + item.slug());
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
     * Вычислить уровень вставки для каждого элемента батча.
     *
     * <p>Уровень 0 — корневые темы и темы с внешним родителем. Уровень ребёнка
     * всегда больше уровня родителя из этого же батча. Благодаря топологическому
     * порядку уровень родителя уже известен к моменту обработки ребёнка.
     *
     * @param ordered    элементы в топологическом порядке
     * @param batchSlugs слаги всех элементов батча
     * @return мапа slug - уровень вставки
     */
    private Map<String, Integer> buildInsertionLevels(List<AdminTopicBatchItemRequest> ordered,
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

    /**
     * Определить UUID родителя для элемента батча.
     *
     * @param item                элемент батча
     * @param batchSlugs          слаги всех элементов батча
     * @param createdBySlug       уже созданные в этом батче темы
     * @param externalParentUuids внешние родители, найденные в БД
     * @return UUID родителя или {@code null} для корневой темы
     */
    private UUID resolveParentUuid(AdminTopicBatchItemRequest item,
                                   Set<String> batchSlugs,
                                   Map<String, UUID> createdBySlug,
                                   Map<String, UUID> externalParentUuids) {
        String parentSlug = item.parentSlug();

        if (parentSlug == null) {
            return null;
        }

        if (batchSlugs.contains(parentSlug)) {
            UUID parentUuid = createdBySlug.get(parentSlug);

            if (parentUuid == null) {
                throw new IllegalStateException(
                        "Родительская тема ещё не создана: " + parentSlug);
            }

            return parentUuid;
        }

        return externalParentUuids.get(parentSlug);
    }
}
