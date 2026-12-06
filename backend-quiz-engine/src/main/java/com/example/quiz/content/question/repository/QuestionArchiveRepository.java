package com.example.quiz.content.question.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.UUID;

/**
 * Репозиторий для управления статусами вопросов (архивация, публикация)
 */
@Repository
public class QuestionArchiveRepository {

    private final JdbcClient jdbcClient;

    /**
     * Конструирует репозиторий архивации вопросов.
     *
     * @param jdbcClient клиент для JDBC-запросов
     */
    public QuestionArchiveRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Архивировать вопросы темы, отсутствующие в импортированном снимке
     *
     * <p>Запоминает статус до архивации и идентификатор операции, чтобы
     * архивацию можно было откатить, не угадывая исходное состояние
     *
     * @param topicUuid     UUID темы
     * @param importedSlugs слаги вопросов из Excel
     * @param operationId   идентификатор операции архивации
     * @param updatedAt     время обновления
     * @return количество архивированных вопросов
     */
    public int archiveMissingQuestions(UUID topicUuid, Collection<String> importedSlugs,
                                       UUID operationId, Instant updatedAt) {
        String sql = """
                UPDATE question
                SET archived_from_status = status,
                    archive_operation_uuid = :operationId,
                    status = 'ARCHIVED',
                    updated_at = :updatedAt
                WHERE topic_uuid = :topicUuid
                  AND status <> 'ARCHIVED'
                """;

        if (importedSlugs != null && !importedSlugs.isEmpty()) {
            sql += """
                      AND slug NOT IN (:slugs)
                    """;
        }

        JdbcClient.StatementSpec query = jdbcClient.sql(sql)
                .param("topicUuid", topicUuid)
                .param("operationId", operationId)
                .param("updatedAt", Timestamp.from(updatedAt));

        if (importedSlugs != null && !importedSlugs.isEmpty()) {
            query = query.param("slugs", importedSlugs);
        }

        return query.update();
    }
}
