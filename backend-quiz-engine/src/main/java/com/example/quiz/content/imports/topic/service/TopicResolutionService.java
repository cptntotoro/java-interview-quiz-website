package com.example.quiz.content.imports.topic.service;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.topic.repository.TopicSlugRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Сервис получения соответствий "slug темы - UUID"
 */
@Slf4j
@Service
public class TopicResolutionService {

    /**
     * Репозиторий для поиска тем по slug
     */
    private final TopicSlugRepository topicSlugRepository;

    public TopicResolutionService(TopicSlugRepository topicSlugRepository) {
        this.topicSlugRepository = topicSlugRepository;
    }

    /**
     * Получить соответствие "slug темы - UUID"
     *
     * <p>Собирает slug из:
     * <ul>
     *   <li>Имён валидных листов Excel</li>
     *   <li>Поля topicSlug всех строк импорта</li>
     * </ul>
     *
     * @param readResult результат чтения Excel
     * @return мапа соответствия "slug темы - UUID"
     */
    public Map<String, UUID> resolveTopicUuids(ExcelReadResult<QuestionImportRow> readResult) {
        Set<String> topicSlugs = collectTopicSlugs(readResult);
        Map<String, UUID> topicUuids = topicSlugRepository.findUuidsBySlug(topicSlugs);
        log.debug("TopicResolutionService: найдено {} тем из {} slug", topicUuids.size(), topicSlugs.size());
        return topicUuids;
    }

    private Set<String> collectTopicSlugs(ExcelReadResult<QuestionImportRow> readResult) {
        Set<String> topicSlugs = java.util.HashSet.newHashSet(readResult.validSheets().size());
        topicSlugs.addAll(readResult.validSheets());

        for (QuestionImportRow row : readResult.rows()) {
            String topicSlug = row.topicSlug();
            if (topicSlug != null && !topicSlug.isBlank()) {
                topicSlugs.add(topicSlug);
            }
        }

        return topicSlugs;
    }
}
