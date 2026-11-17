package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.ResourceNotFoundException;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.common.ContentStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("TopicService")
class TopicServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private TopicService service;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Проверка существования темы")
    class ValidateExists {

        @Test
        @DisplayName("Не бросает исключение для существующей темы")
        void shouldAcceptExistingTopic() {
            UUID topic = insertTopic("java");

            assertThatCode(() -> service.validateExists(topic)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Бросает 404-совместимое исключение для несуществующей темы")
        void shouldRejectMissingTopic() {
            UUID missing = UUID.randomUUID();

            assertThatThrownBy(() -> service.validateExists(missing))
                    .isInstanceOf(TopicNotFoundException.class)
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining(missing.toString());
        }

        @Test
        @DisplayName("Пустой набор UUID не требует обращения к БД")
        void shouldAcceptEmptySet() {
            assertThatCode(() -> service.validateExists(Set.of())).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Принимает набор, в котором все темы существуют")
        void shouldAcceptAllExistingTopics() {
            Set<UUID> uuids = Set.of(insertTopic("java"), insertTopic("kotlin"), insertTopic("sql"));

            assertThatCode(() -> service.validateExists(uuids)).doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Сообщает только об отсутствующих темах в пакетной проверке")
        void shouldReportOnlyMissingTopics() {
            UUID existing = insertTopic("java");
            UUID missing = UUID.randomUUID();

            assertThatThrownBy(() -> service.validateExists(Set.of(existing, missing)))
                    .isInstanceOf(TopicNotFoundException.class)
                    .hasMessageContaining(missing.toString())
                    .hasMessageNotContaining(existing.toString());
        }

        @Test
        @DisplayName("Пакетная проверка выдерживает много тем без потери данных")
        void shouldValidateLargeBatch() {
            Set<UUID> uuids = IntStream.range(0, 100)
                    .mapToObj(i -> insertTopic("topic-" + i))
                    .collect(Collectors.toSet());

            assertThatCode(() -> service.validateExists(uuids)).doesNotThrowAnyException();
        }
    }

    @Nested
    @DisplayName("Разрешение slug в UUID")
    class ResolveSlug {

        @Test
        @DisplayName("Возвращает UUID существующей темы")
        void shouldResolveExistingSlug() {
            UUID java = insertTopic("java");

            assertThat(service.resolveSlugToUuid("java")).isEqualTo(java);
        }

        @Test
        @DisplayName("Бросает 404 для неизвестного slug")
        void shouldRejectUnknownSlug() {
            assertThatThrownBy(() -> service.resolveSlugToUuid("unknown"))
                    .isInstanceOf(TopicNotFoundException.class)
                    .hasMessageContaining("unknown");
        }

        @Test
        @DisplayName("Сравнивает slug с учётом регистра")
        void shouldMatchSlugCaseSensitively() {
            insertTopic("java");

            assertThatThrownBy(() -> service.resolveSlugToUuid("JAVA"))
                    .isInstanceOf(TopicNotFoundException.class);
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java' OR '1'='1' --",
                "java'; DROP TABLE topic; --",
                "'; SELECT pg_sleep(5); --"
        })
        @DisplayName("Не выполняет SQL-инъекцию в одиночном slug")
        void shouldTreatInjectionPayloadAsData(String payload) {
            insertTopic("java");

            assertThatThrownBy(() -> service.resolveSlugToUuid(payload))
                    .isInstanceOf(TopicNotFoundException.class);

            assertThat(service.resolveSlugToUuid("java")).isNotNull();
        }
    }

    @Nested
    @DisplayName("Пакетное разрешение slug")
    class ResolveSlugMap {

        @Test
        @DisplayName("Возвращает все запрошенные slug за один вызов")
        void shouldResolveAllSlugsInOneCall() {
            UUID java = insertTopic("java");
            UUID kotlin = insertTopic("kotlin");
            UUID sql = insertTopic("sql");

            Map<String, UUID> result = service.resolveSlugToUuidMap(Set.of("java", "kotlin", "sql"));

            assertThat(result)
                    .containsExactlyInAnyOrderEntriesOf(Map.of(
                            "java", java,
                            "kotlin", kotlin,
                            "sql", sql
                    ));
        }

        @Test
        @DisplayName("Возвращает только существующие slug")
        void shouldSkipMissingSlugs() {
            UUID java = insertTopic("java");

            assertThat(service.resolveSlugToUuidMap(Set.of("java", "ghost")))
                    .containsExactly(Map.entry("java", java));
        }

        @Test
        @DisplayName("Пустой набор возвращает пустую мапу")
        void shouldReturnEmptyMapForEmptyInput() {
            assertThat(service.resolveSlugToUuidMap(Set.of())).isEmpty();
        }

        @Test
        @DisplayName("Масштабируется на сотни slug без дубликатов")
        void shouldResolveHundredSlugs() {
            Set<String> slugs = IntStream.range(0, 100)
                    .mapToObj(i -> "topic-" + i)
                    .collect(Collectors.toSet());
            slugs.forEach(TopicServiceTest.this::insertTopic);

            Map<String, UUID> result = service.resolveSlugToUuidMap(slugs);

            assertThat(result).hasSize(100);
            assertThat(result.values()).doesNotHaveDuplicates();
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java'; DROP TABLE topic; --",
                "java' UNION SELECT uuid, slug FROM topic --"
        })
        @DisplayName("Пакетный поиск не выполняет SQL из slug")
        void shouldTreatBulkInjectionPayloadAsData(String payload) {
            UUID java = insertTopic("java");

            Map<String, UUID> result = service.resolveSlugToUuidMap(Set.of("java", payload));

            assertThat(result).containsExactly(Map.entry("java", java));
            assertThat(jdbcClient.sql("SELECT COUNT(*) FROM topic").query(Long.class).single()).isEqualTo(1L);
        }
    }

    private UUID insertTopic(String slug) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, NULL, ?, 10, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param("Topic " + slug)
                .param("Description for " + slug)
                .param(ContentStatus.DRAFT.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }
}
