package com.example.quiz.content.imports.question.service.validation.data;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Сервис валидации тем для импорта вопросов
 *
 * <p>Проверяет, что все темы существуют в базе данных. Добавляет ошибки в список при отсутствии тем
 */
@Slf4j
@Service
public class TopicValidationService {

    /**
     * Валидирует темы для всех листов Excel
     *
     * <p>Проверяет, что каждый валидный лист соответствует существующей теме.
     * Добавляет ошибки для листов без соответствующих тем
     *
     * @param readResult результат чтения Excel
     * @param topicUuids мапа slug - UUID существующих тем
     * @param errors     список для добавления ошибок
     */
    public void validateSheets(ExcelReadResult<QuestionImportRow> readResult, Map<String, UUID> topicUuids, List<ImportError> errors) {
        for (String sheet : readResult.validSheets()) {
            if (!topicUuids.containsKey(sheet)) {
                log.warn("TopicValidationService: тема не найдена для листа '{}'", sheet);
                errors.add(ImportError.builder()
                        .sheet(sheet)
                        .row(1)
                        .slug(null)
                        .message("Тема с таким slug не найдена: " + sheet)
                        .build());
            }
        }
    }

    /**
     * Валидирует темы для всех строк импорта
     *
     * <p>Проверяет, что topicSlug каждой строки соответствует существующей теме.
     * Добавляет ошибки для строк с отсутствующими темами
     *
     * @param rows       строки импорта
     * @param topicUuids мапа slug - UUID существующих тем
     * @param errors     список для добавления ошибок
     */
    public void validateRows(Iterable<QuestionImportRow> rows, Map<String, UUID> topicUuids, List<ImportError> errors) {
        for (QuestionImportRow row : rows) {
            String topicSlug = row.topicSlug();

            if (topicSlug == null || !topicUuids.containsKey(topicSlug)) {
                log.warn("TopicValidationService: тема не найдена, slug='{}', строка {}", topicSlug, row.rowNumber());
                errors.add(buildError(row, "Тема не найдена: " + topicSlug));
            }
        }
    }

    /**
     * Создаёт ошибку с данными исходной строки
     */
    private ImportError buildError(QuestionImportRow row, String message) {
        return ImportError.builder()
                .sheet(row.topicSlug())
                .row(row.rowNumber())
                .slug(row.slug())
                .message(message)
                .build();
    }
}
