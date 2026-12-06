package com.example.quiz.content.question.repository;

import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.query.*;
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
@DisplayName("AdminQuestionQueryRepository")
class AdminQuestionQueryRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private AdminQuestionQueryRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Детали вопроса")
    class Details {

        @Test
        @DisplayName("Возвращает текстовый вопрос без структуры")
        void shouldReturnTextQuestion() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED);
            UUID question = insertQuestion(topic, "q1", 2, ContentStatus.DRAFT, QuestionType.FREE_TEXT);

            AdminQuestionDetailsView details = repository.findByUuid(question).orElseThrow();

            assertThat(details.uuid()).isEqualTo(question);
            assertThat(details.topicSlug()).isEqualTo("java");
            assertThat(details.type()).isEqualTo(QuestionType.FREE_TEXT);
            assertThat(details.levelCode()).isEqualTo("JUNIOR");
            assertThat(details.publishedAt()).isNull();
            assertThat(details.options()).isEmpty();
            assertThat(details.matchingPairs()).isEmpty();
            assertThat(details.orderItems()).isEmpty();
        }

        @Test
        @DisplayName("Возвращает publishedAt для опубликованного вопроса")
        void shouldReturnPublishedAt() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED);
            UUID question = insertQuestion(topic, "q1", 2, ContentStatus.PUBLISHED, QuestionType.FREE_TEXT);

            assertThat(repository.findByUuid(question).orElseThrow().publishedAt()).isNotNull();
        }

        @Test
        @DisplayName("Возвращает структуру в порядке сортировки")
        void shouldReturnStructureSorted() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED);
            UUID question = insertQuestion(topic, "q1", 2, ContentStatus.DRAFT, QuestionType.ORDERING);

            UUID secondOption = insertOption(question, "B", false, 2);
            UUID firstOption = insertOption(question, "A", true, 1);
            UUID secondPair = insertMatchingPair(question, "L2", "R2", 2);
            UUID firstPair = insertMatchingPair(question, "L1", "R1", 1);
            UUID secondItem = insertOrderItem(question, "Second", 2);
            UUID firstItem = insertOrderItem(question, "First", 1);

            AdminQuestionDetailsView details = repository.findByUuid(question).orElseThrow();

            assertThat(details.options())
                    .extracting(AdminQuestionOptionView::uuid)
                    .containsExactly(firstOption, secondOption);
            assertThat(details.matchingPairs())
                    .extracting(AdminQuestionMatchingPairView::uuid)
                    .containsExactly(firstPair, secondPair);
            assertThat(details.orderItems())
                    .extracting(AdminQuestionOrderItemView::uuid)
                    .containsExactly(firstItem, secondItem);
        }

        @Test
        @DisplayName("Возвращает пустой Optional для отсутствующего вопроса")
        void shouldReturnEmptyForMissing() {
            assertThat(repository.findByUuid(UUID.randomUUID())).isEmpty();
        }
    }

    @Nested
    @DisplayName("Список вопросов")
    class Listing {

        @Test
        @DisplayName("Включает вопросы подтем только при includeDescendants")
        void shouldIncludeDescendantsOnDemand() {
            UUID parent = insertTopic("java", null, ContentStatus.PUBLISHED);
            UUID child = insertTopic("core", parent, ContentStatus.PUBLISHED);
            insertQuestion(parent, "parent-q", 1, ContentStatus.DRAFT, QuestionType.FREE_TEXT);
            insertQuestion(child, "child-q", 1, ContentStatus.DRAFT, QuestionType.FREE_TEXT);

            List<AdminQuestionListView> withDescendants = repository.find(
                    parent, true, null, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);
            List<AdminQuestionListView> withoutDescendants = repository.find(
                    parent, false, null, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(withDescendants).extracting(AdminQuestionListView::slug)
                    .containsExactly("child-q", "parent-q");
            assertThat(withoutDescendants).extracting(AdminQuestionListView::slug)
                    .containsExactly("parent-q");
        }

        @Test
        @DisplayName("Фильтрует по статусу и уровню")
        void shouldFilterByStatusAndLevel() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED);
            insertQuestion(topic, "draft-junior", 2, ContentStatus.DRAFT, QuestionType.FREE_TEXT);
            insertQuestion(topic, "published-junior", 2, ContentStatus.PUBLISHED, QuestionType.FREE_TEXT);
            insertQuestion(topic, "published-senior", 5, ContentStatus.PUBLISHED, QuestionType.FREE_TEXT);

            List<AdminQuestionListView> result = repository.find(
                    topic, false, (short) 2, ContentStatus.PUBLISHED, 0, 20,
                    QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(result).extracting(AdminQuestionListView::slug)
                    .containsExactly("published-junior");
        }

        @Test
        @DisplayName("Отдаёт не более size + 1 записи")
        void shouldReturnLookaheadRecord() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED);
            insertQuestion(topic, "q1", 1, ContentStatus.DRAFT, QuestionType.FREE_TEXT);
            insertQuestion(topic, "q2", 1, ContentStatus.DRAFT, QuestionType.FREE_TEXT);
            insertQuestion(topic, "q3", 1, ContentStatus.DRAFT, QuestionType.FREE_TEXT);

            List<AdminQuestionListView> result = repository.find(
                    null, false, null, null, 0, 2, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(result).extracting(AdminQuestionListView::slug)
                    .containsExactly("q1", "q2", "q3");
        }
    }

    private UUID insertTopic(String slug, UUID parentUuid, ContentStatus status) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, CAST(? AS UUID), ?, 10, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param("Topic " + slug)
                .param("Description " + slug)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private UUID insertQuestion(UUID topicUuid, String slug, int levelId,
                                ContentStatus status, QuestionType type) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(NOW);
        Timestamp publishedAt = status == ContentStatus.PUBLISHED ? now : null;

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, reference_answer,
                                              explanation, question_type, level_id, status,
                                              created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 'Answer', 'Explanation',
                                ?, ?, ?, ?, ?, ?)
                        """)
                .param(uuid.toString())
                .param(topicUuid.toString())
                .param(slug)
                .param("Question " + slug)
                .param(type.name())
                .param(levelId)
                .param(status.name())
                .param(now)
                .param(now)
                .param(publishedAt)
                .update();

        return uuid;
    }

    private UUID insertOption(UUID questionUuid, String text, boolean correct, int sortOrder) {
        UUID uuid = UUID.randomUUID();

        jdbcClient.sql("""
                        INSERT INTO question_option (uuid, question_uuid, text, correct, sort_order)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?)
                        """)
                .param(uuid.toString())
                .param(questionUuid.toString())
                .param(text)
                .param(correct)
                .param(sortOrder)
                .update();

        return uuid;
    }

    private UUID insertMatchingPair(UUID questionUuid, String left, String right, int sortOrder) {
        UUID uuid = UUID.randomUUID();

        jdbcClient.sql("""
                        INSERT INTO question_matching_pair
                            (uuid, question_uuid, left_text, right_text, sort_order)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?)
                        """)
                .param(uuid.toString())
                .param(questionUuid.toString())
                .param(left)
                .param(right)
                .param(sortOrder)
                .update();

        return uuid;
    }

    private UUID insertOrderItem(UUID questionUuid, String text, int correctOrder) {
        UUID uuid = UUID.randomUUID();

        jdbcClient.sql("""
                        INSERT INTO question_order_item
                            (uuid, question_uuid, text, correct_order)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?)
                        """)
                .param(uuid.toString())
                .param(questionUuid.toString())
                .param(text)
                .param(correctOrder)
                .update();

        return uuid;
    }
}
