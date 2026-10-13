package com.example.quiz.content.imports.question.service.archive;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.question.model.PreparedQuestionImport;
import com.example.quiz.content.imports.question.model.QuestionImportRow;

import java.util.Set;

/**
 * Сервис архивации вопросов
 *
 * <p>Архивирует вопросы темы, отсутствующие в импортированном снимке.
 * Архивация выполняется только для листов без ошибок
 */
public interface QuestionImportArchiveService {

    /**
     * Архивировать отсутствующие вопросы только в листах без ошибок
     *
     * <p>Для каждого валидного листа без ошибок:
     * <ol>
     *   <li>Собирает slug вопросов из импорта</li>
     *   <li>Архивирует вопросы темы, отсутствующие в этом списке</li>
     * </ol>
     *
     * @param readResult       результат чтения Excel
     * @param prepared         подготовленные данные импорта
     * @param sheetsWithErrors листы, содержащие ошибки (исключаются из архивации)
     */
    void archiveMissingQuestions(ExcelReadResult<QuestionImportRow> readResult,
                                 PreparedQuestionImport prepared,
                                 Set<String> sheetsWithErrors);
}
