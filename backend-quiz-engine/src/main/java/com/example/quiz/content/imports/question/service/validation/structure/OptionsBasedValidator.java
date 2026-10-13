package com.example.quiz.content.imports.question.service.validation.structure;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.service.QuestionValidationRules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Стратегия валидации для вопросов с вариантами ответа
 *
 * <p>Применяется для: SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR
 */
@Slf4j
@Component
public class OptionsBasedValidator implements QuestionTypeValidator {

    @Override
    public QuestionType supportedType() {
        return QuestionType.SINGLE_CHOICE;
    }

    @Override
    public void validate(QuestionImportRow row) {
        validateOptions(row);

        switch (row.type()) {
            case SINGLE_CHOICE, TRUE_FALSE ->
                    QuestionValidationRules.validateSingleCorrect(row.type(), row.correctOptions());

            case MULTIPLE_CHOICE ->
                    QuestionValidationRules.validateMultipleCorrect(row.correctOptions());

            case FIND_ERROR ->
                    QuestionValidationRules.validateFindError(row.correctOptions());

            default -> throw new IllegalArgumentException("Неподдерживаемый тип вопроса: " + row.type());
        }
    }

    /**
     * Передаёт валидацию вариантов в доменные правила
     */
    private void validateOptions(QuestionImportRow row) {
        QuestionValidationRules.validateOptions(row.type(), null, row.options());
    }
}
