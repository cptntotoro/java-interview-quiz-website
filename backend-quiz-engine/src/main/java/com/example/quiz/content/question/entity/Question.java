package com.example.quiz.content.question.entity;

import com.example.quiz.content.common.ContentStatus;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.UUID;

/**
 * Вопрос
 *
 * <p>Сущность создаётся только через фабрику {@link #createDraft} и меняется
 * доменными методами: {@link #updateContent}, {@link #publish}, {@link #archive},
 * {@link #restore}, {@link #demoteToDraft}. Публичных сеттеров нет: статус
 * меняется только по правилам жизненного цикла
 */
@Getter
@Entity
@Table(name = "question")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Question {

    @Id
    @Column(nullable = false, updatable = false)
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID uuid;

    @Column(name = "topic_uuid", nullable = false)
    private UUID topicUuid;

    @Column(nullable = false, length = 150)
    private String slug;

    @Column(nullable = false)
    private String question;

    @Column(name = "reference_answer")
    private String referenceAnswer;

    private String explanation;

    @Enumerated(EnumType.STRING)
    @Column(name = "question_type", nullable = false, length = 30)
    private QuestionType type;

    @Column(name = "level_id", nullable = false)
    private Short levelId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContentStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Column(name = "published_at")
    private Instant publishedAt;

    /**
     * Статус вопроса до архивации. Заполняется только для архивных вопросов,
     * чтобы можно было откатить операцию архивации
     */
    @Enumerated(EnumType.STRING)
    @Column(name = "archived_from_status", length = 20)
    private ContentStatus archivedFromStatus;

    /**
     * Идентификатор операции архивации. Все вопросы, архивированные одним
     * действием импорта в рамках темы, получают один и тот же UUID
     */
    @Column(name = "archive_operation_uuid")
    private UUID archiveOperationUuid;

    /**
     * Создать черновик вопроса.
     *
     * @param topicUuid       UUID темы
     * @param slug            слаг
     * @param question        текст вопроса
     * @param referenceAnswer эталонный ответ
     * @param explanation     объяснение
     * @param type            тип вопроса
     * @param levelId         идентификатор уровня
     * @param now             время создания
     * @return новый вопрос в статусе DRAFT
     */
    public static Question createDraft(UUID topicUuid,
                                       String slug,
                                       String question,
                                       String referenceAnswer,
                                       String explanation,
                                       QuestionType type,
                                       Short levelId,
                                       Instant now) {
        Question entity = new Question();
        entity.topicUuid = topicUuid;
        entity.slug = slug;
        entity.question = question;
        entity.referenceAnswer = referenceAnswer;
        entity.explanation = explanation;
        entity.type = type;
        entity.levelId = levelId;
        entity.status = ContentStatus.DRAFT;
        entity.createdAt = now;
        entity.updatedAt = now;
        return entity;
    }

    /**
     * Обновить содержимое вопроса
     *
     * <p>Опубликованный вопрос при любом обновлении возвращается в DRAFT:
     * без истории ревизий менять опубликованный контент на месте нельзя.
     * Архивный вопрос редактировать нельзя — сначала его нужно восстановить.
     * Перенос между темами выполняет {@link #moveToTopic}
     *
     * @param question        текст вопроса
     * @param referenceAnswer эталонный ответ
     * @param explanation     объяснение
     * @param type            тип вопроса
     * @param levelId         идентификатор уровня
     * @param now             время обновления
     * @throws IllegalStateException если вопрос архивный
     */
    public void updateContent(String question,
                              String referenceAnswer,
                              String explanation,
                              QuestionType type,
                              Short levelId,
                              Instant now) {
        requireEditable();

        this.question = question;
        this.referenceAnswer = referenceAnswer;
        this.explanation = explanation;
        this.type = type;
        this.levelId = levelId;

        if (status == ContentStatus.PUBLISHED) {
            status = ContentStatus.DRAFT;
            publishedAt = null;
        }

        updatedAt = now;
    }

    /**
     * Переместить вопрос в другую тему
     *
     * <p>Метод меняет только ссылку на тему. Политику допустимости новой темы
     * проверяет {@code QuestionTopicPolicy} до вызова. Опубликованный вопрос
     * при переносе возвращается в DRAFT: публичная видимость привязана к
     * цепочке темы, и после смены темы её нужно пройти заново
     *
     * @param topicUuid UUID новой темы
     * @param now       время изменения
     * @throws IllegalStateException если вопрос архивный
     */
    public void moveToTopic(UUID topicUuid, Instant now) {
        requireEditable();

        if (topicUuid.equals(this.topicUuid)) {
            return;
        }

        this.topicUuid = topicUuid;

        if (status == ContentStatus.PUBLISHED) {
            status = ContentStatus.DRAFT;
            publishedAt = null;
        }

        updatedAt = now;
    }

    /**
     * Опубликовать вопрос
     *
     * @param now время перехода
     * @throws IllegalStateException если вопрос не в DRAFT
     */
    public void publish(Instant now) {
        if (!status.canPublish()) {
            throw new IllegalStateException("Только вопросы из черновика могут быть опубликованы");
        }

        status = ContentStatus.PUBLISHED;
        publishedAt = now;
        updatedAt = now;
    }

    /**
     * Архивировать вопрос в рамках операции
     *
     * @param now         время перехода
     * @param operationId идентификатор операции архивации
     * @throws IllegalStateException если вопрос уже ARCHIVED
     */
    public void archive(Instant now, UUID operationId) {
        if (!status.canArchive()) {
            throw new IllegalStateException("Архивированные вопросы не могут быть архивированы");
        }

        archivedFromStatus = status;
        archiveOperationUuid = operationId;
        status = ContentStatus.ARCHIVED;
        updatedAt = now;
    }

    /**
     * Восстановить вопрос после архивации
     *
     * <p>Возвращает статус, который был до архивации. Для legacy-записей без
     * сохранённого статуса вопрос восстанавливается в DRAFT
     *
     * @param now время перехода
     * @throws IllegalStateException если вопрос не ARCHIVED
     */
    public void restore(Instant now) {
        if (!status.canRestore()) {
            throw new IllegalStateException("Восстановить можно только архивный вопрос");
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
     * Перевести вопрос в DRAFT после восстановления
     *
     * <p>Вызывается только когда восстановленный статус — PUBLISHED, но
     * цепочка темы уже не опубликована. Прямой перевод непубликованного
     * вопроса в DRAFT не имеет смысла и скрывает ошибки жизненного цикла
     *
     * @param now время перехода
     * @throws IllegalStateException если вопрос не в PUBLISHED
     */
    public void demoteToDraft(Instant now) {
        if (status != ContentStatus.PUBLISHED) {
            throw new IllegalStateException("Перевести в черновик можно только опубликованный вопрос");
        }

        status = ContentStatus.DRAFT;
        publishedAt = null;
        updatedAt = now;
    }

    /**
     * Проверить, что вопрос доступен для редактирования
     */
    private void requireEditable() {
        if (status == ContentStatus.ARCHIVED) {
            throw new IllegalStateException("Архивный вопрос нельзя редактировать: сначала восстановите его");
        }
    }
}
