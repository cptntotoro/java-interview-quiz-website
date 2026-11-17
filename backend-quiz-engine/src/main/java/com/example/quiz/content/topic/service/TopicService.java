package com.example.quiz.content.topic.service;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Общий сервис тем для валидации и разрешения slug - UUID
 */
public interface TopicService {

    /**
     * Проверить существование темы
     *
     * @param uuid UUID темы
     * @throws com.example.quiz.common.exception.TopicNotFoundException если тема не найдена
     */
    void validateExists(UUID uuid);

    /**
     * Проверить существование тем
     *
     * @param uuids UUID тем
     * @throws com.example.quiz.common.exception.TopicNotFoundException если хотя бы одна тема не найдена
     */
    void validateExists(Set<UUID> uuids);

    /**
     * Разрешить slug темы в UUID
     *
     * <p>Используется при импорте для получения UUID темы по slug.
     *
     * @param slug slug темы
     * @return UUID темы, если найдена
     */
    UUID resolveSlugToUuid(String slug);

    /**
     * Разрешить коллекцию slug тем в мапу slug - UUID
     *
     * <p>Используется при импорте для массового разрешения slug в UUID.
     *
     * @param slugs коллекция slug тем
     * @return мапа slug -> UUID
     */
    Map<String, UUID> resolveSlugToUuidMap(Set<String> slugs);
}
