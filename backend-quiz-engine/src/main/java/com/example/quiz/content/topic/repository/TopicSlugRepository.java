package com.example.quiz.content.topic.repository;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * Репозиторий для поиска UUID тем по slug
 *
 * <p>Используется для быстрого разрешения slug - UUID при импорте
 * и валидации родительских тем.
 */
public interface TopicSlugRepository {

    /**
     * Получить соответствия slug - UUID для тем
     *
     * @param slugs список slug для поиска
     * @return мапа slug - UUID
     */
    Map<String, UUID> findUuidsBySlug(Collection<String> slugs);
}
