package com.example.quiz.content.topic.service;

import com.example.quiz.content.topic.event.TopicTreeChangedEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;

import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("TopicTreeCacheInvalidator")
class TopicTreeCacheInvalidatorTest {

    @Mock
    private CacheManager cacheManager;

    @Mock
    private Cache cache;

    @InjectMocks
    private TopicTreeCacheInvalidator invalidator;

    @Test
    @DisplayName("Очищает кэш дерева при событии изменения")
    void shouldClearTreeCache() {
        when(cacheManager.getCache("topicTree")).thenReturn(cache);

        invalidator.onTopicTreeChanged(new TopicTreeChangedEvent());

        verify(cache).clear();
    }

    @Test
    @DisplayName("Не падает, если кэш не сконфигурирован")
    void shouldIgnoreMissingCache() {
        when(cacheManager.getCache("topicTree")).thenReturn(null);

        invalidator.onTopicTreeChanged(new TopicTreeChangedEvent());

        verify(cache, never()).clear();
    }
}
