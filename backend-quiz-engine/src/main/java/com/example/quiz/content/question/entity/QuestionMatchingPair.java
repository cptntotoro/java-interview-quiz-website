package com.example.quiz.content.question.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Пара для вопроса на сопоставление
 */
@Getter
@Entity
@Table(name = "question_matching_pair")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class QuestionMatchingPair {

    @Id
    @Column(nullable = false, updatable = false)
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID uuid;

    @Column(name = "question_uuid", nullable = false)
    private UUID questionUuid;

    @Column(name = "left_text", nullable = false)
    private String leftText;

    @Column(name = "right_text", nullable = false)
    private String rightText;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    /**
     * Создать пару для сопоставления
     *
     * @param questionUuid UUID вопроса
     * @param leftText     левая часть
     * @param rightText    правая часть
     * @param sortOrder    порядок пары, начиная с единицы
     * @return новая пара
     */
    public static QuestionMatchingPair create(UUID questionUuid, String leftText, String rightText, int sortOrder) {
        QuestionMatchingPair pair = new QuestionMatchingPair();
        pair.questionUuid = questionUuid;
        pair.leftText = leftText;
        pair.rightText = rightText;
        pair.sortOrder = sortOrder;
        return pair;
    }
}
