package com.example.quiz.content.question.repository;

import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.query.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Репозиторий для чтения опубликованных вопросов
 */
@Repository
public class PublicQuestionQueryRepository {

    /**
     * Тема видима публично, только если опубликована вся цепочка её предков.
     * Это гарантирует, что в каталоге не появляются «сироты» в корне
     */
    private static final String VISIBLE_TOPIC_CONDITION = """
              AND NOT EXISTS (
                  SELECT 1
                  FROM topic_path_map tpm
                  JOIN topic ancestor ON ancestor.uuid = tpm.ancestor_uuid
                  WHERE tpm.descendant_uuid = t.uuid
                    AND tpm.depth > 0
                    AND ancestor.status <> 'PUBLISHED'
              )
            """;

    private final JdbcClient jdbcClient;

    public PublicQuestionQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить страницу опубликованных вопросов
     *
     * @param levelId   идентификатор уровня
     * @param page      номер страницы (0-based)
     * @param size      размер страницы + 1 запись
     * @param sort      параметр сортировки
     * @param direction направление сортировки
     * @return список вопросов
     */
    public List<PublicQuestionListView> findPublished(Short levelId, int page, int size,
                                                      QuestionSortField sort, SortDirection direction) {
        int offset = page * size;
        int queryLimit = size + 1;

        String orderBy = QuestionSortColumns.of(sort) + " " + direction.name();

        if (sort != QuestionSortField.UUID) {
            orderBy += ", q.uuid " + direction.name();
        }

        String levelCondition = levelId == null
                ? ""
                : " AND q.level_id = :levelId";

        String sql = """
                SELECT
                    q.uuid,
                    q.topic_uuid,
                    t.slug AS topic_slug,
                    q.slug,
                    q.question,
                    q.question_type,
                    q.level_id,
                    ql.code AS level_code,
                    ql.name AS level_name
                FROM question q
                JOIN topic t ON t.uuid = q.topic_uuid
                JOIN question_level ql ON ql.id = q.level_id
                WHERE q.status = 'PUBLISHED'
                  AND t.status = 'PUBLISHED'
                  %s
                  %s
                ORDER BY %s
                LIMIT :limit
                OFFSET :offset
                """.formatted(VISIBLE_TOPIC_CONDITION, levelCondition, orderBy);

        JdbcClient.StatementSpec query = jdbcClient.sql(sql)
                .param("limit", queryLimit)
                .param("offset", offset);

        if (levelId != null) {
            query = query.param("levelId", levelId);
        }

        return query
                .query((rs, rowNum) -> new PublicQuestionListView(
                        rs.getObject("uuid", UUID.class),
                        rs.getObject("topic_uuid", UUID.class),
                        rs.getString("topic_slug"),
                        rs.getString("slug"),
                        rs.getString("question"),
                        QuestionType.valueOf(rs.getString("question_type")),
                        rs.getObject("level_id", Short.class),
                        rs.getString("level_code"),
                        rs.getString("level_name")
                ))
                .list();
    }

    /**
     * Получить опубликованный вопрос по слагу без ответа и объяснения
     *
     * @param slug слаг вопроса
     * @return детали вопроса
     */
    public Optional<PublicQuestionDetailsView> findPublishedBySlug(String slug) {
        String sql = """
                SELECT
                    q.uuid,
                    q.topic_uuid,
                    t.slug AS topic_slug,
                    q.slug,
                    q.question,
                    q.question_type,
                    q.level_id,
                    ql.code AS level_code,
                    ql.name AS level_name
                FROM question q
                JOIN topic t ON t.uuid = q.topic_uuid
                JOIN question_level ql ON ql.id = q.level_id
                WHERE q.slug = :slug
                  AND q.status = 'PUBLISHED'
                  AND t.status = 'PUBLISHED'
                  %s
                """.formatted(VISIBLE_TOPIC_CONDITION);

        return jdbcClient.sql(sql)
                .param("slug", slug)
                .query((rs, rowNum) -> new PublicQuestionDetailsView(
                        rs.getObject("uuid", UUID.class),
                        rs.getObject("topic_uuid", UUID.class),
                        rs.getString("topic_slug"),
                        rs.getString("slug"),
                        rs.getString("question"),
                        QuestionType.valueOf(rs.getString("question_type")),
                        rs.getObject("level_id", Short.class),
                        rs.getString("level_code"),
                        rs.getString("level_name")
                ))
                .optional();
    }

    /**
     * Получить опубликованные вопросы темы
     *
     * @param topicSlug          слаг темы
     * @param includeDescendants включать вопросы подтем
     * @param levelId            идентификатор уровня
     * @param page               номер страницы
     * @param size               размер страницы
     * @param sort               сортировка
     * @param direction          направление сортировки
     * @return список вопросов
     */
    public List<PublicQuestionListView> findPublishedByTopic(String topicSlug, boolean includeDescendants,
                                                             Short levelId, int page, int size,
                                                             QuestionSortField sort, SortDirection direction) {
        int offset = page * size;
        int queryLimit = size + 1;

        String orderBy = QuestionSortColumns.of(sort) + " " + direction.name();

        if (sort != QuestionSortField.UUID) {
            orderBy += ", q.uuid " + direction.name();
        }

        String topicCondition = includeDescendants
                ? """
                  AND t.uuid IN (
                      SELECT root.uuid
                      FROM topic root
                      WHERE root.slug = :topicSlug
                      UNION
                      SELECT tpm.descendant_uuid
                      FROM topic_path_map tpm
                      JOIN topic root ON root.uuid = tpm.ancestor_uuid
                      WHERE root.slug = :topicSlug
                        AND tpm.depth > 0
                  )
                  """
                : " AND t.slug = :topicSlug";

        String levelCondition = levelId == null
                ? ""
                : " AND q.level_id = :levelId";

        String sql = """
                SELECT
                    q.uuid,
                    q.topic_uuid,
                    t.slug AS topic_slug,
                    q.slug,
                    q.question,
                    q.question_type,
                    q.level_id,
                    ql.code AS level_code,
                    ql.name AS level_name
                FROM question q
                JOIN topic t ON t.uuid = q.topic_uuid
                JOIN question_level ql ON ql.id = q.level_id
                WHERE t.status = 'PUBLISHED'
                  AND q.status = 'PUBLISHED'
                  %s
                  %s
                  %s
                ORDER BY %s
                LIMIT :limit
                OFFSET :offset
                """.formatted(topicCondition, VISIBLE_TOPIC_CONDITION, levelCondition, orderBy);

        JdbcClient.StatementSpec query = jdbcClient.sql(sql)
                .param("topicSlug", topicSlug)
                .param("limit", queryLimit)
                .param("offset", offset);

        if (levelId != null) {
            query = query.param("levelId", levelId);
        }

        return query
                .query((rs, rowNum) -> new PublicQuestionListView(
                        rs.getObject("uuid", UUID.class),
                        rs.getObject("topic_uuid", UUID.class),
                        rs.getString("topic_slug"),
                        rs.getString("slug"),
                        rs.getString("question"),
                        QuestionType.valueOf(rs.getString("question_type")),
                        rs.getObject("level_id", Short.class),
                        rs.getString("level_code"),
                        rs.getString("level_name")
                ))
                .list();
    }

    /**
     * Получить ответ и объяснение опубликованного вопроса вместе со структурой
     *
     * @param slug слаг вопроса
     * @return ответ на вопрос
     */
    public Optional<PublicQuestionAnswerView> findPublishedAnswerBySlug(String slug) {
        String sql = """
                SELECT
                    q.uuid,
                    q.question_type,
                    q.reference_answer,
                    q.explanation
                FROM question q
                JOIN topic t ON t.uuid = q.topic_uuid
                WHERE q.slug = :slug
                  AND q.status = 'PUBLISHED'
                  AND t.status = 'PUBLISHED'
                  %s
                """.formatted(VISIBLE_TOPIC_CONDITION);

        Optional<AnswerBase> base = jdbcClient.sql(sql)
                .param("slug", slug)
                .query((rs, rowNum) -> new AnswerBase(
                        rs.getObject("uuid", UUID.class),
                        QuestionType.valueOf(rs.getString("question_type")),
                        rs.getString("reference_answer"),
                        rs.getString("explanation")
                ))
                .optional();

        return base.map(value -> new PublicQuestionAnswerView(
                value.type(),
                value.referenceAnswer(),
                value.explanation(),
                findOptions(value.uuid()),
                findMatchingPairs(value.uuid()),
                findOrderItems(value.uuid())
        ));
    }

    private List<PublicAnswerOptionView> findOptions(UUID questionUuid) {
        return jdbcClient.sql("""
                        SELECT text, correct, sort_order
                        FROM question_option
                        WHERE question_uuid = :questionUuid
                        ORDER BY sort_order
                        """)
                .param("questionUuid", questionUuid)
                .query((rs, rowNum) -> new PublicAnswerOptionView(
                        rs.getString("text"),
                        rs.getBoolean("correct"),
                        rs.getInt("sort_order")
                ))
                .list();
    }

    private List<PublicAnswerMatchingPairView> findMatchingPairs(UUID questionUuid) {
        return jdbcClient.sql("""
                        SELECT left_text, right_text, sort_order
                        FROM question_matching_pair
                        WHERE question_uuid = :questionUuid
                        ORDER BY sort_order
                        """)
                .param("questionUuid", questionUuid)
                .query((rs, rowNum) -> new PublicAnswerMatchingPairView(
                        rs.getString("left_text"),
                        rs.getString("right_text"),
                        rs.getInt("sort_order")
                ))
                .list();
    }

    private List<PublicAnswerOrderItemView> findOrderItems(UUID questionUuid) {
        return jdbcClient.sql("""
                        SELECT text, correct_order
                        FROM question_order_item
                        WHERE question_uuid = :questionUuid
                        ORDER BY correct_order
                        """)
                .param("questionUuid", questionUuid)
                .query((rs, rowNum) -> new PublicAnswerOrderItemView(
                        rs.getString("text"),
                        rs.getInt("correct_order")
                ))
                .list();
    }

    private record AnswerBase(UUID uuid, QuestionType type, String referenceAnswer, String explanation) {
    }
}
