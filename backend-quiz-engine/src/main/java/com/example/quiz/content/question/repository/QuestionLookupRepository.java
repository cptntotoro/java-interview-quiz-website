package com.example.quiz.content.question.repository;

import com.example.quiz.content.common.ContentStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Репозиторий поиска вопросов по слагу
 *
 * <p>Используется импортом для поиска существующих вопросов.
 */
@Repository
public class QuestionLookupRepository {

    private final JdbcClient jdbcClient;

    public QuestionLookupRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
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
                select uuid, slug, topic_uuid, status
                from question
                where slug in (:slugs)
                """;

        return jdbcClient.sql(sql)
                .param("slugs", slugs)
                .query((rs, rowNum) -> new QuestionLookupData(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("slug"),
                        rs.getObject("topic_uuid", UUID.class),
                        ContentStatus.valueOf(rs.getString("status"))
                ))
                .list();
    }
}
