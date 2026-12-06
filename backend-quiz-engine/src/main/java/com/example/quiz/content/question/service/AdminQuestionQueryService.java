package com.example.quiz.content.question.service;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.exception.QuestionNotFoundException;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.common.ContentStatus;
import com.example.quiz.content.question.query.AdminQuestionDetailsView;
import com.example.quiz.content.question.query.AdminQuestionListView;
import com.example.quiz.content.question.query.QuestionSortField;
import com.example.quiz.content.question.repository.AdminQuestionQueryRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

/**
 * Чтение вопросов для админки
 *
 * <p>Отвечает только за пагинацию и выборку, не меняя состояние домена.
 */
@Service
public class AdminQuestionQueryService {

    /**
     * Максимальный размер страницы
     */
    private static final int MAX_SIZE = 100;

    /**
     * Максимальный номер страницы (защита от дорогих OFFSET-запросов)
     */
    private static final int MAX_PAGE = 10_000;

    /**
     * Репозиторий для чтения вопросов в админке
     */
    private final AdminQuestionQueryRepository questionQueryRepository;

    public AdminQuestionQueryService(AdminQuestionQueryRepository questionQueryRepository) {
        this.questionQueryRepository = questionQueryRepository;
    }

    /**
     * Получить вопросы с фильтрами
     *
     * @param topicUuid          UUID темы
     * @param includeDescendants включать вопросы подтем
     * @param levelId            идентификатор уровня
     * @param status             фильтр по статусу
     * @param page               номер страницы (0-based)
     * @param size               размер страницы
     * @param sort               параметр сортировки
     * @param direction          направление сортировки
     * @return страница вопросов
     */
    public PageResponse<AdminQuestionListView> find(UUID topicUuid, boolean includeDescendants, Short levelId,
                                                    ContentStatus status, int page, int size,
                                                    QuestionSortField sort, SortDirection direction) {
        validatePage(page);
        int normalizedSize = normalizeSize(size);

        List<AdminQuestionListView> questions = questionQueryRepository.find(topicUuid, includeDescendants, levelId,
                status, page, normalizedSize, sort, direction);

        boolean hasNext = questions.size() > normalizedSize;

        if (hasNext) {
            questions = questions.subList(0, normalizedSize);
        }

        return new PageResponse<>(questions, page, normalizedSize, hasNext);
    }

    /**
     * Получить вопрос по UUID
     *
     * @param uuid UUID вопроса
     * @return вопрос
     */
    public AdminQuestionDetailsView findByUuid(UUID uuid) {
        return questionQueryRepository.findByUuid(uuid)
                .orElseThrow(() -> new QuestionNotFoundException(uuid));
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
