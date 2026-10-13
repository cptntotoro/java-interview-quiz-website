package com.example.quiz.content.imports.excel;

import com.example.quiz.content.imports.dto.DefaultExcelReadResult;
import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.HasSlug;
import com.example.quiz.content.imports.dto.ImportError;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;

/**
 * Абстрактный базовый класс для чтения Excel-файлов через Apache POI
 *
 * <p>Содержит общую логику: чтение workbook, валидация листов, парсинг заголовков,
 * чтение строк, удаление дубликатов slug. Конкретные реализации переопределяют
 * для парсинга строк своего типа данных
 *
 * <p>Тип строки {@code T} должен реализовывать {@link HasSlug} для поддержки
 * поиска дубликатов slug.
 *
 * @param <T> тип строки импорта (QuestionImportRow, TopicImportRow и т.д.)
 */
@Slf4j
public abstract class AbstractPoiExcelReader<T extends HasSlug> implements ExcelReader<T> {

    /**
     * Получить список обязательных колонок для текущего типа данных
     *
     * @return список названий колонок (в нижнем регистре)
     */
    protected abstract List<String> getRequiredColumns();

    /**
     * Спарсить строку Excel в объект типа T
     *
     * @param row       строка Excel
     * @param columns   маппинг названий колонок в индексы
     * @param sheetName имя листа
     * @param excelRow  номер строки в Excel (1-based)
     * @param slug      slug из строки
     * @param formatter форматтер значений ячеек
     * @return объект типа T
     */
    protected abstract T parseRow(Row row, Map<String, Integer> columns, String sheetName, int excelRow, String slug, DataFormatter formatter);

    /**
     * Прочитать Excel-файл и вернуть результат
     *
     * @param inputStream содержимое Excel
     * @return результат чтения
     * @throws IOException если возникла ошибка чтения файла
     */
    @Override
    public ExcelReadResult<T> read(InputStream inputStream) throws IOException {
        List<T> rows = new ArrayList<>();
        List<ImportError> errors = new ArrayList<>();
        Set<String> validSheets = new LinkedHashSet<>();
        Set<String> skippedSheetNames = new LinkedHashSet<>();
        DataFormatter formatter = new DataFormatter();

        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            int totalSheets = workbook.getNumberOfSheets();
            log.info("Начало чтения Excel: {} листов", totalSheets);

            for (Sheet sheet : workbook) {
                readSheet(sheet, rows, errors, validSheets, skippedSheetNames, formatter);
            }

            log.info("Чтение Excel завершено: {} валидных листов, {} пропущено, {} строк", validSheets.size(), skippedSheetNames.size(), rows.size());

            removeDuplicateSlugs(rows, errors);

            return new DefaultExcelReadResult<>(rows, errors, validSheets, totalSheets, new ArrayList<>(skippedSheetNames));
        }
    }

    private void readSheet(Sheet sheet, List<T> rows, List<ImportError> errors, Set<String> validSheets, Set<String> skippedSheetNames, DataFormatter formatter) {
        if (sheet.getLastRowNum() < 0) {
            log.debug("Пропущен пустой лист: {}", sheet.getSheetName());
            skippedSheetNames.add(sheet.getSheetName());
            return;
        }

        Row headerRow = sheet.getRow(0);

        if (headerRow == null) {
            log.warn("Пропущен лист '{}': отсутствует строка заголовков", sheet.getSheetName());
            errors.add(ImportError.builder().sheet(sheet.getSheetName()).row(1).slug(null).message("Отсутствует строка заголовков").build());
            skippedSheetNames.add(sheet.getSheetName());
            return;
        }

        Map<String, Integer> columns;

        try {
            columns = readColumns(headerRow, formatter);
        } catch (IllegalArgumentException exception) {
            log.warn("Пропущен лист '{}': {}", sheet.getSheetName(), exception.getMessage());
            errors.add(ImportError.builder().sheet(sheet.getSheetName()).row(1).slug(null).message(exception.getMessage()).build());
            skippedSheetNames.add(sheet.getSheetName());
            return;
        }

        List<String> missingColumns = getRequiredColumns().stream().filter(column -> !columns.containsKey(column)).toList();

        if (!missingColumns.isEmpty()) {
            log.warn("Пропущен лист '{}': отсутствуют колонки {}", sheet.getSheetName(), missingColumns);
            errors.add(ImportError.builder().sheet(sheet.getSheetName()).row(1).slug(null).message("Отсутствуют колонки: " + missingColumns).build());
            skippedSheetNames.add(sheet.getSheetName());
            return;
        }

        log.debug("Лист '{}' валиден, начнётся парсинг строк", sheet.getSheetName());
        validSheets.add(sheet.getSheetName());

        for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
            Row row = sheet.getRow(rowIndex);

            if (isEmpty(row, formatter)) {
                continue;
            }

            readRow(sheet, row, rowIndex, columns, rows, errors, formatter);
        }
    }

    private void readRow(Sheet sheet, Row row, int rowIndex, Map<String, Integer> columns, List<T> rows, List<ImportError> errors, DataFormatter formatter) {
        int excelRow = rowIndex + 1;

        String slug = getValue(row, columns, "slug", formatter);

        if (slug == null || slug.isBlank()) {
            log.warn("Пропущена строка {} на листе '{}': не указан slug", excelRow, sheet.getSheetName());
            errors.add(ImportError.builder().sheet(sheet.getSheetName()).row(excelRow).slug(null).message("Не указан slug").build());
            return;
        }

        try {
            T importRow = parseRow(row, columns, sheet.getSheetName(), excelRow, slug, formatter);
            rows.add(importRow);
        } catch (IllegalArgumentException exception) {
            log.warn("Пропущена строка {} на листе '{}', slug='{}': {}", excelRow, sheet.getSheetName(), slug, exception.getMessage());
            errors.add(ImportError.builder().sheet(sheet.getSheetName()).row(excelRow).slug(slug).message(exception.getMessage()).build());
        }
    }

    /**
     * Прочитать заголовки из header row и возвращает маппинг названий колонок в индексы
     *
     * @param headerRow header row
     * @param formatter форматтер значений ячеек
     * @return маппинг название - индекс
     */
    protected Map<String, Integer> readColumns(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> columns = new HashMap<>();

        for (Cell cell : headerRow) {
            String name = formatter.formatCellValue(cell).trim().toLowerCase(Locale.ROOT);

            if (name.isEmpty()) {
                continue;
            }

            Integer previousIndex = columns.putIfAbsent(name, cell.getColumnIndex());

            if (previousIndex != null) {
                throw new IllegalArgumentException("Повторяющаяся колонка '" + name + "'");
            }
        }

        return columns;
    }

    /**
     * Получить значение ячейки по названию колонки
     *
     * @param row       строка
     * @param columns   маппинг названий колонок в индексы
     * @param column    название колонки
     * @param formatter форматтер значений ячеек
     * @return значение или null
     */
    protected String getValue(Row row, Map<String, Integer> columns, String column, DataFormatter formatter) {
        Integer index = columns.get(column);

        if (index == null) {
            return null;
        }

        Cell cell = row.getCell(index, Row.MissingCellPolicy.RETURN_BLANK_AS_NULL);

        if (cell == null) {
            return null;
        }

        String value = formatter.formatCellValue(cell).trim();

        return value.isBlank() ? null : value;
    }

    /**
     * Получить обязательное значение ячейки
     *
     * @param row       строка
     * @param columns   маппинг названий колонок в индексы
     * @param column    название колонки
     * @param formatter форматтер значений ячеек
     * @return значение
     * @throws IllegalArgumentException если значение пустое
     */
    protected String required(Row row, Map<String, Integer> columns, String column, DataFormatter formatter) {
        String value = getValue(row, columns, column, formatter);

        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Не заполнена колонка: " + column);
        }

        return value;
    }

    /**
     * Проверить, пустая ли строка
     *
     * @param row       строка
     * @param formatter форматтер значений ячеек
     * @return true если строка пустая
     */
    protected boolean isEmpty(Row row, DataFormatter formatter) {
        if (row == null) {
            return true;
        }

        for (Cell cell : row) {
            if (!formatter.formatCellValue(cell).isBlank()) {
                return false;
            }
        }

        return true;
    }

    /**
     * Разделить строку по символу ';' и вернуть список непустых элементов
     *
     * @param value строка для разделения
     * @return список элементов
     * @throws IllegalArgumentException если есть пустые элементы
     */
    protected List<String> splitValues(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }

        String[] parts = value.split(";", -1);
        List<String> result = new ArrayList<>(parts.length);

        for (int i = 0; i < parts.length; i++) {
            String item = parts[i].trim();

            if (item.isEmpty()) {
                throw new IllegalArgumentException("Пустой элемент списка с номером " + (i + 1));
            }

            result.add(item);
        }

        return List.copyOf(result);
    }

    /**
     * Исключить дубликаты slug, оставляя первое вхождение
     *
     * <p>Для каждой группы строк с одинаковым slug все кроме первой
     * удаляются из списка и добавляются в ошибки с указанием
     * номера строки первого вхождения.
     *
     * @param rows   список строк для обработки
     * @param errors список ошибок для дополнения
     */
    protected void removeDuplicateSlugs(List<T> rows, List<ImportError> errors) {
        Map<String, List<T>> rowsBySlug = new HashMap<>();

        for (T row : rows) {
            rowsBySlug.computeIfAbsent(row.slug(), ignored -> new ArrayList<>()).add(row);
        }

        Set<T> duplicates = new HashSet<>();

        for (Map.Entry<String, List<T>> entry : rowsBySlug.entrySet()) {
            List<T> matchingRows = entry.getValue();

            if (matchingRows.size() < 2) {
                continue;
            }

            duplicates.addAll(matchingRows.subList(1, matchingRows.size()));

            T firstRow = matchingRows.getFirst();
            for (int i = 1; i < matchingRows.size(); i++) {
                T row = matchingRows.get(i);
                log.warn("Дубликат slug='{}', строка {} (лист '{}'), пропущена (первое вхождение: строка {}, лист '{}')",
                        row.slug(), row.getRowNumber(), row.getSheetName(),
                        firstRow.getRowNumber(), firstRow.getSheetName());
                errors.add(ImportError.builder()
                        .sheet(row.getSheetName())
                        .row(row.getRowNumber())
                        .slug(row.slug())
                        .message(String.format("Slug дублируется (первое вхождение: строка %d, лист '%s')",
                                firstRow.getRowNumber(), firstRow.getSheetName()))
                        .build());
            }
        }

        rows.removeIf(duplicates::contains);
    }
}
