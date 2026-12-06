package com.example.quiz.content.question.repository;

import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.query.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Репозиторий для чтения вопросов в админке
 */
@Repository
public class AdminQuestionQueryRepository {

    private final JdbcClient jdbcClient;

    public AdminQuestionQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить страницу вопросов для админки
     *
     * @param topicUuid          UUID темы
     * @param includeDescendants включать вопросы подтем
     * @param levelId            идентификатор уровня
     * @param status             фильтр по статусу
     * @param page               номер страницы (0-based)
     * @param size               размер страницы + 1 запись
     * @param sort               параметр сортировки
     * @param direction          направление сортировки
     * @return список вопросов
     */
    public List<AdminQuestionListView> find(UUID topicUuid, boolean includeDescendants, Short levelId,
                                            ContentStatus status, int page, int size,
                                            QuestionSortField sort, SortDirection direction) {

        int offset = page * size;
        int queryLimit = size + 1;

        String orderBy = QuestionSortColumns.of(sort) + " " + direction.name();

        if (sort != QuestionSortField.UUID) {
            orderBy += ", q.uuid " + direction.name();
        }

        String topicCondition = topicUuid == null
                ? ""
                : includeDescendants
                ? """
                   AND (q.topic_uuid = :topicUuid
                        OR q.topic_uuid IN (
                            SELECT tpm.descendant_uuid
                            FROM topic_path_map tpm
                            WHERE tpm.ancestor_uuid = :topicUuid
                              AND tpm.depth > 0
                        ))
                  """
                : " AND q.topic_uuid = :topicUuid";
        String levelCondition = levelId == null ? "" : " AND q.level_id = :levelId";
        String statusCondition = status == null ? "" : " AND q.status = :status";

        String sql = """
                SELECT
                    q.uuid,
                    q.topic_uuid,
                    t.slug AS topic_slug,
                    t.status AS topic_status,
                    q.slug,
                    q.question,
                    q.question_type,
                    q.level_id,
                    ql.code AS level_code,
                    ql.name AS level_name,
                    q.status,
                    q.created_at,
                    q.updated_at
                FROM question q
                JOIN topic t ON t.uuid = q.topic_uuid
                JOIN question_level ql ON ql.id = q.level_id
                WHERE 1 = 1
                  %s
                  %s
                  %s
                ORDER BY %s
                LIMIT :limit
                OFFSET :offset
                """.formatted(topicCondition, levelCondition, statusCondition, orderBy);

        JdbcClient.StatementSpec query = jdbcClient.sql(sql).param("limit", queryLimit).param("offset", offset);

        if (topicUuid != null) {
            query = query.param("topicUuid", topicUuid);
        }

        if (levelId != null) {
            query = query.param("levelId", levelId);
        }

        if (status != null) {
            query = query.param("status", status.name());
        }

        return query.query((rs, rowNum) -> new AdminQuestionListView(
                        rs.getObject("uuid", UUID.class),
                        rs.getObject("topic_uuid", UUID.class),
                        rs.getString("topic_slug"),
                        ContentStatus.valueOf(rs.getString("topic_status")),
                        rs.getString("slug"),
                        rs.getString("question"),
                        QuestionType.valueOf(rs.getString("question_type")),
                        rs.getObject("level_id", Short.class),
                        rs.getString("level_code"),
                        rs.getString("level_name"),
                        ContentStatus.valueOf(rs.getString("status")),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant()
                )
        ).list();
    }

    /**
     * Получить вопрос по UUID
     *
     * @param uuid UUID вопроса
     * @return вопрос вместе со структурой ответа
     */
    public Optional<AdminQuestionDetailsView> findByUuid(UUID uuid) {
        Optional<AdminQuestionDetailsView> base = jdbcClient.sql("""
                        SELECT
                            q.uuid,
                            q.topic_uuid,
                            t.slug AS topic_slug,
                            t.status AS topic_status,
                            q.slug,
                            q.question,
                            q.reference_answer,
                            q.explanation,
                            q.question_type,
                            q.level_id,
                            ql.code AS level_code,
                            ql.name AS level_name,
                            q.status,
                            q.created_at,
                            q.updated_at,
                            q.published_at
                        FROM question q
                        JOIN topic t ON t.uuid = q.topic_uuid
                        JOIN question_level ql ON ql.id = q.level_id
                        WHERE q.uuid = :uuid
                        """)
                .param("uuid", uuid)
                .query((rs, rowNum) -> new AdminQuestionDetailsView(
                        rs.getObject("uuid", UUID.class),
                        rs.getObject("topic_uuid", UUID.class),
                        rs.getString("topic_slug"),
                        ContentStatus.valueOf(rs.getString("topic_status")),
                        rs.getString("slug"),
                        rs.getString("question"),
                        rs.getString("reference_answer"),
                        rs.getString("explanation"),
                        QuestionType.valueOf(rs.getString("question_type")),
                        rs.getObject("level_id", Short.class),
                        rs.getString("level_code"),
                        rs.getString("level_name"),
                        ContentStatus.valueOf(rs.getString("status")),
                        rs.getTimestamp("created_at").toInstant(),
                        rs.getTimestamp("updated_at").toInstant(),
                        rs.getTimestamp("published_at") == null ? null : rs.getTimestamp("published_at").toInstant(),
                        List.of(),
                        List.of(),
                        List.of()
                ))
                .optional();

        return base.map(view -> new AdminQuestionDetailsView(
                view.uuid(),
                view.topicUuid(),
                view.topicSlug(),
                view.topicStatus(),
                view.slug(),
                view.question(),
                view.referenceAnswer(),
                view.explanation(),
                view.type(),
                view.levelId(),
                view.levelCode(),
                view.levelName(),
                view.status(),
                view.createdAt(),
                view.updatedAt(),
                view.publishedAt(),
                findOptions(uuid),
                findMatchingPairs(uuid),
                findOrderItems(uuid)
        ));
    }

    private List<AdminQuestionOptionView> findOptions(UUID questionUuid) {
        return jdbcClient.sql("""
                        SELECT uuid, text, correct, sort_order
                        FROM question_option
                        WHERE question_uuid = :questionUuid
                        ORDER BY sort_order
                        """)
                .param("questionUuid", questionUuid)
                .query((rs, rowNum) -> new AdminQuestionOptionView(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("text"),
                        rs.getBoolean("correct"),
                        rs.getInt("sort_order")
                ))
                .list();
    }

    private List<AdminQuestionMatchingPairView> findMatchingPairs(UUID questionUuid) {
        return jdbcClient.sql("""
                        SELECT uuid, left_text, right_text, sort_order
                        FROM question_matching_pair
                        WHERE question_uuid = :questionUuid
                        ORDER BY sort_order
                        """)
                .param("questionUuid", questionUuid)
                .query((rs, rowNum) -> new AdminQuestionMatchingPairView(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("left_text"),
                        rs.getString("right_text"),
                        rs.getInt("sort_order")
                ))
                .list();
    }

    private List<AdminQuestionOrderItemView> findOrderItems(UUID questionUuid) {
        return jdbcClient.sql("""
                        SELECT uuid, text, correct_order
                        FROM question_order_item
                        WHERE question_uuid = :questionUuid
                        ORDER BY correct_order
                        """)
                .param("questionUuid", questionUuid)
                .query((rs, rowNum) -> new AdminQuestionOrderItemView(
                        rs.getObject("uuid", UUID.class),
                        rs.getString("text"),
                        rs.getInt("correct_order")
                ))
                .list();
    }
}
