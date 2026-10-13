package com.example.quiz.content.imports.question.service.resolution;

import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.question.repository.QuestionLevelRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Сервис получения соответствий "коды уровней из строк импорта - ID"
 */
@Slf4j
@Service
public class LevelResolutionService {

    /**
     * Репозиторий уровней вопросов
     */
    private final QuestionLevelRepository levelRepository;

    public LevelResolutionService(QuestionLevelRepository levelRepository) {
        this.levelQueryRepository = levelQueryRepository;
    }

    /**
     * Получить мапу "код уровня - идентификатор"
     *
     * @param rows строки импорта
     * @return мапа "код уровня - идентификатор"
     */
    public Map<String, Short> resolveLevelIds(Iterable<QuestionImportRow> rows) {
        Set<String> levelCodes = collectLevelCodes(rows);
        Map<String, Short> levelIds = levelRepository.findIdsByCode(levelCodes);
        log.debug("LevelResolutionService: найдено {} уровней из {} кодов", levelIds.size(), levelCodes.size());
        return levelIds;
    }

    private Set<String> collectLevelCodes(Iterable<QuestionImportRow> rows) {
        Set<String> levelCodes = HashSet.newHashSet(16);

        for (QuestionImportRow row : rows) {
            String levelCode = row.levelCode();
            if (levelCode != null && !levelCode.isBlank()) {
                levelCodes.add(levelCode);
            }
        }

        return levelCodes;
    }
}
