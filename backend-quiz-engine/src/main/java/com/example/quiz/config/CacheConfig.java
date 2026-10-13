package com.example.quiz.config;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * Конфигурация кэширования
 */
@Configuration
@EnableCaching
public class CacheConfig {

    /**
     * Менеджер кэшей с Caffeine.
     *
     * <p>Настройки:
     * <ul>
     *   <li>maxSize: 50 записей (хватит для admin + public + разные статусы)</li>
     *   <li>expireAfterWrite: 10 минут (защита от stale data)</li>
     *   <li>recordStats: включение метрик hit/miss ratio</li>
     * </ul>
     */
    @Bean
    public CacheManager cacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCacheNames(List.of("topicTree"));
        manager.setCaffeine(Caffeine.newBuilder()
                .maximumSize(50)
                .expireAfterWrite(10, java.util.concurrent.TimeUnit.MINUTES)
                .recordStats());
        return manager;
    }
}
