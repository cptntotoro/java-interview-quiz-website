package com.example.quiz.content.imports.topic.service;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportResult;
import com.example.quiz.content.imports.topic.model.TopicImportRow;

import java.util.UUID;

/**
 * Сервис импорта тем из Excel
 *
 * <p>Выполняет полный цикл импорта: чтение Excel → валидация → обработка тем → формирование результата.
 * Поддерживает upsert-логику: если тема с slug существует, обновляет name, description, sortOrder.
 */
public interface TopicImportService {

    /**
     * Обрабатывает импортируемые темы с опцией архивации
     *
     * <p>Цикл импорта:
     * <ol>
     *   <li>Разрешение parent_slug в parent_uuid</li>
     *   <li>Валидация строк (slug, name, parent_slug)</li>
     *   <li>Upsert тем (создание или обновление)</li>
     *   <li>Архивация отсутствующих тем (если archiveMissing=true)</li>
     *   <li>Формирование итогового результата</li>
     * </ol>
     *
     * @param jobUuid        UUID задачи импорта
     * @param readResult     результат чтения Excel
     * @param archiveMissing автоматически архивировать отсутствующие темы
     * @return итоговый результат импорта со статусом и статистикой
     */
    ImportResult importTopics(UUID jobUuid, ExcelReadResult<TopicImportRow> readResult, boolean archiveMissing);
}
