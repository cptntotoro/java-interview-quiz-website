package com.example.quiz.content.question.mapper;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.dto.admin.AdminQuestionDetailsResponse;
import com.example.quiz.content.question.dto.admin.AdminQuestionListResponse;
import com.example.quiz.content.question.dto.publicapi.PublicQuestionAnswerResponse;
import com.example.quiz.content.question.dto.publicapi.PublicQuestionDetailsResponse;
import com.example.quiz.content.question.dto.publicapi.PublicQuestionListResponse;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.query.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("Мапперы вопросов")
class QuestionQueryMapperTest {

    private static final Instant CREATED = Instant.parse("2026-01-01T10:00:00Z");
    private static final Instant UPDATED = Instant.parse("2026-01-02T10:00:00Z");
    private static final Instant PUBLISHED = Instant.parse("2026-01-03T10:00:00Z");
    private static final UUID QUESTION_UUID = UUID.randomUUID();
    private static final UUID TOPIC_UUID = UUID.randomUUID();

    private final AdminQuestionQueryMapper adminMapper = new AdminQuestionQueryMapper();
    private final PublicQuestionQueryMapper publicMapper = new PublicQuestionQueryMapper();

    @Test
    @DisplayName("AdminQuestionQueryMapper маппит список")
    void shouldMapAdminList() {
        AdminQuestionListView view = new AdminQuestionListView(
                QUESTION_UUID, TOPIC_UUID, "java", ContentStatus.PUBLISHED,
                "q1", "Question", QuestionType.FREE_TEXT, (short) 2,
                "JUNIOR", "Junior", ContentStatus.DRAFT, CREATED, UPDATED);

        AdminQuestionListResponse response = adminMapper.toListResponse(view);

        assertThat(response.uuid()).isEqualTo(QUESTION_UUID);
        assertThat(response.topicUuid()).isEqualTo(TOPIC_UUID);
        assertThat(response.topicSlug()).isEqualTo("java");
        assertThat(response.topicStatus()).isEqualTo(ContentStatus.PUBLISHED);
        assertThat(response.slug()).isEqualTo("q1");
        assertThat(response.type()).isEqualTo(QuestionType.FREE_TEXT);
        assertThat(response.levelCode()).isEqualTo("JUNIOR");
        assertThat(response.status()).isEqualTo(ContentStatus.DRAFT);
        assertThat(response.createdAt()).isEqualTo(CREATED);
        assertThat(response.updatedAt()).isEqualTo(UPDATED);
    }

    @Test
    @DisplayName("AdminQuestionQueryMapper маппит детали со структурой")
    void shouldMapAdminDetailsWithStructure() {
        UUID optionUuid = UUID.randomUUID();
        UUID pairUuid = UUID.randomUUID();
        UUID itemUuid = UUID.randomUUID();

        AdminQuestionDetailsView view = new AdminQuestionDetailsView(
                QUESTION_UUID, TOPIC_UUID, "java", ContentStatus.PUBLISHED,
                "q1", "Question", "Answer", "Explanation",
                QuestionType.MATCHING, (short) 2, "JUNIOR", "Junior",
                ContentStatus.PUBLISHED, CREATED, UPDATED, PUBLISHED,
                List.of(new AdminQuestionOptionView(optionUuid, "A", true, 1)),
                List.of(new AdminQuestionMatchingPairView(pairUuid, "L", "R", 1)),
                List.of(new AdminQuestionOrderItemView(itemUuid, "Step", 1)));

        AdminQuestionDetailsResponse response = adminMapper.toDetailsResponse(view);

        assertThat(response.referenceAnswer()).isEqualTo("Answer");
        assertThat(response.explanation()).isEqualTo("Explanation");
        assertThat(response.publishedAt()).isEqualTo(PUBLISHED);
        assertThat(response.options()).singleElement()
                .satisfies(option -> {
                    assertThat(option.uuid()).isEqualTo(optionUuid);
                    assertThat(option.text()).isEqualTo("A");
                    assertThat(option.correct()).isTrue();
                    assertThat(option.sortOrder()).isEqualTo(1);
                });
        assertThat(response.matchingPairs()).singleElement()
                .satisfies(pair -> {
                    assertThat(pair.uuid()).isEqualTo(pairUuid);
                    assertThat(pair.leftText()).isEqualTo("L");
                    assertThat(pair.rightText()).isEqualTo("R");
                    assertThat(pair.sortOrder()).isEqualTo(1);
                });
        assertThat(response.orderItems()).singleElement()
                .satisfies(item -> {
                    assertThat(item.uuid()).isEqualTo(itemUuid);
                    assertThat(item.text()).isEqualTo("Step");
                    assertThat(item.correctOrder()).isEqualTo(1);
                });
    }

    @Test
    @DisplayName("AdminQuestionQueryMapper маппит пустую структуру")
    void shouldMapAdminDetailsWithoutStructure() {
        AdminQuestionDetailsView view = new AdminQuestionDetailsView(
                QUESTION_UUID, TOPIC_UUID, "java", ContentStatus.DRAFT,
                "q1", "Question", null, null,
                QuestionType.FREE_TEXT, (short) 2, "JUNIOR", "Junior",
                ContentStatus.DRAFT, CREATED, UPDATED, null,
                List.of(), List.of(), List.of());

        AdminQuestionDetailsResponse response = adminMapper.toDetailsResponse(view);

        assertThat(response.options()).isEmpty();
        assertThat(response.matchingPairs()).isEmpty();
        assertThat(response.orderItems()).isEmpty();
        assertThat(response.publishedAt()).isNull();
    }

    @Test
    @DisplayName("PublicQuestionQueryMapper маппит список и детали")
    void shouldMapPublicListAndDetails() {
        PublicQuestionListView listView = new PublicQuestionListView(
                QUESTION_UUID, TOPIC_UUID, "java", "q1", "Question",
                QuestionType.FREE_TEXT, (short) 2, "JUNIOR", "Junior");

        PublicQuestionListResponse list = publicMapper.toListResponse(listView);

        assertThat(list.uuid()).isEqualTo(QUESTION_UUID);
        assertThat(list.type()).isEqualTo(QuestionType.FREE_TEXT);
        assertThat(list.levelName()).isEqualTo("Junior");

        PublicQuestionDetailsView detailsView = new PublicQuestionDetailsView(
                QUESTION_UUID, TOPIC_UUID, "java", "q1", "Question",
                QuestionType.FREE_TEXT, (short) 2, "JUNIOR", "Junior");

        PublicQuestionDetailsResponse details = publicMapper.toDetailsResponse(detailsView);

        assertThat(details.slug()).isEqualTo("q1");
        assertThat(details.levelCode()).isEqualTo("JUNIOR");
    }

    @Test
    @DisplayName("PublicQuestionQueryMapper маппит ответ со структурой")
    void shouldMapPublicAnswerWithStructure() {
        PublicQuestionAnswerView view = new PublicQuestionAnswerView(
                QuestionType.SINGLE_CHOICE, "Answer", "Explanation",
                List.of(new PublicAnswerOptionView("A", true, 1)),
                List.of(new PublicAnswerMatchingPairView("L", "R", 1)),
                List.of(new PublicAnswerOrderItemView("Step", 1)));

        PublicQuestionAnswerResponse response = publicMapper.toAnswerResponse(view);

        assertThat(response.type()).isEqualTo(QuestionType.SINGLE_CHOICE);
        assertThat(response.referenceAnswer()).isEqualTo("Answer");
        assertThat(response.explanation()).isEqualTo("Explanation");
        assertThat(response.options()).singleElement()
                .satisfies(option -> {
                    assertThat(option.text()).isEqualTo("A");
                    assertThat(option.correct()).isTrue();
                    assertThat(option.sortOrder()).isEqualTo(1);
                });
        assertThat(response.matchingPairs()).singleElement()
                .satisfies(pair -> {
                    assertThat(pair.leftText()).isEqualTo("L");
                    assertThat(pair.rightText()).isEqualTo("R");
                    assertThat(pair.sortOrder()).isEqualTo(1);
                });
        assertThat(response.orderItems()).singleElement()
                .satisfies(item -> {
                    assertThat(item.text()).isEqualTo("Step");
                    assertThat(item.correctOrder()).isEqualTo(1);
                });
    }

    @Test
    @DisplayName("PublicQuestionQueryMapper маппит пустую структуру")
    void shouldMapPublicAnswerWithoutStructure() {
        PublicQuestionAnswerView view = new PublicQuestionAnswerView(
                QuestionType.FREE_TEXT, "Answer", null,
                List.of(), List.of(), List.of());

        PublicQuestionAnswerResponse response = publicMapper.toAnswerResponse(view);

        assertThat(response.options()).isEmpty();
        assertThat(response.matchingPairs()).isEmpty();
        assertThat(response.orderItems()).isEmpty();
    }
}
