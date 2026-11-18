package com.example.quiz.content.topic.repository;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.query.TopicListView;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Репозиторий для публичного чтения тем
 */
@Repository
public class PublicTopicQueryRepository {

    private final JdbcClient jdbcClient;

    public PublicTopicQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить список опубликованных тем
     *
     * @return список моделей из БД для списка тем
     */
    public List<TopicListView> findPublished() {
        return jdbcClient.sql("""
                        SELECT
                            t.uuid,
                            t.slug,
                            t.name,
                            t.description,
                            t.parent_uuid,
                            t.status,
                            t.sort_order,
                            (SELECT COUNT(*)
                             FROM question q
                             WHERE q.topic_uuid = t.uuid
                               AND q.status = 'PUBLISHED') AS question_count
                        FROM topic t
                        WHERE t.status = 'PUBLISHED'
                          AND NOT EXISTS (
                              SELECT 1
                              FROM topic_path_map tpm
                              JOIN topic ancestor ON ancestor.uuid = tpm.ancestor_uuid
                              WHERE tpm.descendant_uuid = t.uuid
                                AND tpm.depth > 0
                                AND ancestor.status <> 'PUBLISHED'
                          )
                        ORDER BY t.sort_order, t.uuid
                        """)
                .query((rs, rowNum) -> new TopicListView(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("slug"),
                        rs.getString("name"),
                        rs.getString("description"),
                        rs.getObject("parent_uuid", UUID.class),
                        ContentStatus.valueOf(rs.getString("status")),
                        rs.getInt("sort_order"),
                        rs.getLong("question_count")
                ))
                .list();
    }

    /**
     * Получить опубликованную тему по слагу
     *
     * @param slug слаг
     * @return модель опубликованной темы, если найдена
     */
    public Optional<TopicListView> findPublishedBySlug(String slug) {
        return jdbcClient.sql("""
                        SELECT
                            t.uuid,
                            t.slug,
                            t.name,
                            t.description,
                            t.parent_uuid,
                            t.status,
                            t.sort_order,
                            (SELECT COUNT(*)
                             FROM question q
                             WHERE q.topic_uuid = t.uuid
                               AND q.status = 'PUBLISHED') AS question_count
                        FROM topic t
                        WHERE t.slug = :slug
                          AND t.status = 'PUBLISHED'
                          AND NOT EXISTS (
                              SELECT 1
                              FROM topic_path_map tpm
                              JOIN topic ancestor ON ancestor.uuid = tpm.ancestor_uuid
                              WHERE tpm.descendant_uuid = t.uuid
                                AND tpm.depth > 0
                                AND ancestor.status <> 'PUBLISHED'
                          )
                        """)
                .param("slug", slug)
                .query((rs, rowNum) -> new TopicListView(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("slug"),
                        rs.getString("name"),
                        rs.getString("description"),
                        rs.getObject("parent_uuid", UUID.class),
                        ContentStatus.valueOf(rs.getString("status")),
                        rs.getInt("sort_order"),
                        rs.getLong("question_count")
                ))
                .optional();
    }
}