package com.example.quiz.content.question.controller;

import com.example.quiz.content.common.ContentStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("AdminQuestionController (контракт API)")
class AdminQuestionControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Список вопросов")
    class Listing {

        @Test
        @DisplayName("Отдаёт hasNext и не теряет вопросы на границе страниц")
        void shouldExposeHasNextAcrossPages() throws Exception {
            UUID java = insertTopic("java");
            insertQuestion(java, "q1", ContentStatus.DRAFT);
            insertQuestion(java, "q2", ContentStatus.DRAFT);
            insertQuestion(java, "q3", ContentStatus.DRAFT);

            mockMvc.perform(get("/api/v1/admin/questions")
                            .param("page", "0")
                            .param("size", "2")
                            .param("sort", "SLUG"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].slug").value(contains("q1", "q2")))
                    .andExpect(jsonPath("$.hasNext").value(true));

            mockMvc.perform(get("/api/v1/admin/questions")
                            .param("page", "1")
                            .param("size", "2")
                            .param("sort", "SLUG"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[*].slug").value(contains("q3")))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        @DisplayName("Фильтрует по теме и статусу")
        void shouldFilterByTopicAndStatus() throws Exception {
            UUID java = insertTopic("java");
            UUID core = insertTopic("core");
            insertQuestion(java, "java-draft", ContentStatus.DRAFT);
            insertQuestion(java, "java-published", ContentStatus.PUBLISHED);
            insertQuestion(core, "core-published", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/admin/questions")
                            .param("topicUuid", java.toString())
                            .param("status", "PUBLISHED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("java-published"))
                    .andExpect(jsonPath("$.content[0].topicSlug").value("java"));
        }

        @Test
        @DisplayName("Возвращает 400 для слишком большой страницы и неизвестного статуса")
        void shouldRejectMaliciousQueryParams() throws Exception {
            mockMvc.perform(get("/api/v1/admin/questions").param("page", "10001"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));

            mockMvc.perform(get("/api/v1/admin/questions")
                            .param("status", "DRAFT; DROP TABLE question; --"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("Ограничивает размер страницы значением 100")
        void shouldNormalizeOversizedPageSize() throws Exception {
            mockMvc.perform(get("/api/v1/admin/questions").param("size", "500"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(100));
        }
    }

    @Nested
    @DisplayName("Детали и создание")
    class DetailsAndCreate {

        @Test
        @DisplayName("Возвращает детали существующего вопроса")
        void shouldReturnDetails() throws Exception {
            UUID java = insertTopic("java");
            UUID question = insertQuestion(java, "q1", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/admin/questions/{uuid}", question))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.uuid").value(question.toString()))
                    .andExpect(jsonPath("$.slug").value("q1"))
                    .andExpect(jsonPath("$.topicSlug").value("java"))
                    .andExpect(jsonPath("$.status").value("PUBLISHED"));
        }

        @Test
        @DisplayName("Возвращает 404 для отсутствующего вопроса")
        void shouldReturnNotFoundForMissingQuestion() throws Exception {
            UUID missing = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/admin/questions/{uuid}", missing))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }

        @Test
        @DisplayName("Создаёт FREE_TEXT вопрос в статусе DRAFT")
        void shouldCreateQuestion() throws Exception {
            UUID java = insertTopic("java");

            String request = """
                    {
                      "topicUuid": "%s",
                      "slug": "new-question",
                      "question": "What is Java?",
                      "referenceAnswer": "A programming language",
                      "explanation": "JVM based",
                      "type": "FREE_TEXT",
                      "levelId": 1
                    }
                    """.formatted(java);

            mockMvc.perform(post("/api/v1/admin/questions")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.slug").value("new-question"))
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.topicUuid").value(java.toString()));
        }

        @Test
        @DisplayName("Возвращает 409 для занятого slug")
        void shouldReturnConflictForDuplicateSlug() throws Exception {
            UUID java = insertTopic("java");
            insertQuestion(java, "existing", ContentStatus.DRAFT);

            String request = """
                    {
                      "topicUuid": "%s",
                      "slug": "existing",
                      "question": "Duplicate?",
                      "referenceAnswer": "Answer",
                      "type": "FREE_TEXT",
                      "levelId": 1
                    }
                    """.formatted(java);

            mockMvc.perform(post("/api/v1/admin/questions")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @DisplayName("Возвращает 400 для пустого батча и невалидного тела")
        void shouldReturnBadRequestForInvalidBody() throws Exception {
            mockMvc.perform(post("/api/v1/admin/questions/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"questions\": []}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));

            mockMvc.perform(post("/api/v1/admin/questions")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"slug\": \"\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Nested
    @DisplayName("Смена статуса и безопасность")
    class StatusAndSecurity {

        @Test
        @DisplayName("Публикация уже опубликованного вопроса возвращает 409")
        void shouldReturnConflictWhenPublishingNonDraft() throws Exception {
            UUID java = insertTopic("java");
            UUID question = insertQuestion(java, "q1", ContentStatus.PUBLISHED);

            mockMvc.perform(patch("/api/v1/admin/questions/{uuid}/publish", question))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @DisplayName("Архивация уже архивного вопроса возвращает 409")
        void shouldReturnConflictWhenArchivingArchived() throws Exception {
            UUID java = insertTopic("java");
            UUID question = insertQuestion(java, "q1", ContentStatus.ARCHIVED);

            mockMvc.perform(patch("/api/v1/admin/questions/{uuid}/archive", question))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @DisplayName("Невалидный UUID в path возвращает 400 и не ломает таблицу")
        void shouldRejectMaliciousUuid() throws Exception {
            UUID java = insertTopic("java");
            insertQuestion(java, "q1", ContentStatus.DRAFT);

            mockMvc.perform(get("/api/v1/admin/questions/{uuid}", "1' OR '1'='1"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));

            mockMvc.perform(get("/api/v1/admin/questions"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("q1"));
        }
    }

    private UUID insertTopic(String slug) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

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
        Timestamp now = Timestamp.from(FIXED_NOW);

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
