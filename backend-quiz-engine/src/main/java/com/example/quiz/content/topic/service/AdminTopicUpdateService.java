package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.topic.dto.TopicUpdateRequest;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Сервис обновления темы и перемещение по иерархии
 */
@Service
public class AdminTopicUpdateService {

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Правила видимости и целостности иерархии
     */
    private final TopicHierarchyPolicy hierarchyPolicy;

    /**
     * Публикатор событий изменения дерева тем
     */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Источник времени
     */
    private final Clock clock;

    public AdminTopicUpdateService(JpaTopicRepository jpaTopicRepository,
                                   TopicHierarchyPolicy hierarchyPolicy,
                                   ApplicationEventPublisher eventPublisher,
                                   Clock clock) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.hierarchyPolicy = hierarchyPolicy;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Обновить тему
     *
     * <p>Полная замена: {@code parentUuid = null} делает тему корневой,
     * {@code sortOrder = null} означает 0
     *
     * @param uuid    UUID темы
     * @param request DTO запроса на обновление темы
     * @return обновлённая тема
     */
    @Transactional
    public Topic update(UUID uuid, TopicUpdateRequest request) {
        UUID newParentUuid = request.parentUuid();

        if (newParentUuid != null && newParentUuid.equals(uuid)) {
            throw new IllegalArgumentException("Тема не может быть собственным родителем");
        }

        Topic topic;
        Topic parent = null;

        if (newParentUuid == null) {
            topic = lockTopic(uuid);
        } else {
            // Блокируем обе темы в детерминированном порядке, чтобы конкурентные
            // перемещения не блокировали друг друга
            boolean topicFirst = uuid.compareTo(newParentUuid) < 0;
            Topic first = lockTopic(topicFirst ? uuid : newParentUuid);
            Topic second = lockTopic(topicFirst ? newParentUuid : uuid);

            topic = topicFirst ? first : second;
            parent = topicFirst ? second : first;
        }

        boolean moved = !Objects.equals(topic.getParentUuid(), newParentUuid);

        if (moved) {
            if (newParentUuid != null) {
                hierarchyPolicy.validateNotOwnDescendant(topic, newParentUuid);
            }
            hierarchyPolicy.validateMove(topic, parent);
        }

        Instant now = Instant.now(clock);

        topic.updateDetails(
                request.name(),
                request.description(),
                request.sortOrder() == null ? 0 : request.sortOrder(),
                now
        );

        if (moved) {
            topic.moveTo(newParentUuid, now);
        }

        Topic saved = jpaTopicRepository.save(topic);

        // меняются name/description/sortOrder (и, возможно, родитель) — дерево в кэше устарело
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
        return saved;
    }

    private Topic lockTopic(UUID uuid) {
        return jpaTopicRepository.findByUuidForUpdate(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));
    }
}
