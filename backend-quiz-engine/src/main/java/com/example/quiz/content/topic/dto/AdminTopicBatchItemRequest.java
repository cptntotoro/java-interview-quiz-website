package com.example.quiz.content.topic.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * DTO элемента пакетного создания темы
 *
 * <p>Родитель задаётся через {@code parentSlug}, а не UUID: это позволяет создать
 * родителя и его детей в одном батче. {@code parentSlug = null} — корневая тема.
 *
 * @param slug        слаг
 * @param name        название
 * @param description описание
 * @param parentSlug  слаг родительской темы
 */
public record AdminTopicBatchItemRequest(

        @NotBlank
        @Pattern(regexp = "[a-z0-9_-]+", message = "слаг должен содержать только строчные буквы, цифры, дефис и подчёркивание")
        @Size(max = 150)
        String slug,

        @NotBlank
        @Size(max = 255)
        String name,

        String description,

        @Pattern(regexp = "[a-z0-9_-]+", message = "слаг родителя должен содержать только строчные буквы, цифры, дефис и подчёркивание")
        @Size(max = 150)
        String parentSlug
) {
}
