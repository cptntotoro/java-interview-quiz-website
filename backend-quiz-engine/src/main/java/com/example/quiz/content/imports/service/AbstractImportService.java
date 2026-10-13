package com.example.quiz.content.imports.service;

import com.example.quiz.content.imports.dto.*;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.UUID;

/**
 * Базовый сервис импорта контента
 *
 * <p>Содержит общую логику: формирование результата импорта, определение статуса, создание ошибок
 *
 * @param <T> тип строки импорта
 */
@Slf4j
public abstract class AbstractImportService<T extends HasSlug> {

    /**
     * Сформировать итоговый результат импорта с детализацией по листам.
     *
     * @param jobUuid        UUID задачи импорта
     * @param rows           все обработанные строки
     * @param success        количество успешно обработанных
     * @param errors         список ошибок
     * @param readResult     результат чтения Excel
     * @param sheetResults   детализация по листам
     * @param archiveMissing флаг архивации отсутствующих записей
     * @return результат импорта
     */
    protected ImportResult buildResult(UUID jobUuid, List<T> rows,
                                       int success, List<ImportError> errors,
                                       ExcelReadResult<T> readResult,
                                       List<SheetImportResult> sheetResults,
                                       boolean archiveMissing) {
        return ImportResult.builder()
                .uuid(jobUuid)
                .status(determineStatus(errors))
                .total(rows.size())
                .processed(rows.size())
                .success(success)
                .errors(List.copyOf(errors))
                .totalSheets(readResult.totalSheets())
                .validSheets(readResult.validSheets().size())
                .skippedSheets(readResult.skippedSheetNames().size())
                .skippedSheetNames(readResult.skippedSheetNames())
                .sheetResults(sheetResults)
                .build();
    }

    /**
     * Определить статус импорта по списку ошибок
     *
     * @param errors список ошибок
     * @return COMPLETED если ошибок нет, иначе COMPLETED_WITH_ERRORS
     */
    protected ImportStatus determineStatus(List<ImportError> errors) {
        return errors.isEmpty() ? ImportStatus.COMPLETED : ImportStatus.COMPLETED_WITH_ERRORS;
    }

    /**
     * Получить сообщение об ошибке из исключения
     *
     * @param exception исключение
     * @return сообщение или дефолтное значение
     */
    protected String getErrorMessage(RuntimeException exception) {
        String message = exception.getMessage();
        return (message == null || message.isBlank())
                ? "Не удалось обработать элемент"
                : message;
    }
}
