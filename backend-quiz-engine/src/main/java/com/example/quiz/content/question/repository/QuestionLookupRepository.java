package com.example.quiz.content.question.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Репозиторий поиска вопросов по слагу и темам
 *
 * <p>Обеспечивает:
 * <ul>
 *   <li>Быстрый поиск UUID по slug (для проверки существующих вопросов)</li>
 *   <li>Загрузку вопросов по темам (для поиска существующих вопросов в теме)</li>
 *   <li>Загрузку вопросов по slug (для обновления существующих вопросов)</li>
 * </ul>
 *
 * <p>Используется доменными сервисами и импортом для поиска существующих вопросов.
 */
@Repository
public class QuestionLookupRepository {

    private final JdbcClient jdbcClient;

    public QuestionLookupRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить мапу slug - UUID для вопросов
     *
     * @param slugs слаги вопросов
     * @return соответствие slug → UUID
     */
    public Map<String, UUID> findUuidsBySlug(Collection<String> slugs) {
        if (slugs.isEmpty()) {
            return Map.of();
        }

        String sql = """
                select slug, uuid
                from question
                where slug in (:slugs)
                """;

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

    /**
     * Найти вопросы по UUID тем
     *
     * @param topicUuids UUID тем
     * @return данные о вопросах в указанных темах
     */
    public List<QuestionLookupData> findByTopicUuids(Collection<UUID> topicUuids) {
        if (topicUuids.isEmpty()) {
            return List.of();
        }

        String sql = """
                select uuid, slug, topic_uuid
                from question
                where topic_uuid in (:topicUuids)
                """;

        return jdbcClient.sql(sql)
                .param("topicUuids", topicUuids)
                .query((rs, rowNum) -> new QuestionLookupData(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("slug"),
                        rs.getObject("topic_uuid", UUID.class)
                ))
                .list();
    }

    /**
     * Найти вопросы по slug
     *
     * @param slugs слаги вопросов
     * @return данные о найденных вопросах
     */
    public List<QuestionLookupData> findBySlugs(Collection<String> slugs) {
        if (slugs.isEmpty()) {
            return List.of();
        }

        String sql = """
                select uuid, slug, topic_uuid
                from question
                where slug in (:slugs)
                """;

        return jdbcClient.sql(sql)
                .param("slugs", slugs)
                .query((rs, rowNum) -> new QuestionLookupData(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("slug"),
                        rs.getObject("topic_uuid", UUID.class)
                ))
                .list();
    }
}
