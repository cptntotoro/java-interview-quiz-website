package com.example.quiz.content.imports.topic.controller;

import com.example.quiz.content.imports.controller.AbstractImportController;
import com.example.quiz.content.imports.dto.ImportResult;
import com.example.quiz.content.imports.excel.ExcelFileValidator;
import com.example.quiz.content.imports.job.ImportJobService;
import com.example.quiz.content.imports.job.ImportJobStore;
import com.example.quiz.content.imports.job.TopicImportJobService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin")
public class TopicImportController extends AbstractImportController {

    private final TopicImportJobService topicImportJobService;

    public TopicImportController(TopicImportJobService topicImportJobService,
                                 ImportJobStore jobStore,
                                 ExcelFileValidator excelFileValidator) {
        super(topicImportJobService, jobStore, excelFileValidator);
        this.topicImportJobService = topicImportJobService;
    }

    @PostMapping(value = "/import/topics", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImportResult> importTopics(
            @RequestParam("file") MultipartFile file,
            @RequestParam(name = "archiveMissing", defaultValue = "false") boolean archiveMissing) {
        return importContentAsResponseEntity(file, archiveMissing);
    }

    @Override
    protected ImportJobService getJobService() {
        return topicImportJobService;
    }
}
