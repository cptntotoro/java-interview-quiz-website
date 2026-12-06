package com.example.quiz.content.question.service;

import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.entity.QuestionMatchingPair;
import com.example.quiz.content.question.entity.QuestionOption;
import com.example.quiz.content.question.entity.QuestionOrderItem;
import com.example.quiz.content.question.repository.QuestionMatchingPairRepository;
import com.example.quiz.content.question.repository.QuestionOptionRepository;
import com.example.quiz.content.question.repository.QuestionOrderItemRepository;
import com.example.quiz.content.question.structure.MatchingPairData;
import com.example.quiz.content.question.validation.QuestionContent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Сервис структуры ответа вопроса
 */
@Service
public class QuestionStructureServiceImpl implements QuestionStructureService {

    private final QuestionOptionRepository questionOptionRepository;
    private final QuestionMatchingPairRepository questionMatchingPairRepository;
    private final QuestionOrderItemRepository questionOrderItemRepository;

    public QuestionStructureServiceImpl(QuestionOptionRepository questionOptionRepository,
                                        QuestionMatchingPairRepository questionMatchingPairRepository,
                                        QuestionOrderItemRepository questionOrderItemRepository) {
        this.questionOptionRepository = questionOptionRepository;
        this.questionMatchingPairRepository = questionMatchingPairRepository;
        this.questionOrderItemRepository = questionOrderItemRepository;
    }

    @Override
    @Transactional
    public void save(UUID questionUuid, QuestionContent content) {
        persist(toEntities(questionUuid, content));
    }

    @Override
    @Transactional
    public void replace(UUID questionUuid, QuestionContent content) {
        delete(questionUuid);
        save(questionUuid, content);
    }

    @Override
    @Transactional
    public void delete(UUID questionUuid) {
        deleteAll(List.of(questionUuid));
    }

    @Override
    @Transactional
    public void saveAll(List<Question> questions, List<QuestionContent> contents) {
        validateSizes(questions.size(), contents.size());

        List<QuestionOption> options = new ArrayList<>();
        List<QuestionMatchingPair> matchingPairs = new ArrayList<>();
        List<QuestionOrderItem> orderItems = new ArrayList<>();

        for (int i = 0; i < questions.size(); i++) {
            StructureEntities entities = toEntities(questions.get(i).getUuid(), contents.get(i));
            options.addAll(entities.options());
            matchingPairs.addAll(entities.matchingPairs());
            orderItems.addAll(entities.orderItems());
        }

        persist(new StructureEntities(options, matchingPairs, orderItems));
    }

    @Override
    @Transactional
    public void replaceAll(List<Question> questions, List<QuestionContent> contents) {
        validateSizes(questions.size(), contents.size());

        if (!questions.isEmpty()) {
            deleteAll(questions.stream()
                    .map(Question::getUuid)
                    .toList());
        }

        saveAll(questions, contents);
    }

    private StructureEntities toEntities(UUID questionUuid, QuestionContent content) {
        List<QuestionOption> options = new ArrayList<>();
        List<QuestionMatchingPair> matchingPairs = new ArrayList<>();
        List<QuestionOrderItem> orderItems = new ArrayList<>();

        for (int i = 0; i < content.options().size(); i++) {
            QuestionContent.Option option = content.options().get(i);
            options.add(QuestionOption.create(questionUuid, option.text(), option.answerKey(), i + 1));
        }

        for (int i = 0; i < content.matchingPairs().size(); i++) {
            MatchingPairData pair = content.matchingPairs().get(i);
            matchingPairs.add(QuestionMatchingPair.create(questionUuid, pair.left(), pair.right(), i + 1));
        }

        for (int i = 0; i < content.orderItems().size(); i++) {
            orderItems.add(QuestionOrderItem.create(questionUuid, content.orderItems().get(i), i + 1));
        }

        return new StructureEntities(options, matchingPairs, orderItems);
    }

    private void persist(StructureEntities entities) {
        if (!entities.options().isEmpty()) {
            questionOptionRepository.saveAll(entities.options());
        }

        if (!entities.matchingPairs().isEmpty()) {
            questionMatchingPairRepository.saveAll(entities.matchingPairs());
        }

        if (!entities.orderItems().isEmpty()) {
            questionOrderItemRepository.saveAll(entities.orderItems());
        }
    }

    private void deleteAll(List<UUID> questionUuids) {
        questionOptionRepository.deleteAllByQuestionUuidIn(questionUuids);
        questionMatchingPairRepository.deleteAllByQuestionUuidIn(questionUuids);
        questionOrderItemRepository.deleteAllByQuestionUuidIn(questionUuids);
        questionOptionRepository.flush();
    }

    private void validateSizes(int questionCount, int contentCount) {
        if (questionCount != contentCount) {
            throw new IllegalArgumentException(
                    "Количество вопросов и структур ответа должно совпадать: "
                            + questionCount + " != " + contentCount);
        }
    }

    /**
     * Набор сущностей структуры одного вопроса
     */
    private record StructureEntities(
            List<QuestionOption> options,
            List<QuestionMatchingPair> matchingPairs,
            List<QuestionOrderItem> orderItems
    ) {
    }
}
