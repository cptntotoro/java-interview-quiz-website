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
@DisplayName("QuestionLookupRepository")
class QuestionLookupRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private QuestionLookupRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Поиск по слагам")
    class FindBySlugs {

        @Test
        @DisplayName("Возвращает пустой список для пустого набора")
        void shouldReturnEmptyForEmptySlugs() {
            assertThat(repository.findBySlugs(List.of())).isEmpty();
        }

        @Test
        @DisplayName("Возвращает только найденные вопросы")
        void shouldReturnOnlyExistingQuestions() {
            UUID topic = insertTopic("java");
            UUID draft = insertQuestion(topic, "draft", ContentStatus.DRAFT);
            UUID published = insertQuestion(topic, "published", ContentStatus.PUBLISHED);

            List<QuestionLookupData> found = repository.findBySlugs(
                    List.of("draft", "published", "missing"));

            assertThat(found).hasSize(2);
            assertThat(found).extracting(QuestionLookupData::slug)
                    .containsExactlyInAnyOrder("draft", "published");
            assertThat(found).extracting(QuestionLookupData::uuid)
                    .containsExactlyInAnyOrder(draft, published);
            assertThat(found).extracting(QuestionLookupData::topicUuid)
                    .containsOnly(topic);
        }

        @Test
        @DisplayName("Сохраняет статусы вопросов")
        void shouldExposeStatuses() {
            UUID topic = insertTopic("java");
            insertQuestion(topic, "draft", ContentStatus.DRAFT);
            insertQuestion(topic, "archived", ContentStatus.ARCHIVED);

            List<QuestionLookupData> found = repository.findBySlugs(
                    List.of("draft", "archived"));

            assertThat(found).extracting(QuestionLookupData::status)
                    .containsExactlyInAnyOrder(ContentStatus.DRAFT, ContentStatus.ARCHIVED);
        }

        @Test
        @DisplayName("Не выполняет SQL из слагов")
        void shouldTreatSlugsAsData() {
            UUID topic = insertTopic("java");
            insertQuestion(topic, "q1", ContentStatus.DRAFT);

            assertThat(repository.findBySlugs(List.of("' OR '1'='1"))).isEmpty();
        }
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
}
