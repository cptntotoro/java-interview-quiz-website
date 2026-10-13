package com.example.quiz.content.imports.dto;

import lombok.Builder;

import java.util.List;
import java.util.UUID;

/**
 * Результат импорта
 *
 * @param uuid              идентификатор задачи импорта
 * @param status            текущий статус импорта
 * @param total             общее количество строк в файле
 * @param processed         количество обработанных строк
 * @param success           количество успешно обработанных строк
 * @param errors            список ошибок (может быть пустым)
 * @param totalSheets       общее количество листов в Excel-файле
 * @param validSheets       количество листов с корректной структурой заголовков
 * @param skippedSheets     количество пропущенных листов (totalSheets - validSheets)
 * @param skippedSheetNames имена пропущенных листов (пусто, если все валидны)
 * @param sheetResults      детализация по листам (пусто, если ошибок нет)
 */
@Builder
public record ImportResult(
        UUID uuid,
        ImportStatus status,
        int total,
        int processed,
        int success,
        List<ImportError> errors,
        int totalSheets,
        int validSheets,
        int skippedSheets,
        List<String> skippedSheetNames,
        List<SheetImportResult> sheetResults
) {
}