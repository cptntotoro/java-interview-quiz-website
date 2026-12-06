package com.example.quiz.content.question.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Элемент последовательности
 */
@Getter
@Entity
@Table(name = "question_order_item")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuestionOrderItem {

    @Id
    @Column(nullable = false, updatable = false)
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID uuid;

    @Column(name = "question_uuid", nullable = false)
    private UUID questionUuid;

    @Column(nullable = false)
    private String text;

    @Column(name = "correct_order", nullable = false)
    private int correctOrder;

    /**
     * Создать элемент последовательности
     *
     * @param questionUuid UUID вопроса
     * @param text         текст элемента
     * @param correctOrder правильный порядок, начиная с единицы
     * @return новый элемент
     */
    public static QuestionOrderItem create(UUID questionUuid, String text, int correctOrder) {
        QuestionOrderItem item = new QuestionOrderItem();
        item.questionUuid = questionUuid;
        item.text = text;
        item.correctOrder = correctOrder;
        return item;
    }
}
