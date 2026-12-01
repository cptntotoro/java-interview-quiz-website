package com.example.quiz.content.topic.repository;

import com.example.quiz.content.common.ContentStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Статистика вопросов по темам
 *
 * <p>Читает только агрегаты из таблицы {@code question}
 */
@Repository
public class TopicQuestionStatsRepository {

    private static final String COUNT_BY_TOPIC = """
            SELECT topic_uuid, COUNT(*) AS question_count
            FROM question
            WHERE topic_uuid IN (:topicUuids)
            GROUP BY topic_uuid
            """;

    private static final String COUNT_BY_TOPIC_AND_STATUS = """
            SELECT COUNT(*)
            FROM question
            WHERE topic_uuid IN (:topicUuids)
              AND status = :status
            """;

    private final JdbcClient jdbcClient;

    public TopicQuestionStatsRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Подсчитать количество вопросов для каждой темы
     *
     * <p>Возвращает мапу {@code topic_uuid - questionCount}. Темы без вопросов
     * в мапу не попадают, вызывающая сторона подставляет 0. Учитываются вопросы
     * всех статусов (админское дерево)
     *
     * @param topicUuids коллекция UUID тем
     * @return мапа UUID темы - количество вопросов
     */
    public Map<UUID, Long> countByTopicUuids(Collection<UUID> topicUuids) {
        if (topicUuids.isEmpty()) {
            return Map.of();
        }

        return jdbcClient.sql(COUNT_BY_TOPIC)
                .param("topicUuids", topicUuids)
                .query((rs, rowNum) -> Map.entry(
                        rs.getObject("topic_uuid", UUID.class),
                        rs.getLong("question_count")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
    }

    /**
     * Подсчитать вопросы указанного статуса в наборе тем
     *
     * @param topicUuids UUID тем
     * @param status     статус вопросов
     * @return количество вопросов
     */
    public long countByTopicUuidsAndStatus(Collection<UUID> topicUuids, ContentStatus status) {
        if (topicUuids.isEmpty()) {
            return 0L;
        }

        return jdbcClient.sql(COUNT_BY_TOPIC_AND_STATUS)
                .param("topicUuids", topicUuids)
                .param("status", status.name())
                .query(Long.class)
                .single();
    }
}
