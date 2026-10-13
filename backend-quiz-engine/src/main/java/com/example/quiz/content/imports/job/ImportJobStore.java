package com.example.quiz.content.imports.job;

import java.util.Optional;
import java.util.UUID;

/**
 * Хранилище состояний задач импорта
 */
public interface ImportJobStore {

    /**
     * Сохранить состояние задачи в хранилище
     *
     * @param state состояние задачи для сохранения
     */
    void save(ImportJobState state);

    /**
     * Найти задачу по UUID
     *
     * @param uuid идентификатор задачи
     * @return состояние задачи, если она существует
     */
    Optional<ImportJobState> findById(UUID uuid);

    /**
     * Удалить задачу из хранилища
     *
     * @param uuid идентификатор задачи
     */
    void remove(UUID uuid);
}
