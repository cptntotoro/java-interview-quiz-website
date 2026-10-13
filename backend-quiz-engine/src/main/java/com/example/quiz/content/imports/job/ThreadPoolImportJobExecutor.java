package com.example.quiz.content.imports.job;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;

/**
 * Реализация пула потоков для выполнения импорта
 */
@Slf4j
@Component
public class ThreadPoolImportJobExecutor implements ImportJobExecutor {

    private final ThreadPoolTaskExecutor executor;

    public ThreadPoolImportJobExecutor(@Value("${import.job.core-pool-size:2}") int corePoolSize, @Value("${import.job.max-pool-size:4}") int maxPoolSize, @Value("${import.job.queue-capacity:20}") int queueCapacity) {
        executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(corePoolSize);
        executor.setMaxPoolSize(maxPoolSize);
        executor.setQueueCapacity(queueCapacity);
        executor.setThreadNamePrefix("question-import-");
        executor.initialize();
    }

    @Override
    public void execute(Runnable task) {
        log.debug("Задача передана в пул потоков: {}", Thread.currentThread().getName());
        executor.execute(task);
    }

    @Override
    @PreDestroy
    public void shutdown() {
        log.info("Остановка пула потоков импорта...");
        executor.shutdown();
    }
}
