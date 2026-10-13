package com.example.quiz.content.imports.question.service.preparation;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.question.model.PreparedQuestionImport;
import com.example.quiz.content.imports.question.model.QuestionImportRow;

import java.util.List;

/**
 * Сервис подготовки данных вопросов для импорта
 *
 * <p>Оркестрирует процесс подготовки: разрешение тем и уровней, валидация, поиск существующих вопросов
 */
public interface QuestionImportPreparationService {

    /**
     * Проверяет и подготавливает данные Excel перед записью в базу
     *
     * <p>Алгоритм:
     * <ol>
     *   <li>Разрешение slug тем в UUID</li>
     *   <li>Разрешение кодов уровней в ID</li>
     *   <li>Валидация тем (листы + строки)</li>
     *   <li>Валидация уровней</li>
     *   <li>Валидация строк (структура ответа)</li>
     *   <li>Поиск существующих вопросов по slug</li>
     *   <li>Поиск вопросов в импортируемых темах</li>
     * </ol>
     *
     * @param readResult результат чтения Excel
     * @param errors     список ошибок импорта, дополняется при валидации
     * @return подготовленные данные для обработки
     */
    PreparedQuestionImport prepare(ExcelReadResult<QuestionImportRow> readResult, List<ImportError> errors);
}
