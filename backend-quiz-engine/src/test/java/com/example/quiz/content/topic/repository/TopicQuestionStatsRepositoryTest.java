package com.example.quiz.content.topic.repository;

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
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("TopicQuestionStatsRepository")
class TopicQuestionStatsRepositoryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private TopicQuestionStatsRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Подсчёт вопросов по темам")
    class CountQuestions {

        @Test
        @DisplayName("Тема без вопросов отсутствует в мапе")
        void shouldOmitTopicWithoutQuestions() {
            UUID topic = createTopic("java");

            Map<UUID, Long> result = repository.countByTopicUuids(Set.of(topic));

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Считает все вопросы темы")
        void shouldCountQuestions() {
            UUID topic = createTopic("java");
            createQuestion(topic, "question-1", ContentStatus.DRAFT);
            createQuestion(topic, "question-2", ContentStatus.PUBLISHED);
            createQuestion(topic, "question-3", ContentStatus.ARCHIVED);

            Map<UUID, Long> result = repository.countByTopicUuids(Set.of(topic));

            assertThat(result).containsExactly(Map.entry(topic, 3L));
        }

        @Test
        @DisplayName("Не учитывает вопросы других тем")
        void shouldNotCountQuestionsOfOtherTopics() {
            UUID java = createTopic("java");
            UUID kotlin = createTopic("kotlin");
            createQuestion(java, "java-question", ContentStatus.DRAFT);
            createQuestion(kotlin, "kotlin-question-1", ContentStatus.DRAFT);
            createQuestion(kotlin, "kotlin-question-2", ContentStatus.DRAFT);

            Map<UUID, Long> result = repository.countByTopicUuids(Set.of(java, kotlin));

            assertThat(result)
                    .hasSize(2)
                    .containsEntry(java, 1L)
                    .containsEntry(kotlin, 2L);
        }

        @Test
        @DisplayName("Возвращает только запрошенные темы")
        void shouldReturnOnlyRequestedTopics() {
            UUID java = createTopic("java");
            UUID kotlin = createTopic("kotlin");
            createQuestion(java, "java-question", ContentStatus.DRAFT);
            createQuestion(kotlin, "kotlin-question", ContentStatus.DRAFT);

            Map<UUID, Long> result = repository.countByTopicUuids(Set.of(java));

            assertThat(result).containsOnlyKeys(java);
        }

        @Test
        @DisplayName("Пустая коллекция → пустая мапа")
        void shouldReturnEmptyMapForEmptyCollection() {
            createTopic("java");

            assertThat(repository.countByTopicUuids(Set.of())).isEmpty();
        }
    }

    @Nested
    @DisplayName("Подсчёт вопросов по статусу")
    class CountQuestionsByStatus {

        @Test
        @DisplayName("Считает только вопросы указанного статуса")
        void shouldCountOnlyRequestedStatus() {
            UUID topic = createTopic("java");
            createQuestion(topic, "draft", ContentStatus.DRAFT);
            createQuestion(topic, "published-1", ContentStatus.PUBLISHED);
            createQuestion(topic, "published-2", ContentStatus.PUBLISHED);
            createQuestion(topic, "archived", ContentStatus.ARCHIVED);

            assertThat(repository.countByTopicUuidsAndStatus(Set.of(topic), ContentStatus.PUBLISHED))
                    .isEqualTo(2L);
        }

        @Test
        @DisplayName("Не учитывает вопросы других тем")
        void shouldIgnoreOtherTopics() {
            UUID java = createTopic("java");
            UUID kotlin = createTopic("kotlin");
            createQuestion(java, "java-published", ContentStatus.PUBLISHED);
            createQuestion(kotlin, "kotlin-published", ContentStatus.PUBLISHED);

            assertThat(repository.countByTopicUuidsAndStatus(Set.of(java), ContentStatus.PUBLISHED))
                    .isEqualTo(1L);
        }

        @Test
        @DisplayName("Пустая коллекция → 0")
        void shouldReturnZeroForEmptyCollection() {
            assertThat(repository.countByTopicUuidsAndStatus(Set.of(), ContentStatus.PUBLISHED))
                    .isZero();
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

    private void createQuestion(UUID topicUuid, String slug, ContentStatus status) {
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, question_type,
                                              level_id, status, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 'FREE_TEXT',
                                1, ?, ?, ?, NULL)
                        """)
                .param(UUID.randomUUID().toString())
                .param(topicUuid.toString())
                .param(slug)
                .param("Question " + slug)
                .param(status.name())
                .param(now)
                .param(now)
                .update();
    }
}
