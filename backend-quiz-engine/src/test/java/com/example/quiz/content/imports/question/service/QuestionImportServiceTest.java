package com.example.quiz.content.imports.question.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.imports.dto.*;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.imports.question.service.importing.QuestionImportService;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.repository.QuestionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("Импорт вопросов")
class QuestionImportServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private QuestionImportService service;

    @Autowired
    private QuestionRepository questionRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Создание")
    class Create {

        @Test
        @DisplayName("Создаёт новый вопрос в статусе DRAFT")
        void shouldCreateDraftQuestion() {
            insertTopic("java");

            ImportResult result = run(readResult(List.of(freeTextRow("java", "q1", "Question q1"))), false);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED);
            assertThat(result.success()).isEqualTo(1);
            assertThat(questionStatus("q1")).isEqualTo(ContentStatus.DRAFT);
            assertThat(questionColumn("q1", "question")).isEqualTo("Question q1");
            assertThat(questionColumn("q1", "reference_answer")).isEqualTo("Answer q1");
            assertThat(levelId("q1")).isEqualTo(2);
        }

        @Test
        @DisplayName("Сохраняет структуру вариантов ответа")
        void shouldSaveOptionsStructure() {
            insertTopic("java");

            QuestionImportRow row = QuestionImportRow.builder()
                    .rowNumber(2)
                    .sheetName("java")
                    .slug("q1")
                    .topicSlug("java")
                    .question("Choose one")
                    .type(QuestionType.SINGLE_CHOICE)
                    .levelCode("JUNIOR")
                    .options(List.of("First", "Second"))
                    .correctOptions(List.of(2))
                    .build();

            ImportResult result = run(readResult(List.of(row)), false);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED);
            assertThat(optionRows("q1"))
                    .containsExactly(
                            Map.of("text", "First", "correct", false, "sort_order", 1),
                            Map.of("text", "Second", "correct", true, "sort_order", 2));
        }
    }

    @Nested
    @DisplayName("Обновление")
    class Update {

        @Test
        @DisplayName("Обновляет содержимое и переводит PUBLISHED в DRAFT")
        void shouldDemotePublishedQuestionOnUpdate() {
            UUID java = insertTopic("java");
            insertQuestion(java, "q1", "Old question", "Old answer", ContentStatus.PUBLISHED);

            ImportResult result = run(readResult(List.of(freeTextRow("java", "q1", "New question"))), false);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED);
            assertThat(questionStatus("q1")).isEqualTo(ContentStatus.DRAFT);
            assertThat(questionColumn("q1", "question")).isEqualTo("New question");
            assertThat(questionColumn("q1", "reference_answer")).isEqualTo("Answer q1");
            assertThat(questionColumn("q1", "published_at")).isNull();
        }

        @Test
        @DisplayName("Не переносит вопрос в другую тему")
        void shouldRejectTopicMove() {
            insertTopic("java");
            UUID core = insertTopic("core");
            insertQuestion(core, "q1", "Old question", "Old answer", ContentStatus.PUBLISHED);

            ImportResult result = run(readResult(List.of(freeTextRow("java", "q1", "New question"))), false);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED_WITH_ERRORS);
            assertThat(result.errors()).extracting(ImportError::message)
                    .anyMatch(message -> message.contains("другой теме"));
            assertThat(questionStatus("q1")).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(questionColumn("q1", "question")).isEqualTo("Old question");
            assertThat(topicSlugOf("q1")).isEqualTo("core");
        }

        @Test
        @DisplayName("Не изменяет архивный вопрос")
        void shouldRejectArchivedQuestion() {
            UUID java = insertTopic("java");
            insertQuestion(java, "q1", "Old question", "Old answer", ContentStatus.ARCHIVED);

            ImportResult result = run(readResult(List.of(freeTextRow("java", "q1", "New question"))), false);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED_WITH_ERRORS);
            assertThat(result.errors()).extracting(ImportError::message)
                    .anyMatch(message -> message.contains("архивирован"));
            assertThat(questionStatus("q1")).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(questionColumn("q1", "question")).isEqualTo("Old question");
        }
    }

    @Nested
    @DisplayName("Дубликаты")
    class Duplicates {

        @Test
        @DisplayName("Оставляет первое вхождение slug и сообщает об ошибке")
        void shouldKeepFirstDuplicateAndReportError() {
            insertTopic("java");

            ImportResult result = run(readResult(List.of(
                    freeTextRow("java", "q1", "First question"),
                    freeTextRow("java", "q1", "Second question"))), false);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED_WITH_ERRORS);
            assertThat(result.errors()).extracting(ImportError::message)
                    .anyMatch(message -> message.contains("Дублирующийся slug"));
            assertThat(questionCount("q1")).isEqualTo(1);
            assertThat(questionColumn("q1", "question")).isEqualTo("First question");
        }
    }

    @Nested
    @DisplayName("Архивация отсутствующих")
    class ArchiveMissing {

        @Test
        @DisplayName("Архивирует отсутствующие вопросы с сохранением прежнего статуса")
        void shouldArchiveMissingQuestions() {
            UUID java = insertTopic("java");
            insertQuestion(java, "q1", "Old question", "Old answer", ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", "Missing question", "Missing answer", ContentStatus.PUBLISHED);

            ImportResult result = run(readResult(List.of(freeTextRow("java", "q1", "Updated question"))), true);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED);
            assertThat(questionStatus("q2")).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(questionColumn("q2", "archived_from_status")).isEqualTo("PUBLISHED");
            assertThat(questionColumn("q2", "archive_operation_uuid")).isNotBlank();
            assertThat(questionStatus("q1")).isEqualTo(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Не архивирует, если флаг выключен")
        void shouldNotArchiveWithoutFlag() {
            UUID java = insertTopic("java");
            insertQuestion(java, "q1", "Old question", "Old answer", ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", "Missing question", "Missing answer", ContentStatus.PUBLISHED);

            run(readResult(List.of(freeTextRow("java", "q1", "Updated question"))), false);

            assertThat(questionStatus("q2")).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(questionColumn("q2", "archive_operation_uuid")).isNull();
        }

        @Test
        @DisplayName("Не архивирует лист, в котором были ошибки")
        void shouldSkipArchiveForSheetWithErrors() {
            UUID java = insertTopic("java");
            insertQuestion(java, "q1", "Old question", "Old answer", ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", "Missing question", "Missing answer", ContentStatus.PUBLISHED);

            QuestionImportRow invalid = QuestionImportRow.builder()
                    .rowNumber(2)
                    .sheetName("java")
                    .slug("q1")
                    .topicSlug("java")
                    .question("Invalid")
                    .type(QuestionType.SINGLE_CHOICE)
                    .levelCode("JUNIOR")
                    .options(List.of("Only one"))
                    .correctOptions(List.of(1))
                    .build();

            ImportResult result = run(readResult(List.of(invalid)), true);

            assertThat(result.status()).isEqualTo(ImportStatus.COMPLETED_WITH_ERRORS);
            assertThat(result.errors()).isNotEmpty();
            assertThat(questionStatus("q1")).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(questionStatus("q2")).isEqualTo(ContentStatus.PUBLISHED);
        }
    }

    private ImportResult run(ExcelReadResult<QuestionImportRow> readResult, boolean archiveMissing) {
        ImportResult result = service.importQuestions(UUID.randomUUID(), readResult, archiveMissing);
        questionRepository.flush();
        return result;
    }

    private ExcelReadResult<QuestionImportRow> readResult(List<QuestionImportRow> rows) {
        Set<String> sheets = rows.stream()
                .map(QuestionImportRow::topicSlug)
                .collect(Collectors.toSet());

        return new DefaultExcelReadResult<>(rows, List.of(), sheets, sheets.size(), List.of());
    }

    private QuestionImportRow freeTextRow(String topicSlug, String slug, String question) {
        return QuestionImportRow.builder()
                .rowNumber(2)
                .sheetName(topicSlug)
                .slug(slug)
                .topicSlug(topicSlug)
                .question(question)
                .type(QuestionType.FREE_TEXT)
                .levelCode("JUNIOR")
                .referenceAnswer("Answer " + slug)
                .build();
    }

    private UUID insertTopic(String slug) {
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
                .param(ContentStatus.PUBLISHED.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private UUID insertQuestion(UUID topicUuid, String slug, String question, String answer, ContentStatus status) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, reference_answer,
                                              explanation, question_type, level_id, status,
                                              created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, ?, ?,
                                NULL, 'FREE_TEXT', 2, ?, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(topicUuid.toString())
                .param(slug)
                .param(question)
                .param(answer)
                .param(status.name())
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private ContentStatus questionStatus(String slug) {
        return ContentStatus.valueOf(questionColumn(slug, "status"));
    }

    private String questionColumn(String slug, String column) {
        return jdbcClient.sql("SELECT " + column + " FROM question WHERE slug = ?")
                .param(slug)
                .query((rs, rowNum) -> rs.getString(column))
                .optional()
                .orElse(null);
    }

    private int levelId(String slug) {
        return jdbcClient.sql("SELECT level_id FROM question WHERE slug = ?")
                .param(slug)
                .query(Integer.class)
                .single();
    }

    private String topicSlugOf(String questionSlug) {
        return jdbcClient.sql("""
                        SELECT t.slug
                        FROM question q
                        JOIN topic t ON t.uuid = q.topic_uuid
                        WHERE q.slug = ?
                        """)
                .param(questionSlug)
                .query(String.class)
                .single();
    }

    private long questionCount(String slug) {
        return jdbcClient.sql("SELECT COUNT(*) FROM question WHERE slug = ?")
                .param(slug)
                .query(Long.class)
                .single();
    }

    private List<Map<String, Object>> optionRows(String slug) {
        return jdbcClient.sql("""
                        SELECT o.text, o.correct, o.sort_order
                        FROM question_option o
                        JOIN question q ON q.uuid = o.question_uuid
                        WHERE q.slug = ?
                        ORDER BY o.sort_order
                        """)
                .param(slug)
                .query()
                .listOfRows();
    }
}
