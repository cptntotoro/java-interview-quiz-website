package com.example.quiz.content.question.repository;

import com.example.quiz.content.common.ContentStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("QuestionArchiveRepository")
class QuestionArchiveRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant UPDATED_AT = NOW.plusSeconds(60);

    @Autowired
    private QuestionArchiveRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Архивация вопросов, отсутствующих в импорте")
    class ArchiveMissing {

        @Test
        @DisplayName("Архивирует только вопросы вне импортированного снимка")
        void shouldArchiveOnlyMissingFromSnapshot() {
            UUID topic = insertTopic("java");
            UUID imported = insertQuestion(topic, "imported", ContentStatus.PUBLISHED);
            UUID missing = insertQuestion(topic, "missing", ContentStatus.DRAFT);
            UUID operationId = UUID.randomUUID();

            int archived = repository.archiveMissingQuestions(
                    topic, List.of("imported"), operationId, UPDATED_AT);

            assertThat(archived).isEqualTo(1);
            assertThat(statusOf(imported)).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(statusOf(missing)).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(archivedFromStatusOf(missing)).isEqualTo(ContentStatus.DRAFT);
            assertThat(archiveOperationOf(missing)).isEqualTo(operationId);
        }

        @Test
        @DisplayName("Архивирует все неархивные вопросы при пустом снимке")
        void shouldArchiveAllWhenSnapshotEmpty() {
            UUID topic = insertTopic("java");
            UUID published = insertQuestion(topic, "published", ContentStatus.PUBLISHED);
            UUID draft = insertQuestion(topic, "draft", ContentStatus.DRAFT);
            UUID archived = insertArchivedQuestion(topic, "archived");
            UUID operationId = UUID.randomUUID();

            int count = repository.archiveMissingQuestions(
                    topic, List.of(), operationId, UPDATED_AT);

            assertThat(count).isEqualTo(2);
            assertThat(statusOf(published)).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(archivedFromStatusOf(published)).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(statusOf(draft)).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(archivedFromStatusOf(draft)).isEqualTo(ContentStatus.DRAFT);
            assertThat(statusOf(archived)).isEqualTo(ContentStatus.ARCHIVED);
        }

        @Test
        @DisplayName("Архивирует все неархивные вопросы при null-снимке")
        void shouldArchiveAllWhenSnapshotNull() {
            UUID topic = insertTopic("java");
            UUID published = insertQuestion(topic, "published", ContentStatus.PUBLISHED);

            int count = repository.archiveMissingQuestions(
                    topic, null, UUID.randomUUID(), UPDATED_AT);

            assertThat(count).isEqualTo(1);
            assertThat(statusOf(published)).isEqualTo(ContentStatus.ARCHIVED);
        }

        @Test
        @DisplayName("Не трогает вопросы других тем")
        void shouldNotTouchOtherTopics() {
            UUID java = insertTopic("java");
            UUID core = insertTopic("core");
            UUID javaQuestion = insertQuestion(java, "java-q", ContentStatus.PUBLISHED);
            UUID coreQuestion = insertQuestion(core, "core-q", ContentStatus.PUBLISHED);

            repository.archiveMissingQuestions(java, List.of(), UUID.randomUUID(), UPDATED_AT);

            assertThat(statusOf(javaQuestion)).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(statusOf(coreQuestion)).isEqualTo(ContentStatus.PUBLISHED);
        }

        @Test
        @DisplayName("Не архивирует уже архивные вопросы повторно")
        void shouldSkipAlreadyArchived() {
            UUID topic = insertTopic("java");
            UUID archived = insertArchivedQuestion(topic, "archived");
            UUID operationId = UUID.randomUUID();

            int count = repository.archiveMissingQuestions(
                    topic, List.of(), operationId, UPDATED_AT);

            assertThat(count).isZero();
            assertThat(archiveOperationOf(archived)).isNotEqualTo(operationId);
        }
    }

    private ContentStatus statusOf(UUID questionUuid) {
        return ContentStatus.valueOf(jdbcClient.sql(
                        "SELECT status FROM question WHERE uuid = CAST(? AS UUID)")
                .param(questionUuid.toString())
                .query(String.class)
                .single());
    }

    private ContentStatus archivedFromStatusOf(UUID questionUuid) {
        return ContentStatus.valueOf(jdbcClient.sql(
                        "SELECT archived_from_status FROM question WHERE uuid = CAST(? AS UUID)")
                .param(questionUuid.toString())
                .query(String.class)
                .single());
    }

    private UUID archiveOperationOf(UUID questionUuid) {
        String value = jdbcClient.sql(
                        "SELECT archive_operation_uuid FROM question WHERE uuid = CAST(? AS UUID)")
                .param(questionUuid.toString())
                .query(String.class)
                .optional()
                .orElse(null);

        return value == null ? null : UUID.fromString(value);
    }

    private UUID insertTopic(String slug) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, NULL, 'PUBLISHED', 10, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param("Topic " + slug)
                .param("Description " + slug)
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private UUID insertQuestion(UUID topicUuid, String slug, ContentStatus status) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(NOW);

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, reference_answer,
                                              explanation, question_type, level_id, status,
                                              created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 'Answer', 'Explanation',
                                'FREE_TEXT', 1, ?, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(topicUuid.toString())
                .param(slug)
                .param("Question " + slug)
                .param(status.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private UUID insertArchivedQuestion(UUID topicUuid, String slug) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(NOW);

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, reference_answer,
                                              explanation, question_type, level_id, status,
                                              created_at, updated_at, published_at,
                                              archived_from_status, archive_operation_uuid)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 'Answer', 'Explanation',
                                'FREE_TEXT', 1, 'ARCHIVED', ?, ?, NULL, 'DRAFT',
                                CAST(? AS UUID))
                        """)
                .param(uuid.toString())
                .param(topicUuid.toString())
                .param(slug)
                .param("Question " + slug)
                .param(now)
                .param(now)
                .param(UUID.randomUUID().toString())
                .update();

        return uuid;
    }
}
