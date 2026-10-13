package com.example.quiz.content.imports.excel;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.poifs.filesystem.FileMagic;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Locale;

@Slf4j
@Component
public class XlsxFileValidator implements ExcelFileValidator {

    @Override
    public void validateXlsx(String filename, byte[] content) {
        log.debug("Начало валидации файла: {}, размер: {} байт", filename, content.length);

        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            log.warn("Файл '{}' имеет неподдерживаемое расширение", filename);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Поддерживаются только файлы формата .xlsx");
        }

        if (content.length == 0) {
            log.warn("Файл '{}' пустой", filename);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Файл не должен быть пустым");
        }

        try {
            FileMagic magic = FileMagic.valueOf(new ByteArrayInputStream(content));

            if (magic != FileMagic.OOXML) {
                log.warn("Файл '{}' не является документом XLSX (magic bytes: {})", filename, magic);
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Файл не является документом XLSX");
            }

            try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(content))) {
                int sheetCount = workbook.getNumberOfSheets();
                if (sheetCount == 0) {
                    log.warn("Файл '{}' не содержит листов", filename);
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Excel-файл не содержит листов");
                }
                log.info("Файл '{}' успешно прошёл валидацию: {} листов", filename, sheetCount);
            }
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof ResponseStatusException responseException) {
                throw responseException;
            }

            log.error("Файл '{}' повреждён или имеет неподдерживаемый формат: {}", filename, exception.getMessage());
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Файл повреждён или имеет неподдерживаемый формат XLSX", exception);
        }
    }
}
