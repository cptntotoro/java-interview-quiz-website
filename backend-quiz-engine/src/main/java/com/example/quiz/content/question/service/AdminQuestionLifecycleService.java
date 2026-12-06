package com.example.quiz.content.question.service;

import com.example.quiz.common.exception.QuestionNotFoundException;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.dto.admin.AdminQuestionBatchPublishRequest;
import com.example.quiz.content.question.entity.Question;
import com.example.quiz.content.question.policy.QuestionTopicPolicy;
import com.example.quiz.content.question.repository.QuestionRepository;
import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Жизненный цикл вопросов: публикация, архивация и восстановление
 */
@Service
public class AdminQuestionLifecycleService {

    /**
     * JPA репозиторий вопросов
     */
    private final QuestionRepository questionRepository;

    /**
     * Правила взаимодействия вопросов и тем
     */
    private final QuestionTopicPolicy questionTopicPolicy;

    /**
     * Публикатор событий: количество вопросов входит в дерево тем
     */
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Источник времени
     */
    private final Clock clock;

    public AdminQuestionLifecycleService(QuestionRepository questionRepository,
                                         QuestionTopicPolicy questionTopicPolicy,
                                         ApplicationEventPublisher eventPublisher,
                                         Clock clock) {
        this.questionRepository = questionRepository;
        this.questionTopicPolicy = questionTopicPolicy;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Опубликовать вопрос
     *
     * @param uuid UUID вопроса
     * @return опубликованный вопрос
     */
    @Transactional
    public Question publish(UUID uuid) {
        Question question = lockQuestion(uuid);

        questionTopicPolicy.validatePublishedChain(question.getTopicUuid());

        question.publish(Instant.now(clock));

        Question saved = questionRepository.save(question);
        publishTreeChanged();
        return saved;
    }

    /**
     * Массово опубликовать вопросы
     *
     * @param request UUID вопросов
     * @return опубликованные вопросы
     */
    @Transactional
    public List<Question> publishBatch(AdminQuestionBatchPublishRequest request) {
        Set<UUID> requestedUuids = validateUniqueUuids(request.uuids());

        List<Question> questions = questionRepository.findAllByUuidInForUpdate(requestedUuids);

        if (questions.size() != requestedUuids.size()) {
            Set<UUID> existingUuids = questions.stream()
                    .map(Question::getUuid)
                    .collect(Collectors.toSet());

            Set<UUID> missingUuids = new HashSet<>(requestedUuids);
            missingUuids.removeAll(existingUuids);

            throw new QuestionNotFoundException(String.valueOf(missingUuids));
        }

        // Сначала проверяем весь батч, чтобы ошибка одного вопроса не оставила
        // частично опубликованные данные.
        for (Question question : questions) {
            if (!question.getStatus().canPublish()) {
                throw new IllegalStateException("Только вопросы из черновика могут быть опубликованы: " + question.getUuid());
            }

            questionTopicPolicy.validatePublishedChain(question.getTopicUuid());
        }

        Instant now = Instant.now(clock);

        for (Question question : questions) {
            question.publish(now);
        }

        List<Question> saved = questionRepository.saveAll(questions);
        publishTreeChanged();
        return saved;
    }

    /**
     * Архивировать вопрос
     *
     * @param uuid UUID вопроса
     * @return архивированный вопрос
     */
    @Transactional
    public Question archive(UUID uuid) {
        Question question = lockQuestion(uuid);

        question.archive(Instant.now(clock), UUID.randomUUID());

        Question saved = questionRepository.save(question);
        publishTreeChanged();
        return saved;
    }

    /**
     * Восстановить вопрос после архивации
     *
     * @param uuid UUID вопроса
     * @return восстановленный вопрос
     */
    @Transactional
    public Question restore(UUID uuid) {
        Question question = lockQuestion(uuid);

        questionTopicPolicy.validateNotArchived(question.getTopicUuid());

        Instant now = Instant.now(clock);
        question.restore(now);

        // Если вопрос был опубликован, но цепочка темы уже не опубликована,
        // возвращаем его в черновик: PUBLISHED должен означать «готов к показу».
        if (question.getStatus() == ContentStatus.PUBLISHED
                && !questionTopicPolicy.isPublishedChain(question.getTopicUuid())) {
            question.demoteToDraft(now);
        }

        Question saved = questionRepository.save(question);
        publishTreeChanged();
        return saved;
    }

    private Set<UUID> validateUniqueUuids(List<UUID> uuids) {
        Set<UUID> uniqueUuids = new HashSet<>(uuids);

        if (uniqueUuids.size() != uuids.size()) {
            throw new IllegalArgumentException("В запросе присутствуют одинаковые UUID");
        }

        return uniqueUuids;
    }

    private void publishTreeChanged() {
        eventPublisher.publishEvent(new TopicTreeChangedEvent());
    }

    private Question lockQuestion(UUID uuid) {
        return questionRepository.findByUuidForUpdate(uuid)
                .orElseThrow(() -> new QuestionNotFoundException(uuid));
    }
}
