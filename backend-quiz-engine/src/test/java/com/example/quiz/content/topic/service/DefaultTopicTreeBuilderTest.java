package com.example.quiz.content.topic.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.TopicTreeNode;
import com.example.quiz.content.topic.query.TopicListView;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("DefaultTopicTreeBuilder")
class DefaultTopicTreeBuilderTest {

    private static final TopicNodeFactory<TopicTreeNode> FACTORY = (item, depth, children) -> {
        TopicListView view = (TopicListView) item;
        return TopicTreeNode.of(
                view.uuid().toString(),
                view.slug(),
                view.name(),
                view.description(),
                depth,
                ContentStatus.valueOf(view.status()),
                view.sortOrder(),
                0,
                children
        );
    };

    private final DefaultTopicTreeBuilder<TopicListView, TopicTreeNode> builder =
            new DefaultTopicTreeBuilder<>();

    @Nested
    @DisplayName("Построение дерева")
    class Building {

        @Test
        @DisplayName("Пустой список → пустое дерево")
        void shouldReturnEmptyForEmptyList() {
            assertThat(builder.buildTree(List.of(), FACTORY)).isEmpty();
        }

        @Test
        @DisplayName("Один корень без детей")
        void shouldBuildSingleRoot() {
            TopicListView root = topic("java", UUID.randomUUID(), null, 10);

            List<TopicTreeNode> tree = builder.buildTree(List.of(root), FACTORY);

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).slug()).isEqualTo("java");
            assertThat(tree.get(0).children()).isEmpty();
            assertThat(tree.get(0).depth()).isZero();
        }

        @Test
        @DisplayName("Собирает вложенную иерархию из плоского списка")
        void shouldBuildNestedHierarchy() {
            UUID java = UUID.randomUUID();
            UUID core = UUID.randomUUID();
            UUID oop = UUID.randomUUID();
            UUID collections = UUID.randomUUID();

            List<TopicListView> items = List.of(
                    topic("java", java, null, 10),
                    topic("core", core, java, 20),
                    topic("oop", oop, core, 30),
                    topic("collections", collections, java, 40)
            );

            List<TopicTreeNode> tree = builder.buildTree(items, FACTORY);

            assertThat(tree).hasSize(1);
            TopicTreeNode javaNode = tree.get(0);
            assertThat(javaNode.slug()).isEqualTo("java");
            assertThat(javaNode.children()).extracting(TopicTreeNode::slug)
                    .containsExactly("core", "collections");

            TopicTreeNode coreNode = javaNode.children().get(0);
            assertThat(coreNode.children()).extracting(TopicTreeNode::slug)
                    .containsExactly("oop");
        }

        @Test
        @DisplayName("Несколько корней сортируются между собой")
        void shouldSortMultipleRoots() {
            UUID java = UUID.randomUUID();
            UUID kotlin = UUID.randomUUID();
            UUID sql = UUID.randomUUID();

            List<TopicListView> items = List.of(
                    topic("kotlin", kotlin, null, 20),
                    topic("sql", sql, null, 30),
                    topic("java", java, null, 10)
            );

            List<TopicTreeNode> tree = builder.buildTree(items, FACTORY);

            assertThat(tree).extracting(TopicTreeNode::slug)
                    .containsExactly("java", "kotlin", "sql");
        }
    }

    @Nested
    @DisplayName("Глубина")
    class Depth {

        @Test
        @DisplayName("Глубина растёт от корня к внуку")
        void shouldComputeDepthRecursively() {
            UUID java = UUID.randomUUID();
            UUID core = UUID.randomUUID();
            UUID oop = UUID.randomUUID();

            List<TopicTreeNode> tree = builder.buildTree(List.of(
                    topic("java", java, null, 10),
                    topic("core", core, java, 10),
                    topic("oop", oop, core, 10)
            ), FACTORY);

            TopicTreeNode coreNode = tree.get(0).children().get(0);

            assertThat(tree.get(0).depth()).isZero();
            assertThat(coreNode.depth()).isEqualTo(1);
            assertThat(coreNode.children().get(0).depth()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("Сортировка")
    class Sorting {

        @Test
        @DisplayName("Дети сортируются по sortOrder")
        void shouldSortChildrenBySortOrder() {
            UUID root = UUID.randomUUID();
            UUID third = UUID.randomUUID();
            UUID first = UUID.randomUUID();
            UUID second = UUID.randomUUID();

            List<TopicTreeNode> tree = builder.buildTree(List.of(
                    topic("root", root, null, 0),
                    topic("third", third, root, 30),
                    topic("first", first, root, 10),
                    topic("second", second, root, 20)
            ), FACTORY);

            assertThat(tree.get(0).children()).extracting(TopicTreeNode::slug)
                    .containsExactly("first", "second", "third");
        }

        @Test
        @DisplayName("При равном sortOrder дети сортируются по uuid")
        void shouldTiebreakChildrenByUuid() {
            UUID root = UUID.randomUUID();
            UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
            UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
            UUID third = UUID.fromString("00000000-0000-0000-0000-000000000003");

            List<TopicTreeNode> tree = builder.buildTree(List.of(
                    topic("root", root, null, 0),
                    topic("third", third, root, 10),
                    topic("first", first, root, 10),
                    topic("second", second, root, 10)
            ), FACTORY);

            assertThat(tree.get(0).children()).extracting(TopicTreeNode::uuid)
                    .containsExactly(first.toString(), second.toString(), third.toString());
        }

        @Test
        @DisplayName("При равном sortOrder корни сортируются по uuid")
        void shouldTiebreakRootsByUuid() {
            UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
            UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");

            List<TopicTreeNode> tree = builder.buildTree(List.of(
                    topic("second", second, null, 10),
                    topic("first", first, null, 10)
            ), FACTORY);

            assertThat(tree).extracting(TopicTreeNode::uuid)
                    .containsExactly(first.toString(), second.toString());
        }
    }

    @Nested
    @DisplayName("Узлы с отсутствующим родителем")
    class OrphanNodes {

        @Test
        @DisplayName("Тема с отсутствующим родителем становится корнем")
        void shouldPromoteOrphanToRoot() {
            UUID orphan = UUID.randomUUID();

            List<TopicTreeNode> tree = builder.buildTree(List.of(
                    topic("orphan", orphan, UUID.randomUUID(), 10)
            ), FACTORY);

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).slug()).isEqualTo("orphan");
            assertThat(tree.get(0).depth()).isZero();
        }

        @Test
        @DisplayName("Дети «осиротевшей» темы остаются при ней")
        void shouldKeepChildrenOfOrphanNode() {
            UUID orphan = UUID.randomUUID();
            UUID childOfOrphan = UUID.randomUUID();

            List<TopicTreeNode> tree = builder.buildTree(List.of(
                    topic("orphan", orphan, UUID.randomUUID(), 10),
                    topic("child", childOfOrphan, orphan, 10)
            ), FACTORY);

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).children()).extracting(TopicTreeNode::slug)
                    .containsExactly("child");
            assertThat(tree.get(0).children().get(0).depth()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("Неподдерживаемый тип")
    class UnsupportedType {

        @Test
        @DisplayName("Бросает исключение для неизвестного типа элемента")
        void shouldRejectUnsupportedItemType() {
            DefaultTopicTreeBuilder<String, String> stringBuilder = new DefaultTopicTreeBuilder<>();

            assertThatThrownBy(() -> stringBuilder.buildTree(List.of("java"), (item, depth, children) -> "node"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Неподдерживаемый тип");
        }
    }

    private TopicListView topic(String slug, UUID uuid, UUID parentUuid, int sortOrder) {
        return new TopicListView(
                uuid,
                slug,
                "Name " + slug,
                "Description " + slug,
                parentUuid,
                "PUBLISHED",
                sortOrder,
                0L
        );
    }
}
