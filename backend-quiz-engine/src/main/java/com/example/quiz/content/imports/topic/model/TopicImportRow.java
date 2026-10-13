package com.example.quiz.content.imports.topic.model;

import com.example.quiz.content.imports.dto.HasSlug;
import lombok.Builder;

/**
 * Строка импорта темы из Excel-файла
 *
 * <p>Каждая строка соответствует одной теме. Поля {@code description},
 * {@code parentSlug}, {@code sortOrder} являются опциональными
 *
 * @param rowNumber    номер строки в Excel (1-based)
 * @param sheetName    имя листа Excel, где найдена строка
 * @param slug         уникальный идентификатор темы (должен совпадать с topic.slug в БД)
 * @param name         название темы (обязательно)
 * @param description  описание темы (опционально)
 * @param parentSlug   slug родительской темы для построения иерархии (опционально)
 * @param sortOrder    порядок сортировки в списке тем (опционально, default 0)
 */
@Builder
public record TopicImportRow(
        int rowNumber,
        String sheetName,
        String slug,
        String name,
        String description,
        String parentSlug,
        Integer sortOrder
) implements HasSlug {

    /**
     * Получить номер строки для поддержки абстрактного ридера
     *
     * @return номер строки
     */
    public int getRowNumber() {
        return rowNumber;
    }

    /**
     * Получить имя листа для поддержки абстрактного ридера
     *
     * @return имя листа
     */
    public String getSheetName() {
        return sheetName;
    }
}
