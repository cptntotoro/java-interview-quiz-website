package com.example.quiz.content.topic.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * DTO запроса на массовое создание тем
 */
public record AdminTopicBatchCreateRequest(

        @NotEmpty
        @Size(max = 100)
        List<@Valid AdminTopicBatchItemRequest> topics
) {
}
