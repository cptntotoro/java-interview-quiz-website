package com.example.quiz.content.question.repository;

import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.query.PublicQuestionDetailsView;
import com.example.quiz.content.question.query.PublicQuestionListView;
import com.example.quiz.content.question.query.QuestionSortField;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("PublicQuestionQueryRepository")
class PublicQuestionQueryRepositoryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private PublicQuestionQueryRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Публичная выборка вопросов")
    class FindPublished {

        @Test
        @DisplayName("Скрывает черновики вопросов и вопросы черновиков тем")
        void shouldExcludeDrafts() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID draftTopic = insertTopic("draft-topic", ContentStatus.DRAFT);

            insertQuestion(java, "visible", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "draft", 1, ContentStatus.DRAFT);
            insertQuestion(java, "archived", 1, ContentStatus.ARCHIVED);
            insertQuestion(draftTopic, "hidden", 1, ContentStatus.PUBLISHED);

            List<PublicQuestionListView> result = repository.findPublished(
                    null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(result).extracting(PublicQuestionListView::slug)
                    .containsExactly("visible");
        }

        @Test
        @DisplayName("Возвращает size + 1 запись для вычисления hasNext на уровне сервиса")
        void shouldReturnOneExtraRowForHasNext() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q3", 1, ContentStatus.PUBLISHED);

            List<PublicQuestionListView> result = repository.findPublished(
                    null, 0, 2, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(result).extracting(PublicQuestionListView::slug)
                    .containsExactly("q1", "q2", "q3");
        }

        @Test
        @DisplayName("Не дублирует вопросы между страницами")
        void shouldPaginateWithoutDuplicates() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q3", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q4", 1, ContentStatus.PUBLISHED);

            List<String> first = repository.findPublished(
                            null, 0, 2, QuestionSortField.SLUG, SortDirection.ASC).stream()
                    .limit(2)
                    .map(PublicQuestionListView::slug)
                    .toList();
            List<String> second = repository.findPublished(
                            null, 1, 2, QuestionSortField.SLUG, SortDirection.ASC).stream()
                    .limit(2)
                    .map(PublicQuestionListView::slug)
                    .toList();

            assertThat(first).containsExactly("q1", "q2");
            assertThat(second).containsExactly("q3", "q4");
            assertThat(first).doesNotContainAnyElementsOf(second);
        }

        @Test
        @DisplayName("Фильтрует по уровню сложности")
        void shouldFilterByLevel() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "junior", 2, ContentStatus.PUBLISHED);
            insertQuestion(java, "senior", 5, ContentStatus.PUBLISHED);

            List<PublicQuestionListView> result = repository.findPublished(
                    (short) 5, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(result).extracting(PublicQuestionListView::slug)
                    .containsExactly("senior");
        }

        @Test
        @DisplayName("Сортирует только по допустимым enum-полям")
        void shouldSortByEnumFields() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "bravo", 3, ContentStatus.PUBLISHED);
            insertQuestion(java, "alpha", 5, ContentStatus.PUBLISHED);
            insertQuestion(java, "charlie", 1, ContentStatus.PUBLISHED);

            assertThat(repository.findPublished(
                            null, 0, 20, QuestionSortField.SLUG, SortDirection.DESC))
                    .extracting(PublicQuestionListView::slug)
                    .containsExactly("charlie", "bravo", "alpha");

            assertThat(repository.findPublished(
                            null, 0, 20, QuestionSortField.LEVEL, SortDirection.ASC))
                    .extracting(PublicQuestionListView::levelId)
                    .containsExactly((short) 1, (short) 3, (short) 5);
        }
        @Test
        @DisplayName("Скрывает вопросы опубликованной темы с неопубликованным предком")
        void shouldHideQuestionsOfTopicWithUnpublishedAncestor() {
            UUID draftRoot = insertTopic("java", ContentStatus.DRAFT);
            UUID publishedChild = insertTopic("core", draftRoot, ContentStatus.PUBLISHED);
            insertQuestion(publishedChild, "hidden-by-ancestor", 1, ContentStatus.PUBLISHED);

            assertThat(repository.findPublished(
                    null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isEmpty();
            assertThat(repository.findPublishedByTopic(
                    "core", true, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isEmpty();
            assertThat(repository.findPublishedBySlug("hidden-by-ancestor")).isEmpty();
            assertThat(repository.findPublishedAnswerBySlug("hidden-by-ancestor")).isEmpty();
        }
    }

    @Nested
    @DisplayName("Навигация тема → вопросы")
    class FindByTopic {

        @Test
        @DisplayName("Возвращает только вопросы запрошенной темы")
        void shouldReturnOnlyTopicQuestions() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID core = insertTopic("core", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-q", 1, ContentStatus.PUBLISHED);
            insertQuestion(core, "core-q", 1, ContentStatus.PUBLISHED);

            List<PublicQuestionListView> result = repository.findPublishedByTopic(
                    "java", true, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(result).extracting(PublicQuestionListView::slug)
                    .containsExactly("java-q");
        }

        @Test
        @DisplayName("Не отдаёт вопросы темы-черновика")
        void shouldHideDraftTopic() {
            UUID draft = insertTopic("draft", ContentStatus.DRAFT);
            insertQuestion(draft, "hidden", 1, ContentStatus.PUBLISHED);

            assertThat(repository.findPublishedByTopic(
                    "draft", true, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isEmpty();
        }

        @Test
        @DisplayName("Фильтр по уровню работает внутри темы")
        void shouldFilterByLevelWithinTopic() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "junior", 2, ContentStatus.PUBLISHED);
            insertQuestion(java, "senior", 5, ContentStatus.PUBLISHED);

            assertThat(repository.findPublishedByTopic(
                            "java", true, (short) 2, 0, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .extracting(PublicQuestionListView::slug)
                    .containsExactly("junior");
        }

        @Test
        @DisplayName("Не включает вопросы подтем при includeDescendants = false")
        void shouldExcludeDescendantQuestions() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED);
            insertQuestion(java, "parent-q", 1, ContentStatus.PUBLISHED);
            insertQuestion(core, "child-q", 1, ContentStatus.PUBLISHED);

            List<PublicQuestionListView> result = repository.findPublishedByTopic(
                    "java", false, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(result).extracting(PublicQuestionListView::slug)
                    .containsExactly("parent-q");
        }
    }

    @Nested
    @DisplayName("Ответ со структурой")
    class AnswerStructure {

        @Test
        @DisplayName("Возвращает варианты, пары и элементы порядка")
        void shouldReturnStructuredAnswer() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            insertOption(question, "B", false, 2);
            insertOption(question, "A", true, 1);
            insertMatchingPair(question, "L2", "R2", 2);
            insertMatchingPair(question, "L1", "R1", 1);
            insertOrderItem(question, "Second", 2);
            insertOrderItem(question, "First", 1);

            var answer = repository.findPublishedAnswerBySlug("q1").orElseThrow();

            assertThat(answer.options())
                    .extracting(option -> option.text())
                    .containsExactly("A", "B");
            assertThat(answer.options())
                    .extracting(option -> option.correct())
                    .containsExactly(true, false);
            assertThat(answer.matchingPairs())
                    .extracting(pair -> pair.leftText())
                    .containsExactly("L1", "L2");
            assertThat(answer.matchingPairs())
                    .extracting(pair -> pair.rightText())
                    .containsExactly("R1", "R2");
            assertThat(answer.orderItems())
                    .extracting(item -> item.text())
                    .containsExactly("First", "Second");
        }

        @Test
        @DisplayName("Не отдаёт ответ для неопубликованного вопроса")
        void shouldHideAnswerForDraft() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.DRAFT);

            assertThat(repository.findPublishedAnswerBySlug("q1")).isEmpty();
        }
    }

    @Nested
    @DisplayName("Защита от SQL-инъекций")
    class SqlInjection {

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "q1' OR '1'='1' --",
                "q1'; DROP TABLE question; --",
                "q1' UNION SELECT uuid, topic_uuid, slug, question, question_type, level_id FROM question --",
                "'; SELECT pg_sleep(5); --"
        })
        @DisplayName("Не выполняет SQL из slug в деталях вопроса")
        void shouldTreatQuestionSlugAsData(String payload) {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            assertThat(repository.findPublishedBySlug(payload)).isEmpty();
            assertThat(repository.findPublishedBySlug("q1")).isPresent();
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java' OR '1'='1' --",
                "java'; DROP TABLE question; --",
                "java' UNION SELECT uuid FROM question --"
        })
        @DisplayName("Не выполняет SQL из slug темы")
        void shouldTreatTopicSlugAsData(String payload) {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            assertThat(repository.findPublishedByTopic(
                    payload, true, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isEmpty();
        }

        @Test
        @DisplayName("Не раскрывает ответ по injection-payload")
        void shouldNotLeakAnswer() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            assertThat(repository.findPublishedAnswerBySlug("' OR '1'='1")).isEmpty();
        }

        @Test
        @DisplayName("SQL-подобные значения сохраняются как обычный текст")
        void shouldStoreSqlLikeValuesAsPlainText() {
            String weirdSlug = "topic-with-quotes";
            String weirdQuestion = "What is Robert'); DROP TABLE question; -- ?";
            UUID java = insertTopic(weirdSlug, ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED, weirdQuestion);

            PublicQuestionDetailsView details = repository.findPublishedBySlug("q1").orElseThrow();

            assertThat(details.question()).isEqualTo(weirdQuestion);
            assertThat(repository.findPublishedBySlug("q1")).isPresent();
        }
    }

    private UUID insertTopic(String slug, ContentStatus status) {
        return insertTopic(slug, null, status);
    }

    private UUID insertTopic(String slug, UUID parentUuid, ContentStatus status) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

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

    private UUID insertQuestion(UUID topicUuid, String slug, int levelId, ContentStatus status) {
        return insertQuestion(topicUuid, slug, levelId, status, "Question " + slug);
    }

    private UUID insertQuestion(UUID topicUuid, String slug, int levelId, ContentStatus status,
                                String questionText) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, reference_answer,
                                              explanation, question_type, level_id, status,
                                              created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, ?,
                                'FREE_TEXT', ?, ?, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(topicUuid.toString())
                .param(slug)
                .param(questionText)
                .param("Answer " + slug)
                .param("Explanation " + slug)
                .param(levelId)
                .param(status.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private void insertOption(UUID questionUuid, String text, boolean correct, int sortOrder) {
        jdbcClient.sql("""
                        INSERT INTO question_option (question_uuid, text, correct, sort_order)
                        VALUES (CAST(? AS UUID), ?, ?, ?)
                        """)
                .param(questionUuid.toString())
                .param(text)
                .param(correct)
                .param(sortOrder)
                .update();
    }

    private void insertMatchingPair(UUID questionUuid, String left, String right, int sortOrder) {
        jdbcClient.sql("""
                        INSERT INTO question_matching_pair
                            (question_uuid, left_text, right_text, sort_order)
                        VALUES (CAST(? AS UUID), ?, ?, ?)
                        """)
                .param(questionUuid.toString())
                .param(left)
                .param(right)
                .param(sortOrder)
                .update();
    }

    private void insertOrderItem(UUID questionUuid, String text, int correctOrder) {
        jdbcClient.sql("""
                        INSERT INTO question_order_item (question_uuid, text, correct_order)
                        VALUES (CAST(? AS UUID), ?, ?)
                        """)
                .param(questionUuid.toString())
                .param(text)
                .param(correctOrder)
                .update();
    }
}
