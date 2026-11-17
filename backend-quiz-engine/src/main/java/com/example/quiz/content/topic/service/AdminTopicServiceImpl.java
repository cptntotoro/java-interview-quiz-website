package com.example.quiz.content.topic.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.*;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import com.example.quiz.content.topic.query.AdminTopicListView;
import com.example.quiz.content.topic.repository.AdminTopicQueryRepository;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicPathMapRepository;
import com.example.quiz.content.topic.repository.TopicSlugRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Сервис управления темами
 *
 * <p>Иерархия хранится в closure-таблице topic_path_map: сервис меняет только parent_uuid,
 * связи предок-потомок поддерживает триггер БД (включая перемещение всего поддерева).
 */
@Service
public class AdminTopicServiceImpl implements AdminTopicService {

    /**
     * Максимальный размер страницы
     */
    private static final int MAX_SIZE = 100;

    /**
     * Максимальный номер страницы (защита от дорогих OFFSET-запросов)
     */
    private static final int MAX_PAGE = 10_000;

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Репозиторий для чтения тем в админке
     */
    private final AdminTopicQueryRepository topicQueryRepository;

    /**
     * Репозиторий Closure Table (связи предок-потомок)
     */
    private final TopicPathMapRepository pathMapRepository;

    /**
     * Репозиторий для пакетного поиска тем по slug
     */
    private final TopicSlugRepository topicSlugRepository;

    /**
     * Строитель дерева тем
     */
    private final DefaultTopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder;

    /**
     * Публикатор событий изменения дерева тем
     */
    private final ApplicationEventPublisher eventPublisher;

    public AdminTopicServiceImpl(JpaTopicRepository jpaTopicRepository,
                                 AdminTopicQueryRepository topicQueryRepository,
                                 TopicPathMapRepository pathMapRepository,
                                 TopicSlugRepository topicSlugRepository,
                                 DefaultTopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder,
                                 ApplicationEventPublisher eventPublisher) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.topicQueryRepository = topicQueryRepository;
        this.pathMapRepository = pathMapRepository;
        this.topicSlugRepository = topicSlugRepository;
        this.topicTreeBuilder = topicTreeBuilder;
        this.eventPublisher = eventPublisher;
    }

    @Override
    public PageResponse<AdminTopicListView> find(ContentStatus status, int page, int size, SortDirection direction) {
        validatePage(page);
        int normalizedSize = normalizeSize(size);

        // запрашиваем на одну запись больше, чтобы определить наличие следующей страницы
        long offset = (long) page * normalizedSize;
        List<AdminTopicListView> topics = topicQueryRepository.find(
                status, offset, normalizedSize + 1, direction);

        boolean hasNext = topics.size() > normalizedSize;
        if (hasNext) {
            topics = new ArrayList<>(topics.subList(0, normalizedSize));
        }

        return new PageResponse<>(topics, page, normalizedSize, hasNext);
    }

    @Transactional
    @Override
    public Topic create(TopicCreateRequest request) {
        if (jpaTopicRepository.existsBySlug(request.slug())) {
            throw new DuplicateSlugException(request.slug());
        }

        if (request.parentUuid() != null && !jpaTopicRepository.existsById(request.parentUuid())) {
            throw new TopicNotFoundException(request.parentUuid());
        }

        Topic topic = createTopic(request, Instant.now());
        Topic saved = jpaTopicRepository.save(topic);

        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    @Transactional
    @Override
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
                levelTopics.add(createTopic(item, parentUuid, now));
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

    @Transactional
    @Override
    public Topic update(UUID uuid, TopicUpdateRequest request) {
        Topic topic = jpaTopicRepository.findByUuidForUpdate(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));

        UUID newParentUuid = request.parentUuid();

        if (newParentUuid != null) {
            if (newParentUuid.equals(uuid)) {
                throw new IllegalArgumentException("Тема не может быть собственным родителем");
            }

            if (!jpaTopicRepository.existsById(newParentUuid)) {
                throw new TopicNotFoundException(newParentUuid);
            }
        }

        boolean moved = !Objects.equals(topic.getParentUuid(), newParentUuid);

        // Цикл возникает, когда новый родитель находится внутри поддерева перемещаемой темы.
        // pathMapRepository.isDescendant(uuid, newParentUuid) == "новый родитель — потомок темы".
        if (moved && newParentUuid != null && pathMapRepository.isDescendant(uuid, newParentUuid)) {
            throw new IllegalArgumentException("Нельзя переместить тему внутрь собственного поддерева");
        }

        topic.setName(request.name());
        topic.setDescription(request.description());
        topic.setSortOrder(request.sortOrder() == null ? 0 : request.sortOrder());

        if (moved) {
            topic.setParentUuid(newParentUuid);
        }

        topic.setUpdatedAt(Instant.now());

        Topic saved = jpaTopicRepository.save(topic);

        // меняются name/description/sortOrder (и, возможно, родитель) — дерево в кэше устарело
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    @Transactional
    @Override
    public Topic publish(UUID uuid) {
        Topic topic = jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));

        if (!topic.getStatus().canPublish()) {
            throw new IllegalStateException("Только темы из черновика могут быть опубликованы");
        }

        validateAncestorsPublished(uuid);

        Instant now = Instant.now();

        topic.setStatus(ContentStatus.PUBLISHED);
        topic.setPublishedAt(now);
        topic.setUpdatedAt(now);

        Topic saved = jpaTopicRepository.save(topic);

        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    @Transactional
    @Override
    public Topic archive(UUID uuid) {
        Topic topic = jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));

        if (!topic.getStatus().canArchive()) {
            throw new IllegalStateException("Архивированные темы не могут быть архивированы");
        }

        topic.setStatus(ContentStatus.ARCHIVED);
        topic.setUpdatedAt(Instant.now());

        Topic saved = jpaTopicRepository.save(topic);

        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    @Override
    public Topic findByUuid(UUID uuid) {
        return jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));
    }

    @Override
    public List<Topic> findChildren(UUID parentUuid) {
        if (!jpaTopicRepository.existsById(parentUuid)) {
            throw new TopicNotFoundException(parentUuid);
        }

        return jpaTopicRepository.findByParentUuidOrderBySortOrderAscUuidAsc(parentUuid);
    }

    @Override
    @Cacheable(value = "topicTree", key = "'admin:' + #status.name()", sync = true)
    public List<TopicTreeNode> getTopicTree(ContentStatus status) {
        List<Topic> allTopics = jpaTopicRepository.findAllByStatusOrderBySortOrderAscUuidAsc(status);

        if (allTopics.isEmpty()) {
            return List.of();
        }

        Collection<UUID> topicUuids = allTopics.stream()
                .map(Topic::getUuid)
                .toList();
        Map<UUID, Long> questionCounts = jpaTopicRepository.countQuestionsByTopicUuids(topicUuids);

        List<TopicTreeNode> tree = topicTreeBuilder.buildTree(allTopics, (item, depth, children) -> {
            Topic topic = (Topic) item;
            long count = questionCounts.getOrDefault(topic.getUuid(), 0L);
            return TopicTreeNode.of(
                    topic.getUuid().toString(),
                    topic.getSlug(),
                    topic.getName(),
                    topic.getDescription(),
                    depth,
                    topic.getStatus(),
                    topic.getSortOrder(),
                    (int) count,
                    children
            );
        });

        List<TopicTreeNode> result = new ArrayList<>(tree.size());
        for (TopicTreeNode node : tree) {
            result.add(accumulateQuestionCount(node));
        }

        return result;
    }

    /**
     * Проверить, что все предки темы опубликованы
     *
     * @param uuid UUID темы
     * @throws IllegalStateException если хотя бы один предок не опубликован
     */
    private void validateAncestorsPublished(UUID uuid) {
        List<UUID> ancestorUuids = pathMapRepository.findAncestorUuids(uuid);
        if (ancestorUuids.isEmpty()) {
            return;
        }

        List<Topic> ancestors = jpaTopicRepository.findAllById(ancestorUuids);
        List<String> unpublished = ancestors.stream()
                .filter(ancestor -> ancestor.getStatus() != ContentStatus.PUBLISHED)
                .map(Topic::getSlug)
                .sorted()
                .toList();

        if (!unpublished.isEmpty()) {
            throw new IllegalStateException(
                    "Нельзя опубликовать тему, пока не опубликованы все её предки: " + unpublished);
        }
    }

    private void validatePage(int page) {
        if (page < 0) {
            throw new IllegalArgumentException("номер страницы должен быть больше или равен 0");
        }

        if (page > MAX_PAGE) {
            throw new IllegalArgumentException("номер страницы не должен превышать " + MAX_PAGE);
        }
    }

    private int normalizeSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("размер страницы должен быть больше 0");
        }

        return Math.min(size, MAX_SIZE);
    }

    private Topic createTopic(TopicCreateRequest request, Instant now) {
        Topic topic = new Topic();
        topic.setSlug(request.slug());
        topic.setName(request.name());
        topic.setDescription(request.description());
        topic.setParentUuid(request.parentUuid());
        topic.setStatus(ContentStatus.DRAFT);
        topic.setSortOrder(0);
        topic.setCreatedAt(now);
        topic.setUpdatedAt(now);
        return topic;
    }

    private Topic createTopic(AdminTopicBatchItemRequest item, UUID parentUuid, Instant now) {
        Topic topic = new Topic();
        topic.setSlug(item.slug());
        topic.setName(item.name());
        topic.setDescription(item.description());
        topic.setParentUuid(parentUuid);
        topic.setStatus(ContentStatus.DRAFT);
        topic.setSortOrder(0);
        topic.setCreatedAt(now);
        topic.setUpdatedAt(now);
        return topic;
    }

    /**
     * Проверить, что все слаги внутри запроса уникальны
     *
     * @param requests список DTO запросов на создание тем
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
     * Разрешить родителей, которые уже существуют в БД, одним bulk-запросом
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
     * Упорядочить элементы батча так, чтобы родители шли раньше детей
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
     * Определить UUID родителя для элемента батча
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

    /**
     * Рекурсивно накопить questionCount для каждого узла
     *
     * <p>questionCount = количество вопросов в теме + все вопросы дочерних тем
     *
     * @param node узел дерева
     * @return новый узел с накопленным questionCount
     */
    private TopicTreeNode accumulateQuestionCount(TopicTreeNode node) {
        int count = node.questionCount();
        List<TopicTreeNode> children = new ArrayList<>(node.children().size());

        for (TopicTreeNode child : node.children()) {
            TopicTreeNode accumulatedChild = accumulateQuestionCount(child);
            count += accumulatedChild.questionCount();
            children.add(accumulatedChild);
        }

        return TopicTreeNode.of(
                node.uuid(),
                node.slug(),
                node.name(),
                node.description(),
                node.depth(),
                node.status(),
                node.sortOrder(),
                count,
                children
        );
    }
}
