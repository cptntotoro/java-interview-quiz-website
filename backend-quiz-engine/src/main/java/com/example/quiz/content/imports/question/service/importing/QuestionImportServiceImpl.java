package com.example.quiz.content.imports.question.service.importing;

import com.example.quiz.content.imports.dto.*;
import com.example.quiz.content.imports.question.model.PreparedQuestionImport;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.imports.question.service.archive.QuestionImportArchiveService;
import com.example.quiz.content.imports.question.service.preparation.QuestionImportPreparationService;
import com.example.quiz.content.imports.question.service.processing.QuestionImportBatchProcessor;
import com.example.quiz.content.imports.service.AbstractImportService;
import com.example.quiz.content.question.repository.QuestionLookupData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class QuestionImportServiceImpl extends AbstractImportService<QuestionImportRow> implements QuestionImportService {

    /**
     * Сервис подготовки данных вопросов для импорта
     */
    private final QuestionImportPreparationService preparationService;

    /**
     * Пакетный обработчик вопросов по листам
     */
    private final QuestionImportBatchProcessor batchProcessor;

    /**
     * Сервис архивации вопросов
     */
    private final QuestionImportArchiveService archiveService;

    public QuestionImportServiceImpl(QuestionImportPreparationService preparationService,
                                     QuestionImportBatchProcessor batchProcessor,
                                     QuestionImportArchiveService archiveService) {
        this.preparationService = preparationService;
        this.batchProcessor = batchProcessor;
        this.archiveService = archiveService;
    }

    @Override
    @Transactional
    public ImportResult importQuestions(UUID jobUuid, ExcelReadResult<QuestionImportRow> readResult, boolean archiveMissing) {
        List<QuestionImportRow> rows = readResult.rows();

        if (rows.isEmpty()) {
            log.warn("Импорт пропущен: файл не содержит строк для импорта");
            return buildResult(jobUuid, rows, 0, readResult.errors(), readResult, List.of(), archiveMissing);
        }

        log.info("Начало импорта вопросов для задачи {}: {} строк, {} листов",
                jobUuid, rows.size(), readResult.totalSheets());

        List<ImportError> errors = new ArrayList<>(readResult.errors());

        log.debug("Подготовка данных импорта...");
        PreparedQuestionImport prepared = preparationService.prepare(readResult, errors);

        Map<String, QuestionLookupData> existingBySlug = indexExistingQuestions(prepared.existingQuestions());

        log.debug("Обработка {} строк по листам...", prepared.rows().size());
        List<SheetImportResult> sheetResults = processBySheets(prepared, existingBySlug, errors);

        handleArchiving(readResult, prepared, errors, archiveMissing);

        ImportStatus status = determineStatus(errors);

        log.info("Импорт завершён для задачи {}: статус={}, успешно={}, ошибок={}",
                jobUuid, status, getGlobalSuccess(sheetResults), errors.size());

        return buildResult(jobUuid, rows, getGlobalSuccess(sheetResults), errors, readResult, sheetResults, archiveMissing);
    }

    private List<SheetImportResult> processBySheets(PreparedQuestionImport prepared,
                                                    Map<String, QuestionLookupData> existingBySlug,
                                                    List<ImportError> errors) {
        Map<String, List<QuestionImportRow>> rowsBySheet = prepared.rows().stream()
                .collect(Collectors.groupingBy(QuestionImportRow::topicSlug));

        List<SheetImportResult> sheetResults = new ArrayList<>();

        for (Map.Entry<String, List<QuestionImportRow>> entry : rowsBySheet.entrySet()) {
            String sheetName = entry.getKey();
            List<QuestionImportRow> sheetRows = entry.getValue();

            SheetImportResult result = processSingleSheet(sheetName, sheetRows, prepared, existingBySlug);
            sheetResults.add(result);
            errors.addAll(result.errors());
        }

        return sheetResults;
    }

    private SheetImportResult processSingleSheet(String sheetName,
                                                 List<QuestionImportRow> sheetRows,
                                                 PreparedQuestionImport prepared,
                                                 Map<String, QuestionLookupData> existingBySlug) {
        List<ImportError> sheetErrors = new ArrayList<>();
        UUID topicUuid = prepared.topicUuids().get(sheetName);

        try {
            Map<String, UUID> existingUuids = buildExistingUuidsMap(existingBySlug);
            int success = batchProcessor.processSheet(sheetRows, topicUuid, prepared.levelIds(), existingUuids, sheetErrors);
            return new SheetImportResult(sheetName, sheetRows.size(), success, sheetErrors.size(), sheetErrors);
        } catch (RuntimeException e) {
            log.error("Ошибка обработки листа '{}': {}", sheetName, e.getMessage());
            sheetErrors.add(ImportError.builder()
                    .sheet(sheetName)
                    .row(0)
                    .slug(null)
                    .message("Ошибка обработки листа: " + e.getMessage())
                    .build());
            return new SheetImportResult(sheetName, sheetRows.size(), 0, sheetErrors.size(), sheetErrors);
        }
    }

    private Map<String, UUID> buildExistingUuidsMap(Map<String, QuestionLookupData> existingBySlug) {
        return existingBySlug.entrySet().stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey,
                        e -> e.getValue().uuid(),
                        (first, second) -> first,
                        HashMap::new
                ));
    }

    private int getGlobalSuccess(List<SheetImportResult> sheetResults) {
        return sheetResults.stream()
                .mapToInt(SheetImportResult::successCount)
                .sum();
    }

    private void handleArchiving(ExcelReadResult<QuestionImportRow> readResult,
                                 PreparedQuestionImport prepared,
                                 List<ImportError> errors,
                                 boolean archiveMissing) {
        Set<String> sheetsWithErrors = errors.stream()
                .map(ImportError::sheet)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());

        if (archiveMissing && !sheetsWithErrors.isEmpty()) {
            log.info("Архивация отсутствующих вопросов (листов с ошибками: {})", sheetsWithErrors);
            try {
                archiveService.archiveMissingQuestions(readResult, prepared, sheetsWithErrors);
            } catch (RuntimeException exception) {
                errors.add(ImportError.builder()
                        .message("Не удалось архивировать отсутствующие вопросы: " + getErrorMessage(exception))
                        .build());
            }
        } else if (!archiveMissing) {
            log.info("Автоматическая архивация отключена (archiveMissing=false)");
        } else {
            log.info("Нет листов с ошибками — архивация не требуется");
        }
    }

    private Map<String, QuestionLookupData> indexExistingQuestions(List<QuestionLookupData> questions) {
        return questions.stream()
                .collect(Collectors.toMap(
                        QuestionLookupData::slug,
                        q -> q,
                        (first, second) -> first,
                        HashMap::new
                ));
    }

}
