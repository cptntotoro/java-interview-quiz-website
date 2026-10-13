package com.example.quiz.content.imports.question.excel;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.excel.AbstractPoiExcelReader;
import com.example.quiz.content.imports.question.model.QuestionExcelReadResult;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairImportData;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Реализация чтения Excel с вопросами через Apache POI
 */
@Slf4j
@Component
public class PoiQuestionExcelReader extends AbstractPoiExcelReader<QuestionImportRow> {

    private static final String SLUG = "slug";
    private static final String QUESTION = "question";
    private static final String TYPE = "type";
    private static final String LEVEL = "level";
    private static final String OPTIONS = "options";
    private static final String CORRECT_OPTIONS = "correct_options";
    private static final String MATCHING_LEFT = "matching_left";
    private static final String MATCHING_RIGHT = "matching_right";
    private static final String ORDERING_ITEMS = "ordering_items";
    private static final String REFERENCE_ANSWER = "reference_answer";
    private static final String EXPLANATION = "explanation";

    /**
     * Обязательные колонки для импорта вопросов
     */
    private static final List<String> REQUIRED_COLUMNS = List.of(
            SLUG, QUESTION, TYPE, LEVEL, OPTIONS, CORRECT_OPTIONS,
            MATCHING_LEFT, MATCHING_RIGHT, ORDERING_ITEMS, REFERENCE_ANSWER, EXPLANATION
    );

    @Override
    public QuestionExcelReadResult read(InputStream inputStream) throws IOException {
        ExcelReadResult<QuestionImportRow> result = super.read(inputStream);
        return new QuestionExcelReadResult(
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
    protected QuestionImportRow parseRow(Row row, Map<String, Integer> columns, String sheetName,
                                         int excelRow, String slug, DataFormatter formatter) {
        String question = required(row, columns, QUESTION, formatter);
        QuestionType type = parseType(row, columns, formatter);
        String levelCode = required(row, columns, LEVEL, formatter);

        List<String> options = splitValues(getValue(row, columns, OPTIONS, formatter));
        List<String> correctOptionsRaw = splitValues(getValue(row, columns, CORRECT_OPTIONS, formatter));

        List<String> matchingLeft = splitValues(getValue(row, columns, MATCHING_LEFT, formatter));
        List<String> matchingRight = splitValues(getValue(row, columns, MATCHING_RIGHT, formatter));
        List<MatchingPairImportData> matchingPairs = parseMatchingPairs(matchingLeft, matchingRight, type);

        List<String> orderingItems = splitValues(getValue(row, columns, ORDERING_ITEMS, formatter));

        return QuestionImportRow.builder()
                .rowNumber(excelRow)
                .sheetName(sheetName)
                .topicSlug(sheetName)
                .slug(slug)
                .question(question)
                .type(type)
                .levelCode(levelCode)
                .options(options)
                .correctOptions(parseCorrectOptionIndexes(correctOptionsRaw))
                .matchingPairs(matchingPairs)
                .orderingItems(orderingItems)
                .referenceAnswer(getValue(row, columns, REFERENCE_ANSWER, formatter))
                .explanation(getValue(row, columns, EXPLANATION, formatter))
                .build();
    }

    private QuestionType parseType(Row row, Map<String, Integer> columns, DataFormatter formatter) {
        String value = required(row, columns, TYPE, formatter);

        try {
            return QuestionType.valueOf(value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Неизвестный тип вопроса: " + value);
        }
    }

    private List<Integer> parseCorrectOptionIndexes(List<String> rawValues) {
        if (rawValues.isEmpty()) {
            return List.of();
        }

        List<Integer> result = new ArrayList<>(rawValues.size());

        for (String rawValue : rawValues) {
            result.add(Integer.parseInt(rawValue));
        }

        return List.copyOf(result);
    }

    private List<MatchingPairImportData> parseMatchingPairs(List<String> left, List<String> right, QuestionType type) {
        if (type != QuestionType.MATCHING) {
            return List.of();
        }

        if (left.size() != right.size()) {
            throw new IllegalArgumentException("Количество matching_left и matching_right должно совпадать");
        }

        List<MatchingPairImportData> pairs = new ArrayList<>(left.size());

        for (int i = 0; i < left.size(); i++) {
            pairs.add(new MatchingPairImportData(left.get(i), right.get(i)));
        }

        return pairs;
    }
}
