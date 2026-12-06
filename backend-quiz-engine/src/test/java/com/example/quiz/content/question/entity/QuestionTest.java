package com.example.quiz.content.question.entity;

import com.example.quiz.content.common.ContentStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Question (доменная модель)")
class QuestionTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");

    private Question draft() {
        return Question.createDraft(
                UUID.randomUUID(), "q1", "Question", "Answer", null,
                QuestionType.FREE_TEXT, (short) 1, NOW);
    }

    @Nested
    @DisplayName("Создание")
    class Create {

        @Test
        @DisplayName("Создаёт вопрос в статусе DRAFT")
        void shouldCreateDraft() {
            Question question = draft();

            assertThat(question.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(question.getCreatedAt()).isEqualTo(NOW);
            assertThat(question.getUpdatedAt()).isEqualTo(NOW);
            assertThat(question.getPublishedAt()).isNull();
            assertThat(question.getArchivedFromStatus()).isNull();
            assertThat(question.getArchiveOperationUuid()).isNull();
        }

        @Test
        @DisplayName("Разрешает необязательные поля без ответа и объяснения")
        void shouldAllowNullOptionalFields() {
            Question question = Question.createDraft(
                    UUID.randomUUID(), "q1", "Question", null, null,
                    QuestionType.FREE_TEXT, (short) 1, NOW);

            assertThat(question.getReferenceAnswer()).isNull();
            assertThat(question.getExplanation()).isNull();
        }
    }

    @Nested
    @DisplayName("Обновление содержимого")
    class UpdateContent {

        @Test
        @DisplayName("Обновляет черновик и время изменения, не меняя статус")
        void shouldUpdateDraftContent() {
            Question question = draft();
            Instant updatedAt = NOW.plusSeconds(60);

            question.updateContent("New question", "New answer", "New explanation",
                    QuestionType.SINGLE_CHOICE, (short) 2, updatedAt);

            assertThat(question.getQuestion()).isEqualTo("New question");
            assertThat(question.getReferenceAnswer()).isEqualTo("New answer");
            assertThat(question.getExplanation()).isEqualTo("New explanation");
            assertThat(question.getType()).isEqualTo(QuestionType.SINGLE_CHOICE);
            assertThat(question.getLevelId()).isEqualTo((short) 2);
            assertThat(question.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(question.getUpdatedAt()).isEqualTo(updatedAt);
            assertThat(question.getPublishedAt()).isNull();
        }

        @Test
        @DisplayName("Обновление опубликованного вопроса переводит его в DRAFT")
        void shouldDemotePublishedOnContentUpdate() {
            Question question = draft();
            question.publish(NOW);

            question.updateContent("New question", "New answer", null,
                    QuestionType.FREE_TEXT, (short) 2, NOW.plusSeconds(60));

            assertThat(question.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(question.getPublishedAt()).isNull();
            assertThat(question.getQuestion()).isEqualTo("New question");
            assertThat(question.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
        }

        @Test
        @DisplayName("Архивный вопрос нельзя обновить")
        void shouldRejectUpdateOfArchived() {
            Question question = draft();
            question.archive(NOW, UUID.randomUUID());

            assertThatThrownBy(() -> question.updateContent("New question", "New answer", null,
                    QuestionType.FREE_TEXT, (short) 2, NOW))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("Перенос в другую тему")
    class MoveToTopic {

        @Test
        @DisplayName("Меняет тему, не меняя содержимое")
        void shouldChangeTopic() {
            Question question = draft();
            UUID newTopic = UUID.randomUUID();

            question.moveToTopic(newTopic, NOW.plusSeconds(60));

            assertThat(question.getTopicUuid()).isEqualTo(newTopic);
            assertThat(question.getStatus()).isEqualTo(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Перенос опубликованного вопроса переводит его в DRAFT")
        void shouldDemotePublishedOnMove() {
            Question question = draft();
            question.publish(NOW);

            question.moveToTopic(UUID.randomUUID(), NOW.plusSeconds(60));

            assertThat(question.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(question.getPublishedAt()).isNull();
        }

        @Test
        @DisplayName("Перенос в ту же тему не меняет статус")
        void shouldKeepStatusWhenTopicIsSame() {
            Question question = draft();
            question.publish(NOW);

            question.moveToTopic(question.getTopicUuid(), NOW.plusSeconds(60));

            assertThat(question.getStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(question.getPublishedAt()).isEqualTo(NOW);
            assertThat(question.getUpdatedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("Перенос в новую тему обновляет время изменения")
        void shouldUpdateTimestampWhenTopicChanges() {
            Question question = draft();

            question.moveToTopic(UUID.randomUUID(), NOW.plusSeconds(60));

            assertThat(question.getUpdatedAt()).isEqualTo(NOW.plusSeconds(60));
        }

        @Test
        @DisplayName("Архивный вопрос нельзя перенести")
        void shouldRejectMoveOfArchived() {
            Question question = draft();
            question.archive(NOW, UUID.randomUUID());

            assertThatThrownBy(() -> question.moveToTopic(UUID.randomUUID(), NOW))
                    .isInstanceOf(IllegalStateException.class);
        }
    }

    @Nested
    @DisplayName("Жизненный цикл статусов")
    class StatusMachine {

        @Test
        @DisplayName("Архивация черновика запоминает DRAFT")
        void shouldArchiveDraft() {
            Question question = draft();
            UUID operationId = UUID.randomUUID();
            Instant archivedAt = NOW.plusSeconds(60);

            question.archive(archivedAt, operationId);

            assertThat(question.getStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(question.getArchivedFromStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(question.getArchiveOperationUuid()).isEqualTo(operationId);
            assertThat(question.getUpdatedAt()).isEqualTo(archivedAt);
            assertThat(question.getPublishedAt()).isNull();
        }

        @Test
        @DisplayName("Архивация опубликованного вопроса запоминает PUBLISHED")
        void shouldArchivePublished() {
            Question question = draft();
            question.publish(NOW);

            question.archive(NOW.plusSeconds(60), UUID.randomUUID());

            assertThat(question.getArchivedFromStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(question.getPublishedAt()).isEqualTo(NOW);
        }

        @Test
        @DisplayName("Архивация запоминает прежний статус и восстанавливает его")
        void shouldRestorePreviousStatus() {
            Question question = draft();
            question.publish(NOW);

            question.archive(NOW.plusSeconds(60), UUID.randomUUID());
            assertThat(question.getStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(question.getArchivedFromStatus()).isEqualTo(ContentStatus.PUBLISHED);

            question.restore(NOW.plusSeconds(120));
            assertThat(question.getStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(question.getPublishedAt()).isEqualTo(NOW);
            assertThat(question.getArchiveOperationUuid()).isNull();
            assertThat(question.getArchivedFromStatus()).isNull();
        }

        @Test
        @DisplayName("Восстановление черновика не оставляет publishedAt")
        void shouldRestoreDraftWithoutPublishedAt() {
            Question question = draft();

            question.archive(NOW.plusSeconds(60), UUID.randomUUID());
            question.restore(NOW.plusSeconds(120));

            assertThat(question.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(question.getPublishedAt()).isNull();
        }

        @Test
        @DisplayName("Нельзя восстановить неархивный вопрос")
        void shouldRejectRestoreOfDraft() {
            Question question = draft();

            assertThatThrownBy(() -> question.restore(NOW))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Нельзя опубликовать архивный вопрос")
        void shouldRejectPublishingArchived() {
            Question question = draft();
            question.archive(NOW, UUID.randomUUID());

            assertThatThrownBy(() -> question.publish(NOW))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Повторная публикация запрещена")
        void shouldRejectRepublish() {
            Question question = draft();
            question.publish(NOW);

            assertThatThrownBy(() -> question.publish(NOW))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Перевод в DRAFT допустим только для опубликованного вопроса")
        void shouldRejectDemoteOfDraft() {
            Question question = draft();

            assertThatThrownBy(() -> question.demoteToDraft(NOW))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Нельзя перевести в DRAFT архивный вопрос")
        void shouldRejectDemoteOfArchived() {
            Question question = draft();
            question.archive(NOW, UUID.randomUUID());

            assertThatThrownBy(() -> question.demoteToDraft(NOW))
                    .isInstanceOf(IllegalStateException.class);
        }
    }
}
