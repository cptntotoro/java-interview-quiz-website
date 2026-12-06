package com.example.quiz.content.imports.topic.service;

import com.example.quiz.content.imports.dto.*;
import com.example.quiz.content.imports.service.AbstractImportService;
import com.example.quiz.content.imports.topic.model.TopicImportRow;
import com.example.quiz.content.imports.topic.validation.TopicImportValidator;
import com.example.quiz.content.topic.service.TopicService;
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
     * Общий сервис тем
     */
    private final TopicService topicService;

    /**
     * Пакетный обработчик тем
     */
    private final TopicImportBatchProcessor batchProcessor;

    public TopicImportServiceImpl(TopicImportValidator validator,
                                  TopicService topicService,
                                  TopicImportBatchProcessor batchProcessor) {
        this.validator = validator;
        this.topicService = topicService;
        this.batchProcessor = batchProcessor;
    }

    @Override
    @Transactional
    public ImportResult importTopics(UUID jobUuid, ExcelReadResult<TopicImportRow> readResult) {
        List<TopicImportRow> rows = readResult.rows();

        if (rows.isEmpty()) {
            log.warn("Импорт пропущен: файл не содержит строк для импорта");
            return buildResult(jobUuid, rows, 0, readResult.errors(), readResult, List.of());
        }

        log.info("Начало импорта тем для задачи {}: {} строк, {} листов", jobUuid, rows.size(), readResult.totalSheets());

        List<ImportError> errors = new ArrayList<>(readResult.errors());

        List<TopicImportRow> validRows = validateRows(rows, errors);
        validRows = removeDuplicateSlugs(validRows, errors);

        Map<String, UUID> parentUuids = resolveParentUuids(validRows, errors);
        List<TopicImportRow> orderedRows = sortTopologically(validRows, errors);

        log.debug("Валидировано {} строк из {}", orderedRows.size(), rows.size());

        int errorsBefore = errors.size();
        int success = batchProcessor.processSheet(orderedRows, parentUuids, errors);

        List<SheetImportResult> sheetResults = buildSheetResults(orderedRows, errors, errorsBefore, success);

        ImportStatus status = determineStatus(errors);

        log.info("Импорт тем завершён для задачи {}: статус={}, успешно={}, ошибок={}", jobUuid, status, success, errors.size());

        return buildResult(jobUuid, rows, success, errors, readResult, sheetResults);
    }

    /**
     * Разложить темы так, чтобы родитель всегда обрабатывался раньше потомка
     *
     * <p>Иерархия может пересекать листы Excel, поэтому сортировка выполняется
     * по всему файлу, а не внутри листа. Темы с циклической зависимостью
     * отбрасываются с ошибкой
     */
    private List<TopicImportRow> sortTopologically(List<TopicImportRow> rows, List<ImportError> errors) {
        Map<String, TopicImportRow> bySlug = rows.stream()
                .collect(Collectors.toMap(TopicImportRow::slug, row -> row, (first, second) -> first, LinkedHashMap::new));

        Map<String, Integer> indegree = new HashMap<>();
        Map<String, List<String>> children = new HashMap<>();

        for (TopicImportRow row : bySlug.values()) {
            indegree.putIfAbsent(row.slug(), 0);
        }

        for (TopicImportRow row : bySlug.values()) {
            String parentSlug = row.parentSlug();

            if (parentSlug == null || parentSlug.isBlank() || !bySlug.containsKey(parentSlug)) {
                continue;
            }

            indegree.merge(row.slug(), 1, Integer::sum);
            children.computeIfAbsent(parentSlug, key -> new ArrayList<>()).add(row.slug());
        }

        Deque<String> queue = new ArrayDeque<>();
        bySlug.keySet().stream()
                .filter(slug -> indegree.get(slug) == 0)
                .forEach(queue::add);

        List<TopicImportRow> ordered = new ArrayList<>(bySlug.size());

        while (!queue.isEmpty()) {
            String slug = queue.removeFirst();
            ordered.add(bySlug.get(slug));

            for (String child : children.getOrDefault(slug, List.of())) {
                if (indegree.merge(child, -1, Integer::sum) == 0) {
                    queue.addLast(child);
                }
            }
        }

        if (ordered.size() != bySlug.size()) {
            Set<String> orderedSlugs = ordered.stream()
                    .map(TopicImportRow::slug)
                    .collect(Collectors.toSet());

            for (TopicImportRow row : bySlug.values()) {
                if (!orderedSlugs.contains(row.slug())) {
                    errors.add(buildError(row,
                            "Циклическая зависимость parent_slug для темы: " + row.slug()));
                }
            }
        }

        return ordered;
    }

    /**
     * Оставить только первое вхождение каждого slug
     */
    private List<TopicImportRow> removeDuplicateSlugs(List<TopicImportRow> rows, List<ImportError> errors) {
        Set<String> seen = new HashSet<>();
        List<TopicImportRow> uniqueRows = new ArrayList<>(rows.size());

        for (TopicImportRow row : rows) {
            if (seen.add(row.slug())) {
                uniqueRows.add(row);
                continue;
            }

            errors.add(buildError(row, "Дублирующийся slug в файле импорта: " + row.slug()));
        }

        return uniqueRows;
    }

    /**
     * Собрать статистику по листам на основе ошибок обработки
     */
    private List<SheetImportResult> buildSheetResults(List<TopicImportRow> rows,
                                                      List<ImportError> errors,
                                                      int errorsBefore,
                                                      int success) {
        Map<String, List<TopicImportRow>> rowsBySheet = rows.stream()
                .collect(Collectors.groupingBy(TopicImportRow::sheetName, LinkedHashMap::new, Collectors.toList()));

        List<ImportError> processingErrors = errors.subList(errorsBefore, errors.size());

        List<SheetImportResult> sheetResults = new ArrayList<>();

        for (Map.Entry<String, List<TopicImportRow>> entry : rowsBySheet.entrySet()) {
            String sheetName = entry.getKey();
            List<ImportError> sheetErrors = processingErrors.stream()
                    .filter(error -> sheetName.equals(error.sheet()))
                    .toList();

            int sheetSuccess = Math.max(0, entry.getValue().size() - sheetErrors.size());
            sheetResults.add(new SheetImportResult(sheetName, entry.getValue().size(), sheetSuccess,
                    sheetErrors.size(), sheetErrors));
        }

        log.debug("Обработано успешно {} тем из {}", success, rows.size());
        return sheetResults;
    }

    private Map<String, UUID> resolveParentUuids(List<TopicImportRow> rows, List<ImportError> errors) {
        Set<String> fileSlugs = rows.stream()
                .map(TopicImportRow::slug)
                .filter(slug -> slug != null && !slug.isBlank())
                .collect(Collectors.toSet());

        Set<String> parentSlugs = rows.stream()
                .map(TopicImportRow::parentSlug)
                .filter(slug -> slug != null && !slug.isBlank())
                .collect(Collectors.toSet());

        Set<String> allSlugs = new HashSet<>(fileSlugs);
        allSlugs.addAll(parentSlugs);

        Map<String, UUID> existingUuids = new HashMap<>(topicService.resolveSlugToUuidMap(allSlugs));

        // Родитель может быть создан в этом же файле: тогда его UUID появится
        // в карте после сохранения. Ошибка — только если родителя нет нигде.
        rows.removeIf(row -> {
            String parentSlug = row.parentSlug();

            if (parentSlug == null || parentSlug.isBlank()) {
                return false;
            }

            if (fileSlugs.contains(parentSlug) || existingUuids.containsKey(parentSlug)) {
                return false;
            }

            errors.add(buildError(row, "Родительская тема не найдена: " + parentSlug));
            return true;
        });

        return existingUuids;
    }

    private List<TopicImportRow> validateRows(List<TopicImportRow> rows, List<ImportError> errors) {
        List<TopicImportRow> validRows = new ArrayList<>();

        for (TopicImportRow row : rows) {
            try {
                validator.validate(row);
                validRows.add(row);
            } catch (IllegalArgumentException exception) {
                log.warn("Ошибка валидации строки {} (slug='{}'): {}", row.rowNumber(), row.slug(), exception.getMessage());
                errors.add(buildError(row, exception.getMessage()));
            }
        }

        return validRows;
    }

    private ImportError buildError(TopicImportRow row, String message) {
        return ImportError.builder()
                .sheet(row.getSheetName())
                .row(row.getRowNumber())
                .slug(row.slug())
                .message(message)
                .build();
    }
}
