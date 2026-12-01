package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.topic.batch.TopicBatchPlanner;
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

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Сервис создания тем: одиночное и пакетное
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

    /**
     * Источник времени
     */
    private final Clock clock;

    /**
     * Правила видимости и целостности иерархии
     */
    private final TopicHierarchyPolicy hierarchyPolicy;

    public AdminTopicCreateService(JpaTopicRepository jpaTopicRepository,
                                   TopicSlugRepository topicSlugRepository,
                                   ApplicationEventPublisher eventPublisher,
                                   Clock clock,
                                   TopicHierarchyPolicy hierarchyPolicy) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.topicSlugRepository = topicSlugRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.hierarchyPolicy = hierarchyPolicy;
    }

    /**
     * Создать тему
     *
     * @param request DTO запроса на создание темы
     * @return созданная тема
     */
    @Transactional
    public Topic create(TopicCreateRequest request) {
        if (jpaTopicRepository.existsBySlug(request.slug())) {
            throw new DuplicateSlugException(request.slug());
        }

        if (request.parentUuid() != null) {
            Topic parent = jpaTopicRepository.findById(request.parentUuid())
                    .orElseThrow(() -> new TopicNotFoundException(request.parentUuid()));
            hierarchyPolicy.validateParentAllowsNewTopic(parent);
        }

        Topic topic = Topic.createDraft(
                request.slug(),
                request.name(),
                request.description(),
                request.parentUuid(),
                0,
                Instant.now(clock)
        );

        Topic saved = jpaTopicRepository.save(topic);
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    /**
     * Массово создать темы
     *
     * <p>Родитель задаётся через {@code parentSlug}. Родитель может быть создан
     * в этом же батче (в том числе позже ребёнка в списке) или уже существовать
     * в БД. Вставка выполняется в топологическом порядке: родители раньше детей
     *
     * @param request DTO запроса на массовое создание тем
     * @return созданные темы в порядке запроса
     */
    @Transactional
    public List<Topic> createBatch(AdminTopicBatchCreateRequest request) {
        List<AdminTopicBatchItemRequest> items = request.topics();

        // планировщик проверяет уникальность slug внутри запроса и отсутствие циклов
        TopicBatchPlanner.Plan plan = TopicBatchPlanner.plan(items);
        Set<String> batchSlugs = plan.batchSlugs();

        validateExistingSlugs(items);

        // один bulk-запрос на всех внешних (уже существующих) родителей
        Map<String, UUID> externalParentUuids = resolveExternalParents(items, batchSlugs);
        validateExternalParentsNotArchived(externalParentUuids);

        Instant now = Instant.now(clock);
        Map<String, UUID> createdBySlug = new HashMap<>(items.size() * 2);
        Map<String, Topic> savedBySlug = new LinkedHashMap<>(items.size() * 2);

        for (List<AdminTopicBatchItemRequest> levelItems : plan.levels()) {
            if (levelItems.isEmpty()) {
                continue;
            }

            List<Topic> levelTopics = new ArrayList<>(levelItems.size());
            for (AdminTopicBatchItemRequest item : levelItems) {
                levelTopics.add(Topic.createDraft(
                        item.slug(),
                        item.name(),
                        item.description(),
                        resolveParentUuid(item, batchSlugs, createdBySlug, externalParentUuids),
                        0,
                        now
                ));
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

    private void validateExistingSlugs(List<AdminTopicBatchItemRequest> items) {
        Set<String> slugs = items.stream()
                .map(AdminTopicBatchItemRequest::slug)
                .collect(Collectors.toSet());

        Set<String> existingSlugs = jpaTopicRepository.findExistingSlugs(slugs);

        if (!existingSlugs.isEmpty()) {
            throw new DuplicateSlugException("Темы с такими слагами уже существуют: " + existingSlugs);
        }
    }

    /**
     * Разрешить родителей, которые уже существуют в БД, одним bulk-запросом
     *
     * <p>Родители, объявленные в этом же батче, здесь не запрашиваются: их UUID
     * ещё не известны, они будут созданы в порядке топологической сортировки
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
     * Проверить, что внешние родители не архивированы
     *
     * @param externalParentUuids мапа slug - UUID внешних родителей
     * @throws IllegalStateException если хотя бы один родитель архивирован
     */
    private void validateExternalParentsNotArchived(Map<String, UUID> externalParentUuids) {
        if (externalParentUuids.isEmpty()) {
            return;
        }

        for (Topic parent : jpaTopicRepository.findAllById(externalParentUuids.values())) {
            hierarchyPolicy.validateParentAllowsNewTopic(parent);
        }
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
                throw new IllegalStateException("Родительская тема ещё не создана: " + parentSlug);
            }

            return parentUuid;
        }

        return externalParentUuids.get(parentSlug);
    }
}
