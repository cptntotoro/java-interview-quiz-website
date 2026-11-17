package com.example.quiz.content.question.service;

import com.example.quiz.content.question.dto.*;
import com.example.quiz.content.question.entity.*;
import com.example.quiz.content.question.repository.QuestionMatchingPairRepository;
import com.example.quiz.content.question.repository.QuestionOptionRepository;
import com.example.quiz.content.question.repository.QuestionOrderItemRepository;
import com.example.quiz.content.question.structure.MatchingPairImportData;
import com.example.quiz.content.question.structure.QuestionStructureData;
import jakarta.transaction.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Сервис структуры ответа вопроса
 */
@Slf4j
@Service
public class QuestionStructureServiceImpl implements QuestionStructureService {

    /**
     * JPA репозиторий вариантов ответа
     */
    private final QuestionOptionRepository questionOptionRepository;

    /**
     * JPA репозиторий пар для сопоставления
     */
    private final QuestionMatchingPairRepository questionMatchingPairRepository;

    /**
     * JPA репозиторий элементов последовательности
     */
    private final QuestionOrderItemRepository questionOrderItemRepository;

    public QuestionStructureServiceImpl(QuestionOptionRepository questionOptionRepository,
                                        QuestionMatchingPairRepository questionMatchingPairRepository,
                                        QuestionOrderItemRepository questionOrderItemRepository) {
        this.questionOptionRepository = questionOptionRepository;
        this.questionMatchingPairRepository = questionMatchingPairRepository;
        this.questionOrderItemRepository = questionOrderItemRepository;
    }

    /**
     * Сохранить структуру вопроса
     *
     * @param questionUuid UUID вопроса
     * @param request      запрос
     */
    @Override
    public void save(UUID questionUuid, AdminQuestionCreateRequest request) {
        switch (request.type()) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR -> saveOptions(questionUuid, request.options());

            case MATCHING -> saveMatchingPairs(questionUuid, request.matchingPairs());

            case ORDERING -> saveOrderItems(questionUuid, request.orderItems());

            case SELF_ASSESSMENT, FREE_TEXT, DEFINITION_TO_TERM -> {
            }
        }
    }

    /**
     * Сохранить структуру вопроса
     *
     * @param questionUuid UUID вопроса
     * @param structure    структура ответа
     */
    @Override
    public void save(UUID questionUuid, QuestionStructureData structure) {
        switch (structure.type()) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR ->
                    saveImportedOptions(questionUuid, structure.options(), structure.correctOptions());

            case MATCHING -> saveImportedMatchingPairs(questionUuid, structure.matchingPairs());

            case ORDERING -> saveImportedOrderItems(questionUuid, structure.orderingItems());

            case SELF_ASSESSMENT, FREE_TEXT, DEFINITION_TO_TERM -> {
            }
        }
    }

    /**
     * Сохранить структуру вопроса
     *
     * @param questionUuid UUID вопроса
     * @param request      запрос
     */
    // TODO
    @Override
    public void save(UUID questionUuid, AdminQuestionUpdateRequest request) {
        switch (request.type()) {
            case SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR -> saveOptions(questionUuid, request.options());

            case MATCHING -> saveMatchingPairs(questionUuid, request.matchingPairs());

            case ORDERING -> saveOrderItems(questionUuid, request.orderItems());

            case SELF_ASSESSMENT, FREE_TEXT, DEFINITION_TO_TERM -> {
            }
        }
    }

    /**
     * Заменить структуру вопроса
     *
     * @param questionUuid UUID вопроса
     * @param request      запрос
     */
    @Override
    public void replace(UUID questionUuid, AdminQuestionUpdateRequest request) {
        delete(questionUuid);
        save(questionUuid, request);
    }

    /**
     * Удалить структуру вопроса
     *
     * @param questionUuid UUID вопроса
     */
    @Override
    public void delete(UUID questionUuid) {
        questionOptionRepository.deleteAllByQuestionUuid(questionUuid);
        questionOptionRepository.flush();

        questionMatchingPairRepository.deleteAllByQuestionUuid(questionUuid);
        questionMatchingPairRepository.flush();

        questionOrderItemRepository.deleteAllByQuestionUuid(questionUuid);
        questionOrderItemRepository.flush();
    }

    /**
     * Заменить структуру вопроса
     *
     * @param questionUuid UUID вопроса
     * @param structure    новая структура ответа
     */
    @Override
    @Transactional
    public void replace(UUID questionUuid, QuestionStructureData structure) {
        delete(questionUuid);
        save(questionUuid, structure);
    }

    /**
     * Сохранить варианты ответа импортируемого вопроса
     *
     * @param questionUuid   UUID вопроса
     * @param texts          тексты вариантов
     * @param correctIndexes номера правильных вариантов, начиная с единицы
     */
    private void saveImportedOptions(UUID questionUuid, List<String> texts, List<Integer> correctIndexes) {
        List<QuestionOption> options = new ArrayList<>();

        for (int i = 0; i < texts.size(); i++) {
            QuestionOption option = new QuestionOption();
            option.setQuestionUuid(questionUuid);
            option.setText(texts.get(i));
            option.setCorrect(correctIndexes.contains(i + 1));
            option.setSortOrder(i + 1);

            options.add(option);
        }

        questionOptionRepository.saveAll(options);
    }

    /**
     * Сохранить пары для сопоставления импортируемого вопроса
     *
     * @param questionUuid  UUID вопроса
     * @param matchingPairs пары для сопоставления
     */
    private void saveImportedMatchingPairs(UUID questionUuid, List<MatchingPairImportData> matchingPairs) {
        List<QuestionMatchingPair> pairs = new ArrayList<>();

        for (int i = 0; i < matchingPairs.size(); i++) {
            MatchingPairImportData data = matchingPairs.get(i);

            QuestionMatchingPair pair = new QuestionMatchingPair();
            pair.setQuestionUuid(questionUuid);
            pair.setLeftText(data.left());
            pair.setRightText(data.right());
            pair.setSortOrder(i + 1);

            pairs.add(pair);
        }

        questionMatchingPairRepository.saveAll(pairs);
    }

    /**
     * Сохранить последовательность импортируемого вопроса
     *
     * @param questionUuid  UUID вопроса
     * @param orderingItems элементы в правильном порядке
     */
    private void saveImportedOrderItems(UUID questionUuid, List<String> orderingItems) {
        List<QuestionOrderItem> items = new ArrayList<>();

        for (int i = 0; i < orderingItems.size(); i++) {
            QuestionOrderItem item = new QuestionOrderItem();
            item.setQuestionUuid(questionUuid);
            item.setText(orderingItems.get(i));
            item.setCorrectOrder(i + 1);

            items.add(item);
        }

        questionOrderItemRepository.saveAll(items);
    }

    private void saveOptions(UUID questionUuid, List<AdminQuestionOptionRequest> requests) {
        List<QuestionOption> options = new ArrayList<>();

        for (int i = 0; i < requests.size(); i++) {
            AdminQuestionOptionRequest request = requests.get(i);

            QuestionOption option = new QuestionOption();
            option.setQuestionUuid(questionUuid);
            option.setText(request.text());
            option.setCorrect(request.correct());
            option.setSortOrder(i + 1);

            options.add(option);
        }

        questionOptionRepository.saveAll(options);
    }

    private void saveMatchingPairs(UUID questionUuid, List<AdminQuestionMatchingPairRequest> requests) {
        List<QuestionMatchingPair> pairs = new ArrayList<>();

        for (int i = 0; i < requests.size(); i++) {
            AdminQuestionMatchingPairRequest request = requests.get(i);

            QuestionMatchingPair pair = new QuestionMatchingPair();
            pair.setQuestionUuid(questionUuid);
            pair.setLeftText(request.leftText());
            pair.setRightText(request.rightText());
            pair.setSortOrder(i + 1);

            pairs.add(pair);
        }

        questionMatchingPairRepository.saveAll(pairs);
    }

    private void saveOrderItems(UUID questionUuid, List<AdminQuestionOrderItemRequest> requests) {
        List<QuestionOrderItem> items = new ArrayList<>();

        for (int i = 0; i < requests.size(); i++) {
            AdminQuestionOrderItemRequest request = requests.get(i);

            QuestionOrderItem item = new QuestionOrderItem();
            item.setQuestionUuid(questionUuid);
            item.setText(request.text());
            item.setCorrectOrder(i + 1);

            items.add(item);
        }

        questionOrderItemRepository.saveAll(items);
    }

    @Override
    public void saveAllQuestions(List<Question> questions, List<QuestionStructureData> structures) {
        if (questions.isEmpty()) {
            return;
        }

        List<QuestionWithType> questionWithStructures = new ArrayList<>(questions.size());
        for (int i = 0; i < questions.size(); i++) {
            questionWithStructures.add(new QuestionWithType(questions.get(i), structures.get(i)));
        }

        Map<QuestionType, List<QuestionWithType>> grouped = questionWithStructures.stream()
                .collect(Collectors.groupingBy(qw -> qw.question.getType()));

        for (Map.Entry<QuestionType, List<QuestionWithType>> entry : grouped.entrySet()) {
            QuestionType type = entry.getKey();
            List<QuestionWithType> typeQuestions = entry.getValue();

            switch (type) {
                case SINGLE_CHOICE, MULTIPLE_CHOICE, TRUE_FALSE, FIND_ERROR ->
                        saveImportedOptionsByQuestions(typeQuestions);

                case MATCHING ->
                        saveImportedMatchingPairsByQuestions(typeQuestions);

                case ORDERING ->
                        saveImportedOrderItemsByQuestions(typeQuestions);

                case SELF_ASSESSMENT, FREE_TEXT, DEFINITION_TO_TERM -> {
                }
            }
        }
    }

    @Override
    @Transactional
    public void replaceAllQuestions(List<Question> questions, List<QuestionStructureData> structures) {
        List<UUID> uuids = questions.stream()
                .map(Question::getUuid)
                .toList();

        if (!uuids.isEmpty()) {
            deleteAll(uuids);
        }

        saveAllQuestions(questions, structures);
    }

    private void saveImportedOptionsByQuestions(List<QuestionWithType> questions) {
        List<QuestionOption> options = new ArrayList<>();

        for (QuestionWithType qw : questions) {
            Question question = qw.question;
            QuestionStructureData structure = qw.structure;

            if (structure.options() == null || structure.options().isEmpty()) {
                continue;
            }

            for (int i = 0; i < structure.options().size(); i++) {
                QuestionOption option = new QuestionOption();
                option.setQuestionUuid(question.getUuid());
                option.setText(structure.options().get(i));
                option.setCorrect(structure.correctOptions().contains(i + 1));
                option.setSortOrder(i + 1);
                options.add(option);
            }
        }

        if (!options.isEmpty()) {
            questionOptionRepository.saveAll(options);
        }
    }

    private void saveImportedMatchingPairsByQuestions(List<QuestionWithType> questions) {
        List<QuestionMatchingPair> pairs = new ArrayList<>();

        for (QuestionWithType qw : questions) {
            Question question = qw.question;
            QuestionStructureData structure = qw.structure;

            if (structure.matchingPairs() == null || structure.matchingPairs().isEmpty()) {
                continue;
            }

            for (int i = 0; i < structure.matchingPairs().size(); i++) {
                MatchingPairImportData data = structure.matchingPairs().get(i);
                QuestionMatchingPair pair = new QuestionMatchingPair();
                pair.setQuestionUuid(question.getUuid());
                pair.setLeftText(data.left());
                pair.setRightText(data.right());
                pair.setSortOrder(i + 1);
                pairs.add(pair);
            }
        }

        if (!pairs.isEmpty()) {
            questionMatchingPairRepository.saveAll(pairs);
        }
    }

    private void saveImportedOrderItemsByQuestions(List<QuestionWithType> questions) {
        List<QuestionOrderItem> items = new ArrayList<>();

        for (QuestionWithType qw : questions) {
            Question question = qw.question;
            QuestionStructureData structure = qw.structure;

            if (structure.orderingItems() == null || structure.orderingItems().isEmpty()) {
                continue;
            }

            for (int i = 0; i < structure.orderingItems().size(); i++) {
                QuestionOrderItem item = new QuestionOrderItem();
                item.setQuestionUuid(question.getUuid());
                item.setText(structure.orderingItems().get(i));
                item.setCorrectOrder(i + 1);
                items.add(item);
            }
        }

        if (!items.isEmpty()) {
            questionOrderItemRepository.saveAll(items);
        }
    }

    /**
     * Удаляет все структуры ответов для списка вопросов
     */
    private void deleteAll(List<UUID> questionUuids) {
        questionOptionRepository.deleteAllByQuestionUuidIn(questionUuids);
        questionOptionRepository.flush();

        questionMatchingPairRepository.deleteAllByQuestionUuidIn(questionUuids);
        questionMatchingPairRepository.flush();

        questionOrderItemRepository.deleteAllByQuestionUuidIn(questionUuids);
        questionOrderItemRepository.flush();
    }

    /**
     * Вспомогательный класс для хранения вопроса со структурой
     */
    private record QuestionWithType(Question question, QuestionStructureData structure) {}
}