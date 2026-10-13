package com.example.quiz.content.topic.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.AdminTopicBatchCreateRequest;
import com.example.quiz.content.topic.dto.TopicCreateRequest;
import com.example.quiz.content.topic.dto.TopicTreeNode;
import com.example.quiz.content.topic.dto.TopicUpdateRequest;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.query.AdminTopicListView;
import com.example.quiz.content.topic.repository.AdminTopicQueryRepository;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class AdminTopicServiceImpl implements AdminTopicService {

    /**
     * Максимальный размер страницы
     */
    private static final int MAX_SIZE = 100;

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Репозиторий для чтения тем в админке
     */
    private final AdminTopicQueryRepository topicQueryRepository;

    /**
     * Строитель дерева тем
     */
    private final DefaultTopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder;

    /**
     * Публичный сервис тем (для инвалидации кэша)
     */
    private final PublicTopicService publicTopicService;

    public AdminTopicServiceImpl(JpaTopicRepository jpaTopicRepository,
                                 AdminTopicQueryRepository topicQueryRepository,
                                 DefaultTopicTreeBuilder<Topic, TopicTreeNode> topicTreeBuilder,
                                 PublicTopicService publicTopicService) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.topicQueryRepository = topicQueryRepository;
        this.topicTreeBuilder = topicTreeBuilder;
        this.publicTopicService = publicTopicService;
    }

    @Override
    public PageResponse<AdminTopicListView> find(ContentStatus status, int page, int size, SortDirection direction) {
        validatePage(page);
        int normalizedSize = normalizeSize(size);

        List<AdminTopicListView> topics = topicQueryRepository.find(status, page, normalizedSize, direction);

        boolean hasNext = topics.size() > normalizedSize;

        if (hasNext) {
            topics = topics.subList(0, normalizedSize);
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

        Instant now = Instant.now();

        Topic topic = createTopic(request, now);
        calculatePath(topic);

        return jpaTopicRepository.save(topic);
    }

    @Transactional
    @Override
    public List<Topic> createBatch(AdminTopicBatchCreateRequest request) {
        validateBatchSlugs(request.topics());
        validateExistingSlugs(request.topics());

        Instant now = Instant.now();

        List<Topic> topics = request.topics().stream()
                .map(requestItem -> createTopic(requestItem, now))
                .toList();

        List<Topic> saved = jpaTopicRepository.saveAll(topics);
        publicTopicService.invalidateTreeCache();
        return saved;
    }

    @Transactional
    @Override
    public Topic update(UUID uuid, TopicUpdateRequest request) {
        Topic topic = jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));

        if (request.parentUuid() != null) {
            if (request.parentUuid().equals(uuid)) {
                throw new IllegalArgumentException("Тема не может быть собственным родителем");
            }

            if (!jpaTopicRepository.existsById(request.parentUuid())) {
                throw new TopicNotFoundException(request.parentUuid());
            }

            // Проверить, что новый родитель не является потомком текущей темы
            validateNoCycle(uuid, request.parentUuid());
        }

        topic.setName(request.name());
        topic.setDescription(request.description());
        topic.setParentUuid(request.parentUuid());

        if (request.sortOrder() != null) {
            topic.setSortOrder(request.sortOrder());
        }

        // Пересчитать path при изменении родителя
        calculatePath(topic);

        topic.setUpdatedAt(Instant.now());

        Topic saved = jpaTopicRepository.save(topic);
        publicTopicService.invalidateTreeCache();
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

        Instant now = Instant.now();

        topic.setStatus(ContentStatus.PUBLISHED);
        topic.setPublishedAt(now);
        topic.setUpdatedAt(now);

        Topic saved = jpaTopicRepository.save(topic);
        publicTopicService.invalidateTreeCache();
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
        publicTopicService.invalidateTreeCache();
        return saved;
    }

    @Override
    public Topic findByUuid(UUID uuid) {
        return jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));
    }

    private void validatePage(int page) {
        if (page < 0) {
            throw new IllegalArgumentException("номер страницы должен быть больше или равен 0");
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

    /**
     * Рассчитать path на основе parent.path + slug
     *
     * @param topic тема
     */
    private void calculatePath(Topic topic) {
        if (topic.getParentUuid() == null) {
            // Корневая тема: path = '/' + slug
            topic.setPath("/" + topic.getSlug());
        } else {
            // Дочерняя тема: path = parent.path + '/' + slug
            Topic parent = jpaTopicRepository.findById(topic.getParentUuid())
                    .orElseThrow(() -> new TopicNotFoundException(topic.getParentUuid()));
            topic.setPath(parent.getPath() + "/" + topic.getSlug());
        }
    }

    /**
     * Проверить, что установка newParentUuid не создаст циклическую ссылку.
     *
     * <p>Идёт вверх от newParentUuid и проверяет, не достигнет ли topicUuid.
     * Если достигнет — значит newParentUuid является потомком topicUuid,
     * и установка такого родителя создаст цикл.
     *
     * @param topicUuid     UUID темы, которую обновляем
     * @param newParentUuid UUID нового родителя (null = корневая тема)
     * @throws IllegalArgumentException если будет создан цикл
     */
    private void validateNoCycle(UUID topicUuid, UUID newParentUuid) {
        if (newParentUuid == null) {
            return;
        }

        UUID currentId = newParentUuid;
        Set<UUID> visited = new HashSet<>();

        while (currentId != null) {
            if (currentId.equals(topicUuid)) {
                throw new IllegalArgumentException(
                        "Нельзя сделать тему потомком собственной дочерней темы");
            }

            if (!visited.add(currentId)) {
                throw new IllegalStateException(
                        "Обнаружен цикл в иерархии тем. Невозможно выполнить операцию.");
            }

            final UUID currentIdForLookup = currentId;
            Topic parent = jpaTopicRepository.findById(currentIdForLookup)
                    .orElseThrow(() -> new TopicNotFoundException(currentIdForLookup));
            currentId = parent.getParentUuid();
        }
    }

    /**
     * Проверить, что все слаги внутри запроса уникальны
     *
     * @param requests список DTO запросов на создание тем
     */
    private void validateBatchSlugs(List<TopicCreateRequest> requests) {
        Set<String> slugs = requests.stream()
                .map(TopicCreateRequest::slug)
                .collect(java.util.stream.Collectors.toSet());

        if (slugs.size() != requests.size()) {
            throw new DuplicateSlugException("В запросе присутствуют одинаковые слаги");
        }
    }

    private void validateExistingSlugs(List<TopicCreateRequest> requests) {
        Set<String> slugs = requests.stream()
                .map(TopicCreateRequest::slug)
                .collect(java.util.stream.Collectors.toSet());

        Set<String> existingSlugs = jpaTopicRepository.findExistingSlugs(slugs);

        if (!existingSlugs.isEmpty()) {
            throw new DuplicateSlugException(
                    "Темы с такими слагами уже существуют: " + existingSlugs
            );
        }
    }

    @Override
    public Topic findByPath(String path) {
        return jpaTopicRepository.findByPath(path)
                .orElseThrow(() -> new TopicNotFoundException(path));
    }

    @Override
    public List<Topic> findChildrenByPath(String path) {
        return jpaTopicRepository.findChildrenByPath(path, ContentStatus.PUBLISHED);
    }

    /**
     * Получить дерево тем с дефолтным статусом PUBLISHED
     *
     * @return список корневых узлов дерева
     */
    // TODO
    public List<TopicTreeNode> getTopicTree() {
        return getTopicTree(ContentStatus.PUBLISHED);
    }

    @Override
    @Cacheable(value = "topicTree", key = "'admin:' + #status.name()")
    public List<TopicTreeNode> getTopicTree(ContentStatus status) {
        // Получаем все темы с указанным статусом
        List<Topic> allTopics = jpaTopicRepository.findAllByStatusOrderByPath(status);

        if (allTopics.isEmpty()) {
            return List.of();
        }

        // Получаем реальные count вопросов для всех тем
        Collection<UUID> topicUuids = allTopics.stream()
                .map(Topic::getUuid)
                .toList();
        Map<UUID, Long> questionCounts = jpaTopicRepository.countQuestionsByTopicUuids(topicUuids);

        // Строим дерево с TopicTreeNode
        List<TopicTreeNode> tree = topicTreeBuilder.buildTree(allTopics, (item, depth, children) -> {
            com.example.quiz.content.topic.entity.Topic topic = (com.example.quiz.content.topic.entity.Topic) item;
            long count = questionCounts.getOrDefault(topic.getUuid(), 0L);
            return TopicTreeNode.of(
                    topic.getUuid().toString(),
                    topic.getSlug(),
                    topic.getName(),
                    topic.getDescription(),
                    topic.getPath(),
                    depth,
                    topic.getStatus(),
                    topic.getSortOrder(),
                    (int) count,
                    children
            );
        });

        // Рассчитываем questionCount для каждой темы (включая потомков)
        List<TopicTreeNode> updatedTree = new ArrayList<>();
        for (TopicTreeNode node : tree) {
            updatedTree.add(accumulateQuestionCount(node));
        }

        return updatedTree;
    }

    /**
     * Рекурсивно накопить questionCount для каждого узла
     *
     * <p>questionCount = количество вопросов в теме + все вопросы дочерних тем
     *
     * @param node узел дерева
     * @return новый node с накопленным questionCount
     */
    private TopicTreeNode accumulateQuestionCount(TopicTreeNode node) {
        int count = node.questionCount(); // Реальный count из БД (уже установлен)
        for (TopicTreeNode child : node.children()) {
            count += accumulateQuestionCount(child).questionCount();
        }
        // Возвращаем новый node с правильным questionCount
        return TopicTreeNode.of(
                node.uuid(),
                node.slug(),
                node.name(),
                node.description(),
                node.path(),
                node.depth(),
                node.status(),
                node.sortOrder(),
                count,
                node.children()
        );
    }
}