package com.example.quiz.content.imports.question.service.validation.structure;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.validation.QuestionContent;
import com.example.quiz.content.question.validation.QuestionValidationRules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Валидатор импортируемого вопроса.
 *
 * <p>Проверяет базовые поля и структуру ответа. Для структуры строка маппится
 * в нормализованную модель {@link QuestionContent}, после чего применяются те же
 * правила {@link QuestionValidationRules}, что и в admin API.
 */
@Slf4j
@Component
public class QuestionImportValidator {

    /**
     * Валидирует строку импорта вопроса.
     *
     * @param row строка импорта вопроса
     * @throws IllegalArgumentException если валидация не пройдена
     */
    public void validate(QuestionImportRow row) {
        try {
            validateBaseFields(row);
            QuestionValidationRules.validate(toContent(row));
            log.debug("Вопрос slug='{}' прошёл валидацию", row.slug());
        } catch (IllegalArgumentException e) {
            log.warn("Вопрос slug='{}' не прошёл валидацию: {}", row.slug(), e.getMessage());
            throw e;
        }
    }

    /**
     * Преобразовать строку импорта в нормализованное содержимое вопроса
     *
     * <p>Используется после валидации, чтобы не маппить строку повторно в
     * другой модели структуры.
     *
     * @param row строка импорта
     * @return нормализованное содержимое
     */
    public QuestionContent toContent(QuestionImportRow row) {
        return new QuestionContent(
                row.type(),
                row.referenceAnswer(),
                toOptions(row.options(), row.correctOptions()),
                row.matchingPairs(),
                row.orderingItems()
        );
    }

    /**
     * Проверяет обязательные базовые поля.
     */
    private void validateBaseFields(QuestionImportRow row) {
        if (row.slug() == null || row.slug().isBlank()) {
            throw new IllegalArgumentException("Не указан slug");
        }

        if (row.topicSlug() == null || row.topicSlug().isBlank()) {
            throw new IllegalArgumentException("Не указана тема");
        }

        if (row.question() == null || row.question().isBlank()) {
            throw new IllegalArgumentException("Не указан текст вопроса");
        }

        if (row.levelCode() == null || row.levelCode().isBlank()) {
            throw new IllegalArgumentException("Не указан уровень");
        }
    }

    /**
     * Преобразовать тексты вариантов и 1-based индексы правильных в нормализованную модель.
     *
     * <p>Именно здесь проверяется диапазон индексов: индекс не может быть меньше 1
     * или больше количества вариантов.
     */
    private List<QuestionContent.Option> toOptions(List<String> options, List<Integer> correctIndexes) {
        List<String> optionTexts = options == null ? List.of() : options;
        List<Integer> indexes = correctIndexes == null ? List.of() : correctIndexes;

        Set<Integer> uniqueIndexes = new HashSet<>(indexes);
        if (uniqueIndexes.size() != indexes.size()) {
            throw new IllegalArgumentException("Индексы правильных вариантов не должны повторяться");
        }

        List<QuestionContent.Option> result = new ArrayList<>(optionTexts.size());

        for (int i = 0; i < optionTexts.size(); i++) {
            int oneBasedIndex = i + 1;
            result.add(new QuestionContent.Option(optionTexts.get(i), uniqueIndexes.contains(oneBasedIndex)));
        }

        for (Integer index : uniqueIndexes) {
            if (index == null || index < 1 || index > optionTexts.size()) {
                throw new IllegalArgumentException("Индекс правильного варианта выходит за пределы options");
            }
        }

        return result;
    }
}
