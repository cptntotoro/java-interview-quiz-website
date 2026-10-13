package com.example.quiz.content.question.structure;

import com.example.quiz.content.question.entity.QuestionType;
import lombok.Builder;

import java.util.List;

/**
 * Структура ответа вопроса
 *
 * <p>Описывает структуру ответа в зависимости от типа вопроса:
 * <ul>
 *   <li>SINGLE_CHOICE / MULTIPLE_CHOICE — варианты ответов (options) и правильные индексы</li>
 *   <li>MATCHING — пары для сопоставления (matchingPairs)</li>
 *   <li>ORDERING — элементы последовательности в правильном порядке (orderingItems)</li>
 *   <li>OPEN_ANSWER / FREE_TEXT — текстовый ответ (без структуры)</li>
 * </ul>
 *
 * @param type           тип вопроса
 * @param options        варианты ответа
 * @param correctOptions номера правильных вариантов, начиная с единицы
 * @param matchingPairs  пары для сопоставления
 * @param orderingItems  элементы последовательности в правильном порядке
 */
@Builder
public record QuestionStructureData(
        QuestionType type,
        List<String> options,
        List<Integer> correctOptions,
        List<MatchingPairImportData> matchingPairs,
        List<String> orderingItems
) {
}
