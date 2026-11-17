package com.example.quiz.content.question.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.dto.*;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.QuestionStructureData;
import jakarta.persistence.EntityManager;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("QuestionStructureService")
class QuestionStructureServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private QuestionStructureService service;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private EntityManager entityManager;

    @Nested
    @DisplayName("Сохранение структуры")
    class Save {

        @Test
        @DisplayName("Сохраняет варианты ответа с порядком и флагом правильности")
        void shouldSaveOptions() {
            UUID question = insertQuestion();

            service.save(question, singleChoiceRequest(List.of(
                    new AdminQuestionOptionRequest("A", true),
                    new AdminQuestionOptionRequest("B", false),
                    new AdminQuestionOptionRequest("C", false)
            )));

            assertThat(optionTexts(question)).containsExactly("A", "B", "C");
            assertThat(correctOptionTexts(question)).containsExactly("A");
        }

        @Test
        @DisplayName("Сохраняет пары для MATCHING")
        void shouldSaveMatchingPairs() {
            UUID question = insertQuestion();

            service.save(question, new AdminQuestionCreateRequest(
                    null, "q", "Question", null, null, QuestionType.MATCHING, (short) 1,
                    null,
                    List.of(new AdminQuestionMatchingPairRequest("left-1", "right-1"),
                            new AdminQuestionMatchingPairRequest("left-2", "right-2")),
                    null));

            assertThat(count("question_matching_pair", question)).isEqualTo(2);
            assertThat(jdbcClient.sql("""
                            SELECT left_text FROM question_matching_pair
                            WHERE question_uuid = CAST(? AS UUID) ORDER BY sort_order
                            """)
                    .param(question.toString())
                    .query(String.class)
                    .list()).containsExactly("left-1", "left-2");
        }

        @Test
        @DisplayName("Сохраняет элементы для ORDERING с правильным порядком")
        void shouldSaveOrderItems() {
            UUID question = insertQuestion();

            service.save(question, new AdminQuestionCreateRequest(
                    null, "q", "Question", null, null, QuestionType.ORDERING, (short) 1,
                    null, null,
                    List.of(new AdminQuestionOrderItemRequest("first"),
                            new AdminQuestionOrderItemRequest("second"))));

            entityManager.flush();
            assertThat(jdbcClient.sql("""
                            SELECT text FROM question_order_item
                            WHERE question_uuid = CAST(? AS UUID) ORDER BY correct_order
                            """)
                    .param(question.toString())
                    .query(String.class)
                    .list()).containsExactly("first", "second");
        }

        @Test
        @DisplayName("Сохраняет структуру из импортированных данных")
        void shouldSaveImportedStructure() {
            UUID question = insertQuestion();

            service.save(question, QuestionStructureData.builder()
                    .type(QuestionType.MULTIPLE_CHOICE)
                    .options(List.of("A", "B", "C"))
                    .correctOptions(List.of(1, 3))
                    .build());

            assertThat(correctOptionTexts(question)).containsExactly("A", "C");
        }
    }

    @Nested
    @DisplayName("Замена и удаление структуры")
    class ReplaceAndDelete {

        @Test
        @DisplayName("Замена удаляет старые варианты и сохраняет новые")
        void shouldReplaceOptions() {
            UUID question = insertQuestion();
            service.save(question, singleChoiceRequest(List.of(
                    new AdminQuestionOptionRequest("old-1", true),
                    new AdminQuestionOptionRequest("old-2", false)
            )));

            service.replace(question, new AdminQuestionUpdateRequest(
                    null, "Question", null, null, QuestionType.SINGLE_CHOICE, (short) 1,
                    List.of(new AdminQuestionOptionRequest("new-1", false),
                            new AdminQuestionOptionRequest("new-2", true)),
                    null, null));

            assertThat(optionTexts(question)).containsExactly("new-1", "new-2");
        }

        @Test
        @DisplayName("Удаление очищает все структуры вопроса")
        void shouldDeleteAllStructures() {
            UUID question = insertQuestion();
            service.save(question, singleChoiceRequest(List.of(
                    new AdminQuestionOptionRequest("A", true),
                    new AdminQuestionOptionRequest("B", false)
            )));

            service.delete(question);

            assertThat(count("question_option", question)).isZero();
            assertThat(count("question_matching_pair", question)).isZero();
            assertThat(count("question_order_item", question)).isZero();
        }
    }

    @Nested
    @DisplayName("Пакетная работа со структурами")
    class Batch {

        @Test
        @DisplayName("saveAllQuestions сохраняет структуры для вопросов разных типов")
        void shouldSaveAllQuestions() {
            UUID first = insertQuestion();
            UUID second = insertQuestion();

            Question firstQuestion = question(first, QuestionType.SINGLE_CHOICE);
            Question secondQuestion = question(second, QuestionType.ORDERING);

            service.saveAllQuestions(
                    List.of(firstQuestion, secondQuestion),
                    List.of(
                            QuestionStructureData.builder()
                                    .type(QuestionType.SINGLE_CHOICE)
                                    .options(List.of("A", "B"))
                                    .correctOptions(List.of(1))
                                    .build(),
                            QuestionStructureData.builder()
                                    .type(QuestionType.ORDERING)
                                    .orderingItems(List.of("first", "second"))
                                    .build()
                    ));

            assertThat(count("question_option", first)).isEqualTo(2);
            assertThat(count("question_order_item", second)).isEqualTo(2);
        }

        @Test
        @DisplayName("replaceAllQuestions заменяет структуры пачкой")
        void shouldReplaceAllQuestions() {
            UUID first = insertQuestion();
            service.save(first, singleChoiceRequest(List.of(
                    new AdminQuestionOptionRequest("old", true),
                    new AdminQuestionOptionRequest("old-2", false)
            )));

            service.replaceAllQuestions(
                    List.of(question(first, QuestionType.SINGLE_CHOICE)),
                    List.of(QuestionStructureData.builder()
                            .type(QuestionType.SINGLE_CHOICE)
                            .options(List.of("new-1", "new-2"))
                            .correctOptions(List.of(2))
                            .build()));

            assertThat(optionTexts(first)).containsExactly("new-1", "new-2");
        }
    }

    private AdminQuestionCreateRequest singleChoiceRequest(List<AdminQuestionOptionRequest> options) {
        return new AdminQuestionCreateRequest(
                null, "q", "Question", null, null, QuestionType.SINGLE_CHOICE, (short) 1,
                options, null, null);
    }

    private Question question(UUID uuid, QuestionType type) {
        Question question = new Question();
        question.setUuid(uuid);
        question.setType(type);
        return question;
    }

    private List<String> optionTexts(UUID questionUuid) {
        entityManager.flush();
        return jdbcClient.sql("""
                        SELECT text FROM question_option
                        WHERE question_uuid = CAST(? AS UUID) ORDER BY sort_order
                        """)
                .param(questionUuid.toString())
                .query(String.class)
                .list();
    }

    private List<String> correctOptionTexts(UUID questionUuid) {
        entityManager.flush();
        return jdbcClient.sql("""
                        SELECT text FROM question_option
                        WHERE question_uuid = CAST(? AS UUID) AND correct = TRUE
                        ORDER BY sort_order
                        """)
                .param(questionUuid.toString())
                .query(String.class)
                .list();
    }

    private long count(String table, UUID questionUuid) {
        entityManager.flush();
        return jdbcClient.sql("SELECT COUNT(*) FROM " + table + " WHERE question_uuid = CAST(? AS UUID)")
                .param(questionUuid.toString())
                .query(Long.class)
                .single();
    }

    private UUID insertQuestion() {
        UUID topic = UUID.randomUUID();
        UUID question = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, NULL, NULL, ?, 10, ?, ?, NULL)
                        """)
                .param(topic.toString())
                .param("topic-" + topic)
                .param("Topic " + topic)
                .param(ContentStatus.DRAFT.name())
                .param(now)
                .param(now)
                .update();

        jdbcClient.sql("""
                        INSERT INTO question (uuid, topic_uuid, slug, question, question_type,
                                              level_id, status, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), CAST(? AS UUID), ?, 'Question', 'FREE_TEXT',
                                1, ?, ?, ?, NULL)
                        """)
                .param(question.toString())
                .param(topic.toString())
                .param("q-" + question)
                .param(ContentStatus.DRAFT.name())
                .param(now)
                .param(now)
                .update();

        return question;
    }
}
