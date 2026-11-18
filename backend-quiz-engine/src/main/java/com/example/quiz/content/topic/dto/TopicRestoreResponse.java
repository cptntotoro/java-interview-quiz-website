package com.example.quiz.content.topic.dto;

/**
 * Результат восстановления операции архивации.
 *
 * @param restoredTopics количество восстановленных тем
 * @param demotedToDraft количество тем, которые пришлось вернуть в DRAFT,
 *                       потому что их цепочка предков не опубликована
 */
public record TopicRestoreResponse(
        int restoredTopics,
        int demotedToDraft
) {
}
