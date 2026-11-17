package com.example.quiz.content.topic.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("JdbcTopicSlugRepository")
class JdbcTopicSlugRepositoryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    @Qualifier("topicSlugRepository")
    private TopicSlugRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Пустая коллекция")
    class EmptyCollection {

        @Test
        @DisplayName("Пустой набор slug → пустая мапа без обращения к БД")
        void shouldReturnEmptyMapForEmptyCollection() {
            Map<String, UUID> result = repository.findUuidsBySlug(Set.of());

            assertThat(result).isEmpty();
        }
    }

    @Nested
    @DisplayName("Поиск UUID по slug")
    class FindBySlug {

        @Test
        @DisplayName("Находит UUID существующего slug")
        void shouldFindUuidBySlug() {
            UUID javaUuid = createTopic("java");

            Map<String, UUID> result = repository.findUuidsBySlug(Set.of("java"));

            assertThat(result).containsExactly(Map.entry("java", javaUuid));
        }

        @Test
        @DisplayName("Находит UUID нескольких slug")
        void shouldFindMultipleUuids() {
            UUID javaUuid = createTopic("java");
            UUID kotlinUuid = createTopic("kotlin");
            UUID sqlUuid = createTopic("sql");

            Map<String, UUID> result = repository.findUuidsBySlug(Set.of("java", "kotlin", "sql"));

            assertThat(result).hasSize(3);
            assertThat(result)
                    .containsEntry("java", javaUuid)
                    .containsEntry("kotlin", kotlinUuid)
                    .containsEntry("sql", sqlUuid);
        }

        @Test
        @DisplayName("Игнорирует отсутствующие slug")
        void shouldIgnoreMissingSlugs() {
            UUID javaUuid = createTopic("java");

            Map<String, UUID> result = repository.findUuidsBySlug(Set.of("java", "kotlin", "sql"));

            assertThat(result).containsExactly(Map.entry("java", javaUuid));
        }

        @Test
        @DisplayName("Все slug отсутствуют → пустая мапа")
        void shouldReturnEmptyMapWhenAllSlugsMissing() {
            createTopic("java");

            Map<String, UUID> result = repository.findUuidsBySlug(Set.of("kotlin", "sql"));

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Возвращает только запрошенные темы")
        void shouldReturnOnlyRequestedTopics() {
            UUID javaUuid = createTopic("java");
            createTopic("kotlin");

            Map<String, UUID> result = repository.findUuidsBySlug(Set.of("java"));

            assertThat(result).containsExactly(Map.entry("java", javaUuid));
        }

        @Test
        @DisplayName("Дубликаты в коллекции не создают дубликатов в мапе")
        void shouldDeduplicateRepeatedSlugs() {
            UUID javaUuid = createTopic("java");

            Map<String, UUID> result = repository.findUuidsBySlug(List.of("java", "java", "java"));

            assertThat(result).containsExactly(Map.entry("java", javaUuid));
        }

        @Test
        @DisplayName("Сравнивает slug с учётом регистра")
        void shouldMatchSlugCaseSensitively() {
            UUID javaUuid = createTopic("java");

            assertThat(repository.findUuidsBySlug(Set.of("JAVA"))).isEmpty();
            assertThat(repository.findUuidsBySlug(Set.of("java")))
                    .containsExactly(Map.entry("java", javaUuid));
        }

        @Test
        @DisplayName("Находит только точное совпадение slug")
        void shouldMatchSlugExactly() {
            UUID javaUuid = createTopic("java");
            createTopic("java-core");

            Map<String, UUID> result = repository.findUuidsBySlug(Set.of("java"));

            assertThat(result).containsExactly(Map.entry("java", javaUuid));
        }

        @Test
        @DisplayName("Пустой slug не совпадает ни с одной темой")
        void shouldReturnEmptyForEmptySlug() {
            createTopic("java");

            assertThat(repository.findUuidsBySlug(Set.of(""))).isEmpty();
        }
    }

    @Nested
    @DisplayName("Спецсимволы в slug")
    class SpecialCharacters {

        @ParameterizedTest(name = "slug = {0}")
        @ValueSource(strings = {
                "java-core_oop-123",
                "java_core_oop",
                "java-core-oop",
                "java-123-core",
                "topic.with.dots"
        })
        @DisplayName("Находит тему по slug со спецсимволами")
        void shouldFindSlugWithSpecialCharacters(String slug) {
            UUID topicUuid = createTopic(slug);

            Map<String, UUID> result = repository.findUuidsBySlug(Set.of(slug));

            assertThat(result).containsExactly(Map.entry(slug, topicUuid));
        }
    }

    @Nested
    @DisplayName("Большие коллекции")
    class LargeCollections {

        @Test
        @DisplayName("Находит 100 тем за один запрос")
        void shouldFindHundredTopics() {
            Set<String> slugs = IntStream.range(0, 100)
                    .mapToObj(i -> "topic-" + i)
                    .collect(Collectors.toSet());
            slugs.forEach(JdbcTopicSlugRepositoryTest.this::createTopic);

            Map<String, UUID> result = repository.findUuidsBySlug(slugs);

            assertThat(result).hasSize(100);
            assertThat(result.keySet()).containsExactlyInAnyOrderElementsOf(slugs);
            assertThat(result.values()).doesNotHaveDuplicates();
        }

        @Test
        @DisplayName("Возвращает уникальные UUID для уникальных slug")
        void shouldReturnUniqueUuidsForUniqueSlugs() {
            createTopic("java-1");
            createTopic("java-2");
            createTopic("java-3");

            Map<String, UUID> result = repository.findUuidsBySlug(
                    Set.of("java-1", "java-2", "java-3"));

            assertThat(result).hasSize(3);
            assertThat(result.values()).doesNotHaveDuplicates();
        }
    }

    private UUID createTopic(String slug) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, NULL, 'DRAFT', 10, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param("Topic " + slug)
                .param("Description for " + slug)
                .param(now)
                .param(now)
                .update();

        return uuid;
    }
}
