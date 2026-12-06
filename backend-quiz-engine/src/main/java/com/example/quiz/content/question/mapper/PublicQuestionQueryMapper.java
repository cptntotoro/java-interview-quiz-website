package com.example.quiz.content.question.mapper;

import com.example.quiz.content.question.dto.publicapi.*;
import com.example.quiz.content.question.query.PublicQuestionAnswerView;
import com.example.quiz.content.question.query.PublicQuestionDetailsView;
import com.example.quiz.content.question.query.PublicQuestionListView;
import org.springframework.stereotype.Component;

/**
 * Маппер вопросов из БД в DTO ответа
 */
@Component
public class PublicQuestionQueryMapper {

    /**
     * Смаппить предпросмотр вопроса (для списка) в DTO ответа
     *
     * @param view запрос на предпросмотр вопроса (для списка)
     * @return DTO ответа с предпросмотром вопроса (для списка)
     */
    public PublicQuestionListResponse toListResponse(PublicQuestionListView view) {
        return PublicQuestionListResponse.builder()
                .uuid(view.uuid())
                .topicUuid(view.topicUuid())
                .topicSlug(view.topicSlug())
                .slug(view.slug())
                .question(view.question())
                .type(view.type())
                .levelId(view.levelId())
                .levelCode(view.levelCode())
                .levelName(view.levelName())
                .build();
    }

    /**
     * Смаппить публичное содержание вопроса в DTO ответа
     *
     * <p>Эталонный ответ и объяснение сюда не попадают: для них есть отдельный endpoint {@code /answer}
     *
     * @param view модель публичного содержания вопроса
     * @return DTO публичной детали вопроса
     */
    public PublicQuestionDetailsResponse toDetailsResponse(PublicQuestionDetailsView view) {
        return PublicQuestionDetailsResponse.builder()
                .uuid(view.uuid())
                .topicUuid(view.topicUuid())
                .topicSlug(view.topicSlug())
                .slug(view.slug())
                .question(view.question())
                .type(view.type())
                .levelId(view.levelId())
                .levelCode(view.levelCode())
                .levelName(view.levelName())
                .build();
    }

    /**
     * Смаппить ответ в DTO ответа
     *
     * @param view модель ответа и объяснения опубликованного вопроса
     * @return Ответ на вопрос
     */
    public PublicQuestionAnswerResponse toAnswerResponse(PublicQuestionAnswerView view) {
        return PublicQuestionAnswerResponse.builder()
                .type(view.type())
                .referenceAnswer(view.referenceAnswer())
                .explanation(view.explanation())
                .options(view.options().stream()
                        .map(option -> new PublicAnswerOptionResponse(
                                option.text(), option.correct(), option.sortOrder()))
                        .toList())
                .matchingPairs(view.matchingPairs().stream()
                        .map(pair -> new PublicAnswerMatchingPairResponse(
                                pair.leftText(), pair.rightText(), pair.sortOrder()))
                        .toList())
                .orderItems(view.orderItems().stream()
                        .map(item -> new PublicAnswerOrderItemResponse(
                                item.text(), item.correctOrder()))
                        .toList())
                .build();
    }
}
