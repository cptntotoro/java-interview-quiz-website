package com.example.quiz.content.topic.entity;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.tree.TopicTreeSource;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Тема
 *
 * <p>Сущность создаётся только через фабрику {@link #createDraft} и меняется
 * доменными методами: {@link #updateDetails}, {@link #moveTo}, {@link #publish},
 * {@link #archive}, {@link #restore}, {@link #demoteToDraft}. </p>
 *
 * <p>Публичных сеттеров
 * для {@code uuid} и {@code status} нет — идентификатор генерирует БД, а статус
 * меняется только по правилам жизненного цикла.
 */
@Getter
@Entity
@Table(name = "topic")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Topic implements TopicTreeSource {

    @Id
    @Column(nullable = false, updatable = false)
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID uuid;

    @Column(nullable = false, length = 150)
    private String slug;

    @Column(nullable = false, length = 255)
    private String name;

    @Column
    private String description;

    @Column(name = "parent_uuid")
    private UUID parentUuid;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContentStatus status;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    /**
     * Статус темы до архивации. Заполняется только для архивных тем,
     * чтобы можно было откатить операцию архивации
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "archived_from_status", length = 20)
    private ContentStatus archivedFromStatus;

    /**
     * Идентификатор операции архивации. Все темы, архивированные одним действием
     * (сама тема и её опубликованные потомки), получают один и тот же UUID
     */
    @Column(name = "archive_operation_uuid")
    private UUID archiveOperationUuid;

    /**
     * Создать черновик темы
     *
     * @param slug        слаг
     * @param name        название
     * @param description описание
     * @param parentUuid  UUID родителя или {@code null} для корня
     * @param sortOrder   порядок сортировки
     * @param now         время создания
     * @return новая тема в статусе DRAFT
     */
    public static Topic createDraft(String slug,
                                    String name,
                                    String description,
                                    UUID parentUuid,
                                    int sortOrder,
                                    Instant now) {
        Topic topic = new Topic();
        topic.slug = slug;
        topic.name = name;
        topic.description = description;
        topic.parentUuid = parentUuid;
        topic.status = ContentStatus.DRAFT;
        topic.sortOrder = sortOrder;
        topic.createdAt = now;
        topic.updatedAt = now;
        return topic;
    }

    @Override
    public UUID uuid() {
        return uuid;
    }

    @Override
    public UUID parentUuid() {
        return parentUuid;
    }

    @Override
    public int sortOrder() {
        return sortOrder;
    }

    /**
     * Обновить редактируемые поля темы
     *
     * @param name        новое название
     * @param description новое описание
     * @param sortOrder   новый порядок сортировки
     * @param now         время обновления
     */
    public void updateDetails(String name, String description, int sortOrder, Instant now) {
        this.name = name;
        this.description = description;
        this.sortOrder = sortOrder;
        this.updatedAt = now;
    }

    /**
     * Перевести тему в PUBLISHED
     *
     * @param now время перехода
     * @throws IllegalStateException если тема не в DRAFT
     */
    public void publish(Instant now) {
        if (!status.canPublish()) {
            throw new IllegalStateException("Только темы из черновика могут быть опубликованы");
        }

        status = ContentStatus.PUBLISHED;
        publishedAt = now;
        updatedAt = now;
    }

    /**
     * Архивировать тему в рамках операции
     *
     * @param now         время перехода
     * @param operationId идентификатор операции архивации
     * @throws IllegalStateException если тема уже ARCHIVED
     */
    public void archive(Instant now, UUID operationId) {
        if (!status.canArchive()) {
            throw new IllegalStateException("Архивированные темы не могут быть архивированы");
        }

        archivedFromStatus = status;
        archiveOperationUuid = operationId;
        status = ContentStatus.ARCHIVED;
        updatedAt = now;
    }

    /**
     * Восстановить тему после архивации
     *
     * <p>Возвращает статус, который был до архивации. Для legacy-записей без
     * сохранённого статуса тема восстанавливается в DRAFT
     *
     * @param now время перехода
     * @throws IllegalStateException если тема не ARCHIVED
     */
    public void restore(Instant now) {
        if (!status.canRestore()) {
            throw new IllegalStateException("Восстановить можно только архивную тему");
        }

        status = archivedFromStatus == null ? ContentStatus.DRAFT : archivedFromStatus;
        archivedFromStatus = null;
        archiveOperationUuid = null;

        if (status != ContentStatus.PUBLISHED) {
            publishedAt = null;
        }

        updatedAt = now;
    }

    /**
     * Перевести тему в DRAFT, если после восстановления нарушаются правила видимости
     *
     * @param now время перехода
     */
    public void demoteToDraft(Instant now) {
        status = ContentStatus.DRAFT;
        publishedAt = null;
        updatedAt = now;
    }

    /**
     * Переместить тему к новому родителю
     *
     * <p>Метод меняет только указатель на прямого родителя; проверки видимости
     * иерархии выполняет {@code TopicHierarchyPolicy} до вызова, а связи
     * Closure Table пересчитывает триггер БД
     *
     * @param parentUuid UUID нового родителя или {@code null} для корня
     * @param now        время изменения
     * @throws IllegalArgumentException если тема назначена собственным родителем
     */
    public void moveTo(UUID parentUuid, Instant now) {
        if (parentUuid != null && parentUuid.equals(uuid)) {
            throw new IllegalArgumentException("Тема не может быть собственным родителем");
        }

        this.parentUuid = parentUuid;
        this.updatedAt = now;
    }
}
