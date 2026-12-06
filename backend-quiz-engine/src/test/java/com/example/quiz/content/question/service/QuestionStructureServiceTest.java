package com.example.quiz.content.question.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairData;
import com.example.quiz.content.question.validation.QuestionContent;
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

            service.save(question, content(QuestionType.SINGLE_CHOICE,
                    List.of(new QuestionContent.Option("A", true),
                            new QuestionContent.Option("B", false),
                            new QuestionContent.Option("C", false)),
                    List.of(), List.of()));

            assertThat(optionTexts(question)).containsExactly("A", "B", "C");
            assertThat(correctOptionTexts(question)).containsExactly("A");
        }

        @Test
        @DisplayName("Сохраняет пары для MATCHING")
        void shouldSaveMatchingPairs() {
            UUID question = insertQuestion();

            service.save(question, content(QuestionType.MATCHING, List.of(), List.of(
                    new MatchingPairData("left-1", "right-1"),
                    new MatchingPairData("left-2", "right-2")), List.of()));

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

            service.save(question, content(QuestionType.ORDERING, List.of(), List.of(),
                    List.of("first", "second")));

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
        @DisplayName("Сохраняет структуру из нормализованных данных")
        void shouldSaveImportedStructure() {
            UUID question = insertQuestion();

            service.save(question, content(QuestionType.MULTIPLE_CHOICE,
                    List.of(new QuestionContent.Option("A", true),
                            new QuestionContent.Option("B", false),
                            new QuestionContent.Option("C", true)),
                    List.of(), List.of()));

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
            service.save(question, content(QuestionType.SINGLE_CHOICE,
                    List.of(new QuestionContent.Option("old-1", true),
                            new QuestionContent.Option("old-2", false)),
                    List.of(), List.of()));

            service.replace(question, content(QuestionType.SINGLE_CHOICE,
                    List.of(new QuestionContent.Option("new-1", false),
                            new QuestionContent.Option("new-2", true)),
                    List.of(), List.of()));

            assertThat(optionTexts(question)).containsExactly("new-1", "new-2");
        }

        @Test
        @DisplayName("Удаление очищает все структуры вопроса")
        void shouldDeleteAllStructures() {
            UUID question = insertQuestion();
            service.save(question, content(QuestionType.SINGLE_CHOICE,
                    List.of(new QuestionContent.Option("A", true),
                            new QuestionContent.Option("B", false)),
                    List.of(), List.of()));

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
        @DisplayName("saveAll сохраняет структуры для вопросов разных типов")
        void shouldSaveAllQuestions() {
            UUID first = insertQuestion();
            UUID second = insertQuestion();

            Question firstQuestion = question(first, QuestionType.SINGLE_CHOICE);
            Question secondQuestion = question(second, QuestionType.ORDERING);

            service.saveAll(
                    List.of(firstQuestion, secondQuestion),
                    List.of(
                            content(QuestionType.SINGLE_CHOICE,
                                    List.of(new QuestionContent.Option("A", true),
                                            new QuestionContent.Option("B", false)),
                                    List.of(), List.of()),
                            content(QuestionType.ORDERING, List.of(), List.of(),
                                    List.of("first", "second"))
                    ));

            assertThat(count("question_option", first)).isEqualTo(2);
            assertThat(count("question_order_item", second)).isEqualTo(2);
        }

        @Test
        @DisplayName("replaceAll заменяет структуры пачкой")
        void shouldReplaceAllQuestions() {
            UUID first = insertQuestion();
            service.save(first, content(QuestionType.SINGLE_CHOICE,
                    List.of(new QuestionContent.Option("old", true),
                            new QuestionContent.Option("old-2", false)),
                    List.of(), List.of()));

            service.replaceAll(
                    List.of(question(first, QuestionType.SINGLE_CHOICE)),
                    List.of(content(QuestionType.SINGLE_CHOICE,
                            List.of(new QuestionContent.Option("new-1", false),
                                    new QuestionContent.Option("new-2", true)),
                            List.of(), List.of())));

            assertThat(optionTexts(first)).containsExactly("new-1", "new-2");
        }

        @Test
        @DisplayName("replaceAll для пустого набора ничего не делает")
        void shouldDoNothingForEmptyReplaceAll() {
            service.replaceAll(List.of(), List.of());

            assertThat(count("question_option", UUID.randomUUID())).isZero();
        }

        @Test
        @DisplayName("replaceAll отклоняет несовпадение количества вопросов и структур")
        void shouldRejectMismatchedReplaceAll() {
            UUID question = insertQuestion();

            org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.replaceAll(
                            List.of(question(question, QuestionType.FREE_TEXT)),
                            List.of()))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Количество вопросов и структур ответа должно совпадать");
        }
    }

    private QuestionContent content(QuestionType type,
                                    List<QuestionContent.Option> options,
                                    List<MatchingPairData> matchingPairs,
                                    List<String> orderItems) {
        return new QuestionContent(type, null, options, matchingPairs, orderItems);
    }

    private Question question(UUID uuid, QuestionType type) {
        jdbcClient.sql("UPDATE question SET question_type = ? WHERE uuid = CAST(? AS UUID)")
                .param(type.name())
                .param(uuid.toString())
                .update();

        return entityManager.find(Question.class, uuid);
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
