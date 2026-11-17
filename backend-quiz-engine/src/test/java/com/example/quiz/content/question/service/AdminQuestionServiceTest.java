package com.example.quiz.content.question.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.common.exception.QuestionNotFoundException;
import com.example.quiz.common.exception.ResourceNotFoundException;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.dto.AdminQuestionBatchCreateRequest;
import com.example.quiz.content.question.dto.AdminQuestionBatchPublishRequest;
import com.example.quiz.content.question.dto.AdminQuestionCreateRequest;
import com.example.quiz.content.question.dto.AdminQuestionUpdateRequest;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.query.AdminQuestionDetailsView;
import com.example.quiz.content.question.query.AdminQuestionListView;
import com.example.quiz.content.question.query.QuestionSortField;
import com.example.quiz.content.question.repository.QuestionRepository;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("AdminQuestionService")
class AdminQuestionServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private AdminQuestionService service;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Админский список вопросов")
    class Find {

        @Test
        @DisplayName("Фильтрует по статусу")
        void shouldFilterByStatus() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "draft", 1, ContentStatus.DRAFT);
            insertQuestion(java, "published", 1, ContentStatus.PUBLISHED);

            PageResponse<AdminQuestionListView> page = service.find(
                    null, null, ContentStatus.PUBLISHED, 0, 20,
                    QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).extracting(AdminQuestionListView::slug)
                    .containsExactly("published");
        }

        @Test
        @DisplayName("Фильтрует по теме и уровню одновременно")
        void shouldFilterByTopicAndLevel() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID core = insertTopic("core", ContentStatus.PUBLISHED);
            insertQuestion(java, "java-junior", 2, ContentStatus.DRAFT);
            insertQuestion(java, "java-senior", 5, ContentStatus.DRAFT);
            insertQuestion(core, "core-senior", 5, ContentStatus.DRAFT);

            PageResponse<AdminQuestionListView> page = service.find(
                    java, (short) 5, null, 0, 20,
                    QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.content()).extracting(AdminQuestionListView::slug)
                    .containsExactly("java-senior");
        }

        @Test
        @DisplayName("Сортирует по slug в обратном порядке")
        void shouldSortDescending() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "alpha", 1, ContentStatus.DRAFT);
            insertQuestion(java, "omega", 1, ContentStatus.DRAFT);

            PageResponse<AdminQuestionListView> page = service.find(
                    null, null, null, 0, 20, QuestionSortField.SLUG, SortDirection.DESC);

            assertThat(page.content()).extracting(AdminQuestionListView::slug)
                    .containsExactly("omega", "alpha");
        }

        @Test
        @DisplayName("Отдаёт hasNext и не теряет вопросы на границе страниц")
        void shouldPaginateWithoutLosses() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.DRAFT);
            insertQuestion(java, "q2", 1, ContentStatus.DRAFT);
            insertQuestion(java, "q3", 1, ContentStatus.DRAFT);

            PageResponse<AdminQuestionListView> first = service.find(
                    null, null, null, 0, 2, QuestionSortField.SLUG, SortDirection.ASC);
            PageResponse<AdminQuestionListView> second = service.find(
                    null, null, null, 1, 2, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(first.content()).extracting(AdminQuestionListView::slug)
                    .containsExactly("q1", "q2");
            assertThat(first.hasNext()).isTrue();
            assertThat(second.content()).extracting(AdminQuestionListView::slug)
                    .containsExactly("q3");
            assertThat(second.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Ограничивает size значением 100")
        void shouldNormalizeOversizedPageSize() {
            PageResponse<AdminQuestionListView> page = service.find(
                    null, null, null, 0, 500, QuestionSortField.SLUG, SortDirection.ASC);

            assertThat(page.size()).isEqualTo(100);
        }

        @Test
        @DisplayName("Отклоняет отрицательную и слишком большую страницу")
        void shouldRejectOutOfRangePage() {
            assertThatThrownBy(() -> service.find(
                    null, null, null, -1, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> service.find(
                    null, null, null, 10_001, 20, QuestionSortField.SLUG, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Отклоняет размер страницы меньше 1")
        void shouldRejectNonPositiveSize() {
            assertThatThrownBy(() -> service.find(
                    null, null, null, 0, 0, QuestionSortField.SLUG, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Поиск вопроса по UUID")
    class FindByUuid {

        @Test
        @DisplayName("Возвращает детали вопроса вместе со slug темы")
        void shouldReturnDetails() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 3, ContentStatus.PUBLISHED);

            AdminQuestionDetailsView details = service.findByUuid(question);

            assertThat(details.uuid()).isEqualTo(question);
            assertThat(details.topicSlug()).isEqualTo("java");
            assertThat(details.slug()).isEqualTo("q1");
        }

        @Test
        @DisplayName("Бросает 404 для отсутствующего вопроса")
        void shouldThrowForMissingQuestion() {
            UUID missing = UUID.randomUUID();

            assertThatThrownBy(() -> service.findByUuid(missing))
                    .isInstanceOf(QuestionNotFoundException.class)
                    .isInstanceOf(ResourceNotFoundException.class)
                    .hasMessageContaining(missing.toString());
        }
    }

    @Nested
    @DisplayName("Смена статуса")
    class StatusChanges {

        @Test
        @DisplayName("Публикует черновик и проставляет publishedAt")
        void shouldPublishDraft() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 1, ContentStatus.DRAFT);

            Question published = service.publish(question);

            assertThat(published.getStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(published.getPublishedAt()).isNotNull();
        }

        @Test
        @DisplayName("Повторная публикация возвращает 409-совместимое исключение")
        void shouldRejectPublishingPublishedQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            assertThatThrownBy(() -> service.publish(question))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Архивирует опубликованный вопрос")
        void shouldArchivePublishedQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 1, ContentStatus.PUBLISHED);

            assertThat(service.archive(question).getStatus()).isEqualTo(ContentStatus.ARCHIVED);
        }

        @Test
        @DisplayName("Повторная архивация возвращает 409-совместимое исключение")
        void shouldRejectArchivingArchivedQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 1, ContentStatus.ARCHIVED);

            assertThatThrownBy(() -> service.archive(question))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Бросает 404 при публикации отсутствующего вопроса")
        void shouldThrowWhenPublishingMissingQuestion() {
            assertThatThrownBy(() -> service.publish(UUID.randomUUID()))
                    .isInstanceOf(QuestionNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Пакетная публикация")
    class PublishBatch {

        @Test
        @DisplayName("Публикует все черновики за один вызов")
        void shouldPublishAllDrafts() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID first = insertQuestion(java, "q1", 1, ContentStatus.DRAFT);
            UUID second = insertQuestion(java, "q2", 1, ContentStatus.DRAFT);

            List<Question> published = service.publishBatch(
                    new AdminQuestionBatchPublishRequest(List.of(first, second)));

            assertThat(published).extracting(Question::getStatus)
                    .containsOnly(ContentStatus.PUBLISHED);
        }

        @Test
        @DisplayName("Не публикует ничего, если один UUID отсутствует")
        void shouldNotPublishAnythingWhenUuidMissing() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID draft = insertQuestion(java, "q1", 1, ContentStatus.DRAFT);

            assertThatThrownBy(() -> service.publishBatch(
                    new AdminQuestionBatchPublishRequest(List.of(draft, UUID.randomUUID()))))
                    .isInstanceOf(QuestionNotFoundException.class);

            assertThat(currentStatus(draft)).isEqualTo(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Не публикует ничего, если один вопрос уже опубликован")
        void shouldBeAtomicWhenOneQuestionCannotBePublished() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID draft = insertQuestion(java, "q1", 1, ContentStatus.DRAFT);
            UUID published = insertQuestion(java, "q2", 1, ContentStatus.PUBLISHED);

            assertThatThrownBy(() -> service.publishBatch(
                    new AdminQuestionBatchPublishRequest(List.of(draft, published))))
                    .isInstanceOf(IllegalStateException.class);

            assertThat(currentStatus(draft)).isEqualTo(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Отклоняет дубликаты UUID в запросе")
        void shouldRejectDuplicateUuids() {
            UUID uuid = UUID.randomUUID();

            assertThatThrownBy(() -> service.publishBatch(
                    new AdminQuestionBatchPublishRequest(List.of(uuid, uuid))))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("Создание вопросов")
    class Create {

        @Test
        @DisplayName("Создаёт черновик с валидной структурой")
        void shouldCreateDraftQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);

            Question created = service.create(freeTextRequest(java, "q1"));

            assertThat(created.getUuid()).isNotNull();
            assertThat(created.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(created.getSlug()).isEqualTo("q1");
        }

        @Test
        @DisplayName("Бросает 404, если тема не существует")
        void shouldRejectMissingTopic() {
            assertThatThrownBy(() -> service.create(freeTextRequest(UUID.randomUUID(), "q1")))
                    .isInstanceOf(TopicNotFoundException.class)
                    .isInstanceOf(ResourceNotFoundException.class);
        }

        @Test
        @DisplayName("Бросает 409-совместимое исключение для занятого slug")
        void shouldRejectDuplicateSlug() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            insertQuestion(java, "q1", 1, ContentStatus.DRAFT);

            assertThatThrownBy(() -> service.create(freeTextRequest(java, "q1")))
                    .isInstanceOf(DuplicateSlugException.class);
        }

        @ParameterizedTest(name = "slug = {0}")
        @ValueSource(strings = {
                "q' OR '1'='1",
                "q'; DROP TABLE question; --",
                "q\\'; DELETE FROM question; --"
        })
        @DisplayName("Сохраняет SQL-подобный slug как обычные данные")
        void shouldStoreSqlLikeSlugAsPlainText(String slug) {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);

            Question created = service.create(freeTextRequest(java, slug));
            questionRepository.flush();

            assertThat(service.findByUuid(created.getUuid()).slug()).isEqualTo(slug);
            assertThat(jdbcClient.sql("SELECT COUNT(*) FROM question WHERE uuid = CAST(? AS UUID)")
                    .param(created.getUuid().toString())
                    .query(Long.class)
                    .single()).isEqualTo(1L);
        }

        @Test
        @DisplayName("Пакетно создаёт вопросы и сохраняет порядок")
        void shouldCreateBatchInOrder() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);

            List<Question> created = service.createBatch(new AdminQuestionBatchCreateRequest(List.of(
                    freeTextRequest(java, "q1"),
                    freeTextRequest(java, "q2"),
                    freeTextRequest(java, "q3")
            )));

            assertThat(created).extracting(Question::getSlug)
                    .containsExactly("q1", "q2", "q3");
        }

        @Test
        @DisplayName("Не создаёт ничего при дубликате slug внутри батча")
        void shouldRejectDuplicateSlugsInBatch() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);

            assertThatThrownBy(() -> service.createBatch(new AdminQuestionBatchCreateRequest(List.of(
                    freeTextRequest(java, "q1"),
                    freeTextRequest(java, "q1")
            )))).isInstanceOf(DuplicateSlugException.class);

            assertThat(questionCount()).isZero();
        }

        @Test
        @DisplayName("Не создаёт ничего, если тема в батче отсутствует")
        void shouldRejectBatchWithMissingTopic() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);

            assertThatThrownBy(() -> service.createBatch(new AdminQuestionBatchCreateRequest(List.of(
                    freeTextRequest(java, "q1"),
                    freeTextRequest(UUID.randomUUID(), "q2")
            )))).isInstanceOf(TopicNotFoundException.class);

            assertThat(questionCount()).isZero();
        }
    }

    @Nested
    @DisplayName("Обновление вопроса")
    class Update {

        @Test
        @DisplayName("Обновляет текст, уровень и тему вопроса")
        void shouldUpdateQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID core = insertTopic("core", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 1, ContentStatus.DRAFT);

            AdminQuestionUpdateRequest request = new AdminQuestionUpdateRequest(
                    core, "Updated question", "Updated answer", "Updated explanation",
                    QuestionType.FREE_TEXT, (short) 5, null, null, null);

            Question updated = service.update(question, request);

            assertThat(updated.getQuestion()).isEqualTo("Updated question");
            assertThat(updated.getTopicUuid()).isEqualTo(core);
            assertThat(updated.getLevelId()).isEqualTo((short) 5);
        }

        @Test
        @DisplayName("Бросает 404 для отсутствующего вопроса")
        void shouldThrowForMissingQuestion() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);

            AdminQuestionUpdateRequest request = new AdminQuestionUpdateRequest(
                    java, "Question", "Answer", null,
                    QuestionType.FREE_TEXT, (short) 1, null, null, null);

            assertThatThrownBy(() -> service.update(UUID.randomUUID(), request))
                    .isInstanceOf(QuestionNotFoundException.class);
        }

        @Test
        @DisplayName("Бросает 404, если новая тема не существует")
        void shouldThrowForMissingTopic() {
            UUID java = insertTopic("java", ContentStatus.PUBLISHED);
            UUID question = insertQuestion(java, "q1", 1, ContentStatus.DRAFT);

            AdminQuestionUpdateRequest request = new AdminQuestionUpdateRequest(
                    UUID.randomUUID(), "Question", "Answer", null,
                    QuestionType.FREE_TEXT, (short) 1, null, null, null);

            assertThatThrownBy(() -> service.update(question, request))
                    .isInstanceOf(TopicNotFoundException.class);
        }
    }

    private AdminQuestionCreateRequest freeTextRequest(UUID topicUuid, String slug) {
        return new AdminQuestionCreateRequest(
                topicUuid, slug, "Question " + slug, "Answer " + slug,
                "Explanation " + slug, QuestionType.FREE_TEXT, (short) 1,
                null, null, null);
    }

    private ContentStatus currentStatus(UUID questionUuid) {
        return ContentStatus.valueOf(jdbcClient.sql("SELECT status FROM question WHERE uuid = CAST(? AS UUID)")
                .param(questionUuid.toString())
                .query(String.class)
                .single());
    }

    private long questionCount() {
        return jdbcClient.sql("SELECT COUNT(*) FROM question").query(Long.class).single();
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
