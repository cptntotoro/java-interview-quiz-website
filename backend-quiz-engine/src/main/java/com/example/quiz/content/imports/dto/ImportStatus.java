package com.example.quiz.content.imports.dto;

/**
 * Статус импорта
 */
public enum ImportStatus {
    PENDING,
    RUNNING,
    COMPLETED,
    COMPLETED_WITH_ERRORS,
    FAILED
}