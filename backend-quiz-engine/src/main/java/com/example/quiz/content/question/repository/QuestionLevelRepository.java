package com.example.quiz.content.question.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Репозиторий уровней вопросов
 */
@Repository
public class QuestionLevelRepository {

    private final JdbcClient jdbcClient;

    /**
     * Конструирует репозиторий уровней вопросов.
     *
     * @param jdbcClient клиент для JDBC-запросов
     */
    public QuestionLevelRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * Проверить, что уровень существует и активен
     *
     * @param id идентификатор уровня
     * @return true, если уровень активен
     */
    public boolean existsActiveById(Short id) {
        if (id == null) {
            return false;
        }

        return jdbcClient.sql("""
                        SELECT EXISTS (
                            SELECT 1 FROM question_level WHERE id = :id AND active = true
                        )
                        """)
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    /**
     * Получить идентификаторы уровней по кодам
     *
     * @param codes коды уровней
     * @return соответствие кода и идентификатора
     */
    public Map<String, Short> findIdsByCode(Collection<String> codes) {
        if (codes.isEmpty()) {
            return Map.of();
        }

        String sql = """
                select code, id
                from question_level
                where code in (:codes)
                  and active = true
                """;

        return jdbcClient.sql(sql)
                .param("codes", codes)
                .query((rs, rowNum) ->
                        Map.entry(
                                rs.getString("code"),
                                rs.getShort("id")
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
