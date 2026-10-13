package com.example.quiz.content.imports.question.service.validation.structure;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.QuestionType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Валидатор типов вопросов без структуры ответа
 *
 * <p>Применяется для: SELF_ASSESSMENT, FREE_TEXT, DEFINITION_TO_TERM,
 * TRUE_FALSE, FIND_ERROR. Проверяет, что все поля структуры ответа пусты
 */
@Slf4j
@Component
public class EmptyStructureValidator implements QuestionTypeValidator {

    @Override
    public QuestionType supportedType() {
        return QuestionType.SELF_ASSESSMENT;
    }

    @Override
    public void validate(QuestionImportRow row) {
        if (!row.options().isEmpty()
                || !row.correctOptions().isEmpty()
                || !row.matchingPairs().isEmpty()
                || !row.orderingItems().isEmpty()) {
            throw new IllegalArgumentException(
                    "Для типа " + row.type() + " поля структуры ответа должны быть пустыми");
        }
    }
}
