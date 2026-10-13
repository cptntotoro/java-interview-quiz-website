package com.example.quiz.content.imports.question.model;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportError;

import java.util.List;
import java.util.Set;

/**
 * Типизированный результат чтения Excel с вопросами.
 *
 * @param rows              успешно прочитанные строки вопросов
 * @param errors            ошибки чтения файла
 * @param validSheets       листы с корректной структурой заголовков
 * @param totalSheets       общее количество листов в файле
 * @param skippedSheetNames имена пропущенных листов
 */
public record QuestionExcelReadResult(List<QuestionImportRow> rows, List<ImportError> errors, Set<String> validSheets,
                                      int totalSheets, List<String> skippedSheetNames) implements ExcelReadResult<QuestionImportRow> {

    public QuestionExcelReadResult {
        rows = List.copyOf(rows);
        errors = List.copyOf(errors);
        validSheets = Set.copyOf(validSheets);
        skippedSheetNames = List.copyOf(skippedSheetNames);
    }
}
