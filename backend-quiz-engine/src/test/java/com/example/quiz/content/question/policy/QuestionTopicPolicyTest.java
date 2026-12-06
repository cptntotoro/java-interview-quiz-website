package com.example.quiz.content.question.policy;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.service.TopicHierarchyPolicy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

@ExtendWith(MockitoExtension.class)
@DisplayName("QuestionTopicPolicy")
class QuestionTopicPolicyTest {

    private static final Instant NOW = Instant.parse("2026-01-01T10:00:00Z");
    private static final UUID TOPIC_UUID = UUID.randomUUID();

    @Mock
    private TopicHierarchyPolicy hierarchyPolicy;

    @InjectMocks
    private QuestionTopicPolicy policy;

    private static Topic topic(ContentStatus status) {
        Topic topic = Topic.createDraft("java", "Java", null, null, 1, NOW);
        if (status == ContentStatus.PUBLISHED) {
            topic.publish(NOW);
        } else if (status == ContentStatus.ARCHIVED) {
            topic.archive(NOW, UUID.randomUUID());
        }
        return topic;
    }

    @Nested
    @DisplayName("Проверка темы для создания и редактирования")
    class AcceptsContent {

        @Test
        @DisplayName("Пропускает черновик без архивных предков")
        void shouldAcceptDraftTopic() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.DRAFT));
            given(hierarchyPolicy.findArchivedAncestorSlugs(TOPIC_UUID)).willReturn(List.of());

            assertThatCode(() -> policy.validateAcceptsContent(TOPIC_UUID))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Отклоняет архивную тему")
        void shouldRejectArchivedTopic() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.ARCHIVED));

            assertThatThrownBy(() -> policy.validateAcceptsContent(TOPIC_UUID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("архивной теме")
                    .hasMessageContaining("java");
        }

        @Test
        @DisplayName("Отклоняет тему с архивными предками")
        void shouldRejectArchivedAncestors() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.DRAFT));
            given(hierarchyPolicy.findArchivedAncestorSlugs(TOPIC_UUID))
                    .willReturn(List.of("root", "backend"));

            assertThatThrownBy(() -> policy.validateAcceptsContent(TOPIC_UUID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("архивны предки")
                    .hasMessageContaining("root");
        }

        @Test
        @DisplayName("Пробрасывает 404 для отсутствующей темы")
        void shouldPropagateMissingTopic() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID))
                    .willThrow(new TopicNotFoundException(TOPIC_UUID));

            assertThatThrownBy(() -> policy.validateAcceptsContent(TOPIC_UUID))
                    .isInstanceOf(TopicNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Проверка опубликованной цепочки")
    class PublishedChain {

        @Test
        @DisplayName("Пропускает опубликованную тему с опубликованными предками")
        void shouldAcceptPublishedChain() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.PUBLISHED));

            assertThatCode(() -> policy.validatePublishedChain(TOPIC_UUID))
                    .doesNotThrowAnyException();

            then(hierarchyPolicy).should().validateAncestorsPublished(TOPIC_UUID);
        }

        @Test
        @DisplayName("Отклоняет черновик")
        void shouldRejectDraft() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.DRAFT));

            assertThatThrownBy(() -> policy.validatePublishedChain(TOPIC_UUID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("тема не опубликована")
                    .hasMessageContaining("DRAFT");
        }

        @Test
        @DisplayName("Отклоняет архивную тему")
        void shouldRejectArchived() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.ARCHIVED));

            assertThatThrownBy(() -> policy.validatePublishedChain(TOPIC_UUID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("ARCHIVED");
        }

        @Test
        @DisplayName("Пробрасывает ошибку неопубликованного предка")
        void shouldPropagateUnpublishedAncestor() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.PUBLISHED));
            org.mockito.BDDMockito.willThrow(new IllegalStateException("ancestor"))
                    .given(hierarchyPolicy).validateAncestorsPublished(TOPIC_UUID);

            assertThatThrownBy(() -> policy.validatePublishedChain(TOPIC_UUID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessage("ancestor");
        }
    }

    @Nested
    @DisplayName("Восстановление вопроса")
    class Restore {

        @Test
        @DisplayName("Пропускает неархивную тему")
        void shouldAcceptNonArchived() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.PUBLISHED));

            assertThatCode(() -> policy.validateNotArchived(TOPIC_UUID))
                    .doesNotThrowAnyException();
        }

        @Test
        @DisplayName("Отклоняет архивную тему")
        void shouldRejectArchived() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.ARCHIVED));

            assertThatThrownBy(() -> policy.validateNotArchived(TOPIC_UUID))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("восстановите тему");
        }
    }

    @Nested
    @DisplayName("Признак опубликованной цепочки")
    class IsPublishedChain {

        @Test
        @DisplayName("Возвращает true для опубликованной темы с опубликованными предками")
        void shouldReturnTrue() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.PUBLISHED));
            given(hierarchyPolicy.ancestorsPublished(TOPIC_UUID)).willReturn(true);

            assertThat(policy.isPublishedChain(TOPIC_UUID)).isTrue();
        }

        @Test
        @DisplayName("Возвращает false для неопубликованной темы и не проверяет предков")
        void shouldReturnFalseForDraft() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.DRAFT));

            assertThat(policy.isPublishedChain(TOPIC_UUID)).isFalse();

            then(hierarchyPolicy).should(never()).ancestorsPublished(TOPIC_UUID);
        }

        @Test
        @DisplayName("Возвращает false, если предок не опубликован")
        void shouldReturnFalseForUnpublishedAncestor() {
            given(hierarchyPolicy.requireTopic(TOPIC_UUID)).willReturn(topic(ContentStatus.PUBLISHED));
            given(hierarchyPolicy.ancestorsPublished(TOPIC_UUID)).willReturn(false);

            assertThat(policy.isPublishedChain(TOPIC_UUID)).isFalse();
        }
    }
}
