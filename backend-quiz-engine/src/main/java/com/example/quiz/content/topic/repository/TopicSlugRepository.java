package com.example.quiz.content.topic.repository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Репозиторий для поиска UUID тем по slug.
 *
 * <p>Используется для быстрого разрешения slug - UUID при импорте
 * и валидации родительских тем.
 *
 * <p>Политика репозиториев: отдельный интерфейс вводится только при наличии
 * нескольких реализаций. Здесь реализация одна, поэтому это конкретный
 * {@code @Repository}-класс, а не интерфейс с единственным наследником.
 */
@Slf4j
@Repository
public class TopicSlugRepository {

    private final JdbcClient jdbcClient;

    public TopicSlugRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить соответствия slug - UUID для тем.
     *
     * @param slugs список slug для поиска
     * @return мапа slug - UUID
     */
    public Map<String, UUID> findUuidsBySlug(Collection<String> slugs) {
        if (slugs.isEmpty()) {
            return Map.of();
        }

        String sql = """
                select slug, uuid
                from topic
                where slug in (:slugs)
                """;

        log.debug("TopicSlugRepository: findUuidsBySlug(count={})", slugs.size());

        return jdbcClient.sql(sql)
                .param("slugs", slugs)
                .query((rs, rowNum) ->
                        Map.entry(
                                rs.getString("slug"),
                                rs.getObject("uuid", UUID.class)
                        )
                )
                .list()
                .stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        Map.Entry::getValue
                ));
    }
}
