package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicSlugRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Общий сервис тем: проверка существования и массовое разрешение slug в UUID
 */
@Slf4j
@Service
public class TopicService {

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Репозиторий для поиска тем по slug
     */
    private final TopicSlugRepository topicSlugRepository;

    public TopicService(JpaTopicRepository jpaTopicRepository,
                        TopicSlugRepository topicSlugRepository) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.topicSlugRepository = topicSlugRepository;
    }

    public void validateExists(UUID uuid) {
        if (!jpaTopicRepository.existsById(uuid)) {
            throw new TopicNotFoundException(uuid);
        }
    }

    public void validateExists(Set<UUID> uuids) {
        if (uuids.isEmpty()) {
            return;
        }

        Set<UUID> existingUuids = new HashSet<>(jpaTopicRepository.findExistingUuids(uuids));

        if (existingUuids.size() != uuids.size()) {
            Set<UUID> missingUuids = new HashSet<>(uuids);
            missingUuids.removeAll(existingUuids);

            throw new TopicNotFoundException(missingUuids);
        }
    }

    public Map<String, UUID> resolveSlugToUuidMap(Set<String> slugs) {
        log.debug("TopicService: resolveSlugToUuidMap(count={})", slugs.size());
        return topicSlugRepository.findUuidsBySlug(slugs);
    }
}
