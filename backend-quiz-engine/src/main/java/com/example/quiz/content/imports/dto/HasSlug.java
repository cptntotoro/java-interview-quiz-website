package com.example.quiz.content.imports.dto;

/**
 * Интерфейс для строк импорта, имеющих slug
 *
 * <p>Реализуется всеми типами строк импорта (вопросы и темы) для поддержки универсальной обработки:
 * поиск дубликатов slug, валидация, группировка.
 */
public interface HasSlug {

    /**
     * Получить slug строки импорта
     *
     * @return slug или null, если не указан
     */
    String slug();

    /**
     * Получить номер строки в Excel (1-based)
     *
     * @return номер строки
     */
    int getRowNumber();

    /**
     * Получить имя листа Excel, где найдена строка
     *
     * @return имя листа
     */
    String getSheetName();
}
