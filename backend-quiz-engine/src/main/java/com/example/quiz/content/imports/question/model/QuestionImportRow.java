package com.example.quiz.content.imports.question.model;

import com.example.quiz.content.imports.dto.HasSlug;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairImportData;
import lombok.Builder;

import java.util.List;
import java.util.UUID;

/**
 * Строка импорта вопроса
 *
 * @param rowNumber       номер строки в Excel (1-based)
 * @param sheetName       имя листа Excel, где найдена строка
 * @param slug            стабильный идентификатор вопроса
 * @param topicSlug       slug темы (имя листа Excel)
 * @param question        текст вопроса
 * @param type            тип вопроса
 * @param levelCode       код уровня
 * @param options         варианты ответа (разделитель ';')
 * @param correctOptions  номера правильных вариантов (нумерация с 1, разделитель ';')
 * @param matchingPairs   пары для типа MATCHING
 * @param orderingItems   элементы в правильном порядке для типа ORDERING
 * @param referenceAnswer эталонный ответ
 * @param explanation     объяснение
 * @param existingUuid    UUID существующего вопроса (null для новых)
 */
@Builder
public record QuestionImportRow(int rowNumber, String sheetName, String slug, String topicSlug, String question,
                                QuestionType type, String levelCode, List<String> options, List<Integer> correctOptions,
                                List<MatchingPairImportData> matchingPairs, List<String> orderingItems,
                                String referenceAnswer, String explanation, UUID existingUuid) implements HasSlug {

    /**
     * Получить номер строки для поддержки абстрактного ридера
     *
     * @return номер строки
     */
    public int getRowNumber() {
        return rowNumber;
    }

    /**
     * Получить имя листа для поддержки абстрактного ридера
     *
     * @return имя листа
     */
    public String getSheetName() {
        return sheetName;
    }
}
