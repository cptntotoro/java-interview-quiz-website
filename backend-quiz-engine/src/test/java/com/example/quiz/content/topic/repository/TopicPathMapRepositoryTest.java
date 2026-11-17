package com.example.quiz.content.topic.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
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
@DisplayName("TopicPathMapRepository")
class TopicPathMapRepositoryTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private TopicPathMapRepository repository;

    @Autowired
    private JdbcClient jdbcClient;

    @Nested
    @DisplayName("Потомки")
    class Descendants {

        @Test
        @DisplayName("Корневая тема без детей → пустой список")
        void shouldReturnEmptyForRootWithoutChildren() {
            UUID root = createTopic("java", null);

            assertThat(repository.findDescendantUuids(root)).isEmpty();
        }

        @Test
        @DisplayName("Возвращает вложенных потомков")
        void shouldReturnNestedDescendants() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);

            assertThat(repository.findDescendantUuids(java))
                    .containsExactlyInAnyOrder(core, oop);
            assertThat(repository.findDescendantUuids(core)).containsExactly(oop);
        }

        @Test
        @DisplayName("Возвращает потомков всех веток")
        void shouldReturnDescendantsOfAllBranches() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID collections = createTopic("collections", java);
            UUID oop = createTopic("oop", core);
            UUID stream = createTopic("stream", collections);

            assertThat(repository.findDescendantUuids(java))
                    .containsExactlyInAnyOrder(core, collections, oop, stream);
            assertThat(repository.findDescendantUuids(core)).containsExactly(oop);
            assertThat(repository.findDescendantUuids(collections)).containsExactly(stream);
        }

        @Test
        @DisplayName("Не включает саму тему")
        void shouldNotIncludeSelf() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            createTopic("oop", core);

            assertThat(repository.findDescendantUuids(java)).doesNotContain(java);
            assertThat(repository.findDescendantUuids(core)).doesNotContain(core);
        }

        @Test
        @DisplayName("Не возвращает потомков другой ветки")
        void shouldNotReturnTopicsFromAnotherBranch() {
            UUID java = createTopic("java", null);
            createTopic("core", java);

            UUID kotlin = createTopic("kotlin", null);
            UUID coroutines = createTopic("coroutines", kotlin);

            assertThat(repository.findDescendantUuids(java))
                    .doesNotContain(kotlin, coroutines);
        }

        @Test
        @DisplayName("Несуществующая тема → пустой список")
        void shouldReturnEmptyForNonExistentTopic() {
            assertThat(repository.findDescendantUuids(UUID.randomUUID())).isEmpty();
        }
    }

    @Nested
    @DisplayName("Предки")
    class Ancestors {

        @Test
        @DisplayName("Корневая тема → пустой список")
        void shouldReturnEmptyForRoot() {
            UUID root = createTopic("java", null);

            assertThat(repository.findAncestorUuids(root)).isEmpty();
        }

        @Test
        @DisplayName("Возвращает предков от корня к родителю")
        void shouldReturnAncestorsFromRootToParent() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);

            assertThat(repository.findAncestorUuids(oop)).containsExactly(java, core);
            assertThat(repository.findAncestorUuids(core)).containsExactly(java);
        }

        @Test
        @DisplayName("Возвращает предков только своей ветки")
        void shouldReturnAncestorsOfOwnBranchOnly() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);

            UUID kotlin = createTopic("kotlin", null);
            createTopic("coroutines", kotlin);

            assertThat(repository.findAncestorUuids(oop))
                    .containsExactly(java, core)
                    .doesNotContain(kotlin);
        }

        @Test
        @DisplayName("Не включает саму тему")
        void shouldNotIncludeSelf() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);

            assertThat(repository.findAncestorUuids(core)).doesNotContain(core);
        }

        @Test
        @DisplayName("Несуществующая тема → пустой список")
        void shouldReturnEmptyForNonExistentTopic() {
            assertThat(repository.findAncestorUuids(UUID.randomUUID())).isEmpty();
        }
    }

    @Nested
    @DisplayName("Глубина вложенности")
    class Depth {

        @Test
        @DisplayName("Прямой ребёнок имеет глубину 1")
        void shouldReturnOneForDirectChild() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);

            assertThat(repository.findDepth(java, core)).isEqualTo(1);
        }

        @Test
        @DisplayName("Внук имеет глубину 2")
        void shouldReturnTwoForGrandchild() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);

            assertThat(repository.findDepth(java, oop)).isEqualTo(2);
        }

        @Test
        @DisplayName("Тема относительно самой себя имеет глубину 0")
        void shouldReturnZeroForSelf() {
            UUID java = createTopic("java", null);

            assertThat(repository.findDepth(java, java)).isZero();
        }

        @Test
        @DisplayName("Несвязанная тема имеет глубину 0")
        void shouldReturnZeroForUnrelatedTopic() {
            UUID java = createTopic("java", null);
            UUID kotlin = createTopic("kotlin", null);

            assertThat(repository.findDepth(java, kotlin)).isZero();
        }

        @Test
        @DisplayName("Несуществующая тема имеет глубину 0")
        void shouldReturnZeroForNonExistentTopic() {
            UUID java = createTopic("java", null);

            assertThat(repository.findDepth(java, UUID.randomUUID())).isZero();
        }
    }

    @Nested
    @DisplayName("Проверка потомка")
    class IsDescendant {

        @Test
        @DisplayName("Возвращает true для прямого и вложенного потомка")
        void shouldReturnTrueForDescendants() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);

            assertThat(repository.isDescendant(java, core)).isTrue();
            assertThat(repository.isDescendant(java, oop)).isTrue();
            assertThat(repository.isDescendant(core, oop)).isTrue();
        }

        @Test
        @DisplayName("Возвращает false для обратного направления")
        void shouldReturnFalseForReverseDirection() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);

            assertThat(repository.isDescendant(core, java)).isFalse();
        }

        @Test
        @DisplayName("Возвращает false для самой темы")
        void shouldReturnFalseForSelf() {
            UUID java = createTopic("java", null);

            assertThat(repository.isDescendant(java, java)).isFalse();
        }

        @Test
        @DisplayName("Возвращает false для несвязанных тем")
        void shouldReturnFalseForUnrelatedTopics() {
            UUID java = createTopic("java", null);
            UUID kotlin = createTopic("kotlin", null);

            assertThat(repository.isDescendant(java, kotlin)).isFalse();
            assertThat(repository.isDescendant(kotlin, java)).isFalse();
        }

        @Test
        @DisplayName("Возвращает false для несуществующих тем")
        void shouldReturnFalseForNonExistentTopics() {
            UUID java = createTopic("java", null);
            UUID fake = UUID.randomUUID();

            assertThat(repository.isDescendant(java, fake)).isFalse();
            assertThat(repository.isDescendant(fake, java)).isFalse();
            assertThat(repository.isDescendant(fake, fake)).isFalse();
        }
    }

    @Nested
    @DisplayName("Прямые дети")
    class DirectChildren {

        @Test
        @DisplayName("Возвращает только детей первого уровня")
        void shouldReturnOnlyDirectChildren() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID collections = createTopic("collections", java);
            UUID oop = createTopic("oop", core);

            List<UUID> children = repository.findDirectChildUuids(java);

            assertThat(children).containsExactlyInAnyOrder(core, collections);
            assertThat(children).doesNotContain(oop);
        }

        @Test
        @DisplayName("Сортирует детей по uuid")
        void shouldSortChildrenByUuid() {
            UUID java = createTopic("java", null);
            UUID first = UUID.fromString("00000000-0000-0000-0000-000000000001");
            UUID second = UUID.fromString("00000000-0000-0000-0000-000000000002");
            UUID third = UUID.fromString("00000000-0000-0000-0000-000000000003");

            createTopic(third, "third", java);
            createTopic(first, "first", java);
            createTopic(second, "second", java);

            assertThat(repository.findDirectChildUuids(java))
                    .containsExactly(first, second, third);
        }

        @Test
        @DisplayName("Лист → пустой список")
        void shouldReturnEmptyForLeaf() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);

            assertThat(repository.findDirectChildUuids(core)).containsExactly(oop);
            assertThat(repository.findDirectChildUuids(oop)).isEmpty();
        }

        @Test
        @DisplayName("Несуществующая тема → пустой список")
        void shouldReturnEmptyForNonExistentTopic() {
            assertThat(repository.findDirectChildUuids(UUID.randomUUID())).isEmpty();
        }
    }

    @Nested
    @DisplayName("Триггеры обновления path map")
    class Triggers {

        @Test
        @DisplayName("При создании темы создаёт связь с самой собой")
        void shouldCreateSelfRelationOnInsert() {
            UUID java = createTopic("java", null);

            Long selfRelations = jdbcClient.sql("""
                            SELECT COUNT(*)
                            FROM topic_path_map
                            WHERE ancestor_uuid = CAST(? AS UUID)
                              AND descendant_uuid = CAST(? AS UUID)
                              AND depth = 0
                            """)
                    .param(java.toString())
                    .param(java.toString())
                    .query(Long.class)
                    .single();

            assertThat(selfRelations).isEqualTo(1L);
        }

        @Test
        @DisplayName("При создании дочерней темы создаёт связи с предками")
        void shouldCreateAncestorRelationsOnInsert() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);

            assertThat(repository.findAncestorUuids(core)).containsExactly(java);
            assertThat(repository.findDescendantUuids(java)).containsExactly(core);
            assertThat(repository.findDepth(java, core)).isEqualTo(1);
        }

        @Test
        @DisplayName("При создании вложенной темы проставляет корректные depth")
        void shouldCreateRelationsWithCorrectDepthOnInsert() {
            UUID root = createTopic("root", null);
            UUID level1 = createTopic("level-1", root);
            UUID level2 = createTopic("level-2", level1);
            UUID level3 = createTopic("level-3", level2);

            assertThat(repository.findDepth(root, level1)).isEqualTo(1);
            assertThat(repository.findDepth(root, level2)).isEqualTo(2);
            assertThat(repository.findDepth(root, level3)).isEqualTo(3);
            assertThat(repository.findDescendantUuids(root))
                    .containsExactlyInAnyOrder(level1, level2, level3);
        }

        @Test
        @DisplayName("Обновление не связанного с иерархией поля не меняет связи")
        void shouldKeepRelationsWhenNonParentFieldUpdated() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);

            jdbcClient.sql("""
                            UPDATE topic
                            SET status = 'PUBLISHED',
                                sort_order = 99
                            WHERE uuid = CAST(? AS UUID)
                            """)
                    .param(core.toString())
                    .update();

            assertThat(repository.isDescendant(java, core)).isTrue();
            assertThat(repository.findDepth(java, core)).isEqualTo(1);
            assertThat(repository.findAncestorUuids(core)).containsExactly(java);
        }

        @Test
        @DisplayName("Перемещение темы обновляет связи со старым и новым родителем")
        void shouldUpdateRelationsOnTopicMove() {
            UUID java = createTopic("java", null);
            UUID kotlin = createTopic("kotlin", null);
            UUID core = createTopic("core", java);

            assertThat(repository.isDescendant(java, core)).isTrue();
            assertThat(repository.isDescendant(kotlin, core)).isFalse();

            moveTopic(core, kotlin);

            assertThat(repository.isDescendant(java, core)).isFalse();
            assertThat(repository.isDescendant(kotlin, core)).isTrue();
            assertThat(repository.findAncestorUuids(core)).containsExactly(kotlin);
            assertThat(repository.findDescendantUuids(java)).isEmpty();
            assertThat(repository.findDescendantUuids(kotlin)).containsExactly(core);
        }

        @Test
        @DisplayName("Перемещение темы переносит всё поддерево")
        void shouldMoveWholeSubtree() {
            UUID java = createTopic("java", null);
            UUID kotlin = createTopic("kotlin", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);
            UUID generics = createTopic("generics", oop);

            moveTopic(core, kotlin);

            assertThat(repository.findAncestorUuids(generics))
                    .containsExactly(kotlin, core, oop);
            assertThat(repository.findDepth(kotlin, generics)).isEqualTo(3);
            assertThat(repository.findDescendantUuids(kotlin))
                    .containsExactlyInAnyOrder(core, oop, generics);
            assertThat(repository.findDescendantUuids(java)).isEmpty();
            assertThat(repository.findDepth(java, generics)).isZero();
        }

        @Test
        @DisplayName("Перемещение в корень удаляет связи с прежними предками")
        void shouldDetachFromAncestorsWhenMovedToRoot() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);

            moveTopic(core, null);

            assertThat(repository.findAncestorUuids(core)).isEmpty();
            assertThat(repository.findDescendantUuids(java)).isEmpty();
            assertThat(repository.findDepth(java, core)).isZero();
        }

        @Test
        @DisplayName("Перемещение корня под другую тему делает её потомком")
        void shouldAttachRootNodeUnderAnotherTopic() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);
            UUID kotlin = createTopic("kotlin", null);

            moveTopic(kotlin, oop);

            assertThat(repository.findAncestorUuids(kotlin))
                    .containsExactly(java, core, oop);
            assertThat(repository.findDescendantUuids(oop)).containsExactly(kotlin);
            assertThat(repository.findDepth(java, kotlin)).isEqualTo(3);
        }

        @Test
        @DisplayName("Запрещает перемещение темы в собственное поддерево")
        void shouldRejectMoveIntoOwnSubtree() {
            UUID java = createTopic("java", null);
            UUID core = createTopic("core", java);
            UUID oop = createTopic("oop", core);

            assertMoveRejected(java, oop);

            assertThat(repository.findAncestorUuids(oop)).containsExactly(java, core);
            assertThat(repository.findDescendantUuids(java))
                    .containsExactlyInAnyOrder(core, oop);
        }

        @Test
        @DisplayName("Запрещает делать тему собственным родителем")
        void shouldRejectSelfParent() {
            UUID java = createTopic("java", null);

            assertMoveRejected(java, java);

            assertThat(repository.findAncestorUuids(java)).isEmpty();
        }
    }

    @Nested
    @DisplayName("Глубокая иерархия")
    class DeepHierarchy {

        @Test
        @DisplayName("Корректно работает с иерархией из 20 уровней")
        void shouldWorkWithTwentyLevelHierarchy() {
            UUID root = createTopic("level-0", null);
            UUID previous = root;
            for (int level = 1; level < 20; level++) {
                previous = createTopic("level-" + level, previous);
            }
            UUID last = previous;

            assertThat(repository.findDescendantUuids(root)).hasSize(19);
            assertThat(repository.findAncestorUuids(last)).hasSize(19);
            assertThat(repository.findDepth(root, last)).isEqualTo(19);
            assertThat(repository.findDirectChildUuids(root)).hasSize(1);
            assertThat(repository.isDescendant(root, last)).isTrue();
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private UUID createTopic(String slug, UUID parentUuid) {
        UUID uuid = UUID.randomUUID();
        createTopic(uuid, slug, parentUuid);
        return uuid;
    }

    private void createTopic(UUID uuid, String slug, UUID parentUuid) {
        Timestamp now = Timestamp.from(FIXED_NOW);

        jdbcClient.sql("""
                        INSERT INTO topic (uuid, slug, name, description, parent_uuid,
                                           status, sort_order, created_at, updated_at, published_at)
                        VALUES (CAST(? AS UUID), ?, ?, ?, CAST(? AS UUID),
                                'DRAFT', 10, ?, ?, NULL)
                        """)
                .param(uuid.toString())
                .param(slug)
                .param("Topic " + slug)
                .param("Description for " + slug)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(now)
                .param(now)
                .update();
    }

    private void moveTopic(UUID topicUuid, UUID newParentUuid) {
        jdbcClient.sql("""
                        UPDATE topic
                        SET parent_uuid = CAST(? AS UUID)
                        WHERE uuid = CAST(? AS UUID)
                        """)
                .param(newParentUuid == null ? null : newParentUuid.toString())
                .param(topicUuid.toString())
                .update();
    }

    /**
     * Проверяет, что перемещение отклонено БД.
     *
     * <p>Ошибка в PostgreSQL прерывает всю транзакцию, поэтому после ожидаемого исключения
     * состояние откатывается к savepoint — иначе последующие запросы упадут с «25P02».
     */
    private void assertMoveRejected(UUID topicUuid, UUID newParentUuid) {
        jdbcClient.sql("SAVEPOINT before_move").update();

        assertThatThrownBy(() -> moveTopic(topicUuid, newParentUuid))
                .isInstanceOf(DataIntegrityViolationException.class);

        jdbcClient.sql("ROLLBACK TO SAVEPOINT before_move").update();
        jdbcClient.sql("RELEASE SAVEPOINT before_move").update();
    }
}
