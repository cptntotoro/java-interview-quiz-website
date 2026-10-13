package com.example.quiz.content.imports.job;

import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.dto.ImportResult;
import com.example.quiz.content.imports.dto.ImportStatus;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.UUID;

/**
 * Состояние асинхронной задачи импорта
 *
 * <p>Отслеживает жизненный цикл задачи: {@code PENDING} - {@code RUNNING} - {@code COMPLETED} / {@code FAILED}.
 * Хранит текущий снимок результата импорта в потокобезопасном режиме
 */
@Slf4j
public class ImportJobState {

    /**
     * Идентификатор задачи
     */
    private final UUID uuid;

    /**
     * Текущий снимок результата импорта
     */
    private volatile ImportResult result;

    public ImportJobState(UUID uuid) {
        this.uuid = uuid;
        this.result = ImportResult.builder()
                .uuid(uuid)
                .status(ImportStatus.PENDING)
                .total(0)
                .processed(0)
                .success(0)
                .errors(List.of())
                .totalSheets(0)
                .validSheets(0)
                .skippedSheets(0)
                .skippedSheetNames(List.of())
                .build();
    }

    /**
     * Перевести задачу в состояние выполнения
     */
    public synchronized void markRunning() {
        log.info("Задача импорта {} переведена в статус RUNNING", uuid);
        result = ImportResult.builder()
                .uuid(uuid)
                .status(ImportStatus.RUNNING)
                .total(result.total())
                .processed(result.processed())
                .success(result.success())
                .errors(result.errors())
                .totalSheets(result.totalSheets())
                .validSheets(result.validSheets())
                .skippedSheets(result.skippedSheets())
                .skippedSheetNames(result.skippedSheetNames())
                .build();
    }

    /**
     * Сохранить результат импорта
     *
     * @param importResult результат импорта
     */
    public synchronized void complete(ImportResult importResult) {
        log.info("Задача импорта {} завершена: статус={}, успешно={}, ошибок={}",
                uuid, importResult.status(), importResult.success(), importResult.errors().size());
        result = importResult;
    }

    /**
     * Завершить задачу с критической ошибкой
     *
     * @param message описание ошибки
     */
    public synchronized void fail(String message) {
        log.error("Задача импорта {} завершена с ошибкой: {}", uuid, message);
        ImportError error = ImportError.builder().message(message).build();

        result = ImportResult.builder()
                .uuid(uuid)
                .status(ImportStatus.FAILED)
                .total(result.total())
                .processed(result.processed())
                .success(result.success())
                .errors(List.of(error))
                .totalSheets(result.totalSheets())
                .validSheets(result.validSheets())
                .skippedSheets(result.skippedSheets())
                .skippedSheetNames(result.skippedSheetNames())
                .build();
    }

    /**
     * Вернуть текущий снимок результата
     *
     * @return результат задачи
     */
    public ImportResult snapshot() {
        return result;
    }
}
