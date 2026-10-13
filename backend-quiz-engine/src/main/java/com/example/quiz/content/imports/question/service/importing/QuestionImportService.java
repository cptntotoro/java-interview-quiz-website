package com.example.quiz.content.imports.question.service.importing;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportResult;
import com.example.quiz.content.imports.question.model.QuestionImportRow;

import java.util.UUID;

/**
 * Сервис импорта вопросов из Excel
 *
 * <p>Выполняет полный цикл импорта: подготовка данных → валидация → обработка → архивация.
 * Определяет итоговый статус импорта (COMPLETED / COMPLETED_WITH_ERRORS / FAILED)
 */
public interface QuestionImportService {

    /**
     * Подготавливает и обрабатывает импортируемые вопросы с опцией архивации
     *
     * <p>Цикл импорта:
     * <ol>
     *   <li>Подготовка данных (поиск тем, уровней, валидация)</li>
     *   <li>Обработка по листам (создание или обновление вопросов)</li>
     *   <li>Архивация отсутствующих вопросов (если archiveMissing=true)</li>
     *   <li>Формирование итогового результата с детализацией по листам</li>
     * </ol>
     *
     * @param jobUuid        UUID задачи импорта
     * @param readResult     результат чтения Excel
     * @param archiveMissing автоматически архивировать отсутствующие вопросы
     * @return итоговый результат импорта со статусом и статистикой
     */
    ImportResult importQuestions(UUID jobUuid, ExcelReadResult<QuestionImportRow> readResult, boolean archiveMissing);
}
