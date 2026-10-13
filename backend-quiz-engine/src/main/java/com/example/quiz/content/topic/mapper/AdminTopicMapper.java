package com.example.quiz.content.topic.mapper;

import com.example.quiz.content.topic.dto.AdminTopicResponse;
import com.example.quiz.content.topic.entity.Topic;
import org.springframework.stereotype.Component;

/**
 * Маппер тем в DTO для админки
 */
@Component
public class AdminTopicMapper {

    /**
     * Смаппить тему в DTO ответа темы для админки
     *
     * @param topic тема
     * @return DTO ответа темы для админки
     */
    public AdminTopicResponse toResponse(Topic topic) {
        return AdminTopicResponse.builder()
                .uuid(topic.getUuid())
                .slug(topic.getSlug())
                .name(topic.getName())
                .description(topic.getDescription())
                .path(topic.getPath())
                .parentUuid(topic.getParentUuid())
                .status(topic.getStatus())
                .sortOrder(topic.getSortOrder())
                .build();
    }
}