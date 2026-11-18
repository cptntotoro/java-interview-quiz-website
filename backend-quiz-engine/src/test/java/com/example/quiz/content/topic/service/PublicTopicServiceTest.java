package com.example.quiz.content.topic.service;

import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.PublicTopicTreeNode;
import com.example.quiz.content.topic.query.TopicListView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("PublicTopicService")
class PublicTopicServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private PublicTopicService service;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void clearTreeCache() {
        Cache cache = cacheManager.getCache("topicTree");
        if (cache != null) {
            cache.clear();
        }
    }

    @Nested
    @DisplayName("Список тем для навигации")
    class FindPublished {

        @Test
        @DisplayName("Возвращает все опубликованные темы без пагинации")
        void shouldReturnAllPublishedTopicsWithoutPagination() {
            for (int i = 0; i < 50; i++) {
                insertTopic("topic-" + i, "java", null, ContentStatus.PUBLISHED, i);
            }
            insertTopic("draft", null, null, ContentStatus.DRAFT, 100);

            List<TopicListView> topics = service.findPublished();

            assertThat(topics).hasSize(50);
            assertThat(topics).extracting(TopicListView::slug)
                    .doesNotContain("draft");
        }

        @Test
        @DisplayName("Отдаёт счётчик опубликованных вопросов для каждой темы")
        void shouldExposeQuestionCountForEveryTopic() {
            UUID java = insertTopic("java", null, null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", null, null, ContentStatus.PUBLISHED, 20);

            insertQuestion(java, "q1", ContentStatus.PUBLISHED);
            insertQuestion(java, "q2", ContentStatus.PUBLISHED);
            insertQuestion(java, "q-draft", ContentStatus.DRAFT);
            insertQuestion(core, "q3", ContentStatus.PUBLISHED);

            List<TopicListView> topics = service.findPublished();

            assertThat(topics).filteredOn(topic -> topic.slug().equals("java"))
                    .singleElement()
                    .extracting(TopicListView::questionCount)
                    .isEqualTo(2L);
            assertThat(topics).filteredOn(topic -> topic.slug().equals("core"))
                    .singleElement()
                    .extracting(TopicListView::questionCount)
                    .isEqualTo(1L);
        }

        @Test
        @DisplayName("Возвращает пустой список, если нет опубликованных тем")
        void shouldReturnEmptyWhenNothingPublished() {
            insertTopic("draft", null, null, ContentStatus.DRAFT, 10);

            assertThat(service.findPublished()).isEmpty();
        }

        @Test
        @DisplayName("Не показывает опубликованную тему с неопубликованным предком")
        void shouldExcludePublishedTopicWithUnpublishedAncestor() {
            UUID draftRoot = insertTopic("java", null, null, ContentStatus.DRAFT, 10);
            UUID publishedChild = insertTopic("core", null, draftRoot, ContentStatus.PUBLISHED, 20);
            insertTopic("oop", null, publishedChild, ContentStatus.PUBLISHED, 30);

            assertThat(service.findPublished()).extracting(TopicListView::slug)
                    .doesNotContain("core", "oop");
            assertThat(service.getTree()).isEmpty();
            assertThatThrownBy(() -> service.findPublishedBySlug("core"))
                    .isInstanceOf(TopicNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Детали темы для breadcrumb")
    class FindPublishedBySlug {

        @Test
        @DisplayName("Возвращает тему с родителем и счётчиком вопросов")
        void shouldReturnTopicWithParentAndQuestionCount() {
            UUID parent = insertTopic("java", null, null, ContentStatus.PUBLISHED, 10);
            UUID child = insertTopic("core", null, parent, ContentStatus.PUBLISHED, 20);
            insertQuestion(child, "q1", ContentStatus.PUBLISHED);
            insertQuestion(child, "q2", ContentStatus.PUBLISHED);

            TopicListView details = service.findPublishedBySlug("core");

            assertThat(details.uuid()).isEqualTo(child);
            assertThat(details.parentUuid()).isEqualTo(parent);
            assertThat(details.questionCount()).isEqualTo(2L);
        }

        @Test
        @DisplayName("Возвращает 404-исключение для черновика")
        void shouldThrowForDraftTopic() {
            insertTopic("draft", null, null, ContentStatus.DRAFT, 10);

            assertThatThrownBy(() -> service.findPublishedBySlug("draft"))
                    .isInstanceOf(TopicNotFoundException.class);
        }

        @ParameterizedTest(name = "payload = {0}")
        @ValueSource(strings = {
                "' OR '1'='1",
                "java'; DROP TABLE topic; --",
                "java' UNION SELECT uuid FROM topic --"
        })
        @DisplayName("Не выполняет SQL-инъекцию в slug")
        void shouldNotExecuteSqlFromSlug(String payload) {
            insertTopic("java", null, null, ContentStatus.PUBLISHED, 10);

            assertThatThrownBy(() -> service.findPublishedBySlug(payload))
                    .isInstanceOf(TopicNotFoundException.class);

            assertThat(service.findPublished()).extracting(TopicListView::slug)
                    .containsExactly("java");
        }
    }

    @Nested
    @DisplayName("Дерево тем для навигации")
    class GetTree {

        @Test
        @DisplayName("Строит вложенное дерево с количеством вопросов в каждом узле")
        void shouldBuildNestedTreeWithQuestionCounts() {
            UUID java = insertTopic("java", null, null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", null, java, ContentStatus.PUBLISHED, 20);
            UUID oop = insertTopic("oop", null, core, ContentStatus.PUBLISHED, 30);

            insertQuestion(java, "q-java", ContentStatus.PUBLISHED);
            insertQuestion(core, "q-core-1", ContentStatus.PUBLISHED);
            insertQuestion(core, "q-core-2", ContentStatus.PUBLISHED);

            List<PublicTopicTreeNode> tree = service.getTree();

            assertThat(tree).hasSize(1);
            PublicTopicTreeNode javaNode = tree.get(0);
            assertThat(javaNode.slug()).isEqualTo("java");
            assertThat(javaNode.questionCount()).isEqualTo(1L);
            assertThat(javaNode.children()).hasSize(1);

            PublicTopicTreeNode coreNode = javaNode.children().get(0);
            assertThat(coreNode.slug()).isEqualTo("core");
            assertThat(coreNode.questionCount()).isEqualTo(2L);
            assertThat(coreNode.children()).extracting(PublicTopicTreeNode::slug)
                    .containsExactly("oop");

            PublicTopicTreeNode oopNode = coreNode.children().get(0);
            assertThat(oopNode.questionCount()).isZero();
            assertThat(oopNode.children()).isEmpty();
        }

        @Test
        @DisplayName("Не включает неопубликованные темы в навигацию")
        void shouldExcludeNonPublishedTopics() {
            UUID java = insertTopic("java", null, null, ContentStatus.PUBLISHED, 10);
            insertTopic("draft", null, java, ContentStatus.DRAFT, 20);
            insertTopic("archived", null, java, ContentStatus.ARCHIVED, 30);

            List<PublicTopicTreeNode> tree = service.getTree();

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).children()).isEmpty();
        }

        @Test
        @DisplayName("Поднимает тему в корень, если её родитель не опубликован")
        void shouldPromoteTopicWhoseParentIsHidden() {
            insertTopic("java", null, null, ContentStatus.DRAFT, 10);
            UUID publishedRoot = insertTopic("kotlin", null, null, ContentStatus.PUBLISHED, 20);
            UUID child = insertTopic("core", null, publishedRoot, ContentStatus.PUBLISHED, 30);
            insertTopic("hidden-parent", null, null, ContentStatus.DRAFT, 40);
            UUID visible = insertTopic("visible", null, null, ContentStatus.PUBLISHED, 50);

            List<PublicTopicTreeNode> tree = service.getTree();

            List<String> rootSlugs = tree.stream().map(PublicTopicTreeNode::slug).toList();
            assertThat(rootSlugs).contains("kotlin", "visible");
            assertThat(rootSlugs).doesNotContain("java", "hidden-parent");

            assertThat(nodeBySlug(tree, "kotlin").children())
                    .extracting(PublicTopicTreeNode::slug)
                    .containsExactly("core");
            assertThat(nodeBySlug(tree, "core").uuid()).isEqualTo(child.toString());
            assertThat(nodeBySlug(tree, "visible").uuid()).isEqualTo(visible.toString());
        }

        @Test
        @DisplayName("Возвращает все уровни без ограничения пагинации")
        void shouldReturnDeepTreeWithoutPagination() {
            UUID root = insertTopic("root", null, null, ContentStatus.PUBLISHED, 0);
            UUID current = root;

            for (int depth = 1; depth <= 20; depth++) {
                current = insertTopic("level-" + depth, null, current, ContentStatus.PUBLISHED, depth);
            }

            List<PublicTopicTreeNode> tree = service.getTree();

            assertThat(tree).hasSize(1);
            PublicTopicTreeNode node = tree.get(0);
            int depth = 0;
            while (!node.children().isEmpty()) {
                node = node.children().get(0);
                depth++;
            }

            assertThat(depth).isEqualTo(20);
            assertThat(node.slug()).isEqualTo("level-20");
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private PublicTopicTreeNode nodeBySlug(List<PublicTopicTreeNode> nodes, String slug) {
        return nodes.stream()
                .flatMap(this::descendants)
                .filter(node -> slug.equals(node.slug()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Тема не найдена в дереве: " + slug));
    }

    private Stream<PublicTopicTreeNode> descendants(PublicTopicTreeNode node) {
        return Stream.concat(
                Stream.of(node),
                node.children().stream().flatMap(this::descendants)
        );
    }

    private UUID insertTopic(String slug, String description, UUID parentUuid,
                             ContentStatus status, int sortOrder) {
        UUID uuid = UUID.randomUUID();
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, CAST(? AS UUID), ?, ?, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param("Topic " + slug)
                .param(description)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(sortOrder)
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private void insertQuestion(UUID topicUuid, String slug, ContentStatus status) {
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
