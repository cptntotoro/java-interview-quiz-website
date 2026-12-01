package com.example.quiz.content.topic.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.exception.TopicNotFoundException;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.topic.entity.Topic;
import com.example.quiz.content.topic.query.AdminTopicListView;
import com.example.quiz.content.topic.repository.AdminTopicQueryRepository;
import com.example.quiz.content.topic.repository.JpaTopicRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Сервис чтения тем в админке
 */
@Service
@Transactional(readOnly = true)
public class AdminTopicQueryService {

    /**
     * Максимальный размер страницы
     */
    private static final int MAX_SIZE = 100;

    /**
     * Максимальный номер страницы (защита от дорогих OFFSET-запросов)
     */
    private static final int MAX_PAGE = 10_000;

    /**
     * JPA репозиторий тем
     */
    private final JpaTopicRepository jpaTopicRepository;

    /**
     * Репозиторий для чтения тем в админке
     */
    private final AdminTopicQueryRepository topicQueryRepository;

    public AdminTopicQueryService(JpaTopicRepository jpaTopicRepository,
                                  AdminTopicQueryRepository topicQueryRepository) {
        this.jpaTopicRepository = jpaTopicRepository;
        this.topicQueryRepository = topicQueryRepository;
    }

    /**
     * Получить темы с фильтром по статусу
     *
     * @param status    фильтр по статусу
     * @param page      номер страницы (0-based)
     * @param size      размер страницы
     * @param direction направление сортировки
     * @return страница тем
     */
    public PageResponse<AdminTopicListView> find(ContentStatus status, int page, int size,
                                                 SortDirection direction) {
        validatePage(page);
        int normalizedSize = normalizeSize(size);

        // запрашиваем на одну запись больше, чтобы определить наличие следующей страницы
        long offset = (long) page * normalizedSize;
        List<AdminTopicListView> topics = topicQueryRepository.find(
                status, offset, normalizedSize + 1, direction);

        boolean hasNext = topics.size() > normalizedSize;
        if (hasNext) {
            topics = new ArrayList<>(topics.subList(0, normalizedSize));
        }

        return new PageResponse<>(topics, page, normalizedSize, hasNext);
    }

    /**
     * Получить тему по UUID
     *
     * @param uuid UUID темы
     * @return тема
     */
    public Topic findByUuid(UUID uuid) {
        return jpaTopicRepository.findById(uuid)
                .orElseThrow(() -> new TopicNotFoundException(uuid));
    }

    /**
     * Получить прямые дочерние темы
     *
     * @param parentUuid UUID родительской темы
     * @return дочерние темы, отсортированные по sortOrder и UUID
     */
    public List<Topic> findChildren(UUID parentUuid) {
        if (!jpaTopicRepository.existsById(parentUuid)) {
            throw new TopicNotFoundException(parentUuid);
        }

        return jpaTopicRepository.findByParentUuidOrderBySortOrderAscUuidAsc(parentUuid);
    }

    private void validatePage(int page) {
        if (page < 0) {
            throw new IllegalArgumentException("номер страницы должен быть больше или равен 0");
        }

        if (page > MAX_PAGE) {
            throw new IllegalArgumentException("номер страницы не должен превышать " + MAX_PAGE);
        }
    }

    private int normalizeSize(int size) {
        if (size < 1) {
            throw new IllegalArgumentException("размер страницы должен быть больше 0");
        }

        return Math.min(size, MAX_SIZE);
    }
}
