package com.example.quiz.content.topic.controller;

import com.example.quiz.content.common.ContentStatus;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("AdminTopicController (контракт API для фронтенда)")
class AdminTopicControllerTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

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
    @DisplayName("Пакетное создание тем")
    class BatchCreate {

        @Test
        @DisplayName("Возвращает темы в порядке запроса и связывает ребёнка с родителем из того же батча")
        void shouldPreserveRequestOrderAndResolveInBatchParent() throws Exception {
            String request = """
                    {
                      "topics": [
                        { "slug": "core", "name": "Core", "parentSlug": "java" },
                        { "slug": "java", "name": "Java", "parentSlug": null }
                      ]
                    }
                    """;

            MvcResult result = mockMvc.perform(post("/api/v1/admin/topics/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.topics", hasSize(2)))
                    .andExpect(jsonPath("$.topics[0].slug").value("core"))
                    .andExpect(jsonPath("$.topics[1].slug").value("java"))
                    .andReturn();

            JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
            String coreParentUuid = body.at("/topics/0/parentUuid").asText();
            String javaUuid = body.at("/topics/1/uuid").asText();

            assertThat(coreParentUuid).isEqualTo(javaUuid);

            // то же дерево, которое отрисует админка
            mockMvc.perform(get("/api/v1/admin/topics/tree").param("status", "DRAFT"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].slug").value("java"))
                    .andExpect(jsonPath("$[0].depth").value(0))
                    .andExpect(jsonPath("$[0].children", hasSize(1)))
                    .andExpect(jsonPath("$[0].children[0].slug").value("core"))
                    .andExpect(jsonPath("$[0].children[0].depth").value(1));
        }

        @Test
        @DisplayName("Привязывает новую тему к существующему родителю по slug")
        void shouldAttachTopicToExistingParentBySlug() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);

            String request = """
                    {
                      "topics": [
                        { "slug": "core", "name": "Core", "parentSlug": "java" }
                      ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/admin/topics/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.topics[0].parentUuid").value(java.toString()));

            mockMvc.perform(get("/api/v1/admin/topics/{uuid}/children", java))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].slug").value("core"));
        }

        @Test
        @DisplayName("Возвращает 404 и не создаёт ничего, если внешний родитель не найден")
        void shouldReturnNotFoundAndRollbackWhenParentIsMissing() throws Exception {
            String request = """
                    {
                      "topics": [
                        { "slug": "valid", "name": "Valid", "parentSlug": null },
                        { "slug": "core", "name": "Core", "parentSlug": "ghost" }
                      ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/admin/topics/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message", containsString("ghost")));

            mockMvc.perform(get("/api/v1/admin/topics"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", empty()));
        }

        @Test
        @DisplayName("Возвращает 409 для слага, который уже есть в БД")
        void shouldReturnConflictForExistingSlug() throws Exception {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            String request = """
                    {
                      "topics": [
                        { "slug": "java", "name": "Java", "parentSlug": null }
                      ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/admin/topics/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @DisplayName("Возвращает 400, если тема ссылается на себя как на родителя")
        void shouldReturnBadRequestForSelfParent() throws Exception {
            String request = """
                    {
                      "topics": [
                        { "slug": "java", "name": "Java", "parentSlug": "java" }
                      ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/admin/topics/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }

        @Test
        @DisplayName("Возвращает 400 при цикле в иерархии батча")
        void shouldReturnBadRequestForCycle() throws Exception {
            String request = """
                    {
                      "topics": [
                        { "slug": "java", "name": "Java", "parentSlug": "core" },
                        { "slug": "core", "name": "Core", "parentSlug": "java" }
                      ]
                    }
                    """;

            mockMvc.perform(post("/api/v1/admin/topics/batch")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message", not(emptyString())));
        }
    }

    @Nested
    @DisplayName("Список тем и пагинация")
    class Listing {

        @Test
        @DisplayName("Отдаёт hasNext так, чтобы фронтенд мог показать следующую страницу")
        void shouldExposeHasNextAcrossPageBoundary() throws Exception {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            insertTopic("sql", null, ContentStatus.DRAFT, 30);

            mockMvc.perform(get("/api/v1/admin/topics").param("page", "0").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(2)))
                    .andExpect(jsonPath("$.content[0].slug").value("java"))
                    .andExpect(jsonPath("$.page").value(0))
                    .andExpect(jsonPath("$.size").value(2))
                    .andExpect(jsonPath("$.hasNext").value(true));

            mockMvc.perform(get("/api/v1/admin/topics").param("page", "1").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("sql"))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        @DisplayName("Не дублирует и не теряет темы на границе страниц")
        void shouldNotDuplicateOrLoseTopicsOnPageBoundary() throws Exception {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            insertTopic("sql", null, ContentStatus.DRAFT, 30);
            insertTopic("gradle", null, ContentStatus.DRAFT, 40);

            mockMvc.perform(get("/api/v1/admin/topics").param("page", "0").param("size", "2"))
                    .andExpect(jsonPath("$.content[*].slug").value(contains("java", "kotlin")))
                    .andExpect(jsonPath("$.hasNext").value(true));

            mockMvc.perform(get("/api/v1/admin/topics").param("page", "1").param("size", "2"))
                    .andExpect(jsonPath("$.content[*].slug").value(contains("sql", "gradle")))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        @DisplayName("Возвращает пустую страницу за пределами данных")
        void shouldReturnEmptyPageBeyondData() throws Exception {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            mockMvc.perform(get("/api/v1/admin/topics").param("page", "10").param("size", "2"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", empty()))
                    .andExpect(jsonPath("$.page").value(10))
                    .andExpect(jsonPath("$.hasNext").value(false));
        }

        @Test
        @DisplayName("Ограничивает размер страницы и сообщает фактический size")
        void shouldNormalizeOversizedPageSize() throws Exception {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            mockMvc.perform(get("/api/v1/admin/topics").param("size", "500"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.size").value(100));
        }

        @Test
        @DisplayName("Возвращает 400 для слишком большого номера страницы")
        void shouldRejectTooLargePage() throws Exception {
            mockMvc.perform(get("/api/v1/admin/topics").param("page", "10001"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }

        @Test
        @DisplayName("Поддерживает сортировку для переключателя в админке")
        void shouldSortByRequestedDirection() throws Exception {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            insertTopic("sql", null, ContentStatus.DRAFT, 30);

            mockMvc.perform(get("/api/v1/admin/topics").param("direction", "DESC"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content[0].slug").value("sql"))
                    .andExpect(jsonPath("$.content[2].slug").value("java"));
        }

        @Test
        @DisplayName("Фильтрует список по статусу")
        void shouldFilterByStatus() throws Exception {
            insertTopic("draft", null, ContentStatus.DRAFT, 10);
            insertTopic("published", null, ContentStatus.PUBLISHED, 20);

            mockMvc.perform(get("/api/v1/admin/topics").param("status", "PUBLISHED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].slug").value("published"))
                    .andExpect(jsonPath("$.content[0].status").value("PUBLISHED"));
        }
    }

    @Nested
    @DisplayName("Дерево тем")
    class Tree {

        @Test
        @DisplayName("Отдаёт вложенное дерево с накопленным questionCount")
        void shouldReturnNestedTreeWithAccumulatedQuestionCount() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 20);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 30);
            insertQuestion(java, "q-java");
            insertQuestion(core, "q-core-1");
            insertQuestion(core, "q-core-2");
            insertQuestion(oop, "q-oop");

            mockMvc.perform(get("/api/v1/admin/topics/tree").param("status", "DRAFT"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].slug").value("java"))
                    .andExpect(jsonPath("$[0].questionCount").value(4))
                    .andExpect(jsonPath("$[0].children[0].slug").value("core"))
                    .andExpect(jsonPath("$[0].children[0].questionCount").value(3))
                    .andExpect(jsonPath("$[0].children[0].children[0].slug").value("oop"))
                    .andExpect(jsonPath("$[0].children[0].children[0].questionCount").value(1))
                    .andExpect(jsonPath("$[0].orphanReason").value("NONE"))
                    .andExpect(jsonPath("$[0].children[0].parentStatus").value("DRAFT"));
        }

        @Test
        @DisplayName("Отдаёт причину показа темы в корне при отфильтрованном родителе")
        void shouldExposeOrphanReasonForFilteredParent() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 20);
            insertTopic("oop", core, ContentStatus.PUBLISHED, 30);

            mockMvc.perform(get("/api/v1/admin/topics/tree").param("status", "PUBLISHED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].slug").value("oop"))
                    .andExpect(jsonPath("$[0].parentStatus").value("DRAFT"))
                    .andExpect(jsonPath("$[0].orphanReason").value("PARENT_FILTERED"));
        }
    }

    @Nested
    @DisplayName("Навигация администратора по темам")
    class Navigation {

        @Test
        @DisplayName("Дерево не обрезается пагинацией даже при большом числе тем")
        void shouldReturnLargeTreeWithoutPagination() throws Exception {
            for (int i = 0; i < 120; i++) {
                insertTopic("topic-" + i, null, ContentStatus.DRAFT, i);
            }

            mockMvc.perform(get("/api/v1/admin/topics/tree").param("status", "DRAFT"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(120)))
                    .andExpect(jsonPath("$[0].slug").value("topic-0"))
                    .andExpect(jsonPath("$[119].slug").value("topic-119"));
        }

        @Test
        @DisplayName("Дочерние темы доступны для перехода без пагинации")
        void shouldReturnAllChildrenForNavigation() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            for (int i = 0; i < 30; i++) {
                insertTopic("child-" + i, java, ContentStatus.DRAFT, i);
            }

            mockMvc.perform(get("/api/v1/admin/topics/{uuid}/children", java))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(30)))
                    .andExpect(jsonPath("$[0].slug").value("child-0"))
                    .andExpect(jsonPath("$[29].slug").value("child-29"));
        }

        @Test
        @DisplayName("В дереве навигации счётчик включает только вопросы поддерева")
        void shouldCountOnlySubtreeQuestions() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID kotlin = insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 30);

            insertQuestion(java, "java-q");
            insertQuestion(core, "core-q-1");
            insertQuestion(core, "core-q-2");
            insertQuestion(kotlin, "kotlin-q");

            mockMvc.perform(get("/api/v1/admin/topics/tree").param("status", "DRAFT"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].slug").value("java"))
                    .andExpect(jsonPath("$[0].questionCount").value(3))
                    .andExpect(jsonPath("$[1].slug").value("kotlin"))
                    .andExpect(jsonPath("$[1].questionCount").value(1));
        }

        @Test
        @DisplayName("Некорректный статус фильтра возвращает 400, а не SQL-ошибку")
        void shouldRejectInvalidStatusFilter() throws Exception {
            mockMvc.perform(get("/api/v1/admin/topics/tree")
                            .param("status", "PUBLISHED; DROP TABLE topic; --"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400));
        }
    }

    @Nested
    @DisplayName("Архивация и восстановление")
    class ArchiveRestore {

        @Test
        @DisplayName("Оценивает влияние, архивирует поддерево и восстанавливает всю операцию")
        void shouldExposeImpactArchiveAndRestoreWholeOperation() throws Exception {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 20);
            insertTopic("oop", core, ContentStatus.DRAFT, 30);
            insertQuestion(java, "q-java", ContentStatus.PUBLISHED);

            mockMvc.perform(get("/api/v1/admin/topics/{uuid}/archive-impact", java))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.publishedTopics").value(2))
                    .andExpect(jsonPath("$.publishedQuestions").value(1));

            mockMvc.perform(patch("/api/v1/admin/topics/{uuid}/archive", java))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.operationId").isNotEmpty())
                    .andExpect(jsonPath("$.archivedTopics").value(3))
                    .andExpect(jsonPath("$.hiddenPublishedQuestions").value(1));

            mockMvc.perform(patch("/api/v1/admin/topics/{uuid}/restore", core))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.restoredTopics").value(3))
                    .andExpect(jsonPath("$.demotedToDraft").value(0));

            mockMvc.perform(get("/api/v1/admin/topics/{uuid}", java))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("PUBLISHED"));
            mockMvc.perform(get("/api/v1/admin/topics/{uuid}", core))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("PUBLISHED"));
        }

        @Test
        @DisplayName("Возвращает 404 для оценки архивации несуществующей темы")
        void shouldReturnNotFoundForImpactOfMissingTopic() throws Exception {
            UUID missing = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/admin/topics/{uuid}/archive-impact", missing))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404));
        }

        @Test
        @DisplayName("Повторная архивация возвращает 409")
        void shouldReturnConflictForArchivedTopic() throws Exception {
            UUID archived = insertTopic("java", null, ContentStatus.ARCHIVED, 10);

            mockMvc.perform(patch("/api/v1/admin/topics/{uuid}/archive", archived))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409));
        }

        @Test
        @DisplayName("Создание темы под архивным родителем возвращает 409")
        void shouldReturnConflictWhenCreatingUnderArchivedParent() throws Exception {
            UUID archived = insertTopic("kotlin", null, ContentStatus.ARCHIVED, 10);

            String request = """
                    {
                      "slug": "core",
                      "name": "Core",
                      "parentUuid": "%s"
                    }
                    """.formatted(archived);

            mockMvc.perform(post("/api/v1/admin/topics")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.message", containsString("архивной")));
        }
    }

    @Nested
    @DisplayName("Коды ошибок API")
    class ErrorContract {

        @Test
        @DisplayName("Публикация не-черновика возвращает 409")
        void shouldReturnConflictWhenPublishingNonDraft() throws Exception {
            UUID published = insertTopic("java", null, ContentStatus.PUBLISHED, 10);

            mockMvc.perform(patch("/api/v1/admin/topics/{uuid}/publish", published))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }

        @Test
        @DisplayName("Запрос несуществующей темы возвращает 404")
        void shouldReturnNotFoundForMissingTopic() throws Exception {
            UUID missing = UUID.randomUUID();

            mockMvc.perform(get("/api/v1/admin/topics/{uuid}", missing))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.status").value(404))
                    .andExpect(jsonPath("$.message", containsString(missing.toString())));
        }

        @Test
        @DisplayName("Невалидный запрос создания возвращает 400 с указанием поля")
        void shouldReturnBadRequestForInvalidCreateRequest() throws Exception {
            String request = """
                    {
                      "slug": "",
                      "name": "Java"
                    }
                    """;

            mockMvc.perform(post("/api/v1/admin/topics")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(request))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.message", containsString("slug")));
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
                .param("Description for " + slug)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(sortOrder)
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private void insertQuestion(UUID topicUuid, String slug) {
        insertQuestion(topicUuid, slug, ContentStatus.DRAFT);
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
