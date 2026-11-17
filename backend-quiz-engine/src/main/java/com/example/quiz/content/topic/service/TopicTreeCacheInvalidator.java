package com.example.quiz.content.topic.service;

import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Инвалидация кэша дерева тем после успешного коммита изменений.
 *
 * <p>Если событие опубликовано вне транзакции (fallbackExecution), кэш очищается сразу.
 */
@Component
// TODO: Мб перенести в отдельную папку event
public class TopicTreeCacheInvalidator {

    /**
     * Имя кэша дерева тем
     */
    private static final String TOPIC_TREE_CACHE = "topicTree";

    private final CacheManager cacheManager;

    public TopicTreeCacheInvalidator(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onTopicTreeChanged(TopicTreeChangedEvent event) {
        Cache cache = cacheManager.getCache(TOPIC_TREE_CACHE);
        if (cache != null) {
            cache.clear();
        }
    }
}
