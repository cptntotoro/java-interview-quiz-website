package com.example.quiz.content.imports.question.service.validation.structure;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.service.QuestionValidationRules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Стратегия валидации для типа MATCHING (сопоставление)
 */
@Slf4j
@Component
public class MatchingPairsValidator implements QuestionTypeValidator {

    @Override
    public QuestionType supportedType() {
        return QuestionType.MATCHING;
    }

    @Override
    public void validate(QuestionImportRow row) {
        QuestionValidationRules.validateMatching(null, row.matchingPairs());
    }
}
