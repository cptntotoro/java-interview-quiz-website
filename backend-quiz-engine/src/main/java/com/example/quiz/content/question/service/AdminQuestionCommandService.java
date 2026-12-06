package com.example.quiz.content.question.service;

import com.example.quiz.common.exception.DuplicateSlugException;
import com.example.quiz.common.exception.QuestionNotFoundException;
import com.example.quiz.content.question.dto.admin.AdminQuestionBatchCreateRequest;
import com.example.quiz.content.question.dto.admin.AdminQuestionCreateRequest;
import com.example.quiz.content.question.dto.admin.AdminQuestionUpdateRequest;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.policy.QuestionTopicPolicy;
import com.example.quiz.content.question.repository.QuestionLevelRepository;
import com.example.quiz.content.question.repository.QuestionRepository;
import com.example.quiz.content.question.validation.QuestionContent;
import com.example.quiz.content.question.validation.QuestionStructureValidator;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Создание и редактирование вопросов
 *
 * <p>Отвечает за валидацию входа, сохранение вопросов и их структуры.
 * Жизненный цикл статусов живёт в {@link AdminQuestionLifecycleService}.
 */
@Service
public class AdminQuestionCommandService {

    /**
     * JPA репозиторий вопросов
     */
    private final QuestionRepository questionRepository;

    /**
     * Сервис структуры ответа вопроса
     */
    private final QuestionStructureService questionStructureService;

    /**
     * Валидатор структуры вопроса
     */
    private final QuestionStructureValidator questionStructureValidator;

    /**
     * Правила взаимодействия вопросов и тем
     */
    private final QuestionTopicPolicy questionTopicPolicy;

    /**
     * Справочник уровней сложности
     */
    private final QuestionLevelRepository questionLevelRepository;

    /**
     * Публикатор событий: количество вопросов входит в дерево тем
     */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Источник времени
     */
    private final Clock clock;

    public AdminQuestionCommandService(QuestionRepository questionRepository,
                                       QuestionStructureService questionStructureService,
                                       QuestionStructureValidator questionStructureValidator,
                                       QuestionTopicPolicy questionTopicPolicy,
                                       QuestionLevelRepository questionLevelRepository,
                                       ApplicationEventPublisher eventPublisher,
                                       Clock clock) {
        this.questionRepository = questionRepository;
        this.questionStructureService = questionStructureService;
        this.questionStructureValidator = questionStructureValidator;
        this.questionTopicPolicy = questionTopicPolicy;
        this.questionLevelRepository = questionLevelRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Создать вопрос
     *
     * @param request данные вопроса
     * @return созданный вопрос
     */
    @Transactional
    public Question create(AdminQuestionCreateRequest request) {
        questionTopicPolicy.validateAcceptsContent(request.topicUuid());
        validateLevel(request.levelId());
        validateSlug(request.slug());
        QuestionContent content = questionStructureValidator.validate(request);

        Instant now = Instant.now(clock);

        Question question = Question.createDraft(
                request.topicUuid(),
                request.slug(),
                request.question(),
                request.referenceAnswer(),
                request.explanation(),
                request.type(),
                request.levelId(),
                now
        );

        Question savedQuestion = questionRepository.save(question);
        questionStructureService.save(savedQuestion.getUuid(), content);

        publishTreeChanged();
        return savedQuestion;
    }

    /**
     * Массово создать вопросы
     *
     * @param request данные вопросов
     * @return созданные вопросы
     */
    @Transactional
    public List<Question> createBatch(AdminQuestionBatchCreateRequest request) {
        validateBatchSlugs(request.questions());
        validateExistingSlugs(request.questions());
        validateTopics(request.questions());
        validateLevels(request.questions());

        List<QuestionContent> contents = request.questions().stream()
                .map(questionStructureValidator::validate)
                .toList();

        Instant now = Instant.now(clock);

        List<Question> questions = request.questions().stream()
                .map(questionRequest -> Question.createDraft(
                        questionRequest.topicUuid(),
                        questionRequest.slug(),
                        questionRequest.question(),
                        questionRequest.referenceAnswer(),
                        questionRequest.explanation(),
                        questionRequest.type(),
                        questionRequest.levelId(),
                        now
                ))
                .toList();

        List<Question> savedQuestions = questionRepository.saveAll(questions);
        questionStructureService.saveAll(savedQuestions, contents);

        publishTreeChanged();
        return savedQuestions;
    }

    /**
     * Обновить вопрос
     *
     * @param uuid    UUID вопроса
     * @param request новые данные
     * @return обновлённый вопрос
     */
    @Transactional
    public Question update(UUID uuid, AdminQuestionUpdateRequest request) {
        Question question = lockQuestion(uuid);

        questionTopicPolicy.validateAcceptsContent(request.topicUuid());
        validateLevel(request.levelId());
        QuestionContent content = questionStructureValidator.validate(request);

        Instant now = Instant.now(clock);
        question.updateContent(
                request.question(),
                request.referenceAnswer(),
                request.explanation(),
                request.type(),
                request.levelId(),
                now
        );
        question.moveToTopic(request.topicUuid(), now);

        Question savedQuestion = questionRepository.save(question);

        questionStructureService.replace(uuid, content);

        publishTreeChanged();
        return savedQuestion;
    }

    private void validateTopics(List<AdminQuestionCreateRequest> requests) {
        Set<UUID> topicUuids = requests.stream()
                .map(AdminQuestionCreateRequest::topicUuid)
                .collect(Collectors.toSet());

        topicUuids.forEach(questionTopicPolicy::validateAcceptsContent);
    }

    private void validateLevels(List<AdminQuestionCreateRequest> requests) {
        Set<Short> levelIds = requests.stream()
                .map(AdminQuestionCreateRequest::levelId)
                .collect(Collectors.toSet());

        levelIds.forEach(this::validateLevel);
    }

    private void validateLevel(Short levelId) {
        if (!questionLevelRepository.existsActiveById(levelId)) {
            throw new IllegalArgumentException("Уровень сложности не найден или неактивен: " + levelId);
        }
    }

    private void validateExistingSlugs(List<AdminQuestionCreateRequest> requests) {
        Set<String> slugs = requests.stream()
                .map(AdminQuestionCreateRequest::slug)
                .collect(Collectors.toSet());

        Set<String> existingSlugs = questionRepository.findExistingSlugs(slugs);

        if (!existingSlugs.isEmpty()) {
            throw new DuplicateSlugException("Вопросы с такими слагами уже существуют: " + existingSlugs);
        }
    }

    private void validateBatchSlugs(List<AdminQuestionCreateRequest> requests) {
        Set<String> slugs = requests.stream()
                .map(AdminQuestionCreateRequest::slug)
                .collect(Collectors.toSet());

        if (slugs.size() != requests.size()) {
            throw new DuplicateSlugException("В запросе присутствуют одинаковые слаги");
        }
    }

    private void validateSlug(String slug) {
        if (questionRepository.existsBySlug(slug)) {
            throw new DuplicateSlugException(slug);
        }
    }

    private void publishTreeChanged() {
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
    }

    private Question lockQuestion(UUID uuid) {
        return questionRepository.findByUuidForUpdate(uuid)
                .orElseThrow(() -> new QuestionNotFoundException(uuid));
    }
}
