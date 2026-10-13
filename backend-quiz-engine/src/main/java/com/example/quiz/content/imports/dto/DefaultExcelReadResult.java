package com.example.quiz.content.imports.dto;

import java.util.List;
import java.util.Set;

/**
 * <p>Внутреннее DTO для возврата результата чтения Excel.
 *
 * @param <T> тип строки импорта
 */
public class DefaultExcelReadResult<T extends HasSlug> implements ExcelReadResult<T> {

    /**
     * Строки импорта
     */
    private final List<T> rows;

    /**
     * Ошибки импорта
     */
    private final List<ImportError> errors;

    /**
     * Список корректных листов
     */
    private final Set<String> validSheets;

    /**
     * Общее количество листов
     */
    private final int totalSheets;

    /**
     * Список листов, которые не были прочитаны
     */
    private final List<String> skippedSheetNames;

    public DefaultExcelReadResult(List<T> rows, List<ImportError> errors,
                                  Set<String> validSheets, int totalSheets,
                                  List<String> skippedSheetNames) {
        this.rows = List.copyOf(rows);
        this.errors = List.copyOf(errors);
        this.validSheets = Set.copyOf(validSheets);
        this.totalSheets = totalSheets;
        this.skippedSheetNames = List.copyOf(skippedSheetNames);
    }

    @Override
    public List<T> rows() {
        return rows;
    }

    @Override
    public List<ImportError> errors() {
        return errors;
    }

    @Override
    public Set<String> validSheets() {
        return validSheets;
    }

    @Override
    public int totalSheets() {
        return totalSheets;
    }

    @Override
    public List<String> skippedSheetNames() {
        return skippedSheetNames;
    }
}
