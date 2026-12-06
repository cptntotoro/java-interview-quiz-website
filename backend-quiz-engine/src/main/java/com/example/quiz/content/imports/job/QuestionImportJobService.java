package com.example.quiz.content.imports.job;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportResult;
import com.example.quiz.content.imports.excel.ExcelReader;
import com.example.quiz.content.imports.question.model.QuestionImportRow;
import com.example.quiz.content.imports.question.service.importing.QuestionImportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.util.UUID;

/**
 * Сервис управления задачами импорта вопросов
 */
@Slf4j
@Service
public class QuestionImportJobService extends AbstractImportJobService {

    /**
     * Ридер строки импорта вопроса из Excel-файла
     */
    private final ExcelReader<QuestionImportRow> questionExcelReader;

    /**
     * Сервис импорта вопросов из Excel
     */
    private final QuestionImportService questionImportService;

    public QuestionImportJobService(ImportJobExecutor executor, ImportJobStore store,
                                    ExcelReader<QuestionImportRow> questionExcelReader,
                                    QuestionImportService questionImportService) {
        super(executor, store);
        this.questionExcelReader = questionExcelReader;
        this.questionImportService = questionImportService;
    }

    @Override
    protected void executeImport(UUID jobUuid, ByteArrayInputStream inputStream, boolean archiveMissing) {
        log.info("Начало выполнения задачи импорта вопросов: {}, archiveMissing={}", jobUuid, archiveMissing);

        try {
            ExcelReadResult<QuestionImportRow> readResult = questionExcelReader.read(inputStream);
            log.info("Прочитано {} строк вопросов из {} валидных листов",
                    readResult.rows().size(), readResult.validSheets().size());

            ImportResult result = questionImportService.importQuestions(jobUuid, readResult, archiveMissing);
            store.findById(jobUuid).ifPresent(state -> state.complete(result));
        } catch (Exception exception) {
            log.error("Ошибка импорта вопросов для задачи {}: {}", jobUuid, exception.getMessage());
            store.findById(jobUuid).ifPresent(state -> state.fail(getErrorMessage(exception)));
        }
    }
}
