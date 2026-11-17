package com.example.quiz.content.topic.repository;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("JpaTopicRepository")
class JpaTopicRepositoryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant PUBLISHED_AT = Instant.parse("2026-01-05T12:00:00Z");

    @Autowired
    private JpaTopicRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private EntityManager entityManager;

    @Nested
    @DisplayName("Сохранение и чтение")
    class Persistence {

        @Test
        @DisplayName("Сохраняет и читает все поля темы")
        void shouldSaveAndReadAllFields() {
            Topic topic = newRootTopic("java", "Java");
            topic.setDescription("Java description");
            topic.setStatus(ContentStatus.PUBLISHED);
            topic.setSortOrder(42);
            topic.setPublishedAt(PUBLISHED_AT);

            Topic saved = persist(topic);

            Optional<Topic> found = repository.findById(saved.getUuid());

            assertThat(found).isPresent();
            assertThat(found.get())
                    .extracting(
                            Topic::getUuid,
                            Topic::getSlug,
                            Topic::getName,
                            Topic::getDescription,
                            Topic::getParentUuid,
                            Topic::getStatus,
                            Topic::getSortOrder,
                            Topic::getCreatedAt,
                            Topic::getUpdatedAt,
                            Topic::getPublishedAt)
                    .containsExactly(
                            saved.getUuid(), "java", "Java", "Java description",
                            null, ContentStatus.PUBLISHED, 42,
                            FIXED_NOW, FIXED_NOW, PUBLISHED_AT);
        }

        @Test
        @DisplayName("Генерирует UUID при сохранении")
        void shouldGenerateUuidOnSave() {
            Topic saved = persist(newRootTopic("java", "Java"));

            assertThat(saved.getUuid()).isNotNull();
            assertThat(repository.findById(saved.getUuid())).isPresent();
        }

        @Test
        @DisplayName("Сохраняет null в необязательных полях")
        void shouldPersistNullOptionalFields() {
            Topic topic = newRootTopic("java", "Java");
            topic.setDescription(null);
            topic.setPublishedAt(null);

            Topic saved = persist(topic);
            Topic found = repository.findById(saved.getUuid()).orElseThrow();

            assertThat(found.getDescription()).isNull();
            assertThat(found.getParentUuid()).isNull();
            assertThat(found.getPublishedAt()).isNull();
        }

        @Test
        @DisplayName("Сохраняет parent_uuid дочерней темы")
        void shouldPersistParentRelation() {
            Topic parent = persist(newRootTopic("java", "Java"));
            Topic child = persist(newChildTopic(parent, "core", "Core"));

            Topic found = repository.findById(child.getUuid()).orElseThrow();

            assertThat(found.getParentUuid()).isEqualTo(parent.getUuid());
        }

        @Test
        @DisplayName("Обновляет существующую тему")
        void shouldUpdateExistingTopic() {
            Topic saved = persist(newRootTopic("java", "Java"));

            Topic loaded = repository.findById(saved.getUuid()).orElseThrow();
            loaded.setName("Java Updated");
            loaded.setDescription("Updated description");
            loaded.setStatus(ContentStatus.ARCHIVED);
            loaded.setSortOrder(99);
            loaded.setUpdatedAt(PUBLISHED_AT);
            repository.saveAndFlush(loaded);
            entityManager.clear();

            Topic updated = repository.findById(saved.getUuid()).orElseThrow();

            assertThat(updated.getName()).isEqualTo("Java Updated");
            assertThat(updated.getDescription()).isEqualTo("Updated description");
            assertThat(updated.getStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(updated.getSortOrder()).isEqualTo(99);
            assertThat(updated.getUpdatedAt()).isEqualTo(PUBLISHED_AT);
        }

        @Test
        @DisplayName("Не сохраняет дубликат slug")
        void shouldRejectDuplicateSlug() {
            persist(newRootTopic("java", "Java"));

            Topic duplicate = newRootTopic("java", "Java Duplicate");

            assertThatThrownBy(() -> repository.saveAndFlush(duplicate))
                    .isInstanceOf(DataIntegrityViolationException.class);
        }

        @Test
        @DisplayName("Не позволяет теме быть собственным родителем")
        void shouldRejectSelfParent() {
            Topic saved = persist(newRootTopic("java", "Java"));

            assertThatThrownBy(() -> jdbcClient.sql(
                            "UPDATE topic SET parent_uuid = uuid WHERE uuid = CAST(? AS UUID)")
                    .param(saved.getUuid().toString())
                    .update())
                    .isInstanceOf(DataIntegrityViolationException.class);
        }
    }

    @Nested
    @DisplayName("Поиск по slug")
    class FindBySlug {

        @Test
        @DisplayName("Находит тему по slug")
        void shouldFindBySlug() {
            Topic saved = persist(newRootTopic("java", "Java"));

            Optional<Topic> found = repository.findBySlug("java");

            assertThat(found).isPresent();
            assertThat(found.get().getUuid()).isEqualTo(saved.getUuid());
        }

        @Test
        @DisplayName("Возвращает пустой Optional для неизвестного slug")
        void shouldReturnEmptyForUnknownSlug() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findBySlug("kotlin")).isEmpty();
        }

        @Test
        @DisplayName("Сравнивает slug с учётом регистра")
        void shouldMatchSlugCaseSensitively() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findBySlug("Java")).isEmpty();
            assertThat(repository.findBySlug("java")).isPresent();
        }

        @Test
        @DisplayName("Возвращает пустой Optional для пустого slug")
        void shouldReturnEmptyForEmptySlug() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findBySlug("")).isEmpty();
        }

        @Test
        @DisplayName("Находит только точное совпадение slug")
        void shouldMatchSlugExactly() {
            persist(newRootTopic("java", "Java"));
            persist(newRootTopic("java-core", "Java Core"));

            Topic found = repository.findBySlug("java").orElseThrow();

            assertThat(found.getName()).isEqualTo("Java");
        }

        @Test
        @DisplayName("Корректно обрабатывает спецсимволы в slug")
        void shouldFindSlugWithSpecialChars() {
            String slug = "java-core_oop-concepts-123";
            persist(newRootTopic(slug, "Java Core OOP"));

            assertThat(repository.findBySlug(slug))
                    .get()
                    .extracting(Topic::getSlug)
                    .isEqualTo(slug);
        }

        @Test
        @DisplayName("UUID по slug возвращается без загрузки сущности")
        void shouldFindUuidBySlug() {
            Topic saved = persist(newRootTopic("java", "Java"));

            assertThat(repository.findUuidBySlug("java")).contains(saved.getUuid());
        }

        @Test
        @DisplayName("UUID по неизвестному slug отсутствует")
        void shouldReturnEmptyUuidForUnknownSlug() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findUuidBySlug("kotlin")).isEmpty();
        }
    }

    @Nested
    @DisplayName("Проверка существования по slug")
    class ExistsBySlug {

        @Test
        @DisplayName("Возвращает true для существующего slug")
        void shouldReturnTrueForExistingSlug() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.existsBySlug("java")).isTrue();
        }

        @Test
        @DisplayName("Возвращает false для отсутствующего slug")
        void shouldReturnFalseForMissingSlug() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.existsBySlug("kotlin")).isFalse();
        }

        @Test
        @DisplayName("Сравнивает slug с учётом регистра")
        void shouldMatchSlugCaseSensitively() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.existsBySlug("Java")).isFalse();
            assertThat(repository.existsBySlug("java")).isTrue();
        }

        @Test
        @DisplayName("Возвращает false для пустого slug")
        void shouldReturnFalseForEmptySlug() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.existsBySlug("")).isFalse();
        }
    }

    @Nested
    @DisplayName("Поиск существующих slug")
    class FindExistingSlugs {

        @Test
        @DisplayName("Возвращает только существующие slug")
        void shouldReturnOnlyExistingSlugs() {
            persist(newRootTopic("java", "Java"));
            persist(newRootTopic("kotlin", "Kotlin"));

            Set<String> result = repository.findExistingSlugs(
                    List.of("java", "kotlin", "sql", "scala"));

            assertThat(result).containsExactlyInAnyOrder("java", "kotlin");
        }

        @Test
        @DisplayName("Возвращает все запрошенные slug, если все существуют")
        void shouldReturnAllRequestedSlugs() {
            persist(newRootTopic("java", "Java"));
            persist(newRootTopic("kotlin", "Kotlin"));
            persist(newRootTopic("sql", "SQL"));

            Set<String> result = repository.findExistingSlugs(
                    List.of("java", "kotlin", "sql"));

            assertThat(result).containsExactlyInAnyOrder("java", "kotlin", "sql");
        }

        @Test
        @DisplayName("Возвращает пустой набор, если ни один slug не существует")
        void shouldReturnEmptyWhenNothingExists() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findExistingSlugs(List.of("kotlin", "sql"))).isEmpty();
        }

        @Test
        @DisplayName("Игнорирует дубликаты во входной коллекции")
        void shouldIgnoreDuplicatesInInput() {
            persist(newRootTopic("java", "Java"));

            Set<String> result = repository.findExistingSlugs(
                    List.of("java", "java", "java"));

            assertThat(result).containsExactly("java");
        }

        @Test
        @DisplayName("Пустая коллекция → пустой набор")
        void shouldReturnEmptyForEmptyCollection() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findExistingSlugs(List.of())).isEmpty();
        }

        @Test
        @DisplayName("Не фильтрует темы по статусу")
        void shouldNotFilterByStatus() {
            Topic draft = newRootTopic("draft", "Draft");
            draft.setStatus(ContentStatus.DRAFT);
            persist(draft);

            Topic published = newRootTopic("published", "Published");
            published.setStatus(ContentStatus.PUBLISHED);
            persist(published);

            Topic archived = newRootTopic("archived", "Archived");
            archived.setStatus(ContentStatus.ARCHIVED);
            persist(archived);

            Set<String> result = repository.findExistingSlugs(
                    List.of("draft", "published", "archived"));

            assertThat(result).containsExactlyInAnyOrder("draft", "published", "archived");
        }
    }

    @Nested
    @DisplayName("Поиск существующих UUID")
    class FindExistingUuids {

        @Test
        @DisplayName("Возвращает только существующие UUID")
        void shouldReturnOnlyExistingUuids() {
            Topic java = persist(newRootTopic("java", "Java"));
            Topic kotlin = persist(newRootTopic("kotlin", "Kotlin"));
            UUID missing = UUID.randomUUID();

            List<UUID> result = repository.findExistingUuids(
                    List.of(java.getUuid(), kotlin.getUuid(), missing));

            assertThat(result).containsExactlyInAnyOrder(java.getUuid(), kotlin.getUuid());
        }

        @Test
        @DisplayName("Возвращает пустой список, если ничего не существует")
        void shouldReturnEmptyWhenNothingExists() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findExistingUuids(List.of(UUID.randomUUID()))).isEmpty();
        }
    }

    @Nested
    @DisplayName("Прямые дочерние темы")
    class FindChildren {

        @Test
        @DisplayName("Возвращает только прямых детей")
        void shouldReturnOnlyDirectChildren() {
            Topic java = persist(newRootTopic("java", "Java"));
            Topic core = persist(newChildTopic(java, "core", "Core"));
            persist(newChildTopic(core, "oop", "OOP"));
            persist(newChildTopic(java, "collections", "Collections"));

            List<Topic> result = repository.findByParentUuidOrderBySortOrderAscUuidAsc(java.getUuid());

            assertThat(result).extracting(Topic::getSlug)
                    .containsExactlyInAnyOrder("core", "collections");
        }

        @Test
        @DisplayName("Сортирует по sort_order")
        void shouldSortBySortOrder() {
            Topic root = persist(newRootTopic("java", "Java"));
            persist(newChildTopic(root, "third", "Third", ContentStatus.DRAFT, 30));
            persist(newChildTopic(root, "first", "First", ContentStatus.DRAFT, 10));
            persist(newChildTopic(root, "second", "Second", ContentStatus.DRAFT, 20));

            List<Topic> result = repository.findByParentUuidOrderBySortOrderAscUuidAsc(root.getUuid());

            assertThat(result).extracting(Topic::getSlug)
                    .containsExactly("first", "second", "third");
        }

        @Test
        @DisplayName("Возвращает пустой список, если у темы нет детей")
        void shouldReturnEmptyWhenNoChildren() {
            Topic java = persist(newRootTopic("java", "Java"));

            assertThat(repository.findByParentUuidOrderBySortOrderAscUuidAsc(java.getUuid())).isEmpty();
        }

        @Test
        @DisplayName("Возвращает пустой список для неизвестного родителя")
        void shouldReturnEmptyForUnknownParent() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.findByParentUuidOrderBySortOrderAscUuidAsc(UUID.randomUUID())).isEmpty();
        }
    }

    @Nested
    @DisplayName("Темы по статусу")
    class FindAllByStatus {

        @ParameterizedTest(name = "status = {0}")
        @EnumSource(ContentStatus.class)
        @DisplayName("Возвращает темы только указанного статуса")
        void shouldFilterByStatus(ContentStatus status) {
            persist(newRootTopic("draft", "Draft", ContentStatus.DRAFT));
            persist(newRootTopic("published", "Published", ContentStatus.PUBLISHED));
            persist(newRootTopic("archived", "Archived", ContentStatus.ARCHIVED));

            List<Topic> result = repository.findAllByStatusOrderBySortOrderAscUuidAsc(status);

            assertThat(result).hasSize(1);
            assertThat(result).extracting(Topic::getStatus).containsOnly(status);
        }

        @Test
        @DisplayName("Сортирует темы по sort_order")
        void shouldSortBySortOrder() {
            Topic third = newRootTopic("third", "Third");
            third.setSortOrder(30);
            persist(third);

            Topic first = newRootTopic("first", "First");
            first.setSortOrder(10);
            persist(first);

            Topic second = newRootTopic("second", "Second");
            second.setSortOrder(20);
            persist(second);

            List<Topic> result = repository.findAllByStatusOrderBySortOrderAscUuidAsc(ContentStatus.DRAFT);

            assertThat(result).extracting(Topic::getSlug)
                    .containsExactly("first", "second", "third");
        }

        @Test
        @DisplayName("Возвращает пустой список, если тем с таким статусом нет")
        void shouldReturnEmptyWhenNoTopicsWithStatus() {
            persist(newRootTopic("draft", "Draft", ContentStatus.DRAFT));

            assertThat(repository.findAllByStatusOrderBySortOrderAscUuidAsc(ContentStatus.PUBLISHED)).isEmpty();
        }

        @Test
        @DisplayName("Включает темы всех уровней вложенности")
        void shouldIncludeNestedTopics() {
            Topic root = persist(newRootTopic("java", "Java"));
            Topic core = persist(newChildTopic(root, "core", "Core"));
            persist(newChildTopic(core, "oop", "OOP"));

            List<Topic> result = repository.findAllByStatusOrderBySortOrderAscUuidAsc(ContentStatus.DRAFT);

            assertThat(result).extracting(Topic::getSlug)
                    .containsExactlyInAnyOrder("java", "core", "oop");
        }
    }

    @Nested
    @DisplayName("Подсчёт вопросов по темам")
    class CountQuestions {

        @Test
        @DisplayName("Тема без вопросов отсутствует в мапе")
        void shouldOmitTopicWithoutQuestions() {
            Topic topic = persist(newRootTopic("java", "Java"));

            Map<UUID, Long> result = repository.countQuestionsByTopicUuids(Set.of(topic.getUuid()));

            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("Считает все вопросы темы")
        void shouldCountQuestions() {
            Topic topic = persist(newRootTopic("java", "Java"));
            createQuestion(topic.getUuid(), "question-1", ContentStatus.DRAFT);
            createQuestion(topic.getUuid(), "question-2", ContentStatus.PUBLISHED);
            createQuestion(topic.getUuid(), "question-3", ContentStatus.ARCHIVED);

            Map<UUID, Long> result = repository.countQuestionsByTopicUuids(Set.of(topic.getUuid()));

            assertThat(result).containsExactly(Map.entry(topic.getUuid(), 3L));
        }

        @Test
        @DisplayName("Не учитывает вопросы других тем")
        void shouldNotCountQuestionsOfOtherTopics() {
            Topic java = persist(newRootTopic("java", "Java"));
            Topic kotlin = persist(newRootTopic("kotlin", "Kotlin"));
            createQuestion(java.getUuid(), "java-question", ContentStatus.DRAFT);
            createQuestion(kotlin.getUuid(), "kotlin-question-1", ContentStatus.DRAFT);
            createQuestion(kotlin.getUuid(), "kotlin-question-2", ContentStatus.DRAFT);

            Map<UUID, Long> result = repository.countQuestionsByTopicUuids(
                    Set.of(java.getUuid(), kotlin.getUuid()));

            assertThat(result)
                    .hasSize(2)
                    .containsEntry(java.getUuid(), 1L)
                    .containsEntry(kotlin.getUuid(), 2L);
        }

        @Test
        @DisplayName("Возвращает только запрошенные темы")
        void shouldReturnOnlyRequestedTopics() {
            Topic java = persist(newRootTopic("java", "Java"));
            Topic kotlin = persist(newRootTopic("kotlin", "Kotlin"));
            createQuestion(java.getUuid(), "java-question", ContentStatus.DRAFT);
            createQuestion(kotlin.getUuid(), "kotlin-question", ContentStatus.DRAFT);

            Map<UUID, Long> result = repository.countQuestionsByTopicUuids(Set.of(java.getUuid()));

            assertThat(result).containsOnlyKeys(java.getUuid());
        }

        @Test
        @DisplayName("Пустая коллекция → пустая мапа")
        void shouldReturnEmptyMapForEmptyCollection() {
            persist(newRootTopic("java", "Java"));

            assertThat(repository.countQuestionsByTopicUuids(Set.of())).isEmpty();
        }
    }

    private Topic persist(Topic topic) {
        Topic saved = repository.saveAndFlush(topic);
        entityManager.clear();
        return saved;
    }

    private Topic newRootTopic(String slug, String name) {
        return newRootTopic(slug, name, ContentStatus.DRAFT);
    }

    private Topic newRootTopic(String slug, String name, ContentStatus status) {
        return newTopic(slug, name, null, status, 10);
    }

    private Topic newChildTopic(Topic parent, String slug, String name) {
        return newChildTopic(parent, slug, name, ContentStatus.DRAFT, 20);
    }

    private Topic newChildTopic(Topic parent, String slug, String name, ContentStatus status, int sortOrder) {
        return newTopic(slug, name, parent.getUuid(), status, sortOrder);
    }

    private Topic newTopic(String slug, String name, UUID parentUuid,
                           ContentStatus status, int sortOrder) {
        Topic topic = new Topic();
        topic.setSlug(slug);
        topic.setName(name);
        topic.setDescription("Description for " + name);
        topic.setParentUuid(parentUuid);
        topic.setStatus(status);
        topic.setSortOrder(sortOrder);
        topic.setCreatedAt(FIXED_NOW);
        topic.setUpdatedAt(FIXED_NOW);
        return topic;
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
