package com.example.quiz.content.imports.dto;

import java.util.List;

/**
 * Результат импорта одного листа Excel
 *
 * @param sheetName     имя листа
 * @param totalRows     общее количество строк на листе
 * @param successCount  количество успешно обработанных строк
 * @param errorCount    количество строк с ошибками
 * @param errors        список ошибок для этого листа
 */
public record SheetImportResult(
        String sheetName,
        int totalRows,
        int successCount,
        int errorCount,
        List<ImportError> errors
) {
}
