package com.example.quiz.content.imports.topic.service;

import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.topic.model.TopicImportRow;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Пакетный процессор для импорта тем
 *
 * <p>Группирует темы по листам и сохраняет их batch-операциями
 */
@Slf4j
@Service
public class TopicImportBatchProcessor {

    /**
     * Репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    public TopicImportBatchProcessor(JpaTopicRepository jpaTopicRepository) {
        this.jpaTopicRepository = jpaTopicRepository;
    }

    /**
     * Пакетно обрабатывает темы одного листа
     *
     * <p>Алгоритм:
     * <ol>
     *   <li>Разделение на новые и существующие темы</li>
     *   <li>Batch save всех тем</li>
     * </ol>
     *
     * @param rows        строки импорта одного листа
     * @param parentUuids маппинг slug родителя в UUID
     * @param errors      список ошибок, дополняется при обработке
     * @return количество успешно обработанных строк
     */
    @Transactional
    public int processSheet(List<TopicImportRow> rows, Map<String, UUID> parentUuids,
                            List<ImportError> errors) {
        Instant now = Instant.now();

        List<Topic> newTopics = new ArrayList<>();
        List<Topic> updateTopics = new ArrayList<>();

        for (TopicImportRow row : rows) {
            try {
                UUID parentUuid = resolveParentUuid(row, parentUuids);
                Topic topic = jpaTopicRepository.findBySlug(row.slug()).map(
                        existing -> updateTopic(existing, row, parentUuid, now)
                ).orElseGet(() -> createTopic(row, parentUuid, now));

                if (topic.getUuid() != null) {
                    updateTopics.add(topic);
                } else {
                    newTopics.add(topic);
                }
            } catch (IllegalArgumentException e) {
                errors.add(buildError(row, e.getMessage()));
            }
        }

        List<Topic> allTopics = new ArrayList<>(newTopics.size() + updateTopics.size());
        allTopics.addAll(newTopics);
        allTopics.addAll(updateTopics);

        if (!allTopics.isEmpty()) {
            jpaTopicRepository.saveAll(allTopics);
        }

        return newTopics.size() + updateTopics.size();
    }

    private Topic createTopic(TopicImportRow row, UUID parentUuid, Instant now) {
        Topic topic = new Topic();
        topic.setSlug(row.slug());
        topic.setName(row.name());
        topic.setDescription(row.description());
        topic.setParentUuid(parentUuid);
        topic.setStatus(ContentStatus.DRAFT);
        topic.setSortOrder(row.sortOrder() != null ? row.sortOrder() : 0);
        topic.setCreatedAt(now);
        topic.setUpdatedAt(now);
        calculatePath(topic, parentUuid);

        return topic;
    }

    private Topic updateTopic(Topic topic, TopicImportRow row, UUID parentUuid, Instant now) {
        topic.setName(row.name());
        topic.setDescription(row.description());
        topic.setParentUuid(parentUuid);

        if (row.sortOrder() != null) {
            topic.setSortOrder(row.sortOrder());
        }

        topic.setUpdatedAt(now);

        return topic;
    }

    private UUID resolveParentUuid(TopicImportRow row, Map<String, UUID> parentUuids) {
        if (row.parentSlug() == null || row.parentSlug().isBlank()) {
            return null;
        }

        return parentUuids.get(row.parentSlug());
    }

    /**
     * Рассчитать path на основе parent.path + slug
     */
    private void calculatePath(Topic topic, UUID parentUuid) {
        if (parentUuid == null) {
            // Корневая тема: path = '/' + slug
            topic.setPath("/" + topic.getSlug());
        } else {
            // Дочерняя тема: path = parent.path + '/' + slug
            Topic parent = jpaTopicRepository.findById(parentUuid)
                    .orElseThrow(() -> new IllegalStateException("Родительская тема не найдена: " + parentUuid));
            topic.setPath(parent.getPath() + "/" + topic.getSlug());
        }
    }

    private ImportError buildError(TopicImportRow row, String message) {
        return ImportError.builder()
                .sheet(row.getSheetName())
                .row(row.getRowNumber())
                .slug(row.slug())
                .message(message)
                .build();
    }
}
