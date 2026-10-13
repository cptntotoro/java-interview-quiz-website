package com.example.quiz.content.imports.question.service.validation.structure;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.service.QuestionValidationRules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Стратегия валидации для типа ORDERING (упорядочивание)
 */
@Slf4j
@Component
public class OrderingValidator implements QuestionTypeValidator {

    @Override
    public QuestionType supportedType() {
        return QuestionType.ORDERING;
    }

    @Override
    public void validate(QuestionImportRow row) {
        QuestionValidationRules.validateOrdering(null, row.orderingItems());
    }
}
