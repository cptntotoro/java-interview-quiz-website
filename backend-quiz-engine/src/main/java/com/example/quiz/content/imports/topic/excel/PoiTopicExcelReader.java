package com.example.quiz.content.imports.topic.excel;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.excel.AbstractPoiExcelReader;
import com.example.quiz.content.imports.topic.model.TopicExcelReadResult;
import com.example.quiz.content.imports.topic.model.TopicImportRow;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;

@Slf4j
@Component
public class PoiTopicExcelReader extends AbstractPoiExcelReader<TopicImportRow> {

    private static final String SLUG = "slug";
    private static final String NAME = "name";
    private static final String DESCRIPTION = "description";
    private static final String PARENT_SLUG = "parent_slug";
    private static final String SORT_ORDER = "sort_order";

    /**
     * Обязательные колонки для импорта тем
     */
    private static final List<String> REQUIRED_COLUMNS = List.of(SLUG, NAME);

    @Override
    public TopicExcelReadResult read(InputStream inputStream) throws IOException {
        ExcelReadResult<TopicImportRow> result = super.read(inputStream);
        return new TopicExcelReadResult(
                result.rows(),
                result.errors(),
                result.validSheets(),
                result.totalSheets(),
                result.skippedSheetNames()
        );
    }

    @Override
    protected List<String> getRequiredColumns() {
        return REQUIRED_COLUMNS;
    }

    @Override
    protected TopicImportRow parseRow(Row row, Map<String, Integer> columns, String sheetName,
                                      int excelRow, String slug, DataFormatter formatter) {
        String name = required(row, columns, NAME, formatter);
        String description = getValue(row, columns, DESCRIPTION, formatter);
        String parentSlug = getValue(row, columns, PARENT_SLUG, formatter);
        Integer sortOrder = parseSortOrder(row, columns, formatter);

        return TopicImportRow.builder()
                .rowNumber(excelRow)
                .sheetName(sheetName)
                .slug(slug)
                .name(name)
                .description(description)
                .parentSlug(parentSlug)
                .sortOrder(sortOrder)
                .build();
    }

    /**
     * Спарсить порядок сортировки темы
     *
     * <p>Значение опционально. Возвращает null, если не заполнено
     *
     * @param row       строка Excel
     * @param columns   маппинг колонок
     * @param formatter форматтер значений
     * @return порядок сортировки или null
     * @throws IllegalArgumentException если значение не является числом
     */
    private Integer parseSortOrder(Row row, Map<String, Integer> columns, DataFormatter formatter) {
        String value = getValue(row, columns, SORT_ORDER, formatter);

        if (value == null || value.isBlank()) {
            return null;
        }

        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Некорректное значение sort_order: " + value);
        }
    }
}
