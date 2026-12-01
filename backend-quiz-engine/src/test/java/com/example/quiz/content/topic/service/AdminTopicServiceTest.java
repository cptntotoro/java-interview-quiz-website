package com.example.quiz.content.topic.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.dto.*;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.query.AdminTopicListView;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import com.example.quiz.content.topic.repository.TopicPathMapRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
@DisplayName("AdminTopicService")
class AdminTopicServiceTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    private AdminTopicService service;

    @Autowired
    private JpaTopicRepository jpaTopicRepository;

    @Autowired
    private TopicPathMapRepository pathMapRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void clearTreeCache() {
        Cache cache = cacheManager.getCache("topicTree");
        if (cache != null) {
            cache.clear();
        }
    }

    @Nested
    @DisplayName("Создание темы")
    class Create {

        @Test
        @DisplayName("Создаёт черновик в корне с нулевой сортировкой")
        void shouldCreateDraftRootTopic() {
            Topic created = service.create(new TopicCreateRequest("java", "Java", "Java description", null));

            assertThat(created.getUuid()).isNotNull();
            assertThat(created.getSlug()).isEqualTo("java");
            assertThat(created.getName()).isEqualTo("Java");
            assertThat(created.getDescription()).isEqualTo("Java description");
            assertThat(created.getParentUuid()).isNull();
            assertThat(created.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(created.getSortOrder()).isZero();
            assertThat(created.getCreatedAt()).isNotNull();
            assertThat(created.getUpdatedAt()).isNotNull();
        }

        @Test
        @DisplayName("Создаёт дочернюю тему и связывает её с родителем в closure-таблице")
        void shouldCreateChildTopicWithClosureRelations() {
            UUID parent = insertTopic("java", null, ContentStatus.DRAFT, 10);

            Topic created = service.create(new TopicCreateRequest("core", "Core", null, parent));

            assertThat(created.getParentUuid()).isEqualTo(parent);

            entityManager.flush();
            assertThat(pathMapRepository.isDescendant(parent, created.getUuid())).isTrue();
            assertThat(pathMapRepository.findAncestorUuids(created.getUuid())).containsExactly(parent);
        }

        @Test
        @DisplayName("Отклоняет дубликат slug")
        void shouldRejectDuplicateSlug() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            assertThatThrownBy(() -> service.create(new TopicCreateRequest("java", "Java", null, null)))
                    .isInstanceOf(DuplicateSlugException.class);
        }

        @Test
        @DisplayName("Отклоняет несуществующего родителя")
        void shouldRejectMissingParent() {
            UUID missing = UUID.randomUUID();

            assertThatThrownBy(() -> service.create(new TopicCreateRequest("core", "Core", null, missing)))
                    .isInstanceOf(TopicNotFoundException.class)
                    .hasMessageContaining(missing.toString());
        }

        @Test
        @DisplayName("Отклоняет создание темы под архивным родителем")
        void shouldRejectArchivedParent() {
            UUID archived = insertTopic("kotlin", null, ContentStatus.ARCHIVED, 10);

            assertThatThrownBy(() -> service.create(new TopicCreateRequest("core", "Core", null, archived)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("архивной");
        }
    }

    @Nested
    @DisplayName("Массовое создание тем")
    class CreateBatch {

        @Test
        @DisplayName("Создаёт все темы батча")
        void shouldCreateAllTopics() {
            List<Topic> created = service.createBatch(new AdminTopicBatchCreateRequest(List.of(
                    item("java", "Java", null),
                    item("kotlin", "Kotlin", null)
            )));

            assertThat(created).hasSize(2);
            assertThat(created).extracting(Topic::getSlug).containsExactly("java", "kotlin");
            assertThat(created).extracting(Topic::getStatus).containsOnly(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Создаёт иерархию, когда ребёнок идёт в запросе раньше родителя")
        void shouldCreateHierarchyWhenChildListedBeforeParent() {
            List<Topic> created = service.createBatch(new AdminTopicBatchCreateRequest(List.of(
                    item("core", "Core", "java"),
                    item("java", "Java", null)
            )));

            assertThat(created).extracting(Topic::getSlug).containsExactly("core", "java");

            entityManager.flush();

            UUID java = created.get(1).getUuid();
            UUID core = created.get(0).getUuid();

            assertThat(created.get(0).getParentUuid()).isEqualTo(java);
            assertThat(pathMapRepository.findAncestorUuids(core)).containsExactly(java);
            assertThat(pathMapRepository.isDescendant(java, core)).isTrue();
        }

        @Test
        @DisplayName("Создаёт многоуровневую иерархию в одном батче")
        void shouldCreateDeepHierarchyInOneBatch() {
            List<Topic> created = service.createBatch(new AdminTopicBatchCreateRequest(List.of(
                    item("oop", "OOP", "core"),
                    item("java", "Java", null),
                    item("core", "Core", "java")
            )));

            entityManager.flush();

            UUID java = bySlug(created, "java").getUuid();
            UUID core = bySlug(created, "core").getUuid();
            UUID oop = bySlug(created, "oop").getUuid();

            assertThat(bySlug(created, "core").getParentUuid()).isEqualTo(java);
            assertThat(bySlug(created, "oop").getParentUuid()).isEqualTo(core);
            assertThat(pathMapRepository.findAncestorUuids(oop)).containsExactly(java, core);
        }

        @Test
        @DisplayName("Привязывает тему к уже существующему родителю по slug")
        void shouldAttachToExistingParentBySlug() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);

            List<Topic> created = service.createBatch(new AdminTopicBatchCreateRequest(List.of(
                    item("core", "Core", "java")
            )));

            assertThat(created).hasSize(1);
            assertThat(created.get(0).getParentUuid()).isEqualTo(java);

            entityManager.flush();
            assertThat(pathMapRepository.findAncestorUuids(created.get(0).getUuid()))
                    .containsExactly(java);
        }

        @Test
        @DisplayName("Строит поддерево от существующего родителя и отдаёт только прямых детей")
        void shouldBuildSubtreeUnderExistingParentAndExposeDirectChildren() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);

            service.createBatch(new AdminTopicBatchCreateRequest(List.of(
                    item("oop", "OOP", "core"),
                    item("core", "Core", "java")
            )));

            UUID core = jpaTopicRepository.findBySlug("core").orElseThrow().getUuid();
            UUID oop = jpaTopicRepository.findBySlug("oop").orElseThrow().getUuid();

            entityManager.flush();

            assertThat(pathMapRepository.findAncestorUuids(oop)).containsExactly(java, core);
            assertThat(service.findChildren(java)).extracting(Topic::getSlug).containsExactly("core");
            assertThat(service.findChildren(core)).extracting(Topic::getSlug).containsExactly("oop");
        }

        @Test
        @DisplayName("Не сохраняет ничего, если хотя бы один родитель не найден")
        void shouldRollbackWholeBatchWhenParentIsMissing() {
            AdminTopicBatchCreateRequest request = new AdminTopicBatchCreateRequest(List.of(
                    item("valid", "Valid", null),
                    item("core", "Core", "ghost")
            ));

            assertThatThrownBy(() -> service.createBatch(request))
                    .isInstanceOf(TopicNotFoundException.class);

            assertThat(jpaTopicRepository.findExistingSlugs(Set.of("valid", "core"))).isEmpty();
        }

        @Test
        @DisplayName("Отклоняет батч с несуществующим родителем")
        void shouldRejectMissingParent() {
            AdminTopicBatchCreateRequest request = new AdminTopicBatchCreateRequest(List.of(
                    item("core", "Core", "missing")
            ));

            assertThatThrownBy(() -> service.createBatch(request))
                    .isInstanceOf(TopicNotFoundException.class)
                    .hasMessageContaining("missing");
        }

        @Test
        @DisplayName("Отклоняет батч, если внешний родитель архивирован")
        void shouldRejectArchivedExternalParent() {
            insertTopic("kotlin", null, ContentStatus.ARCHIVED, 10);

            AdminTopicBatchCreateRequest request = new AdminTopicBatchCreateRequest(List.of(
                    item("valid", "Valid", null),
                    item("core", "Core", "kotlin")
            ));

            assertThatThrownBy(() -> service.createBatch(request))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("архивной");

            assertThat(jpaTopicRepository.findExistingSlugs(Set.of("valid", "core"))).isEmpty();
        }

        @Test
        @DisplayName("Отклоняет дубликат slug внутри батча")
        void shouldRejectDuplicateSlugInsideBatch() {
            AdminTopicBatchCreateRequest request = new AdminTopicBatchCreateRequest(List.of(
                    item("java", "Java", null),
                    item("java", "Java Again", null)
            ));

            assertThatThrownBy(() -> service.createBatch(request))
                    .isInstanceOf(DuplicateSlugException.class);
        }

        @Test
        @DisplayName("Отклоняет slug, уже существующий в БД")
        void shouldRejectSlugAlreadyExistingInDatabase() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            AdminTopicBatchCreateRequest request = new AdminTopicBatchCreateRequest(List.of(
                    item("java", "Java", null)
            ));

            assertThatThrownBy(() -> service.createBatch(request))
                    .isInstanceOf(DuplicateSlugException.class);
        }

        @Test
        @DisplayName("Отклоняет тему, которая ссылается на себя как на родителя")
        void shouldRejectSelfParent() {
            AdminTopicBatchCreateRequest request = new AdminTopicBatchCreateRequest(List.of(
                    item("java", "Java", "java")
            ));

            assertThatThrownBy(() -> service.createBatch(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("собственным родителем");
        }

        @Test
        @DisplayName("Отклоняет цикл внутри батча")
        void shouldRejectCycleInsideBatch() {
            AdminTopicBatchCreateRequest request = new AdminTopicBatchCreateRequest(List.of(
                    item("java", "Java", "core"),
                    item("core", "Core", "oop"),
                    item("oop", "OOP", "java")
            ));

            assertThatThrownBy(() -> service.createBatch(request))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("цикл");
        }
    }

    @Nested
    @DisplayName("Обновление темы")
    class Update {

        @Test
        @DisplayName("Редактирует поля дочерней темы, не меняя родителя")
        void shouldEditChildKeepingParent() {
            UUID parent = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID child = insertTopic("core", parent, ContentStatus.DRAFT, 20);

            Topic updated = service.update(child,
                    new TopicUpdateRequest("Core Updated", "New description", parent, 55));

            assertThat(updated.getUuid()).isEqualTo(child);
            assertThat(updated.getSlug()).isEqualTo("core");
            assertThat(updated.getName()).isEqualTo("Core Updated");
            assertThat(updated.getDescription()).isEqualTo("New description");
            assertThat(updated.getParentUuid()).isEqualTo(parent);
            assertThat(updated.getSortOrder()).isEqualTo(55);
        }

        @Test
        @DisplayName("При sortOrder = null проставляет 0")
        void shouldDefaultSortOrderToZero() {
            UUID topic = insertTopic("java", null, ContentStatus.DRAFT, 10);

            Topic updated = service.update(topic,
                    new TopicUpdateRequest("Java", null, null, null));

            assertThat(updated.getSortOrder()).isZero();
        }

        @Test
        @DisplayName("Поднимает дочернюю тему в корень")
        void shouldPromoteChildToRoot() {
            UUID parent = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID child = insertTopic("core", parent, ContentStatus.DRAFT, 20);

            Topic updated = service.update(child,
                    new TopicUpdateRequest("Core", null, null, 20));

            assertThat(updated.getParentUuid()).isNull();

            entityManager.flush();
            assertThat(pathMapRepository.findAncestorUuids(child)).isEmpty();
            assertThat(pathMapRepository.findDescendantUuids(parent)).isEmpty();
        }

        @Test
        @DisplayName("Перемещает тему в другую ветку")
        void shouldMoveTopicToAnotherBranch() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID kotlin = insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 10);

            Topic updated = service.update(core,
                    new TopicUpdateRequest("Core", null, kotlin, 10));

            assertThat(updated.getParentUuid()).isEqualTo(kotlin);

            entityManager.flush();
            assertThat(pathMapRepository.isDescendant(kotlin, core)).isTrue();
            assertThat(pathMapRepository.isDescendant(java, core)).isFalse();
        }

        @Test
        @DisplayName("Перемещает тему вместе со всем поддеревом")
        void shouldMoveWholeSubtree() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID kotlin = insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 10);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 10);

            service.update(core, new TopicUpdateRequest("Core", null, kotlin, 10));

            entityManager.flush();
            assertThat(pathMapRepository.findAncestorUuids(oop)).containsExactly(kotlin, core);
            assertThat(pathMapRepository.findDescendantUuids(kotlin))
                    .containsExactlyInAnyOrder(core, oop);
        }

        @Test
        @DisplayName("Отклоняет перемещение темы в собственное поддерево")
        void shouldRejectMoveIntoOwnSubtree() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 10);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 10);

            assertThatThrownBy(() -> service.update(java,
                    new TopicUpdateRequest("Java", null, oop, 10)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("поддерева");
        }

        @Test
        @DisplayName("Отклоняет перемещение темы в саму себя")
        void shouldRejectMoveIntoItself() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);

            assertThatThrownBy(() -> service.update(java,
                    new TopicUpdateRequest("Java", null, java, 10)))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Отклоняет перемещение под несуществующего родителя")
        void shouldRejectMoveToMissingParent() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);

            assertThatThrownBy(() -> service.update(java,
                    new TopicUpdateRequest("Java", null, UUID.randomUUID(), 10)))
                    .isInstanceOf(TopicNotFoundException.class);
        }

        @Test
        @DisplayName("Отклоняет перемещение опубликованной темы под черновик")
        void shouldRejectMovePublishedUnderDraft() {
            UUID draftParent = insertTopic("kotlin", null, ContentStatus.DRAFT, 10);
            UUID publishedParent = insertTopic("java", null, ContentStatus.PUBLISHED, 20);
            UUID core = insertTopic("core", publishedParent, ContentStatus.PUBLISHED, 10);

            assertThatThrownBy(() -> service.update(core,
                    new TopicUpdateRequest("Core", null, draftParent, 10)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("неопубликованного родителя");

            assertThat(jpaTopicRepository.findById(core).orElseThrow().getParentUuid())
                    .isEqualTo(publishedParent);
        }

        @Test
        @DisplayName("Отклоняет перемещение опубликованной темы под архивного родителя")
        void shouldRejectMovePublishedUnderArchived() {
            UUID archivedParent = insertTopic("kotlin", null, ContentStatus.ARCHIVED, 10);
            UUID publishedParent = insertTopic("java", null, ContentStatus.PUBLISHED, 20);
            UUID core = insertTopic("core", publishedParent, ContentStatus.PUBLISHED, 10);

            assertThatThrownBy(() -> service.update(core,
                    new TopicUpdateRequest("Core", null, archivedParent, 10)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("архивного родителя");
        }

        @Test
        @DisplayName("Перемещает опубликованную тему под опубликованного родителя")
        void shouldMovePublishedUnderPublished() {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID kotlin = insertTopic("kotlin", null, ContentStatus.PUBLISHED, 20);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 10);

            Topic moved = service.update(core,
                    new TopicUpdateRequest("Core", null, kotlin, 10));

            assertThat(moved.getParentUuid()).isEqualTo(kotlin);

            entityManager.flush();
            assertThat(pathMapRepository.isDescendant(kotlin, core)).isTrue();
        }

        @Test
        @DisplayName("Отклоняет перемещение черновика с опубликованными потомками под неопубликованного родителя")
        void shouldRejectMoveDraftSubtreeWithPublishedDescendantUnderDraft() {
            UUID kotlin = insertTopic("kotlin", null, ContentStatus.DRAFT, 10);
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 20);
            insertTopic("core", java, ContentStatus.PUBLISHED, 10);

            assertThatThrownBy(() -> service.update(java,
                    new TopicUpdateRequest("Java", null, kotlin, 10)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("опубликованными темами");

            assertThat(jpaTopicRepository.findById(java).orElseThrow().getParentUuid()).isNull();
        }

        @Test
        @DisplayName("Отклоняет обновление несуществующей темы")
        void shouldRejectUpdateOfMissingTopic() {
            UUID missing = UUID.randomUUID();

            assertThatThrownBy(() -> service.update(missing,
                    new TopicUpdateRequest("Java", null, null, 10)))
                    .isInstanceOf(TopicNotFoundException.class)
                    .hasMessageContaining(missing.toString());
        }
    }

    @Nested
    @DisplayName("Публикация и архивация")
    class StatusChanges {

        @Test
        @DisplayName("Публикует черновик")
        void shouldPublishDraft() {
            UUID topic = insertTopic("java", null, ContentStatus.DRAFT, 10);

            Topic published = service.publish(topic);

            assertThat(published.getStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(published.getPublishedAt()).isNotNull();
            assertThat(published.getUpdatedAt()).isNotNull();
        }

        @Test
        @DisplayName("Не публикует тему при неопубликованном предке")
        void shouldRejectPublishWithDraftAncestor() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 10);

            assertThatThrownBy(() -> service.publish(core))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("предки");

            assertThat(jpaTopicRepository.findById(core).orElseThrow().getStatus())
                    .isEqualTo(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Публикует дочернюю тему после публикации предков")
        void shouldPublishChildAfterAncestors() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 10);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 10);

            service.publish(java);
            service.publish(core);
            Topic published = service.publish(oop);

            assertThat(published.getStatus()).isEqualTo(ContentStatus.PUBLISHED);
        }

        @Test
        @DisplayName("Отклоняет повторную публикацию")
        void shouldRejectPublishOfPublishedTopic() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED, 10);

            assertThatThrownBy(() -> service.publish(topic))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Архивирует опубликованную тему")
        void shouldArchivePublishedTopic() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED, 10);

            TopicArchiveResponse response = service.archive(topic);

            assertThat(response.operationId()).isNotNull();
            assertThat(response.archivedTopics()).isEqualTo(1);
            assertThat(jpaTopicRepository.findById(topic).orElseThrow().getStatus())
                    .isEqualTo(ContentStatus.ARCHIVED);
        }

        @Test
        @DisplayName("Отклоняет повторную архивацию")
        void shouldRejectArchiveOfArchivedTopic() {
            UUID topic = insertTopic("java", null, ContentStatus.ARCHIVED, 10);

            assertThatThrownBy(() -> service.archive(topic))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Каскадно архивирует опубликованных и черновых потомков")
        void shouldArchiveAllDescendantsIncludingDrafts() {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 20);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 30);
            UUID kotlin = insertTopic("kotlin", null, ContentStatus.DRAFT, 40);

            insertQuestion(java, "q-java", ContentStatus.PUBLISHED);
            insertQuestion(core, "q-core", ContentStatus.PUBLISHED);
            insertQuestion(oop, "q-oop", ContentStatus.PUBLISHED);

            TopicArchiveResponse response = service.archive(java);

            Topic archivedJava = jpaTopicRepository.findById(java).orElseThrow();
            Topic archivedCore = jpaTopicRepository.findById(core).orElseThrow();
            Topic archivedOop = jpaTopicRepository.findById(oop).orElseThrow();

            assertThat(response.operationId()).isNotNull();
            assertThat(response.archivedTopics()).isEqualTo(3);
            assertThat(response.hiddenPublishedQuestions()).isEqualTo(2);

            assertThat(archivedJava.getStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(archivedCore.getStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(archivedOop.getStatus()).isEqualTo(ContentStatus.ARCHIVED);

            assertThat(archivedJava.getArchivedFromStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(archivedCore.getArchivedFromStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(archivedOop.getArchivedFromStatus()).isEqualTo(ContentStatus.DRAFT);

            assertThat(archivedJava.getArchiveOperationUuid()).isEqualTo(response.operationId());
            assertThat(archivedCore.getArchiveOperationUuid()).isEqualTo(response.operationId());
            assertThat(archivedOop.getArchiveOperationUuid()).isEqualTo(response.operationId());

            assertThat(jpaTopicRepository.findById(kotlin).orElseThrow().getStatus())
                    .isEqualTo(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Архивация черновика каскадно архивирует всё DRAFT-поддерево")
        void shouldArchiveDraftSubtree() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 20);

            TopicArchiveResponse response = service.archive(java);

            assertThat(response.archivedTopics()).isEqualTo(2);
            assertThat(response.hiddenPublishedQuestions()).isZero();

            Topic archivedJava = jpaTopicRepository.findById(java).orElseThrow();
            Topic archivedCore = jpaTopicRepository.findById(core).orElseThrow();

            assertThat(archivedJava.getStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(archivedCore.getStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(archivedJava.getArchivedFromStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(archivedCore.getArchivedFromStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(archivedCore.getArchiveOperationUuid()).isEqualTo(response.operationId());
        }

        @Test
        @DisplayName("Не перезахватывает потомка из другой операции архивации")
        void shouldNotReattachDescendantArchivedByAnotherOperation() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 20);

            TopicArchiveResponse coreArchive = service.archive(core);
            TopicArchiveResponse javaArchive = service.archive(java);

            assertThat(javaArchive.archivedTopics()).isEqualTo(1);
            assertThat(jpaTopicRepository.findById(core).orElseThrow().getArchiveOperationUuid())
                    .isEqualTo(coreArchive.operationId());

            service.restore(java);

            assertThat(jpaTopicRepository.findById(java).orElseThrow().getStatus())
                    .isEqualTo(ContentStatus.DRAFT);
            assertThat(jpaTopicRepository.findById(core).orElseThrow().getStatus())
                    .isEqualTo(ContentStatus.ARCHIVED);
        }

        @Test
        @DisplayName("Восстанавливает всю операцию архивации из любой её темы")
        void shouldRestoreWholeArchiveOperation() {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 20);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 30);

            service.archive(java);
            TopicRestoreResponse restored = service.restore(core);

            assertThat(restored.restoredTopics()).isEqualTo(3);
            assertThat(restored.demotedToDraft()).isZero();

            Topic restoredJava = jpaTopicRepository.findById(java).orElseThrow();
            Topic restoredCore = jpaTopicRepository.findById(core).orElseThrow();
            Topic restoredOop = jpaTopicRepository.findById(oop).orElseThrow();

            assertThat(restoredJava.getStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(restoredCore.getStatus()).isEqualTo(ContentStatus.PUBLISHED);
            assertThat(restoredOop.getStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(restoredJava.getArchiveOperationUuid()).isNull();
            assertThat(restoredCore.getArchiveOperationUuid()).isNull();
            assertThat(restoredOop.getArchiveOperationUuid()).isNull();
            assertThat(restoredJava.getArchivedFromStatus()).isNull();
        }

        @Test
        @DisplayName("Отклоняет восстановление, если вне операции остался архивный предок")
        void shouldRejectRestoreWhenAncestorIsArchivedByAnotherOperation() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 20);

            service.archive(core);
            service.archive(java);

            assertThatThrownBy(() -> service.restore(core))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("предк");

            assertThat(jpaTopicRepository.findById(core).orElseThrow().getStatus())
                    .isEqualTo(ContentStatus.ARCHIVED);
        }

        @Test
        @DisplayName("При восстановлении возвращает в DRAFT тему с неопубликованным предком")
        void shouldDemoteRestoredTopicWithUnpublishedAncestor() {
            UUID draftParent = insertTopic("kotlin", null, ContentStatus.DRAFT, 10);
            UUID published = insertTopic("core", draftParent, ContentStatus.PUBLISHED, 20);

            service.archive(published);
            TopicRestoreResponse restored = service.restore(published);

            assertThat(restored.restoredTopics()).isEqualTo(1);
            assertThat(restored.demotedToDraft()).isEqualTo(1);
            assertThat(jpaTopicRepository.findById(published).orElseThrow().getStatus())
                    .isEqualTo(ContentStatus.DRAFT);
        }

        @Test
        @DisplayName("Отклоняет восстановление неархивной темы")
        void shouldRejectRestoreOfNonArchivedTopic() {
            UUID topic = insertTopic("java", null, ContentStatus.PUBLISHED, 10);

            assertThatThrownBy(() -> service.restore(topic))
                    .isInstanceOf(IllegalStateException.class);
        }

        @Test
        @DisplayName("Оценивает влияние архивации на публичный каталог")
        void shouldReportArchiveImpact() {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            UUID core = insertTopic("core", java, ContentStatus.PUBLISHED, 20);
            insertTopic("oop", core, ContentStatus.DRAFT, 30);

            insertQuestion(java, "q-java", ContentStatus.PUBLISHED);
            insertQuestion(core, "q-core", ContentStatus.PUBLISHED);
            insertQuestion(core, "q-draft", ContentStatus.DRAFT);

            TopicArchiveImpactResponse impact = service.getArchiveImpact(java);

            assertThat(impact.publishedTopics()).isEqualTo(2);
            assertThat(impact.publishedQuestions()).isEqualTo(2);
        }

        @Test
        @DisplayName("Влияние архивации черновика без опубликованных потомков равно нулю")
        void shouldReportZeroImpactForDraftSubtree() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("core", java, ContentStatus.DRAFT, 20);
            insertQuestion(java, "q-java", ContentStatus.PUBLISHED);

            TopicArchiveImpactResponse impact = service.getArchiveImpact(java);

            assertThat(impact.publishedTopics()).isZero();
            assertThat(impact.publishedQuestions()).isZero();
        }
    }

    @Nested
    @DisplayName("Поиск тем")
    class Finding {

        @Test
        @DisplayName("Возвращает прямых детей, отсортированных по sortOrder")
        void shouldReturnDirectChildrenSorted() {
            UUID root = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID third = insertTopic("third", root, ContentStatus.DRAFT, 30);
            UUID first = insertTopic("first", root, ContentStatus.DRAFT, 10);
            UUID second = insertTopic("second", root, ContentStatus.DRAFT, 20);
            insertTopic("grandchild", third, ContentStatus.DRAFT, 10);

            List<Topic> children = service.findChildren(root);

            assertThat(children).extracting(Topic::getUuid)
                    .containsExactly(first, second, third);
        }

        @Test
        @DisplayName("Отклоняет поиск детей несуществующей темы")
        void shouldRejectChildrenOfMissingTopic() {
            UUID missing = UUID.randomUUID();

            assertThatThrownBy(() -> service.findChildren(missing))
                    .isInstanceOf(TopicNotFoundException.class);
        }

        @Test
        @DisplayName("Отклоняет поиск несуществующей темы по UUID")
        void shouldRejectFindByMissingUuid() {
            UUID missing = UUID.randomUUID();

            assertThatThrownBy(() -> service.findByUuid(missing))
                    .isInstanceOf(TopicNotFoundException.class);
        }
    }

    @Nested
    @DisplayName("Пагинация")
    class Pagination {

        @Test
        @DisplayName("Возвращает hasNext = true, если есть следующая страница")
        void shouldReportHasNextOnMiddlePage() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            insertTopic("sql", null, ContentStatus.DRAFT, 30);

            PageResponse<AdminTopicListView> page = service.find(null, 0, 2, SortDirection.ASC);

            assertThat(page.content()).hasSize(2);
            assertThat(page.page()).isZero();
            assertThat(page.size()).isEqualTo(2);
            assertThat(page.hasNext()).isTrue();
        }

        @Test
        @DisplayName("Возвращает hasNext = false на последней странице")
        void shouldReportNoNextOnLastPage() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            insertTopic("sql", null, ContentStatus.DRAFT, 30);

            PageResponse<AdminTopicListView> page = service.find(null, 1, 2, SortDirection.ASC);

            assertThat(page.content()).hasSize(1);
            assertThat(page.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Делит данные на страницы без пропусков и дублей на границе")
        void shouldPaginateExactPagesWithoutGapsOrDuplicates() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            insertTopic("sql", null, ContentStatus.DRAFT, 30);
            insertTopic("gradle", null, ContentStatus.DRAFT, 40);

            PageResponse<AdminTopicListView> first = service.find(null, 0, 2, SortDirection.ASC);
            PageResponse<AdminTopicListView> second = service.find(null, 1, 2, SortDirection.ASC);

            assertThat(first.content()).extracting(AdminTopicListView::slug)
                    .containsExactly("java", "kotlin");
            assertThat(first.hasNext()).isTrue();

            assertThat(second.content()).extracting(AdminTopicListView::slug)
                    .containsExactly("sql", "gradle");
            assertThat(second.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Возвращает пустую страницу за пределами данных")
        void shouldReturnEmptyPageBeyondLast() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            PageResponse<AdminTopicListView> page = service.find(null, 10, 2, SortDirection.ASC);

            assertThat(page.content()).isEmpty();
            assertThat(page.page()).isEqualTo(10);
            assertThat(page.size()).isEqualTo(2);
            assertThat(page.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Ограничивает размер страницы максимальным значением")
        void shouldClampOversizedPageSize() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            PageResponse<AdminTopicListView> page = service.find(null, 0, 500, SortDirection.ASC);

            assertThat(page.size()).isEqualTo(100);
            assertThat(page.content()).extracting(AdminTopicListView::slug).containsExactly("java");
            assertThat(page.hasNext()).isFalse();
        }

        @Test
        @DisplayName("Сортирует по убыванию, когда запрошено DESC")
        void shouldSortDescending() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("kotlin", null, ContentStatus.DRAFT, 20);
            insertTopic("sql", null, ContentStatus.DRAFT, 30);

            PageResponse<AdminTopicListView> page = service.find(null, 0, 10, SortDirection.DESC);

            assertThat(page.content()).extracting(AdminTopicListView::slug)
                    .containsExactly("sql", "kotlin", "java");
        }

        @Test
        @DisplayName("Фильтрует по статусу")
        void shouldFilterByStatus() {
            insertTopic("draft", null, ContentStatus.DRAFT, 10);
            insertTopic("published", null, ContentStatus.PUBLISHED, 20);

            PageResponse<AdminTopicListView> page =
                    service.find(ContentStatus.PUBLISHED, 0, 20, SortDirection.ASC);

            assertThat(page.content()).extracting(AdminTopicListView::slug)
                    .containsExactly("published");
        }

        @Test
        @DisplayName("Отклоняет отрицательную страницу")
        void shouldRejectNegativePage() {
            assertThatThrownBy(() -> service.find(null, -1, 10, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Отклоняет неположительный размер страницы")
        void shouldRejectNonPositiveSize() {
            assertThatThrownBy(() -> service.find(null, 0, 0, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class);
        }

        @Test
        @DisplayName("Отклоняет слишком большой номер страницы")
        void shouldRejectTooLargePage() {
            assertThatThrownBy(() -> service.find(null, 10_001, 10, SortDirection.ASC))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("10000");
        }
    }

    @Nested
    @DisplayName("Дерево тем")
    class Tree {

        @Test
        @DisplayName("Строит дерево с глубиной и накопленным количеством вопросов")
        void shouldBuildTreeWithDepthAndAccumulatedQuestionCount() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 20);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 30);
            insertQuestion(java, "q-java");
            insertQuestion(core, "q-core-1");
            insertQuestion(core, "q-core-2");
            entityManager.clear();

            List<TopicTreeNode> tree = service.getTopicTree(ContentStatus.DRAFT);

            assertThat(tree).hasSize(1);
            TopicTreeNode javaNode = tree.get(0);
            assertThat(javaNode.slug()).isEqualTo("java");
            assertThat(javaNode.depth()).isZero();
            assertThat(javaNode.questionCount()).isEqualTo(3);

            TopicTreeNode coreNode = javaNode.children().get(0);
            assertThat(coreNode.slug()).isEqualTo("core");
            assertThat(coreNode.depth()).isEqualTo(1);
            assertThat(coreNode.questionCount()).isEqualTo(2);

            TopicTreeNode oopNode = coreNode.children().get(0);
            assertThat(oopNode.slug()).isEqualTo("oop");
            assertThat(oopNode.depth()).isEqualTo(2);
            assertThat(oopNode.questionCount()).isZero();
        }

        @Test
        @DisplayName("Не подмешивает вопросы соседних веток в questionCount")
        void shouldNotLeakQuestionCountBetweenSiblings() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", java, ContentStatus.DRAFT, 20);
            UUID oop = insertTopic("oop", core, ContentStatus.DRAFT, 30);
            UUID sql = insertTopic("sql", java, ContentStatus.DRAFT, 40);

            insertQuestion(java, "q-java");
            insertQuestion(core, "q-core");
            insertQuestion(oop, "q-oop");
            insertQuestion(sql, "q-sql-1");
            insertQuestion(sql, "q-sql-2");
            entityManager.clear();

            TopicTreeNode javaNode = service.getTopicTree(ContentStatus.DRAFT).get(0);

            assertThat(javaNode.questionCount()).isEqualTo(5);
            assertThat(bySlugNode(javaNode, "core").questionCount()).isEqualTo(2);
            assertThat(bySlugNode(javaNode, "oop").questionCount()).isEqualTo(1);
            assertThat(bySlugNode(javaNode, "sql").questionCount()).isEqualTo(2);
        }

        @Test
        @DisplayName("Фильтрует темы по статусу")
        void shouldFilterByStatus() {
            UUID java = insertTopic("java", null, ContentStatus.PUBLISHED, 10);
            insertTopic("draft", java, ContentStatus.DRAFT, 20);
            entityManager.clear();

            List<TopicTreeNode> tree = service.getTopicTree(ContentStatus.PUBLISHED);

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).slug()).isEqualTo("java");
            assertThat(tree.get(0).children()).isEmpty();
        }

        @Test
        @DisplayName("Тема с отфильтрованным родителем становится корнем")
        void shouldPromoteTopicWhoseParentIsFilteredOut() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            UUID core = insertTopic("core", null, ContentStatus.DRAFT, 20);
            UUID oop = insertTopic("oop", core, ContentStatus.PUBLISHED, 30);
            entityManager.clear();

            List<TopicTreeNode> tree = service.getTopicTree(ContentStatus.PUBLISHED);

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).uuid()).isEqualTo(oop.toString());
            assertThat(tree.get(0).depth()).isZero();
            assertThat(tree.get(0).parentStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(tree.get(0).orphanReason()).isEqualTo(OrphanReason.PARENT_FILTERED);
        }

        @Test
        @DisplayName("Помечает тему с архивным родителем как нарушение инварианта")
        void shouldFlagTopicWithArchivedParent() {
            UUID archivedParent = insertTopic("kotlin", null, ContentStatus.ARCHIVED, 10);
            UUID child = insertTopic("core", archivedParent, ContentStatus.DRAFT, 20);
            entityManager.clear();

            List<TopicTreeNode> tree = service.getTopicTree(ContentStatus.DRAFT);

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).uuid()).isEqualTo(child.toString());
            assertThat(tree.get(0).parentStatus()).isEqualTo(ContentStatus.ARCHIVED);
            assertThat(tree.get(0).orphanReason()).isEqualTo(OrphanReason.PARENT_ARCHIVED);
        }

        @Test
        @DisplayName("Для настоящих корней причина сиротства — NONE")
        void shouldMarkRealRootsAsNotOrphans() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);
            entityManager.clear();

            List<TopicTreeNode> tree = service.getTopicTree(ContentStatus.DRAFT);

            assertThat(tree).hasSize(1);
            assertThat(tree.get(0).parentStatus()).isNull();
            assertThat(tree.get(0).orphanReason()).isEqualTo(OrphanReason.NONE);
        }

        @Test
        @DisplayName("Узел с родителем в дереве не считается сиротой")
        void shouldMarkNestedNodeAsNotOrphan() {
            UUID java = insertTopic("java", null, ContentStatus.DRAFT, 10);
            insertTopic("core", java, ContentStatus.DRAFT, 20);
            entityManager.clear();

            TopicTreeNode javaNode = service.getTopicTree(ContentStatus.DRAFT).get(0);
            TopicTreeNode coreNode = javaNode.children().get(0);

            assertThat(coreNode.parentStatus()).isEqualTo(ContentStatus.DRAFT);
            assertThat(coreNode.orphanReason()).isEqualTo(OrphanReason.NONE);
        }

        @Test
        @DisplayName("Пустой результат для статуса без тем")
        void shouldReturnEmptyWhenNoTopicsWithStatus() {
            insertTopic("java", null, ContentStatus.DRAFT, 10);

            assertThat(service.getTopicTree(ContentStatus.PUBLISHED)).isEmpty();
        }
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private AdminTopicBatchItemRequest item(String slug, String name, String parentSlug) {
        return new AdminTopicBatchItemRequest(slug, name, null, parentSlug);
    }

    private Topic bySlug(List<Topic> topics, String slug) {
        return topics.stream()
                .filter(topic -> slug.equals(topic.getSlug()))
                .findFirst()
                .orElseThrow();
    }

    private TopicTreeNode bySlugNode(TopicTreeNode node, String slug) {
        return descendants(node)
                .filter(candidate -> slug.equals(candidate.slug()))
                .findFirst()
                .orElseThrow();
    }

    private Stream<TopicTreeNode> descendants(TopicTreeNode node) {
        return Stream.concat(
                Stream.of(node),
                node.children().stream().flatMap(this::descendants)
        );
    }

    private UUID insertTopic(String slug, UUID parentUuid, ContentStatus status, int sortOrder) {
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
                .param("Description for " + slug)
                .param(parentUuid == null ? null : parentUuid.toString())
                .param(status.name())
                .param(sortOrder)
                .param(now)
                .param(now)
                .update();

        return uuid;
    }

    private void insertQuestion(UUID topicUuid, String slug) {
        insertQuestion(topicUuid, slug, ContentStatus.DRAFT);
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
