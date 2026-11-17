package com.example.quiz.content.topic.repository;

import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.query.AdminTopicListView;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("AdminTopicQueryRepository")
class AdminTopicQueryRepositoryTest {

    @Autowired
    private AdminTopicQueryRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Маппинг полей")
    class Mapping {

        @Test
        @DisplayName("Маппит все поля, включая null-ы")
        void shouldMapAllFieldsIncludingNulls() {
            UUID uuid = UUID.fromString("11111111-1111-1111-1111-111111111111");
            Timestamp createdAt = Timestamp.from(Instant.parse("2026-01-01T10:00:00Z"));
            Timestamp updatedAt = Timestamp.from(Instant.parse("2026-01-02T10:00:00Z"));

            insertRaw(uuid, "test-topic", "Test Topic", "Test Description",
                    null, ContentStatus.DRAFT, 50,
                    createdAt, updatedAt, null);

            List<AdminTopicListView> result = repository.find(null, 0, 20, SortDirection.ASC);

            assertThat(result).hasSize(1);
            assertThat(result.get(0))
                    .extracting(
                            AdminTopicListView::uuid,
                            AdminTopicListView::slug,
                            AdminTopicListView::name,
                            AdminTopicListView::description,
                            AdminTopicListView::parentUuid,
                            AdminTopicListView::status,
                            AdminTopicListView::sortOrder,
                            AdminTopicListView::createdAt,
                            AdminTopicListView::updatedAt,
                            AdminTopicListView::publishedAt)
                    .containsExactly(
                            uuid, "test-topic", "Test Topic", "Test Description", null,
                            ContentStatus.DRAFT, 50,
                            createdAt.toInstant(), updatedAt.toInstant(), null);
        }

        @Test
        @DisplayName("Маппит published_at, если он задан")
        void shouldMapPublishedAtWhenNotNull() {
            UUID uuid = UUID.fromString("22222222-2222-2222-2222-222222222222");
            Timestamp now = Timestamp.from(Instant.parse("2026-01-01T10:00:00Z"));
            Timestamp publishedAt = Timestamp.from(Instant.parse("2026-01-03T12:00:00Z"));

            insertRaw(uuid, "pub", "Pub", "Desc", null,
                    ContentStatus.PUBLISHED, 10, now, now, publishedAt);

            AdminTopicListView topic = repository.find(null, 0, 20, SortDirection.ASC).get(0);

            assertThat(topic.publishedAt()).isEqualTo(publishedAt.toInstant());
        }

        @Test
        @DisplayName("Маппит null description")
        void shouldMapNullDescription() {
            createTopic("java", "Java", null, null, ContentStatus.DRAFT, 10);

            AdminTopicListView topic = repository.find(null, 0, 20, SortDirection.ASC).get(0);

            assertThat(topic.description()).isNull();
        }

        @Test
        @DisplayName("Маппит пустой description как пустую строку")
        void shouldMapEmptyDescriptionAsEmptyString() {
            createTopic("java", "Java", null, "", ContentStatus.DRAFT, 10);

            AdminTopicListView topic = repository.find(null, 0, 20, SortDirection.ASC).get(0);

            assertThat(topic.description()).isEmpty();
        }

        @Test
        @DisplayName("Маппит null parent_uuid для корневой темы")
        void shouldMapNullParentUuidForRoot() {
            createTopic("java", "Java", null, "Desc", ContentStatus.DRAFT, 10);

            AdminTopicListView topic = repository.find(null, 0, 20, SortDirection.ASC).get(0);

            assertThat(topic.parentUuid()).isNull();
        }

        @Test
        @DisplayName("Маппит parent_uuid, если он задан")
        void shouldMapParentUuidWhenNotNull() {
            UUID parent = UUID.fromString("33333333-3333-3333-3333-333333333333");
            UUID child = UUID.fromString("44444444-4444-4444-4444-444444444444");
            createTopicWithUuid("parent", "Parent", parent, null, "D", ContentStatus.DRAFT, 10);
            createTopicWithUuid("child", "Child", child, parent, "D", ContentStatus.DRAFT, 20);

            AdminTopicListView topic = repository.find(null, 0, 20, SortDirection.ASC).stream()
                    .filter(t -> t.uuid().equals(child))
                    .findFirst().orElseThrow();

            assertThat(topic.parentUuid()).isEqualTo(parent);
        }
    }

    @Nested
    @DisplayName("Сортировка по sort_order")
    class Sorting {

        @Test
        @DisplayName("ASC — по возрастанию sort_order")
        void shouldSortAscBySortOrder() {
            createTopic("java", "Java", null, ContentStatus.DRAFT, 10);
            createTopic("kotlin", "Kotlin", null, ContentStatus.DRAFT, 20);
            createTopic("sql", "SQL", null, ContentStatus.DRAFT, 30);

            List<AdminTopicListView> result = repository.find(null, 0, 20, SortDirection.ASC);

            assertThat(result).extracting(AdminTopicListView::slug)
                    .containsExactly("java", "kotlin", "sql");
        }

        @Test
        @DisplayName("DESC — по убыванию sort_order")
        void shouldSortDescBySortOrder() {
            createTopic("java", "Java", null, ContentStatus.DRAFT, 10);
            createTopic("kotlin", "Kotlin", null, ContentStatus.DRAFT, 20);
            createTopic("sql", "SQL", null, ContentStatus.DRAFT, 30);

            List<AdminTopicListView> result = repository.find(null, 0, 20, SortDirection.DESC);

            assertThat(result).extracting(AdminTopicListView::slug)
                    .containsExactly("sql", "kotlin", "java");
        }

        @ParameterizedTest(name = "sort_order = {0}")
        @ValueSource(ints = {Integer.MIN_VALUE, 0, Integer.MAX_VALUE})
        @DisplayName("Корректно работает с граничными sort_order")
        void shouldHandleBoundarySortOrder(int sortOrder) {
            createTopic("java", "Java", null, ContentStatus.DRAFT, sortOrder);

            AdminTopicListView topic = repository.find(null, 0, 20, SortDirection.ASC).get(0);

            assertThat(topic.sortOrder()).isEqualTo(sortOrder);
        }
    }

    @Nested
    @DisplayName("Tiebreaker по uuid при равных sort_order")
    class UuidTiebreaker {

        @Test
        @DisplayName("ASC — uuid по возрастанию")
        void shouldTiebreakUuidAsc() {
            UUID a = UUID.fromString("00000000-0000-0000-0000-000000000001");
            UUID b = UUID.fromString("00000000-0000-0000-0000-000000000002");
            UUID c = UUID.fromString("00000000-0000-0000-0000-000000000003");

            createTopicWithUuid("a", "A", a, null, "D", ContentStatus.DRAFT, 10);
            createTopicWithUuid("b", "B", b, null, "D", ContentStatus.DRAFT, 10);
            createTopicWithUuid("c", "C", c, null, "D", ContentStatus.DRAFT, 10);

            List<UUID> uuids = repository.find(null, 0, 20, SortDirection.ASC).stream()
                    .map(AdminTopicListView::uuid)
                    .toList();

            assertThat(uuids).containsExactly(a, b, c);
        }

        @Test
        @DisplayName("DESC — uuid по убыванию")
        void shouldTiebreakUuidDesc() {
            UUID a = UUID.fromString("00000000-0000-0000-0000-000000000001");
            UUID b = UUID.fromString("00000000-0000-0000-0000-000000000002");
            UUID c = UUID.fromString("00000000-0000-0000-0000-000000000003");

            createTopicWithUuid("a", "A", a, null, "D", ContentStatus.DRAFT, 10);
            createTopicWithUuid("b", "B", b, null, "D", ContentStatus.DRAFT, 10);
            createTopicWithUuid("c", "C", c, null, "D", ContentStatus.DRAFT, 10);

            List<UUID> uuids = repository.find(null, 0, 20, SortDirection.DESC).stream()
                    .map(AdminTopicListView::uuid)
                    .toList();

            assertThat(uuids).containsExactly(c, b, a);
        }

        @Test
        @DisplayName("Сортировка детерминирована между вызовами (стабильный total order)")
        void shouldReturnStableTotalOrderAcrossCalls() {
            for (int i = 0; i < 20; i++) {
                createTopic("topic-" + i, "Topic " + i, null, "D", ContentStatus.DRAFT, 10);
            }

            List<UUID> first = repository.find(null, 0, 100, SortDirection.ASC).stream()
                    .map(AdminTopicListView::uuid)
                    .toList();
            List<UUID> second = repository.find(null, 0, 100, SortDirection.ASC).stream()
                    .map(AdminTopicListView::uuid)
                    .toList();

            assertThat(first).containsExactlyElementsOf(second);
            assertThat(first).doesNotHaveDuplicates();
        }
    }

    @Nested
    @DisplayName("Пагинация")
    class Pagination {

        @Test
        @DisplayName("Возвращает ровно size записей на первой странице")
        void shouldReturnSizeRecordsOnFirstPage() {
            createTopic("java", "Java", null, ContentStatus.DRAFT, 10);
            createTopic("kotlin", "Kotlin", null, ContentStatus.DRAFT, 20);
            createTopic("sql", "SQL", null, ContentStatus.DRAFT, 30);
            createTopic("gradle", "Gradle", null, ContentStatus.DRAFT, 40);

            List<AdminTopicListView> page1 = repository.find(null, 0, 2, SortDirection.ASC);
            List<AdminTopicListView> page2 = repository.find(null, 2, 2, SortDirection.ASC);

            assertThat(page1).extracting(AdminTopicListView::slug)
                    .containsExactly("java", "kotlin");
            assertThat(page2).extracting(AdminTopicListView::slug)
                    .containsExactly("sql", "gradle");
        }

        @Test
        @DisplayName("Последняя страница короче size")
        void shouldReturnShorterLastPage() {
            for (int i = 0; i < 150; i++) {
                createTopic("topic-" + i, "Topic " + i, null, "D", ContentStatus.DRAFT, i);
            }

            List<AdminTopicListView> page = repository.find(null, 0, 100, SortDirection.ASC);
            List<AdminTopicListView> nextPage = repository.find(null, 100, 100, SortDirection.ASC);

            assertThat(page).hasSize(100);
            assertThat(nextPage).hasSize(50);
        }

        @Test
        @DisplayName("Следующая страница не пересекается с текущей")
        void shouldNotOverlapAdjacentPages() {
            createTopic("a", "A", null, "D", ContentStatus.DRAFT, 10);
            createTopic("b", "B", null, "D", ContentStatus.DRAFT, 20);
            createTopic("c", "C", null, "D", ContentStatus.DRAFT, 30);

            List<UUID> page1 = repository.find(null, 0, 1, SortDirection.ASC).stream()
                    .map(AdminTopicListView::uuid).toList();
            List<UUID> page2 = repository.find(null, 1, 1, SortDirection.ASC).stream()
                    .map(AdminTopicListView::uuid).toList();

            assertThat(page1).hasSize(1);
            assertThat(page2).hasSize(1);
            assertThat(page1).doesNotContainAnyElementsOf(page2);
        }

        @Test
        @DisplayName("Страница за пределами данных пуста")
        void shouldReturnEmptyForPageBeyondLastPage() {
            for (int i = 0; i < 10; i++) {
                createTopic("topic-" + i, "Topic " + i, null, "D", ContentStatus.DRAFT, i);
            }

            List<AdminTopicListView> page = repository.find(null, 1000, 10, SortDirection.ASC);

            assertThat(page).isEmpty();
        }

        @ParameterizedTest(name = "offset = {0}")
        @ValueSource(longs = {-1, -10, Integer.MIN_VALUE})
        @DisplayName("Отрицательный offset → пустой результат")
        void shouldReturnEmptyForNegativePage(long offset) {
            createTopic("java", "Java", null, "D", ContentStatus.DRAFT, 10);

            assertThat(repository.find(null, offset, 10, SortDirection.ASC)).isEmpty();
        }

        @ParameterizedTest(name = "size = {0}")
        @ValueSource(ints = {0, -1, -10})
        @DisplayName("Неположительный size → пустой результат")
        void shouldReturnEmptyForNonPositiveSize(int size) {
            createTopic("java", "Java", null, "D", ContentStatus.DRAFT, 10);

            assertThat(repository.find(null, 0, size, SortDirection.ASC)).isEmpty();
        }

        @Test
        @DisplayName("size=1 даёт ровно одну запись")
        void shouldReturnExactlyOneRecordForSizeOne() {
            for (int i = 0; i < 5; i++) {
                createTopic("topic-" + i, "Topic " + i, null, "D", ContentStatus.DRAFT, i);
            }

            assertThat(repository.find(null, 0, 1, SortDirection.ASC)).hasSize(1);
        }

        @Test
        @DisplayName("При равных sort_order страницы не теряют и не дублируют записи")
        void shouldNotLoseOrDuplicateRecordsWhenTies() {
            // 4 темы с одинаковым sort_order, 2 страницы по 2
            createTopic("a", "A", null, "D", ContentStatus.DRAFT, 10);
            createTopic("b", "B", null, "D", ContentStatus.DRAFT, 10);
            createTopic("c", "C", null, "D", ContentStatus.DRAFT, 10);
            createTopic("d", "D", null, "D", ContentStatus.DRAFT, 10);

            List<UUID> p1 = repository.find(null, 0, 2, SortDirection.ASC).stream()
                    .map(AdminTopicListView::uuid).toList();
            List<UUID> p2 = repository.find(null, 2, 2, SortDirection.ASC).stream()
                    .map(AdminTopicListView::uuid).toList();

            assertThat(p1).hasSize(2);
            assertThat(p2).hasSize(2);
            assertThat(p1).doesNotContainAnyElementsOf(p2);

            java.util.Set<UUID> union = new java.util.HashSet<>(p1);
            union.addAll(p2);
            assertThat(union).hasSize(4);
        }
    }

    @Nested
    @DisplayName("Фильтрация по статусу")
    class StatusFiltering {

        @ParameterizedTest(name = "status = {0}")
        @EnumSource(ContentStatus.class)
        @DisplayName("Возвращает только темы указанного статуса")
        void shouldFilterByStatus(ContentStatus status) {
            createTopic("draft", "Draft", null, "D", ContentStatus.DRAFT, 10);
            createTopic("published", "Published", null, "D", ContentStatus.PUBLISHED, 20);
            createTopic("archived", "Archived", null, "D", ContentStatus.ARCHIVED, 30);

            List<AdminTopicListView> result = repository.find(status, 0, 20, SortDirection.ASC);

            assertThat(result).hasSize(1);
            assertThat(result).extracting(AdminTopicListView::status).containsOnly(status);
        }
    }

    @Nested
    @DisplayName("Пустой результат")
    class EmptyResult {

        @Test
        @DisplayName("Пустая БД → пустой список")
        void shouldReturnEmptyWhenNoTopics() {
            List<AdminTopicListView> result = repository.find(null, 0, 20, SortDirection.ASC);

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Нет тем с указанным статусом → пустой список")
        void shouldReturnEmptyWhenNoTopicsWithStatus() {
            createTopic("draft", "Draft", null, "D", ContentStatus.DRAFT, 10);

            List<AdminTopicListView> result = repository.find(ContentStatus.ARCHIVED, 0, 20, SortDirection.ASC);

            assertThat(result).isEmpty();
        }
    }

    private void createTopic(String slug, String name, UUID parentUuid,
                             ContentStatus status, int sortOrder) {
        createTopic(slug, name, parentUuid, "Description for " + name, status, sortOrder);
    }

    private void createTopic(String slug, String name, UUID parentUuid, String description,
                             ContentStatus status, int sortOrder) {
        Timestamp now = Timestamp.from(Instant.now());

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (gen_random_uuid(), ?, ?, ?, CAST(? AS UUID), ?, ?, ?, ?, NULL)
                        """)
                .param(slug)
                .param(name)
                .param(description)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(sortOrder)
                .param(now)
                .param(now)
                .update();
    }

    private void createTopicWithUuid(String slug, String name, UUID uuid, UUID parentUuid,
                                     String description, ContentStatus status, int sortOrder) {
        Timestamp now = Timestamp.from(Instant.now());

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
    }

    /** Полностью контролируемая вставка — все поля, включая published_at. */
    private void insertRaw(UUID uuid, String slug, String name, String description,
                           UUID parentUuid, ContentStatus status, int sortOrder,
                           Timestamp createdAt, Timestamp updatedAt, Timestamp publishedAt) {
        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, CAST(? AS UUID), ?, ?, ?, ?, ?)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param(name)
                .param(description)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(sortOrder)
                .param(createdAt)
                .param(updatedAt)
                .param(publishedAt)
                .update();
    }
}