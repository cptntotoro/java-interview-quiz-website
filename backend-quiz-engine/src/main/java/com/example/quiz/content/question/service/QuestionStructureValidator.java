package com.example.quiz.content.question.service;

import com.example.quiz.content.question.dto.*;
import com.example.quiz.content.question.entity.QuestionType;
import com.example.quiz.content.question.structure.MatchingPairImportData;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Валидатор структуры ответа вопроса
 *
 * <p>Обёртка над {@link QuestionValidationRules} для доменных DTO.
 * Проверяет корректность структуры ответа в зависимости от типа вопроса
 */
@Component
public class QuestionStructureValidator {

    /**
     * Проверить структуру вопроса при создании
     *
     * @param request запрос на создание
     * @throws IllegalArgumentException если валидация не пройдена
     */
    public void validate(AdminQuestionCreateRequest request) {
        validateCrossFields(request);
        validateStructure(request);
    }

    /**
     * Проверить структуру вопроса при обновлении
     *
     * @param request запрос на обновление
     * @throws IllegalArgumentException если валидация не пройдена
     */
    public void validate(AdminQuestionUpdateRequest request) {
        validateCrossFields(request);
        validateStructure(request);
    }

    /**
     * Проверить cross-field правила (какие поля допустимы для данного типа)
     */
    private void validateCrossFields(AdminQuestionCreateRequest request) {
        QuestionValidationRules.validateCrossFields(
                request.type(),
                request.options(),
                request.matchingPairs(),
                request.orderItems()
        );
    }

    private void validateCrossFields(AdminQuestionUpdateRequest request) {
        QuestionValidationRules.validateCrossFields(
                request.type(),
                request.options(),
                request.matchingPairs(),
                request.orderItems()
        );
    }

    /**
     * Проверить содержательную валидацию структуры
     */
    private void validateStructure(AdminQuestionCreateRequest request) {
        validateStructure(
                request.type(),
                request.referenceAnswer(),
                request.options(),
                request.matchingPairs(),
                request.orderItems()
        );
    }

    private void validateStructure(AdminQuestionUpdateRequest request) {
        validateStructure(
                request.type(),
                request.referenceAnswer(),
                request.options(),
                request.matchingPairs(),
                request.orderItems()
        );
    }

    private void validateStructure(
            QuestionType type,
            String referenceAnswer,
            List<AdminQuestionOptionRequest> options,
            List<AdminQuestionMatchingPairRequest> matchingPairs,
            List<AdminQuestionOrderItemRequest> orderItems
    ) {
        switch (type) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR -> validateOptions(type, referenceAnswer, options);

            case MATCHING -> validateMatching(referenceAnswer, matchingPairs);

            case ORDERING -> validateOrdering(referenceAnswer, orderItems);

            case SELF_ASSESSMENT, FREE_TEXT, DEFINITION_TO_TERM -> validateTextAnswer(referenceAnswer);
        }
    }

    private void validateOptions(
            QuestionType type,
            String referenceAnswer,
            List<AdminQuestionOptionRequest> options
    ) {
        QuestionValidationRules.validateOptions(type, referenceAnswer, toOptionTexts(options));

        long correctCount = options.stream()
                .filter(AdminQuestionOptionRequest::correct)
                .count();

        switch (type) {
            case SINGLE_CHOICE, TRUE_FALSE -> QuestionValidationRules.validateSingleCorrectCount(type, correctCount);

            case MULTIPLE_CHOICE -> QuestionValidationRules.validateMultipleCorrectCount(correctCount);

            case FIND_ERROR -> QuestionValidationRules.validateFindErrorCount(correctCount);
        }
    }

    private void validateMatching(String referenceAnswer, List<AdminQuestionMatchingPairRequest> matchingPairs) {
        List<MatchingPairImportData> pairs = toMatchingPairs(matchingPairs);
        QuestionValidationRules.validateMatching(referenceAnswer, pairs);
    }

    private void validateOrdering(String referenceAnswer, List<AdminQuestionOrderItemRequest> orderItems) {
        List<String> texts = toOrderingTexts(orderItems);
        QuestionValidationRules.validateOrdering(referenceAnswer, texts);
    }

    private void validateTextAnswer(String referenceAnswer) {
        QuestionValidationRules.validateTextAnswer(referenceAnswer);
    }

    private List<String> toOptionTexts(List<AdminQuestionOptionRequest> options) {
        return options.stream()
                .map(AdminQuestionOptionRequest::text)
                .toList();
    }

    private List<MatchingPairImportData> toMatchingPairs(List<AdminQuestionMatchingPairRequest> pairs) {
        return pairs.stream()
                .map(pair -> new MatchingPairImportData(pair.leftText(), pair.rightText()))
                .toList();
    }

    private List<String> toOrderingTexts(List<AdminQuestionOrderItemRequest> items) {
        return items.stream()
                .map(AdminQuestionOrderItemRequest::text)
                .toList();
    }
}
