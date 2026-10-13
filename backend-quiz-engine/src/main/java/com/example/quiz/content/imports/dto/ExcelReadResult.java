package com.example.quiz.content.imports.dto;

import java.util.List;
import java.util.Set;

/**
 * Результат чтения Excel-файла
 *
 * <p>Определяет общий контракт: список строк, ошибки, статистика по листам
 *
 * @param <T> тип строки импорта
 */
public interface ExcelReadResult<T extends HasSlug> {

    /**
     * Получить успешно прочитанные строки
     */
    List<T> rows();

    /**
     * Получить ошибки чтения файла
     */
    List<ImportError> errors();

    /**
     * Получить листы с корректной структурой заголовков
     */
    Set<String> validSheets();

    /**
     * Получить общее количество листов в файле
     */
    int totalSheets();

    /**
     * Получить имена пропущенных листов
     */
    List<String> skippedSheetNames();
}
