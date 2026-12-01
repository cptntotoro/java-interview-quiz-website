package com.example.quiz.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * Конфигурация источников времени
 *
 * <p>Сервисы зависят от {@link Clock}, а не от {@code Instant.now()}:
 * это позволяет подменять время в тестах без ожидания и без статических моков
 */
@Configuration
public class TimeConfig {

    /**
     * Системные часы в часовом поясе сервера
     *
     * @return часы приложения
     */
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
