package com.example.quiz.content.topic.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Репозиторий для работы с иерархией тем в таблице связей topic_path_map (Closure Table)
 */
@Repository
public class TopicPathMapRepository {

    private final JdbcClient jdbcClient;

    public TopicPathMapRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Получить UUID всех потомков темы (включая вложенные)
     *
     * @param topicUuid UUID темы
     * @return список UUID всех потомков
     */
    public List<UUID> findDescendantUuids(UUID topicUuid) {
        String sql = """
                SELECT descendant_uuid
                FROM topic_path_map
                WHERE ancestor_uuid = ?
                AND depth > 0
                """;

        return jdbcClient.sql(sql).param(topicUuid).query((rs, rowNum) -> rs.getObject("descendant_uuid", UUID.class)).list();
    }

    /**
     * Получить UUID всех предков темы (для breadcrumb навигации)
     *
     * @param topicUuid UUID темы
     * @return список UUID предков (от корня к родителю)
     */
    public List<UUID> findAncestorUuids(UUID topicUuid) {
        String sql = """
                SELECT ancestor_uuid
                FROM topic_path_map
                WHERE descendant_uuid = ? AND depth > 0
                ORDER BY depth DESC
                """;

        return jdbcClient.sql(sql).param(topicUuid).query((rs, rowNum) -> rs.getObject("ancestor_uuid", UUID.class)).list();
    }

    /**
     * Получить глубину вложенности темы относительно корня
     *
     * @param rootUuid  UUID корневой темы
     * @param topicUuid UUID дочерней темы
     * @return глубина (1 = прямой ребёнок, 2 = внук и т.д.)
     */
    public int findDepth(UUID rootUuid, UUID topicUuid) {
        String sql = """
                SELECT depth
                FROM topic_path_map
                WHERE ancestor_uuid = ?
                AND descendant_uuid = ?
                """;

        return jdbcClient.sql(sql).param(rootUuid).param(topicUuid).query(Integer.class).optional().orElse(0);
    }

    /**
     * Проверить, является ли candidate потомком ancestor
     *
     * @param ancestorUuid  UUID потенциального предка
     * @param candidateUuid UUID кандидата
     * @return true если candidate является потомком ancestor
     */
    public boolean isDescendant(UUID ancestorUuid, UUID candidateUuid) {
        String sql = """
                SELECT EXISTS (
                    SELECT 1 FROM topic_path_map
                    WHERE ancestor_uuid = ?
                    AND descendant_uuid = ?
                    AND depth > 0
                ) AS is_descendant
                """;

        return jdbcClient.sql(sql).param(ancestorUuid).param(candidateUuid).query(Boolean.class).optional().orElse(false);
    }

    /**
     * Получить прямых детей темы (depth = 1)
     *
     * @param parentUuid UUID родительской темы
     * @return список UUID прямых детей
     */
    public List<UUID> findDirectChildUuids(UUID parentUuid) {
        String sql = """
                SELECT descendant_uuid
                FROM topic_path_map
                WHERE ancestor_uuid = ? AND depth = 1
                ORDER BY descendant_uuid
                """;

        return jdbcClient.sql(sql).param(parentUuid).query((rs, rowNum) -> rs.getObject("descendant_uuid", UUID.class)).list();
    }
}
