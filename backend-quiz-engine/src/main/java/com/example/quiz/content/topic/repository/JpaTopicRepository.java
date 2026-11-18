package com.example.quiz.content.topic.repository;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.*;

/**
 * JPA репозиторий тем
 */
public interface JpaTopicRepository extends JpaRepository<Topic, UUID> {

    /**
     * Проверить существование темы по слагу
     *
     * @param slug слаг
     * @return да / нет
     */
    boolean existsBySlug(String slug);

    /**
     * Найти тему по слагу
     *
     * @param slug слаг
     * @return тема, если найдена
     */
    Optional<Topic> findBySlug(String slug);

    /**
     * Найти UUID темы по слагу без загрузки сущности
     *
     * @param slug слаг
     * @return UUID темы, если найдена
     */
    @Query("SELECT t.uuid FROM Topic t WHERE t.slug = :slug")
    Optional<UUID> findUuidBySlug(@Param("slug") String slug);

    /**
     * Получить список уже существующих слагов из коллекции
     *
     * @param slugs коллекция слагов для проверки
     * @return слаги, которые уже существуют в базе
     */
    @Query("""
            SELECT t.slug
            FROM Topic t
            WHERE t.slug IN :slugs
            """)
    Set<String> findExistingSlugs(@Param("slugs") Collection<String> slugs);

    /**
     * Получить UUID существующих тем без загрузки сущностей
     *
     * @param uuids коллекция UUID для проверки
     * @return UUID, которые существуют в базе
     */
    @Query("""
            SELECT t.uuid
            FROM Topic t
            WHERE t.uuid IN :uuids
            """)
    List<UUID> findExistingUuids(@Param("uuids") Collection<UUID> uuids);

    /**
     * Загрузить тему с пессимистичной блокировкой (для перемещения в иерархии)
     *
     * @param uuid UUID темы
     * @return тема, если найдена
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Topic t WHERE t.uuid = :uuid")
    Optional<Topic> findByUuidForUpdate(@Param("uuid") UUID uuid);

    /**
     * Прямые дочерние темы, отсортированные по порядку и UUID
     *
     * @param parentUuid UUID родителя
     * @return дочерние темы
     */
    List<Topic> findByParentUuidOrderBySortOrderAscUuidAsc(UUID parentUuid);

    /**
     * Все темы по статусу в стабильном порядке
     *
     * @param status статус тем
     * @return темы с указанным статусом
     */
    List<Topic> findAllByStatusOrderBySortOrderAscUuidAsc(ContentStatus status);

    /**
     * Подсчитать количество вопросов для каждой темы
     *
     * <p>Возвращает мапу topic_uuid - questionCount. Темы без вопросов в мапу не попадают,
     * вызывающая сторона подставляет 0. Учитываются вопросы всех статусов (админское дерево).
     *
     * @param topicUuids коллекция UUID тем
     * @return мапа UUID темы - количество вопросов
     */
    default Map<UUID, Long> countQuestionsByTopicUuids(Collection<UUID> topicUuids) {
        if (topicUuids.isEmpty()) {
            return Map.of();
        }

        return countQuestionsByTopicUuidsRaw(topicUuids).stream()
                .collect(java.util.stream.Collectors.toMap(
                        row -> (UUID) row[0],
                        row -> (Long) row[1]));
    }

    @Query("""
            SELECT q.topicUuid, COUNT(q.uuid)
            FROM Question q
            WHERE q.topicUuid IN :topicUuids
            GROUP BY q.topicUuid
            """)
    List<Object[]> countQuestionsByTopicUuidsRaw(@Param("topicUuids") Collection<UUID> topicUuids);

    /**
     * Заблокировать набор тем для операций над поддеревом.
     *
     * <p>Сортировка по UUID задаёт детерминированный порядок блокировок и снижает
     * риск взаимных блокировок между конкурентными перемещениями.
     *
     * @param uuids UUID тем
     * @return заблокированные темы
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM Topic t
            WHERE t.uuid IN :uuids
            ORDER BY t.uuid
            """)
    List<Topic> findAllByUuidInForUpdate(@Param("uuids") Collection<UUID> uuids);

    /**
     * Заблокировать все темы одной операции архивации.
     *
     * @param operationId идентификатор операции
     * @return темы операции
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT t FROM Topic t
            WHERE t.archiveOperationUuid = :operationId
            ORDER BY t.uuid
            """)
    List<Topic> findAllByArchiveOperationUuidForUpdate(@Param("operationId") UUID operationId);

    /**
     * Подсчитать вопросы указанного статуса в наборе тем.
     *
     * @param topicUuids UUID тем
     * @param status     статус вопросов
     * @return количество вопросов
     */
    @Query("""
            SELECT COUNT(q.uuid)
            FROM Question q
            WHERE q.topicUuid IN :topicUuids
              AND q.status = :status
            """)
    long countQuestionsByTopicUuidsAndStatus(@Param("topicUuids") Collection<UUID> topicUuids,
                                             @Param("status") ContentStatus status);
}
