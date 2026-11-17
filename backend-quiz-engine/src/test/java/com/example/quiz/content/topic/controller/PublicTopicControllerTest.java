package com.example.quiz.content.topic.controller;

import com.example.quiz.content.common.ContentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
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
@DisplayName("PublicTopicController (навигация по темам)")
class PublicTopicControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void clearTreeCache() {
        Cache cache = cacheManager.getCache("topicTree");
        if (cache != null) {
            cache.clear();
        }
    }

    @Nested
    @DisplayName("Список тем для навигации")
    class TopicList {

        @Test
        @DisplayName("Отдаёт все опубликованные темы без пагинации, включая больше 100")
        void shouldReturnAllPublishedTopicsWithoutPagination() throws Exception {
            for (int i = 0; i < 105; i++) {
                insertTopic("topic-" + i, null, ContentStatus.PUBLISHED, i);
            }
            insertTopic("draft", null, ContentStatus.DRAFT, 1000);

            mockMvc.perform(get("/api/v1/public/topics"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(105)))
                    .andExpect(jsonPath("$[0].slug").value("topic-0"))
                    .andExpect(jsonPath("$[104].slug").value("topic-104"))
                    .andExpect(jsonPath("$.page").doesNotExist())
                    .andExpect(jsonPath("$.size").doesNotExist())
                    .andExpect(jsonPath("$[?(@.slug == 'draft')]").isEmpty());
        }

        @Test
        @DisplayName("Каждая тема содержит счётчик опубликованных вопросов внутри неё")
        void shouldExposeQuestionCountForEveryTopic() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", null, ContentStatus.PUBLISHED, 20);

            insertQuestion(java, "java-1", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-2", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-draft", ContentStatus.DRAFT);
            insertQuestion(core, "core-1", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/topics"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].slug").value("java"))
                    .andExpect(jsonPath("$[0].questionCount").value(2))
                    .andExpect(jsonPath("$[1].slug").value("core"))
                    .andExpect(jsonPath("$[1].questionCount").value(1));
        }

        @Test
        @DisplayName("Не суммирует вопросы дочерних тем в счётчик родителя")
        void shouldCountOnlyDirectQuestions() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 20);

            insertQuestion(java, "java-1", ContentStatus.PUBLISHED);
            insertQuestion(core, "core-1", ContentStatus.PUBLISHED);
            insertQuestion(core, "core-2", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/topics"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].slug").value("java"))
                    .andExpect(jsonPath("$[0].questionCount").value(1))
                    .andExpect(jsonPath("$[1].slug").value("core"))
                    .andExpect(jsonPath("$[1].questionCount").value(2));
        }

        @Test
        @DisplayName("Возвращает пустой список, если опубликованных тем нет")
        void shouldReturnEmptyListWhenNothingPublished() throws Exception {
            insertTopic("draft", null, ContentStatus.DRAFT, 10);

            mockMvc.perform(get("/api/v1/public/topics"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", empty()));
        }
    }

    @Nested
    @DisplayName("Детали темы для breadcrumb")
    class TopicDetails {

        @Test
        @DisplayName("Возвращает тему с родителем и счётчиком вопросов")
        void shouldReturnTopicDetails() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 20);
            insertQuestion(core, "q1", ContentStatus.PUBLISHED);
            insertQuestion(core, "q2", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/topics/{slug}", "core"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.uuid").value(core.toString()))
                    .andExpect(jsonPath("$.slug").value("core"))
                    .andExpect(jsonPath("$.parentUuid").value(java.toString()))
                    .andExpect(jsonPath("$.questionCount").value(2));
        }

        @Test
        @DisplayName("Возвращает 404 для черновика")
        void shouldReturnNotFoundForDraft() throws Exception {
            insertTopic("draft", null, ContentStatus.DRAFT, 10);

            mockMvc.perform(get("/api/v1/public/topics/{slug}", "draft"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message", containsString("draft")));
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java'; DROP TABLE topic; --",
                "java' UNION SELECT uuid FROM topic --"
        })
        @DisplayName("Не выполняет SQL-инъекцию в slug темы")
        void shouldTreatSlugAsData(String payload) throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            insertQuestion(java, "q1", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/topics/{slug}", payload))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));

            mockMvc.perform(get("/api/v1/public/topics"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].slug").value("java"));
        }
    }

    @Nested
    @DisplayName("Дерево тем")
    class TopicTree {

        @Test
        @DisplayName("Отдаёт все уровни вложенности без пагинации")
        void shouldReturnAllLevelsWithoutPagination() throws Exception {
            UUID root = insertTopic("root", null, ContentStatus.PUBLISHED, 0);
            UUID current = root;
            for (int depth = 1; depth <= 15; depth++) {
                current = insertTopic("level-" + depth, current, ContentStatus.PUBLISHED, depth);
            }

            mockMvc.perform(get("/api/v1/public/topics/tree"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].slug").value("root"))
                    .andExpect(jsonPath("$[0].children[0].slug").value("level-1"))
                    .andExpect(jsonPath("$[0].children[0].children[0].slug").value("level-2"));
        }

        @Test
        @DisplayName("Каждый узел дерева содержит количество вопросов и скрывает черновики")
        void shouldExposeCountsAndHideDrafts() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 20);
            insertTopic("draft-child", java, ContentStatus.DRAFT, 30);

            insertQuestion(java, "q-java", ContentStatus.PUBLISHED);
            insertQuestion(core, "q-core-1", ContentStatus.PUBLISHED);
            insertQuestion(core, "q-core-2", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/public/topics/tree"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].slug").value("java"))
                    .andExpect(jsonPath("$[0].questionCount").value(1))
                    .andExpect(jsonPath("$[0].children", hasSize(1)))
                    .andExpect(jsonPath("$[0].children[0].slug").value("core"))
                    .andExpect(jsonPath("$[0].children[0].questionCount").value(2));
        }

        @Test
        @DisplayName("Отдаёт большое дерево навигации без обрезки")
        void shouldReturnLargeTreeWithoutTruncation() throws Exception {
            for (int i = 0; i < 105; i++) {
                insertTopic("topic-" + i, null, ContentStatus.PUBLISHED, i);
            }

            mockMvc.perform(get("/api/v1/public/topics/tree"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(105)));
        }
    }

    private UUID insertTopic(String slug, UUID parentUuid, ContentStatus status, int sortOrder) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, CAST(? AS UUID), ?, ?, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param("Topic " + slug)
                .param("Description " + slug)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(sortOrder)
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private void insertQuestion(UUID topicUuid, String slug, ContentStatus status) {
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
