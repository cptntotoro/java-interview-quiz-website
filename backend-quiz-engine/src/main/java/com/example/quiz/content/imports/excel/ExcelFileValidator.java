package com.example.quiz.content.imports.excel;

/**
 * Валидатор Excel-файлов
 */
public interface ExcelFileValidator {

    /**
     * Проверить имя, формат и структуру XLSX-файла
     *
     * <p>Валидация включает:
     * <ul>
     *   <li>Проверку расширения файла (.xlsx)</li>
     *   <li>Проверку magic bytes через Apache POI</li>
     *   <li>Проверку наличия хотя бы одного листа</li>
     * </ul>
     *
     * @param filename исходное имя файла
     * @param content  содержимое файла в виде байтов
     * @throws org.springframework.web.server.ResponseStatusException если файл не прошёл валидацию
     */
    void validateXlsx(String filename, byte[] content);
}
