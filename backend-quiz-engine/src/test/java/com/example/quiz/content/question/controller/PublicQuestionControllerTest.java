package com.example.quiz.content.question.controller;

import com.example.quiz.content.common.ContentStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("PublicQuestionController (навигация тема → вопросы)")
class PublicQuestionControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Список вопросов темы")
    class QuestionsByTopic {

        @Test
        @DisplayName("Возвращает вопросы выбранной темы с пагинацией и hasNext")
        void shouldReturnQuestionsOfTopic() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q3", 1, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", "java")
                            .param("page", "0")
                            .param("size", "2")
                            .param("sort", "SLUG")
                            .param("direction", "ASC"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(2)))
                    .andExpect(jsonPath("$.content[*].slug").value(contains("q1", "q2")))
                    .andExpect(jsonPath("$.content[0].topicUuid").value(java.toString()))
                    .andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(2))
                    .andExpect(jsonPath("$.hasNext").value(true));

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", "java")
                            .param("page", "1")
                            .param("size", "2")
                            .param("sort", "SLUG")
                            .param("direction", "ASC"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].slug").value(contains("q3")))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        @DisplayName("Не смешивает вопросы соседних тем")
        void shouldNotMixTopics() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID core = insertTopic("core", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-q", 1, ContentStatus.PUBLISHED);
            insertQuestion(core, "core-q", 1, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", "java")
                            .param("sort", "SLUG"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("java-q"));
        }

        @Test
        @DisplayName("Скрывает черновики вопросов и вопросы черновика темы")
        void shouldHideDrafts() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID draftTopic = insertTopic("draft", ContentStatus.DRAFT);
            insertQuestion(java, "published", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "draft-question", 1, ContentStatus.DRAFT);
            insertQuestion(draftTopic, "hidden-by-topic", 1, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", "java")
                            .param("sort", "SLUG"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("published"));

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", "draft"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", empty()));
        }

        @Test
        @DisplayName("Фильтрует вопросы темы по уровню сложности")
        void shouldFilterByLevel() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "junior", 2, ContentStatus.PUBLISHED);
            insertQuestion(java, "senior", 5, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", "java")
                            .param("levelId", "5")
                            .param("sort", "SLUG"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("senior"));
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java'; DROP TABLE question; --",
                "java' UNION SELECT uuid FROM question --"
        })
        @DisplayName("Не выполняет SQL-инъекцию в slug темы")
        void shouldTreatTopicSlugAsData(String payload) throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "visible", 1, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", payload))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", empty()));

            mockMvc.perform(get("/api/v1/public/questions/topics/{topicSlug}/questions", "java"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("visible"));
        }
    }

    @Nested
    @DisplayName("Общий список вопросов")
    class AllQuestions {

        @Test
        @DisplayName("Отдаёт hasNext и не дублирует вопросы на границе страниц")
        void shouldPaginateWithoutDuplicates() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "q3", 1, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions")
                            .param("page", "0")
                            .param("size", "2")
                            .param("sort", "SLUG"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].slug").value(contains("q1", "q2")))
                    .andExpect(jsonPath("$.hasNext").value(true));

            mockMvc.perform(get("/api/v1/public/questions")
                            .param("page", "1")
                            .param("size", "2")
                            .param("sort", "SLUG"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].slug").value(contains("q3")))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        @DisplayName("Ограничивает размер страницы значением 100")
        void shouldNormalizeOversizedPageSize() throws Exception {
            mockMvc.perform(get("/api/v1/public/questions").param("size", "500"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(100));
        }

        @Test
        @DisplayName("Возвращает 400 для отрицательной или слишком большой страницы")
        void shouldRejectOutOfRangePage() throws Exception {
            mockMvc.perform(get("/api/v1/public/questions").param("page", "-1"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));

            mockMvc.perform(get("/api/v1/public/questions").param("page", "10001"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("Возвращает 400 для неизвестной сортировки вместо выполнения SQL")
        void shouldRejectUnknownSortField() throws Exception {
            mockMvc.perform(get("/api/v1/public/questions")
                            .param("sort", "q.uuid; DROP TABLE question; --"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("Возвращает 400 для размера страницы меньше 1")
        void shouldRejectNonPositiveSize() throws Exception {
            mockMvc.perform(get("/api/v1/public/questions").param("size", "0"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Nested
    @DisplayName("Детали вопроса и ответ")
    class QuestionDetails {

        @Test
        @DisplayName("Возвращает опубликованный вопрос")
        void shouldReturnPublishedQuestion() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 3, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/{slug}", "q1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.slug").value("q1"))
                    .andExpect(jsonPath("$.question").value("Question q1"))
                    .andExpect(jsonPath("$.levelId").value(3));
        }

        @Test
        @DisplayName("Возвращает ответ только для опубликованного вопроса")
        void shouldReturnAnswer() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);
            insertQuestion(java, "draft", 1, ContentStatus.DRAFT);

            mockMvc.perform(get("/api/v1/public/questions/{slug}/answer", "q1"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.referenceAnswer").value("Answer q1"))
                    .andExpect(jsonPath("$.explanation").value("Explanation q1"));

            mockMvc.perform(get("/api/v1/public/questions/{slug}/answer", "draft"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }

        @Test
        @DisplayName("Возвращает 404 для черновика и неопубликованной темы")
        void shouldHideDraftQuestions() throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID draftTopic = insertTopic("draft-topic", ContentStatus.DRAFT);
            insertQuestion(java, "draft", 1, ContentStatus.DRAFT);
            insertQuestion(draftTopic, "hidden", 1, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/{slug}", "draft"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
            mockMvc.perform(get("/api/v1/public/questions/{slug}", "hidden"))
                    .andExpect(status().isNotFound());
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "q1'; DROP TABLE question; --",
                "q1' UNION SELECT uuid FROM question --"
        })
        @DisplayName("Не выполняет SQL-инъекцию в slug вопроса")
        void shouldTreatQuestionSlugAsData(String payload) throws Exception {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/questions/{slug}", payload))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.message").isNotEmpty());

            mockMvc.perform(get("/api/v1/public/questions/{slug}", "q1"))
                    .andExpect(status().isOk());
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

    private void insertQuestion(UUID topicUuid, String slug, int levelId, ContentStatus status) {
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, reference_answer,
                                              explanation, question_type, level_id, status,
                                              created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?, ?,
                                'FREE_TEXT', ?, ?, ?, ?, NULL)
                        """)
                .param(UUID.randomUUID().toString())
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
    }
}
