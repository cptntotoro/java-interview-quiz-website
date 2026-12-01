package com.example.quiz.content.topic.batch;

import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.content.topic.dto.AdminTopicBatchItemRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("TopicBatchPlanner")
class TopicBatchPlannerTest {

    @Nested
    @DisplayName("Построение уровней вставки")
    class BuildPlan {

        @Test
        @DisplayName("Одиночная корневая тема попадает в уровень 0")
        void shouldPutSingleRootIntoFirstLevel() {
            TopicBatchPlanner.Plan plan = TopicBatchPlanner.plan(List.of(item("java", null)));

            assertThat(levelSlugs(plan, 0)).containsExactly("java");
            assertThat(plan.levels()).hasSize(1);
            assertThat(plan.batchSlugs()).containsExactly("java");
        }

        @Test
        @DisplayName("Родитель вставляется раньше ребёнка, даже если указан позже")
        void shouldOrderParentBeforeChild() {
            TopicBatchPlanner.Plan plan = TopicBatchPlanner.plan(List.of(
                    item("core", "java"),
                    item("java", null)
            ));

            assertThat(plan.levels()).hasSize(2);
            assertThat(levelSlugs(plan, 0)).containsExactly("java");
            assertThat(levelSlugs(plan, 1)).containsExactly("core");
        }

        @Test
        @DisplayName("Цепочка родителей раскладывается по возрастающим уровням")
        void shouldBuildLevelsForChain() {
            TopicBatchPlanner.Plan plan = TopicBatchPlanner.plan(List.of(
                    item("oop", "core"),
                    item("generics", "oop"),
                    item("java", null),
                    item("core", "java")
            ));

            assertThat(plan.levels()).hasSize(4);
            assertThat(levelSlugs(plan, 0)).containsExactly("java");
            assertThat(levelSlugs(plan, 1)).containsExactly("core");
            assertThat(levelSlugs(plan, 2)).containsExactly("oop");
            assertThat(levelSlugs(plan, 3)).containsExactly("generics");
        }

        @Test
        @DisplayName("Внешний родитель не создаёт дополнительного уровня")
        void shouldTreatExternalParentAsRootLevel() {
            TopicBatchPlanner.Plan plan = TopicBatchPlanner.plan(List.of(
                    item("core", "java"),
                    item("kotlin", null)
            ));

            assertThat(plan.levels()).hasSize(1);
            assertThat(levelSlugs(plan, 0)).containsExactly("core", "kotlin");
        }

        @Test
        @DisplayName("Порядок корней внутри уровня совпадает с порядком запроса")
        void shouldKeepRootOrder() {
            TopicBatchPlanner.Plan plan = TopicBatchPlanner.plan(List.of(
                    item("kotlin", null),
                    item("java", null),
                    item("sql", null)
            ));

            assertThat(levelSlugs(plan, 0)).containsExactly("kotlin", "java", "sql");
        }
    }

    @Nested
    @DisplayName("Ошибки входных данных")
    class Validation {

        @Test
        @DisplayName("Отклоняет дубликат slug внутри батча")
        void shouldRejectDuplicateSlug() {
            assertThatThrownBy(() -> TopicBatchPlanner.plan(List.of(
                    item("java", null),
                    item("java", null)
            )))
                    .isInstanceOf(DuplicateSlugException.class);
        }

        @Test
        @DisplayName("Отклоняет тему, которая является собственным родителем")
        void shouldRejectSelfParent() {
            assertThatThrownBy(() -> TopicBatchPlanner.plan(List.of(item("java", "java"))))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("собственным родителем");
        }

        @Test
        @DisplayName("Отклоняет цикл между темами батча")
        void shouldRejectCycle() {
            assertThatThrownBy(() -> TopicBatchPlanner.plan(List.of(
                    item("java", "core"),
                    item("core", "oop"),
                    item("oop", "java")
            )))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("цикл");
        }
    }

    private static List<String> levelSlugs(TopicBatchPlanner.Plan plan, int level) {
        return plan.levels().get(level).stream()
                .map(AdminTopicBatchItemRequest::slug)
                .toList();
    }

    private static AdminTopicBatchItemRequest item(String slug, String parentSlug) {
        return new AdminTopicBatchItemRequest(slug, "Name " + slug, null, parentSlug);
    }
}
