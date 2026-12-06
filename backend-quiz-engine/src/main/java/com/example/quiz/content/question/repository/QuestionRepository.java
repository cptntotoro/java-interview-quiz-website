package com.example.quiz.content.question.repository;

import com.example.quiz.content.question.entity.Question;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.*;

/**
 * JPA репозиторий вопросов
 */
public interface QuestionRepository extends JpaRepository<Question, UUID> {

    /**
     * Проверить существование вопроса по слагу
     *
     * @param slug слаг
     * @return да / нет
     */
    boolean existsBySlug(String slug);

    /**
     * Получить список дублирующихся слагов
     *
     * @param slugs список слагов
     * @return уже существующие слаги
     */
    @Query("""
            SELECT q.slug
            FROM Question q
            WHERE q.slug IN :slugs
            """)
    Set<String> findExistingSlugs(Collection<String> slugs);

    /**
     * Загрузить вопрос с пессимистичной блокировкой
     *
     * <p>Блокировка нужна для переходов жизненного цикла: два параллельных
     * publish/archive не должны перетирать статус и {@code published_at}
     *
     * @param uuid UUID вопроса
     * @return вопрос, если найден
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM Question q WHERE q.uuid = :uuid")
    Optional<Question> findByUuidForUpdate(@Param("uuid") UUID uuid);

    /**
     * Заблокировать набор вопросов для пакетных операций
     *
     * <p>Сортировка по UUID задаёт детерминированный порядок блокировок
     * и снижает риск взаимных блокировок
     *
     * @param uuids UUID вопросов
     * @return заблокированные вопросы
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT q FROM Question q
            WHERE q.uuid IN :uuids
            ORDER BY q.uuid
            """)
    List<Question> findAllByUuidInForUpdate(@Param("uuids") Collection<UUID> uuids);
}
