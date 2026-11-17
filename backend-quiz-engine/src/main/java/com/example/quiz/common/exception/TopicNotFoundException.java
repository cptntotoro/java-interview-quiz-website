package com.example.quiz.common.exception;

import jakarta.validation.constraints.NotNull;

import java.util.Collection;
import java.util.UUID;

public class TopicNotFoundException extends ResourceNotFoundException {

    public TopicNotFoundException(String slug) {
        super("Топик не найден. Слаг: " + slug);
    }

    public TopicNotFoundException(@NotNull UUID uuid) {
        super("Топик не найден. UUID: " + uuid);
    }

    public TopicNotFoundException(Collection<UUID> uuids) {
        super("Топики не найдены. UUID: " + uuids);
    }
}