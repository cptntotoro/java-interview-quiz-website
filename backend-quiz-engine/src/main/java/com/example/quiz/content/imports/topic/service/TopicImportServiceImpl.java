package com.example.quiz.content.imports.topic.service;

import com.example.quiz.content.imports.dto.*;
import com.example.quiz.content.imports.service.AbstractImportService;
import com.example.quiz.content.imports.topic.model.TopicImportRow;
import com.example.quiz.content.imports.topic.validation.TopicImportValidator;
import com.example.quiz.content.topic.repository.TopicSlugRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class TopicImportServiceImpl extends AbstractImportService<TopicImportRow> implements TopicImportService {

    /**
     * Валидатор тем
     */
    private final TopicImportValidator validator;

    /**
     * Репозиторий для поиска тем по slug
     */
    private final TopicSlugRepository topicSlugRepository;

    /**
     * Пакетный обработчик тем
     */
    private final TopicImportBatchProcessor batchProcessor;

    public TopicImportServiceImpl(TopicImportValidator validator,
                                  TopicSlugRepository topicSlugRepository,
                                  TopicImportBatchProcessor batchProcessor) {
        this.validator = validator;
        this.topicSlugRepository = topicSlugRepository;
        this.batchProcessor = batchProcessor;
    }

    @Override
    @Transactional
    public ImportResult importTopics(UUID jobUuid, ExcelReadResult<TopicImportRow> readResult, boolean archiveMissing) {
        List<TopicImportRow> rows = readResult.rows();

        if (rows.isEmpty()) {
            log.warn("Импорт пропущен: файл не содержит строк для импорта");
            return buildResult(jobUuid, rows, 0, readResult.errors(), readResult, List.of(), archiveMissing);
        }

        log.info("Начало импорта тем для задачи {}: {} строк, {} листов", jobUuid, rows.size(), readResult.totalSheets());

        List<ImportError> errors = new ArrayList<>(readResult.errors());

        Map<String, UUID> parentUuids = resolveParentUuids(rows, errors);
        List<TopicImportRow> validRows = validateRows(rows, parentUuids, errors);

        log.debug("Валидировано {} строк из {}", validRows.size(), rows.size());

        List<SheetImportResult> sheetResults = processBySheets(validRows, parentUuids, errors);

        ImportStatus status = determineStatus(errors);

        log.info("Импорт тем завершён для задачи {}: статус={}, успешно={}, ошибок={}", jobUuid, status, getGlobalSuccess(sheetResults), errors.size());

        return buildResult(jobUuid, rows, getGlobalSuccess(sheetResults), errors, readResult, sheetResults, archiveMissing);
    }

    private List<SheetImportResult> processBySheets(List<TopicImportRow> validRows, Map<String, UUID> parentUuids, List<ImportError> errors) {
        Map<String, List<TopicImportRow>> rowsBySheet = validRows.stream()
                .collect(Collectors.groupingBy(TopicImportRow::sheetName));

        List<SheetImportResult> sheetResults = new ArrayList<>();

        for (Map.Entry<String, List<TopicImportRow>> entry : rowsBySheet.entrySet()) {
            String sheetName = entry.getKey();
            List<TopicImportRow> sheetRows = entry.getValue();

            List<ImportError> sheetErrors = new ArrayList<>();
            int success;

            try {
                success = batchProcessor.processSheet(sheetRows, parentUuids, sheetErrors);
            } catch (RuntimeException e) {
                log.error("Ошибка обработки листа '{}': {}", sheetName, e.getMessage());
                sheetErrors.add(ImportError.builder()
                        .sheet(sheetName)
                        .row(0)
                        .slug(null)
                        .message("Ошибка обработки листа: " + e.getMessage())
                        .build()
                );
                success = 0;
            }

            sheetResults.add(new SheetImportResult(sheetName, sheetRows.size(), success, sheetErrors.size(), sheetErrors));

            errors.addAll(sheetErrors);
        }

        return sheetResults;
    }

    private int getGlobalSuccess(List<SheetImportResult> sheetResults) {
        return sheetResults.stream()
                .mapToInt(SheetImportResult::successCount)
                .sum();
    }

    private Map<String, UUID> resolveParentUuids(List<TopicImportRow> rows, List<ImportError> errors) {
        Set<String> parentSlugs = rows.stream()
                .map(TopicImportRow::parentSlug)
                .filter(slug -> slug != null && !slug.isBlank())
                .collect(Collectors.toSet());

        if (parentSlugs.isEmpty()) {
            return Map.of();
        }

        Set<String> allSlugs = rows.stream()
                .map(TopicImportRow::slug)
                .filter(slug -> slug != null && !slug.isBlank())
                .collect(Collectors.toSet());
        allSlugs.addAll(parentSlugs);

        Map<String, UUID> allUuids = topicSlugRepository.findUuidsBySlug(allSlugs);

        for (String parentSlug : parentSlugs) {
            if (!allUuids.containsKey(parentSlug)) {
                errors.add(ImportError.builder()
                        .sheet(null)
                        .row(0)
                        .slug(parentSlug)
                        .message("Родительская тема не найдена: " + parentSlug).build()
                );
            }
        }

        return allUuids;
    }

    private List<TopicImportRow> validateRows(List<TopicImportRow> rows, Map<String, UUID> parentUuids, List<ImportError> errors) {
        List<TopicImportRow> validRows = new ArrayList<>();

        for (TopicImportRow row : rows) {
            try {
                validator.validate(row);

                if (row.parentSlug() != null && !row.parentSlug().isBlank() && !parentUuids.containsKey(row.parentSlug())) {
                    errors.add(ImportError.builder()
                            .sheet(null)
                            .row(row.rowNumber())
                            .slug(row.slug())
                            .message("Родительская тема не найдена: " + row.parentSlug())
                            .build()
                    );
                    continue;
                }

                validRows.add(row);
            } catch (IllegalArgumentException exception) {
                log.warn("Ошибка валидации строки {} (slug='{}'): {}", row.rowNumber(), row.slug(), exception.getMessage());
                errors.add(ImportError.builder()
                        .sheet(null)
                        .row(row.rowNumber())
                        .slug(row.slug())
                        .message(exception.getMessage())
                        .build()
                );
            }
        }

        return validRows;
    }
}
