package com.example.quiz.content.imports.job;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.ImportResult;
import com.example.quiz.content.imports.excel.ExcelReader;
import com.example.quiz.content.imports.topic.model.TopicImportRow;
import com.example.quiz.content.imports.topic.service.TopicImportService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.util.UUID;

@Slf4j
@Service
public class TopicImportJobService extends AbstractImportJobService {

    /**
     * Ридер тем из Excel
     */
    private final ExcelReader<TopicImportRow> topicExcelReader;

    /**
     * Сервис импорта тем из Excel
     */
    private final TopicImportService topicImportService;

    public TopicImportJobService(ImportJobExecutor executor, ImportJobStore store,
                                 ExcelReader<TopicImportRow> topicExcelReader,
                                 TopicImportService topicImportService) {
        super(executor, store);
        this.topicExcelReader = topicExcelReader;
        this.topicImportService = topicImportService;
    }

    @Override
    protected void executeImport(UUID jobUuid, ByteArrayInputStream inputStream, boolean archiveMissing) {
        log.info("Начало выполнения задачи импорта тем: {}, archiveMissing={}", jobUuid, archiveMissing);

        try {
            ExcelReadResult<TopicImportRow> readResult = topicExcelReader.read(inputStream);
            log.info("Прочитано {} строк тем из {} валидных листов",
                    readResult.rows().size(), readResult.validSheets().size());

            ImportResult result = topicImportService.importTopics(jobUuid, readResult, archiveMissing);
            store.findById(jobUuid).ifPresent(state -> state.complete(result));
        } catch (Exception exception) {
            log.error("Ошибка импорта тем для задачи {}: {}", jobUuid, exception.getMessage());
            store.findById(jobUuid).ifPresent(state -> state.fail(getErrorMessage(exception)));
        }
    }
}
