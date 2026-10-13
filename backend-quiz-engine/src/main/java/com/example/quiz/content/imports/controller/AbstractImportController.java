package com.example.quiz.content.imports.controller;

import com.example.quiz.content.imports.dto.ImportResult;
import com.example.quiz.content.imports.excel.ExcelFileValidator;
import com.example.quiz.content.imports.job.ImportJobService;
import com.example.quiz.content.imports.job.ImportJobState;
import com.example.quiz.content.imports.job.ImportJobStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.UUID;

/**
 * Абстрактный базовый контроллер для импорта контента из Excel
 *
 * <p>Содержит общую логику:
 * <ul>
 *   <li>Валидация формата .xlsx через {@link ExcelFileValidator}</li>
 *   <li>Чтение байтов из {@link MultipartFile}</li>
 *   <li>Отправка задачи на импорт через {@link ImportJobService}</li>
 *   <li>Получение статуса задачи из {@link ImportJobStore}</li>
 * </ul>
 */
@Slf4j
public abstract class AbstractImportController {

    /**
     * Сервис управления задачами импорта
     */
    private final ImportJobService jobService;

    /**
     * Хранилище состояний задач импорта
     */
    private final ImportJobStore jobStore;

    /**
     * Валидатор Excel-файлов
     */
    private final ExcelFileValidator excelFileValidator;

    protected AbstractImportController(ImportJobService jobService, ImportJobStore jobStore, ExcelFileValidator excelFileValidator) {
        this.jobService = jobService;
        this.jobStore = jobStore;
        this.excelFileValidator = excelFileValidator;
    }

    /**
     * Получить сервис импорта для текущего типа данных
     *
     * @return сервис импорта
     */
    protected abstract ImportJobService getJobService();

    /**
     * Обертка над {@link #importContent(MultipartFile, boolean)} для возврата ResponseEntity
     *
     * <p>Используется в конкретных контроллерах с аннотацией {@code @PostMapping}
     *
     * @param file Excel-файл для импорта
     * @return ResponseEntity с результатом импорта
     */
    protected ResponseEntity<ImportResult> importContentAsResponseEntity(MultipartFile file) {
        return importContent(file, false);
    }

    /**
     * Загрузить Excel-файл для импорта и запустить асинхронную задачу
     *
     * <p>Алгоритм:
     * <ol>
     *   <li>Проверка, что файл не пустой</li>
     *   <li>Чтение байтов из файла</li>
     *   <li>Валидация формата .xlsx через {@link ExcelFileValidator}</li>
     *   <li>Отправка задачи через {@link ImportJobService#submit(byte[], boolean)}</li>
     * </ol>
     *
     * @param file Excel-файл для импорта
     * @param archiveMissing флаг автоматической архивации отсутствующих записей
     * @return начальный снимок задачи (статус PENDING)
     * @throws ResponseStatusException если файл пустой, не удалось прочитать или формат файла невалиден
     */
    protected ResponseEntity<ImportResult> importContent(MultipartFile file, boolean archiveMissing) {
        if (file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Файл не должен быть пустым");
        }

        byte[] fileBytes;

        try {
            fileBytes = file.getBytes();
        } catch (IOException exception) {
            log.error("Не удалось прочитать файл '{}': {}", file.getOriginalFilename(), exception.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Не удалось прочитать загруженный файл", exception);
        }

        excelFileValidator.validateXlsx(file.getOriginalFilename(), fileBytes);

        ImportResult result = jobService.submit(fileBytes, archiveMissing);
        return ResponseEntity.accepted().body(result);
    }

    /**
     * Обертка над {@link #importContent(MultipartFile, boolean)} для возврата ResponseEntity
     *
     * <p>Используется в конкретных контроллерах с аннотацией {@code @PostMapping}
     *
     * @param file Excel-файл для импорта
     * @param archiveMissing флаг автоматической архивации отсутствующих записей
     * @return ResponseEntity с результатом импорта
     */
    protected ResponseEntity<ImportResult> importContentAsResponseEntity(MultipartFile file, boolean archiveMissing) {
        return importContent(file, archiveMissing);
    }

    /**
     * Получить статус задачи импорта по UUID
     *
     * @param uuid UUID задачи импорта
     * @return результат импорта со статусом и статистикой
     * @throws ResponseStatusException если задача не найдена
     */
    protected ImportResult getImportStatus(UUID uuid) {
        return jobStore.findById(uuid)
                .map(ImportJobState::snapshot)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Задача импорта не найдена"));
    }
}
