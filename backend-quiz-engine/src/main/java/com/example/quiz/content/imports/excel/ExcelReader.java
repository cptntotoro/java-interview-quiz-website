package com.example.quiz.content.imports.excel;

import com.example.quiz.content.imports.dto.ExcelReadResult;
import com.example.quiz.content.imports.dto.HasSlug;

import java.io.IOException;
import java.io.InputStream;

/**
 * Ридер Excel-файлов
 *
 * <p>Определяет общий контракт: чтение потока ввода и возврат структурированного
 * результата со строками, ошибками и статистикой по листам
 *
 * @param <T> тип строки импорта, должен реализовывать {@link HasSlug}
 */
public interface ExcelReader<T extends HasSlug> {

    /**
     * Прочитать Excel-файл из потока ввода
     *
     * <p>Реализация должна:
     * <ul>
     *   <li>Открыть workbook через Apache POI</li>
     *   <li>Пройти по всем листам</li>
     *   <li>Валидировать заголовки</li>
     *   <li>Парсить данные строки</li>
     *   <li>Удалить дубликаты slug</li>
     * </ul>
     *
     * @param inputStream содержимое Excel-файла
     * @return результат чтения с распарсенными строками и ошибками
     * @throws IOException если возникла ошибка чтения файла
     */
    ExcelReadResult<T> read(InputStream inputStream) throws IOException;
}
