package com.example.quiz.content.topic.repository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * JDBC реализация репозитория slug - UUID для таблицы topic
 */
@Slf4j
@Repository("topicSlugRepository")
public class JdbcTopicSlugRepository implements TopicSlugRepository {

    private static final String TABLE_NAME = "topic";

    private final JdbcClient jdbcClient;

    public JdbcTopicSlugRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить мапу slug - UUID для тем
     */
    @Override
    public Map<String, UUID> findUuidsBySlug(Collection<String> slugs) {
        if (slugs.isEmpty()) {
            return Map.of();
        }

        String sql = """
                select slug, uuid
                from topic
                where slug in (:slugs)
                """;

        log.debug("JdbcTopicSlugRepository: findUuidsBySlug(count={})", slugs.size());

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
