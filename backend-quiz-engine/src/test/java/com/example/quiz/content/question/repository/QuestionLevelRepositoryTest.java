package com.example.quiz.content.question.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("QuestionLevelRepository")
class QuestionLevelRepositoryTest {

    @Autowired
    private QuestionLevelRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Проверка активности уровня")
    class ExistsActive {

        @Test
        @DisplayName("Возвращает false для null")
        void shouldReturnFalseForNull() {
            assertThat(repository.existsActiveById(null)).isFalse();
        }

        @Test
        @DisplayName("Возвращает true для активного уровня")
        void shouldReturnTrueForActiveLevel() {
            assertThat(repository.existsActiveById((short) 1)).isTrue();
        }

        @Test
        @DisplayName("Возвращает false для несуществующего уровня")
        void shouldReturnFalseForMissingLevel() {
            assertThat(repository.existsActiveById((short) 999)).isFalse();
        }

        @Test
        @DisplayName("Возвращает false для деактивированного уровня")
        void shouldReturnFalseForInactiveLevel() {
            setActive((short) 2, false);

            assertThat(repository.existsActiveById((short) 2)).isFalse();
        }
    }

    @Nested
    @DisplayName("Поиск уровней по кодам")
    class FindIdsByCode {

        @Test
        @DisplayName("Возвращает пустую карту для пустого набора")
        void shouldReturnEmptyForEmptyCodes() {
            assertThat(repository.findIdsByCode(List.of())).isEmpty();
        }

        @Test
        @DisplayName("Возвращает идентификаторы известных активных уровней")
        void shouldReturnKnownLevels() {
            Map<String, Short> ids = repository.findIdsByCode(List.of("JUNIOR", "SENIOR"));

            assertThat(ids)
                    .containsEntry("JUNIOR", (short) 2)
                    .containsEntry("SENIOR", (short) 5)
                    .hasSize(2);
        }

        @Test
        @DisplayName("Игнорирует неизвестные коды")
        void shouldIgnoreUnknownCodes() {
            Map<String, Short> ids = repository.findIdsByCode(List.of("MIDDLE", "UNKNOWN"));

            assertThat(ids).containsOnlyKeys("MIDDLE");
        }

        @Test
        @DisplayName("Не возвращает деактивированный уровень")
        void shouldSkipInactiveLevel() {
            setActive((short) 4, false);

            assertThat(repository.findIdsByCode(List.of("MIDDLE"))).isEmpty();
        }
    }

    private void setActive(short levelId, boolean active) {
        jdbcClient.sql("UPDATE question_level SET active = :active WHERE id = :id")
                .param("active", active)
                .param("id", levelId)
                .update();
    }
}
