package com.example.quiz.content.imports.question.service.validation.data;

import com.example.quiz.content.imports.dto.ImportError;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Сервис валидации уровней для импорта вопросов
 *
 * <p>Проверяет, что все уровни, указанные в строках импорта,
 * существуют и активны в базе данных. Добавляет ошибки в список
 * при отсутствии уровней
 */
@Slf4j
@Service
public class LevelValidationService {

    /**
     * Валидирует уровни для всех строк импорта
     *
     * <p>Проверяет, что levelCode каждой строки соответствует
     * активному уровню в базе данных
     *
     * @param rows     строки импорта
     * @param levelIds мапа code - ID активных уровней
     * @param errors   список для добавления ошибок
     */
    public void validateLevels(Iterable<QuestionImportRow> rows, Map<String, Short> levelIds, List<ImportError> errors) {
        for (QuestionImportRow row : rows) {
            if (row.levelCode() == null || !levelIds.containsKey(row.levelCode())) {
                log.warn("LevelValidationService: уровень не найден или неактивен, slug='{}', level='{}', строка {}",
                        row.slug(), row.levelCode(), row.rowNumber());
                errors.add(buildError(row, "Уровень не найден или неактивен: " + row.levelCode()));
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
