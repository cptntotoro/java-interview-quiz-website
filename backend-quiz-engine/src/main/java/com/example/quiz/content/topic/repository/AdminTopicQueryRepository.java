package com.example.quiz.content.topic.repository;

import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.query.AdminTopicListView;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;

/**
 * Репозиторий для чтения тем в админке
 */
@Repository
public class AdminTopicQueryRepository {

    private static final String SELECT_ALL = """
            SELECT
                uuid,
                slug,
                name,
                description,
                parent_uuid,
                status,
                sort_order,
                created_at,
                updated_at,
                published_at
            FROM topic
            """;

    private final JdbcClient jdbcClient;

    public AdminTopicQueryRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить страницу тем для админки
     *
     * <p>Репозиторий не обрезает результат: вызывающая сторона запрашивает на одну запись больше,
     * чтобы определить наличие следующей страницы
     *
     * <p>Направление сортировки задаётся готовым фрагментом SQL по значению enum,
     * а не подстановкой {@code SortDirection.name()}: переименование константы
     * не должно менять текст запроса
     *
     * @param status    фильтр по статусу
     * @param offset    смещение от начала выборки (0-based)
     * @param limit     максимальное количество записей
     * @param direction направление сортировки
     * @return список тем; пустой список при некорректных {@code offset}/{@code limit}
     */
    public List<AdminTopicListView> find(ContentStatus status, long offset, int limit, SortDirection direction) {
        if (offset < 0 || limit <= 0) {
            return List.of();
        }

        String statusCondition = status == null ? "" : "WHERE status = ?\n";
        String orderBy = switch (direction) {
            case ASC -> "ORDER BY sort_order ASC, uuid ASC\n";
            case DESC -> "ORDER BY sort_order DESC, uuid DESC\n";
        };

        JdbcClient.StatementSpec spec = jdbcClient.sql(SELECT_ALL + statusCondition + orderBy + "LIMIT ? OFFSET ?");

        if (status != null) {
            spec = spec.param(status.name());
        }
        spec = spec.param(limit).param(offset);

        return spec.query((rs, rowNum) -> {
            Timestamp publishedAt = rs.getTimestamp("published_at");
            return new AdminTopicListView(
                    rs.getObject("uuid", UUID.class),
                    rs.getString("slug"),
                    rs.getString("name"),
                    rs.getString("description"),
                    rs.getObject("parent_uuid", UUID.class),
                    ContentStatus.valueOf(rs.getString("status")),
                    rs.getInt("sort_order"),
                    rs.getTimestamp("created_at").toInstant(),
                    rs.getTimestamp("updated_at").toInstant(),
                    publishedAt == null ? null : publishedAt.toInstant()
            );
        }).list();
    }
}