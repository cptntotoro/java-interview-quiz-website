package com.example.quiz.content.question.controller;

import com.example.quiz.common.dto.PageResponse;
import com.example.quiz.common.query.SortDirection;
import com.example.quiz.content.question.dto.publicapi.PublicQuestionAnswerResponse;
import com.example.quiz.content.question.dto.publicapi.PublicQuestionDetailsResponse;
import com.example.quiz.content.question.dto.publicapi.PublicQuestionListResponse;
import com.example.quiz.content.question.mapper.PublicQuestionQueryMapper;
import com.example.quiz.content.question.query.PublicQuestionListView;
import com.example.quiz.content.question.query.QuestionSortField;
import com.example.quiz.content.question.service.PublicQuestionService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/public/questions")
public class PublicQuestionController {

    /**
     * Публичный сервис вопросов
     */
    private final PublicQuestionService publicQuestionService;

    /**
     * Маппер вопросов из БД в DTO ответа
     */
    private final PublicQuestionQueryMapper publicQuestionQueryMapper;

    public PublicQuestionController(PublicQuestionService publicQuestionService, PublicQuestionQueryMapper publicQuestionQueryMapper) {
        this.publicQuestionService = publicQuestionService;
        this.publicQuestionQueryMapper = publicQuestionQueryMapper;
    }

    @GetMapping
    public PageResponse<PublicQuestionListResponse> findPublished(@RequestParam(defaultValue = "0") int page,
                                                                  @RequestParam(defaultValue = "20") int size,
                                                                  @RequestParam(defaultValue = "UUID") QuestionSortField sort,
                                                                  @RequestParam(defaultValue = "ASC") SortDirection direction,
                                                                  @RequestParam(required = false) Short levelId) {
        PageResponse<PublicQuestionListView> result = publicQuestionService.findPublished(levelId, page, size, sort, direction);
        return new PageResponse<>(result.content().stream().map(publicQuestionQueryMapper::toListResponse).toList(), result.page(), result.size(), result.hasNext());
    }

    @GetMapping("/{slug}")
    public PublicQuestionDetailsResponse findPublishedBySlug(@PathVariable String slug) {
        return publicQuestionQueryMapper.toDetailsResponse(publicQuestionService.findPublishedBySlug(slug));
    }

    @GetMapping("/topics/{topicSlug}/questions")
    public PageResponse<PublicQuestionListResponse> findPublishedByTopic(@PathVariable String topicSlug,
                                                                         @RequestParam(defaultValue = "true") boolean includeDescendants,
                                                                         @RequestParam(defaultValue = "0") int page,
                                                                         @RequestParam(defaultValue = "20") int size,
                                                                         @RequestParam(defaultValue = "UUID") QuestionSortField sort,
                                                                         @RequestParam(defaultValue = "ASC") SortDirection direction,
                                                                         @RequestParam(required = false) Short levelId) {
        PageResponse<PublicQuestionListView> result = publicQuestionService.findPublishedByTopic(topicSlug,
                includeDescendants, levelId, page, size, sort, direction);
        return new PageResponse<>(result.content().stream()
                .map(publicQuestionQueryMapper::toListResponse)
                .toList(), result.page(), result.size(), result.hasNext());
    }

    @GetMapping("/{slug}/answer")
    public PublicQuestionAnswerResponse getAnswer(@PathVariable String slug) {
        return publicQuestionQueryMapper.toAnswerResponse(publicQuestionService.findPublishedAnswerBySlug(slug));
    }
}
