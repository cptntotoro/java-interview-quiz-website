package com.example.quiz.content.imports.job;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * In-memory реализация хранилища состояний задач импорта
 */
@Slf4j
@Component
public class InMemoryImportJobStore implements ImportJobStore {

    /**
     * Хранилище состояний задач импорта
     */
    private final ConcurrentMap<UUID, ImportJobState> jobs = new ConcurrentHashMap<>();

    @Override
    public void save(ImportJobState state) {
        UUID uuid = state.snapshot().uuid();
        log.debug("Сохранена задача импорта: {}", uuid);
        jobs.put(uuid, state);
    }

    @Override
    public Optional<ImportJobState> findById(UUID uuid) {
        boolean found = jobs.containsKey(uuid);
        log.debug("Поиск задачи импорта {}: {}", uuid, found ? "найдена" : "не найдена");
        return Optional.ofNullable(jobs.get(uuid));
    }

    @Override
    public void remove(UUID uuid) {
        log.debug("Удалена задача импорта: {}", uuid);
        jobs.remove(uuid);
    }
}
