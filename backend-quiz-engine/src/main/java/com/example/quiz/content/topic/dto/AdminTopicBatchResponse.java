package com.example.quiz.content.topic.dto;

import java.util.List;

/**
 * DTO ответа на массовое создание тем
 */
public record AdminTopicBatchResponse(
        List<AdminTopicResponse> topics
) {
}
