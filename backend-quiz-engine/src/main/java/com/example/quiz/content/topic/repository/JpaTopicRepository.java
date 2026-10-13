package com.example.quiz.content.topic.repository;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import org.springframework.data.jpa.repository.JpaRepository;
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
    Set<String> findExistingSlugs(Collection<String> slugs);

    /**
     * Найти все опубликованные дочерние темы (включая вложенные)
     *
     * @param path путь к родительской теме (например, '/java')
     * @return все дочерние темы (не включая саму тему с указанным path)
     */
    @Query("""
            SELECT t FROM Topic t
            WHERE t.path LIKE :path || '/%'
              AND t.status = :status
            ORDER BY t.sortOrder, t.uuid
            """)
    List<Topic> findChildrenByPath(@Param("path") String path, @Param("status") ContentStatus status);

    /**
     * Найти тему по пути в дереве
     *
     * @param path путь к теме (например, '/java/collections')
     * @return тема, если найдена
     */
    Optional<Topic> findByPath(String path);

    /**
     * Найти все опубликованные темы на уровне childrenPath
     *
     * @param parentPath путь к родительской теме (например, '/java')
     * @return дочерние темы первого уровня (не включая вложенные)
     */
    @Query("""
            SELECT t FROM Topic t
            WHERE t.path LIKE :parentPath || '/%'
              AND t.path NOT LIKE '%/%/%'
              AND t.status = :status
            ORDER BY t.sortOrder, t.uuid
            """)
    // TODO
    List<Topic> findDirectChildrenByPath(@Param("parentPath") String parentPath, @Param("status") ContentStatus status);

    /**
     * Получить все опубликованные темы с depth (для построения дерева)
     *
     * @return все темы, отсортированные по depth, sort_order, uuid
     */
    @Query("""
            SELECT t.uuid, t.slug, t.name, t.description, t.path, t.status, t.sortOrder
            FROM topic t
            WHERE t.status = 'PUBLISHED'
            ORDER BY t.path
            """)
    // TODO
    List<Object[]> findAllPublishedWithDepth();

    /**
     * Найти все темы по статусу, отсортированные по path
     *
     * @param status статус тем
     * @return все темы с указанным статусом
     */
    List<Topic> findAllByStatusOrderByPath(ContentStatus status);

    /**
     * Подсчитать количество вопросов для каждой темы (через JOIN с question)
     *
     * <p>Возвращает мапу topic_uuid - questionCount.
     * Включает все темы, даже те у которых 0 вопросов.
     *
     * @param topicUuids коллекция UUID тем
     * @return мапа UUID темы - количество вопросов
     */
    @Query("""
            SELECT t.uuid, COUNT(q.uuid)
            FROM Topic t
            LEFT JOIN Question q ON q.topicUuid = t.uuid
            WHERE t.uuid IN :topicUuids
            GROUP BY t.uuid
            """)
    Map<UUID, Long> countQuestionsByTopicUuids(@Param("topicUuids") Collection<UUID> topicUuids);
}
