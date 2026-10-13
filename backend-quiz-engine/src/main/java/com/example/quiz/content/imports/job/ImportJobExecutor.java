package com.example.quiz.content.imports.job;

/**
 * Исполнитель фоновых задач импорта
 *
 * <p>Обеспечивает выполнение задач импорта в ограниченном пуле потоков
 */
public interface ImportJobExecutor {

    /**
     * Передать задачу в пул потоков для выполнения
     *
     * @param task задача для выполнения
     */
    void execute(Runnable task);

    /**
     * Завершить работу исполнителя и освободить ресурсы пула потоков
     */
    void shutdown();
}
