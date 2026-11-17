package com.example.quiz.content.topic.repository;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.query.TopicDetailsView;
import com.example.quiz.content.topic.query.TopicListView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("PublicTopicQueryRepository")
class PublicTopicQueryRepositoryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private PublicTopicQueryRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Маппинг полей")
    class Mapping {

        @Test
        @DisplayName("Маппит все поля списка, включая null-ы")
        void shouldMapAllListFieldsIncludingNulls() {
            UUID uuid = UUID.fromString("11111111-1111-1111-1111-111111111111");

            insertTopic(uuid, "test-topic", "Test Topic", "Test Description",
                    null, ContentStatus.PUBLISHED, 50);

            List<TopicListView> result = repository.findPublished();

            assertThat(result).hasSize(1);
            assertThat(result.get(0))
                    .extracting(
                            TopicListView::uuid,
                            TopicListView::slug,
                            TopicListView::name,
                            TopicListView::description,
                            TopicListView::parentUuid,
                            TopicListView::status,
                            TopicListView::sortOrder,
                            TopicListView::questionCount)
                    .containsExactly(
                            uuid, "test-topic", "Test Topic", "Test Description",
                            null, "PUBLISHED", 50, 0L);
        }

        @Test
        @DisplayName("Маппит null description")
        void shouldMapNullDescription() {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);

            TopicListView topic = repository.findPublished().get(0);

            assertThat(topic.description()).isNull();
        }

        @Test
        @DisplayName("Маппит пустой description как пустую строку")
        void shouldMapEmptyDescriptionAsEmptyString() {
            insertTopic("java", "Java", "", ContentStatus.PUBLISHED, 10);

            TopicListView topic = repository.findPublished().get(0);

            assertThat(topic.description()).isEmpty();
        }

        @Test
        @DisplayName("Маппит parent_uuid для дочерней темы")
        void shouldMapParentUuidForChild() {
            UUID parent = insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);
            UUID child = insertTopic("collections", "Collections", null,
                    parent, ContentStatus.PUBLISHED, 20);

            TopicListView topic = repository.findPublished().stream()
                    .filter(t -> t.uuid().equals(child))
                    .findFirst()
                    .orElseThrow();

            assertThat(topic.parentUuid()).isEqualTo(parent);
        }

        @ParameterizedTest(name = "sort_order = {0}")
        @ValueSource(ints = {Integer.MIN_VALUE, 0, Integer.MAX_VALUE})
        @DisplayName("Корректно маппит граничные sort_order")
        void shouldMapBoundarySortOrder(int sortOrder) {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, sortOrder);

            TopicListView topic = repository.findPublished().get(0);

            assertThat(topic.sortOrder()).isEqualTo(sortOrder);
        }

        @Test
        @DisplayName("Маппит максимально допустимые name и description")
        void shouldMapMaxLengthTextFields() {
            String longName = "a".repeat(255);
            String longDescription = "x".repeat(10_000);

            insertTopic("long-topic", longName, longDescription, ContentStatus.PUBLISHED, 10);

            TopicListView topic = repository.findPublished().get(0);

            assertThat(topic.name()).hasSize(255);
            assertThat(topic.description()).hasSize(10_000);
        }
    }

    @Nested
    @DisplayName("Фильтрация по статусу")
    class StatusFiltering {

        @Test
        @DisplayName("Возвращает только PUBLISHED темы")
        void shouldReturnOnlyPublishedTopics() {
            insertTopic("published-1", "Published 1", null, ContentStatus.PUBLISHED, 10);
            insertTopic("draft-1", "Draft 1", null, ContentStatus.DRAFT, 20);
            insertTopic("published-2", "Published 2", null, ContentStatus.PUBLISHED, 30);
            insertTopic("archived-1", "Archived 1", null, ContentStatus.ARCHIVED, 40);

            List<TopicListView> result = repository.findPublished();

            assertThat(result).extracting(TopicListView::slug)
                    .containsExactly("published-1", "published-2");
        }

        @Test
        @DisplayName("Пустая БД → пустой список")
        void shouldReturnEmptyWhenNoTopics() {
            assertThat(repository.findPublished()).isEmpty();
        }

        @ParameterizedTest(name = "status = {0}")
        @EnumSource(value = ContentStatus.class, names = {"DRAFT", "ARCHIVED"})
        @DisplayName("Не возвращает темы с непубличным статусом")
        void shouldIgnoreNonPublishedStatuses(ContentStatus status) {
            insertTopic("hidden", "Hidden", null, status, 10);

            assertThat(repository.findPublished()).isEmpty();
        }
    }

    @Nested
    @DisplayName("Сортировка")
    class Sorting {

        @Test
        @DisplayName("Сортирует по возрастанию sort_order")
        void shouldSortBySortOrderAscending() {
            insertTopic("high", "High", null, ContentStatus.PUBLISHED, 100);
            insertTopic("low", "Low", null, ContentStatus.PUBLISHED, 10);
            insertTopic("mid", "Mid", null, ContentStatus.PUBLISHED, 50);

            List<TopicListView> result = repository.findPublished();

            assertThat(result).extracting(TopicListView::slug)
                    .containsExactly("low", "mid", "high");
        }

        @Test
        @DisplayName("При равном sort_order сортирует по uuid")
        void shouldTiebreakByUuidWhenSortOrderIsEqual() {
            UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
            UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
            UUID third = UUID.fromString("00000000-0000-0000-0000-000000000003");

            insertTopic(third, "c", "C", "Description", null, ContentStatus.PUBLISHED, 10);
            insertTopic(first, "a", "A", "Description", null, ContentStatus.PUBLISHED, 10);
            insertTopic(second, "b", "B", "Description", null, ContentStatus.PUBLISHED, 10);

            List<UUID> uuids = repository.findPublished().stream()
                    .map(TopicListView::uuid)
                    .toList();

            assertThat(uuids).containsExactly(first, second, third);
        }

        @Test
        @DisplayName("Корректно сортирует граничные sort_order")
        void shouldSortBoundarySortOrder() {
            insertTopic("max", "Max", null, ContentStatus.PUBLISHED, Integer.MAX_VALUE);
            insertTopic("min", "Min", null, ContentStatus.PUBLISHED, Integer.MIN_VALUE);
            insertTopic("zero", "Zero", null, ContentStatus.PUBLISHED, 0);

            List<TopicListView> result = repository.findPublished();

            assertThat(result).extracting(TopicListView::slug)
                    .containsExactly("min", "zero", "max");
        }
    }

    @Nested
    @DisplayName("Поиск опубликованной темы по slug")
    class FindPublishedBySlug {

        @Test
        @DisplayName("Находит тему и маппит все поля")
        void shouldFindAndMapAllFields() {
            UUID uuid = UUID.fromString("22222222-2222-2222-2222-222222222222");
            UUID parent = UUID.fromString("33333333-3333-3333-3333-333333333333");

            insertTopic(parent, "java", "Java", null, null,
                    ContentStatus.PUBLISHED, 10);
            insertTopic(uuid, "collections", "Collections", "Collections description",
                    parent, ContentStatus.PUBLISHED, 20);

            Optional<TopicDetailsView> result = repository.findPublishedBySlug("collections");

            assertThat(result).isPresent();
            assertThat(result.get())
                    .extracting(
                            TopicDetailsView::uuid,
                            TopicDetailsView::slug,
                            TopicDetailsView::name,
                            TopicDetailsView::description,
                            TopicDetailsView::parentUuid,
                            TopicDetailsView::status,
                            TopicDetailsView::sortOrder,
                            TopicDetailsView::questionCount)
                    .containsExactly(
                            uuid, "collections", "Collections", "Collections description",
                            parent, "PUBLISHED", 20, 0L);
        }

        @ParameterizedTest(name = "status = {0}")
        @EnumSource(value = ContentStatus.class, names = {"DRAFT", "ARCHIVED"})
        @DisplayName("Не находит тему с непубличным статусом")
        void shouldReturnEmptyForNonPublishedStatus(ContentStatus status) {
            insertTopic("hidden", "Hidden", null, status, 10);

            assertThat(repository.findPublishedBySlug("hidden")).isEmpty();
        }

        @Test
        @DisplayName("Возвращает пустой Optional для неизвестного slug")
        void shouldReturnEmptyForUnknownSlug() {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);

            assertThat(repository.findPublishedBySlug("kotlin")).isEmpty();
        }

        @Test
        @DisplayName("Возвращает пустой Optional для пустого slug")
        void shouldReturnEmptyForEmptySlug() {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);

            assertThat(repository.findPublishedBySlug("")).isEmpty();
        }

        @Test
        @DisplayName("Сравнивает slug с учётом регистра")
        void shouldMatchSlugCaseSensitively() {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);

            assertThat(repository.findPublishedBySlug("Java")).isEmpty();
            assertThat(repository.findPublishedBySlug("java")).isPresent();
        }

        @Test
        @DisplayName("Находит только точное совпадение slug")
        void shouldMatchSlugExactly() {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);
            insertTopic("java-core", "Java Core", null, ContentStatus.PUBLISHED, 20);

            assertThat(repository.findPublishedBySlug("java"))
                    .get()
                    .extracting(TopicDetailsView::name)
                    .isEqualTo("Java");
        }

        @Test
        @DisplayName("Корректно обрабатывает спецсимволы в slug")
        void shouldFindSlugWithSpecialChars() {
            String slug = "java-core_oop-concepts-123";

            insertTopic(slug, "Java Core OOP", null, ContentStatus.PUBLISHED, 10);

            assertThat(repository.findPublishedBySlug(slug))
                    .get()
                    .extracting(TopicDetailsView::slug)
                    .isEqualTo(slug);
        }

        @Test
        @DisplayName("Возвращает максимально длинные name и description")
        void shouldReturnMaxLengthTextFields() {
            String longName = "a".repeat(255);
            String longDescription = "x".repeat(10_000);

            insertTopic("long-topic", longName, longDescription, ContentStatus.PUBLISHED, 10);

            Optional<TopicDetailsView> result = repository.findPublishedBySlug("long-topic");

            assertThat(result).isPresent();
            assertThat(result.get().name()).hasSize(255);
            assertThat(result.get().description()).hasSize(10_000);
        }

        @Test
        @DisplayName("Маппит null description")
        void shouldMapNullDescription() {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);

            TopicDetailsView topic = repository.findPublishedBySlug("java").orElseThrow();

            assertThat(topic.description()).isNull();
        }
    }

    @Nested
    @DisplayName("Счётчик вопросов для навигации")
    class QuestionCount {

        @Test
        @DisplayName("Считает только опубликованные вопросы непосредственно в теме")
        void shouldCountOnlyPublishedQuestionsDirectlyInTopic() {
            UUID java = insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", "Core", null, ContentStatus.PUBLISHED, 20);

            insertQuestion(java, "java-1", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-2", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-draft", ContentStatus.DRAFT);
            insertQuestion(core, "core-1", ContentStatus.PUBLISHED);

            List<TopicListView> topics = repository.findPublished();

            assertThat(topics).filteredOn(topic -> topic.slug().equals("java"))
                    .singleElement()
                    .extracting(TopicListView::questionCount)
                    .isEqualTo(2L);
            assertThat(topics).filteredOn(topic -> topic.slug().equals("core"))
                    .singleElement()
                    .extracting(TopicListView::questionCount)
                    .isEqualTo(1L);
        }

        @Test
        @DisplayName("Возвращает 0 для темы без вопросов")
        void shouldReturnZeroForTopicWithoutQuestions() {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);

            assertThat(repository.findPublished().get(0).questionCount()).isZero();
        }

        @Test
        @DisplayName("Не суммирует вопросы дочерних тем в счётчик родителя")
        void shouldNotAccumulateChildQuestionsIntoParent() {
            UUID parent = insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);
            UUID child = insertTopic("core", "Core", null, parent, ContentStatus.PUBLISHED, 20);

            insertQuestion(parent, "java-1", ContentStatus.PUBLISHED);
            insertQuestion(child, "core-1", ContentStatus.PUBLISHED);
            insertQuestion(child, "core-2", ContentStatus.PUBLISHED);

            List<TopicListView> topics = repository.findPublished();

            assertThat(topics).filteredOn(topic -> topic.slug().equals("java"))
                    .singleElement()
                    .extracting(TopicListView::questionCount)
                    .isEqualTo(1L);
            assertThat(topics).filteredOn(topic -> topic.slug().equals("core"))
                    .singleElement()
                    .extracting(TopicListView::questionCount)
                    .isEqualTo(2L);
        }

        @Test
        @DisplayName("Считает опубликованные вопросы в деталях темы")
        void shouldCountQuestionsInTopicDetails() {
            UUID java = insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);

            insertQuestion(java, "java-1", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-2", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-archived", ContentStatus.ARCHIVED);

            TopicDetailsView details = repository.findPublishedBySlug("java").orElseThrow();

            assertThat(details.questionCount()).isEqualTo(2L);
        }

        @Test
        @DisplayName("Счётчик считается в SQL-запросе и не зависит от количества тем")
        void shouldReturnCountsForManyTopicsInOneCall() {
            for (int i = 0; i < 25; i++) {
                UUID topic = insertTopic("topic-" + i, "Topic " + i, null,
                        ContentStatus.PUBLISHED, i);
                insertQuestion(topic, "question-" + i, ContentStatus.PUBLISHED);
            }

            List<TopicListView> topics = repository.findPublished();

            assertThat(topics).hasSize(25);
            assertThat(topics).extracting(TopicListView::questionCount).containsOnly(1L);
        }
    }

    @Nested
    @DisplayName("Защита от SQL-инъекций")
    class SqlInjection {

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java' OR '1'='1' --",
                "java'; DROP TABLE topic; --",
                "java' UNION SELECT uuid, slug FROM topic --",
                "'; SELECT pg_sleep(5); --"
        })
        @DisplayName("Не выполняет SQL из slug и не раскрывает данные")
        void shouldTreatSlugAsData(String payload) {
            insertTopic("java", "Java", null, ContentStatus.PUBLISHED, 10);
            insertTopic("kotlin", "Kotlin", null, ContentStatus.PUBLISHED, 20);

            assertThat(repository.findPublishedBySlug(payload)).isEmpty();

            // таблица и данные не повреждены
            assertThat(repository.findPublished()).extracting(TopicListView::slug)
                    .containsExactly("java", "kotlin");
        }

        @Test
        @DisplayName("Спецсимволы SQL сохраняются как обычный текст")
        void shouldStoreAndReturnSqlSpecialCharactersAsPlainText() {
            String weirdSlug = "topic-with-quotes";
            String weirdName = "Robert'); DROP TABLE topic; --";

            insertTopic(weirdSlug, weirdName, "O'Reilly", ContentStatus.PUBLISHED, 10);

            TopicDetailsView details = repository.findPublishedBySlug(weirdSlug).orElseThrow();

            assertThat(details.name()).isEqualTo(weirdName);
            assertThat(details.description()).isEqualTo("O'Reilly");
        }
    }

    @Nested
    @DisplayName("Навигация без пагинации")
    class NavigationWithoutPagination {

        @Test
        @DisplayName("Возвращает все опубликованные темы одним списком")
        void shouldReturnAllPublishedTopicsWithoutPagination() {
            for (int i = 0; i < 120; i++) {
                insertTopic("topic-" + i, "Topic " + i, null, ContentStatus.PUBLISHED, i);
            }

            List<TopicListView> topics = repository.findPublished();

            assertThat(topics).hasSize(120);
            assertThat(topics.get(0).slug()).isEqualTo("topic-0");
            assertThat(topics.get(119).slug()).isEqualTo("topic-119");
        }

        @Test
        @DisplayName("Скрывает черновики и архив из навигации")
        void shouldHideNonPublishedTopicsFromNavigation() {
            insertTopic("published", "Published", null, ContentStatus.PUBLISHED, 10);
            insertTopic("draft", "Draft", null, ContentStatus.DRAFT, 20);
            insertTopic("archived", "Archived", null, ContentStatus.ARCHIVED, 30);

            assertThat(repository.findPublished()).extracting(TopicListView::slug)
                    .containsExactly("published");
        }
    }

    private UUID insertTopic(String slug, String name, String description,
                             ContentStatus status, int sortOrder) {
        return insertTopic(UUID.randomUUID(), slug, name, description,
                null, status, sortOrder);
    }

    private UUID insertTopic(String slug, String name, String description, UUID parentUuid,
                             ContentStatus status, int sortOrder) {
        return insertTopic(UUID.randomUUID(), slug, name, description, parentUuid, status, sortOrder);
    }

    private UUID insertTopic(UUID uuid, String slug, String name, String description, UUID parentUuid,
                             ContentStatus status, int sortOrder) {
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, CAST(? AS UUID), ?, ?, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param(name)
                .param(description)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(sortOrder)
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private UUID insertQuestion(UUID topicUuid, String slug, ContentStatus status) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, question_type,
                                              level_id, status, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, 'FREE_TEXT',
                                1, ?, ?, ?, NULL)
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
