package com.example.quiz.content.imports.dto;

import lombok.Builder;

/**
 * Ошибка импорта
 *
 * @param sheet   лист Excel, на котором возникла ошибка
 * @param row     номер строки в Excel (1-based)
 * @param slug    slug связанного ресурса (вопроса/темы), если применимо
 * @param message описание ошибки
 */
@Builder
public record ImportError(
        String sheet,
        int row,
        String slug,
        String message
) {
}