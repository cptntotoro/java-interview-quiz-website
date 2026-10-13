package com.example.quiz.content.imports.topic.model;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportError;

import java.util.List;
import java.util.Set;

/**
 * Типизированный результат чтения Excel с темами
 *
 * @param rows              успешно прочитанные строки тем
 * @param errors            ошибки чтения файла
 * @param validSheets       листы с корректной структурой заголовков
 * @param totalSheets       общее количество листов в файле
 * @param skippedSheetNames имена пропущенных листов
 */
public record TopicExcelReadResult(
        List<TopicImportRow> rows,
        List<ImportError> errors,
        Set<String> validSheets,
        int totalSheets,
        List<String> skippedSheetNames
) implements ExcelReadResult<TopicImportRow> {

    public TopicExcelReadResult {
        rows = List.copyOf(rows);
        errors = List.copyOf(errors);
        validSheets = Set.copyOf(validSheets);
        skippedSheetNames = List.copyOf(skippedSheetNames);
    }
}
