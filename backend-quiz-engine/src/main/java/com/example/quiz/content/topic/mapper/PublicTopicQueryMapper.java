package com.example.quiz.content.topic.mapper;

import com.example.quiz.content.topic.dto.PublicTopicResponse;
import com.example.quiz.content.topic.query.TopicListView;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Маппер публичных тем из БД в DTO ответа.
 */
@Component
public class PublicTopicQueryMapper {

    /**
     * Смаппить список тем в список DTO тем для публичного списка.
     *
     * @param views модели тем
     * @return список DTO тем для публичного списка
     */
    public List<PublicTopicResponse> toListResponse(List<TopicListView> views) {
        return views.stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Смаппить модель темы в DTO публичной темы.
     *
     * @param view модель темы
     * @return DTO публичной темы
     */
    public PublicTopicResponse toResponse(TopicListView view) {
        return PublicTopicResponse.builder()
                .uuid(view.uuid())
                .slug(view.slug())
                .name(view.name())
                .description(view.description())
                .parentUuid(view.parentUuid())
                .questionCount(view.questionCount())
                .build();
    }
}
