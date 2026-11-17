package com.example.quiz.content.question.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.exception.QuestionNotFoundException;
import com.example.quiz.common.exception.ResourceNotFoundException;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.query.PublicQuestionAnswerView;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("PublicQuestionService")
class PublicQuestionServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private PublicQuestionService service;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Список вопросов по сложности")
    class FindPublishedByDifficulty {

        @Test
        @DisplayName("Показывает опубликованные вопросы только из опубликованных тем")
        void shouldShowOnlyPublishedQuestionsFromPublishedTopics() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID draftTopic = insertTopic("draft-topic", ContentStatus.DRAFT);

            insertQuestion(java, "visible", 3, ContentStatus.PUBLISHED);
            insertQuestion(java, "draft-question", 3, ContentStatus.DRAFT);
            insertQuestion(java, "archived-question", 3, ContentStatus.ARCHIVED);
            insertQuestion(draftTopic, "hidden-by-topic", 3, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByDifficulty(
                    null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("visible");
            assertThat(page.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Фильтрует вопросы по уровню сложности")
        void shouldFilterByLevel() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "intern", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "middle", 4, ContentStatus.PUBLISHED);
            insertQuestion(java, "senior", 5, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByDifficulty(
                    (short) 4, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("middle");
        }

        @Test
        @DisplayName("hasNext=true на первой странице и false на последней без потерь")
        void shouldPaginateWithoutDuplicatesOrLosses() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q3", 1, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> first = service.findPublishedByDifficulty(
                    null, 0, 2, QuestionSortField.SLUG, SortDirection.ASC);
            PageResponse<PublicQuestionListView> second = service.findPublishedByDifficulty(
                    null, 1, 2, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(first.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("q1", "q2");
            assertThat(first.hasNext()).isTrue();
            assertThat(first.page()).isZero();
            assertThat(first.size()).isEqualTo(2);

            assertThat(second.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("q3");
            assertThat(second.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Возвращает пустую страницу за пределами данных")
        void shouldReturnEmptyPageBeyondData() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByDifficulty(
                    null, 10, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).isEmpty();
            assertThat(page.hasNext()).isFalse();
            assertThat(page.page()).isEqualTo(10);
        }

        @Test
        @DisplayName("Ограничивает size значением 100 и сообщает фактический размер")
        void shouldNormalizeOversizedPageSize() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByDifficulty(
                    null, 0, 500, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.size()).isEqualTo(100);
            assertThat(page.content()).hasSize(1);
        }

        @Test
        @DisplayName("Поддерживает сортировку по slug в обратном порядке")
        void shouldSortDescending() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "alpha", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "omega", 1, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByDifficulty(
                    null, 0, 20, QuestionSortField.SLUG, SortDirection.DESC);

            assertThat(page.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("omega", "alpha");
        }

        @Test
        @DisplayName("Отклоняет отрицательный номер страницы")
        void shouldRejectNegativePage() {
            assertThatThrownBy(() -> service.findPublishedByDifficulty(
                    null, -1, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("0");
        }

        @Test
        @DisplayName("Отклоняет слишком большой номер страницы")
        void shouldRejectTooLargePage() {
            assertThatThrownBy(() -> service.findPublishedByDifficulty(
                    null, 10_001, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("10000");
        }

        @Test
        @DisplayName("Отклоняет размер страницы меньше 1")
        void shouldRejectNonPositiveSize() {
            assertThatThrownBy(() -> service.findPublishedByDifficulty(
                    null, 0, 0, QuestionSortField.SLUG, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Навигация тема → вопросы")
    class FindPublishedByTopic {

        @Test
        @DisplayName("Возвращает вопросы выбранной темы и не смешивает соседние")
        void shouldReturnQuestionsOfRequestedTopicOnly() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID core = insertTopic("core", ContentStatus.PUBLISHED);

            insertQuestion(java, "java-q", 3, ContentStatus.PUBLISHED);
            insertQuestion(core, "core-q", 3, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByTopicAndDifficulty(
                    "java", null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("java-q");
            assertThat(page.content()).extracting(PublicQuestionListView::topicUuid)
                    .containsOnly(java);
        }

        @Test
        @DisplayName("Скрывает вопросы черновика темы от публичной навигации")
        void shouldHideDraftTopicQuestions() {
            UUID draft = insertTopic("draft", ContentStatus.DRAFT);
            insertQuestion(draft, "hidden", 1, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByTopicAndDifficulty(
                    "draft", null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).isEmpty();
        }

        @Test
        @DisplayName("Возвращает пустую страницу для несуществующей темы")
        void shouldReturnEmptyForUnknownTopic() {
            PageResponse<PublicQuestionListView> page = service.findPublishedByTopicAndDifficulty(
                    "ghost", null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).isEmpty();
            assertThat(page.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Пагинация внутри темы не дублирует вопросы")
        void shouldPaginateInsideTopic() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q3", 1, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> first = service.findPublishedByTopicAndDifficulty(
                    "java", null, 0, 2, QuestionSortField.SLUG, SortDirection.ASC);
            PageResponse<PublicQuestionListView> second = service.findPublishedByTopicAndDifficulty(
                    "java", null, 1, 2, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(first.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("q1", "q2");
            assertThat(first.hasNext()).isTrue();
            assertThat(second.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("q3");
            assertThat(second.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Фильтр по уровню применяется вместе с темой")
        void shouldFilterByLevelInsideTopic() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "junior", 2, ContentStatus.PUBLISHED);
            insertQuestion(java, "senior", 5, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByTopicAndDifficulty(
                    "java", (short) 5, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).extracting(PublicQuestionListView::slug)
                    .containsExactly("senior");
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java' OR '1'='1' --",
                "java'; DROP TABLE question; --",
                "java' UNION SELECT uuid FROM question --"
        })
        @DisplayName("Не выполняет SQL-инъекцию в slug темы")
        void shouldTreatTopicSlugAsData(String payload) {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "visible", 1, ContentStatus.PUBLISHED);

            PageResponse<PublicQuestionListView> page = service.findPublishedByTopicAndDifficulty(
                    payload, null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).isEmpty();
            assertThat(service.findPublishedByTopicAndDifficulty(
                    "java", null, 0, 20, QuestionSortField.SLUG, SortDirection.ASC).content())
                    .extracting(PublicQuestionListView::slug)
                    .containsExactly("visible");
        }
    }

    @Nested
    @DisplayName("Детали вопроса")
    class FindPublishedBySlug {

        @Test
        @DisplayName("Возвращает опубликованный вопрос с ответом и объяснением")
        void shouldReturnPublishedQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 3, ContentStatus.PUBLISHED);

            PublicQuestionDetailsView details = service.findPublishedBySlug("q1");

            assertThat(details.uuid()).isEqualTo(question);
            assertThat(details.topicUuid()).isEqualTo(java);
            assertThat(details.referenceAnswer()).isEqualTo("Answer q1");
            assertThat(details.explanation()).isEqualTo("Explanation q1");
        }

        @Test
        @DisplayName("Бросает 404 для черновика и архива")
        void shouldRejectNonPublishedQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "draft", 1, ContentStatus.DRAFT);
            insertQuestion(java, "archived", 1, ContentStatus.ARCHIVED);

            assertThatThrownBy(() -> service.findPublishedBySlug("draft"))
                    .isInstanceOf(QuestionNotFoundException.class)
                    .isInstanceOf(ResourceNotFoundException.class);
            assertThatThrownBy(() -> service.findPublishedBySlug("archived"))
                    .isInstanceOf(QuestionNotFoundException.class);
        }

        @Test
        @DisplayName("Бросает 404, если тема вопроса не опубликована")
        void shouldRejectQuestionFromDraftTopic() {
            UUID draft = insertTopic("draft", ContentStatus.DRAFT);
            insertQuestion(draft, "hidden", 1, ContentStatus.PUBLISHED);

            assertThatThrownBy(() -> service.findPublishedBySlug("hidden"))
                    .isInstanceOf(QuestionNotFoundException.class);
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "q1' OR '1'='1' --",
                "q1'; DROP TABLE question; --",
                "'; SELECT pg_sleep(5); --"
        })
        @DisplayName("Не выполняет SQL-инъекцию в slug вопроса")
        void shouldTreatQuestionSlugAsData(String payload) {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            assertThatThrownBy(() -> service.findPublishedBySlug(payload))
                    .isInstanceOf(QuestionNotFoundException.class);

            assertThat(service.findPublishedBySlug("q1")).isNotNull();
        }
    }

    @Nested
    @DisplayName("Ответ на вопрос")
    class FindPublishedAnswerBySlug {

        @Test
        @DisplayName("Возвращает эталонный ответ и объяснение")
        void shouldReturnAnswer() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            PublicQuestionAnswerView answer = service.findPublishedAnswerBySlug("q1");

            assertThat(answer.referenceAnswer()).isEqualTo("Answer q1");
            assertThat(answer.explanation()).isEqualTo("Explanation q1");
        }

        @Test
        @DisplayName("Бросает 404 для неопубликованного вопроса")
        void shouldRejectDraftAnswer() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "draft", 1, ContentStatus.DRAFT);

            assertThatThrownBy(() -> service.findPublishedAnswerBySlug("draft"))
                    .isInstanceOf(QuestionNotFoundException.class)
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Не раскрывает ответ по injection-payload")
        void shouldNotLeakAnswerForInjectionPayload() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            assertThatThrownBy(() -> service.findPublishedAnswerBySlug("' OR '1'='1"))
                    .isInstanceOf(QuestionNotFoundException.class);
        }
    }

    private UUID insertTopic(String slug, ContentStatus status) {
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
                .param("Description " + slug)
                .param(status.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private UUID insertQuestion(UUID topicUuid, String slug, int levelId, ContentStatus status) {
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
                .param("Question " + slug)
                .param("Answer " + slug)
                .param("Explanation " + slug)
                .param(levelId)
                .param(status.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }
}
