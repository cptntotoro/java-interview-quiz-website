package com.example.quiz.content.imports.job;

import com.example.quiz.content.imports.dto.ImportResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.UUID;

/**
 * Сервис управления задачами импорта
 *
 * <p>Содержит общую логику: создание задачи, сохранение в store,
 * выполнение в фоновом потоке, обработка исключений
 */
@Slf4j
public abstract class AbstractImportJobService implements ImportJobService {

    /**
     * Исполнитель фоновых задач импорта
     */
    private final ImportJobExecutor executor;

    /**
     * Хранилище состояний задач импорта
     */
    protected final ImportJobStore store;

    protected AbstractImportJobService(ImportJobExecutor executor, ImportJobStore store) {
        this.executor = executor;
        this.store = store;
    }

    public ImportResult submit(byte[] fileBytes, boolean archiveMissing) {
        if (fileBytes == null || fileBytes.length == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Файл не должен быть пустым");
        }

        UUID jobUuid = UUID.randomUUID();
        ImportJobState state = new ImportJobState(jobUuid);
        store.save(state);

        try {
            executor.execute(() -> executeImport(jobUuid, fileBytes, archiveMissing));
        } catch (TaskRejectedException exception) {
            store.remove(jobUuid);
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Очередь импорта заполнена. Попробуйте позже", exception);
        }

        return state.snapshot();
    }

    /**
     * Выполнить импорт в фоновом потоке
     *
     * @param jobUuid   UUID задачи
     * @param fileBytes содержимое Excel-файла
     * @param archiveMissing флаг архивации отсутствующих записей
     */
    private void executeImport(UUID jobUuid, byte[] fileBytes, boolean archiveMissing) {
        ImportJobState state = store.findById(jobUuid)
                .orElseThrow(() -> new IllegalStateException("Задача импорта не найдена: " + jobUuid));

        state.markRunning();

        try (ByteArrayInputStream inputStream = new ByteArrayInputStream(fileBytes)) {
            executeImport(jobUuid, inputStream, archiveMissing);
        } catch (IOException | RuntimeException exception) {
            state.fail(getErrorMessage(exception));
        }
    }

    /**
     * Выполнить импорт с открытым потоком
     *
     * @param jobUuid     UUID задачи
     * @param inputStream содержимое Excel
     * @param archiveMissing флаг архивации отсутствующих записей
     */
    protected abstract void executeImport(UUID jobUuid, ByteArrayInputStream inputStream, boolean archiveMissing);

    /**
     * Вернуть текст ошибки
     *
     * @param exception исключение
     * @return сообщение об ошибке
     */
    protected String getErrorMessage(Exception exception) {
        String message = exception.getMessage();
        if (message == null || message.isBlank()) {
            return "Ошибка выполнения импорта: " + exception.getClass().getSimpleName();
        }
        return message;
    }
}
