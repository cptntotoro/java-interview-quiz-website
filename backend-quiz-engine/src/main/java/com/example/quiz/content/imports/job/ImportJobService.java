package com.example.quiz.content.imports.job;

import com.example.quiz.content.imports.dto.ImportResult;

/**
 * Сервис управления задачами импорта
 */
public interface ImportJobService {

    /**
     * Создать задачу с опциями и передать её в фоновый поток
     *
     * @param fileBytes    содержимое Excel-файла
     * @param archiveMissing автоматически архивировать отсутствующие записи
     * @return начальный снимок задачи
     */
    ImportResult submit(byte[] fileBytes, boolean archiveMissing);
}
