package com.example.quiz.content.question.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Вариант ответа
 */
@Getter
@Entity
@Table(name = "question_option")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuestionOption {

    @Id
    @Column(nullable = false, updatable = false)
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID uuid;

    @Column(name = "question_uuid", nullable = false)
    private UUID questionUuid;

    @Column(nullable = false)
    private String text;

    @Column(nullable = false)
    private boolean correct;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /**
     * Создать вариант ответа
     *
     * @param questionUuid UUID вопроса
     * @param text         текст варианта
     * @param correct      входит ли вариант в ключ ответа
     * @param sortOrder    порядок варианта, начиная с единицы
     * @return новый вариант ответа
     */
    public static QuestionOption create(UUID questionUuid, String text, boolean correct, int sortOrder) {
        QuestionOption option = new QuestionOption();
        option.questionUuid = questionUuid;
        option.text = text;
        option.correct = correct;
        option.sortOrder = sortOrder;
        return option;
    }
}
