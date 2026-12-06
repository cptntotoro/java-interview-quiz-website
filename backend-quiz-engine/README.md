# Quiz Backend — Java Interview Quiz Engine

Сервис для подготовки к техническим интервью на Java. Вопросы с иерархическими темами, разными типами ответов и системой
уровней сложности.

---

## 🚀 Основные фичи

### Темы (Topics)

- **Иерархическая структура** — неограниченная вложенность, хранится в closure-таблице `topic_path_map`
- **Статусы контента** — `DRAFT → PUBLISHED → ARCHIVED`
- **Строгая иерархия публикации** — тему нельзя опубликовать или переместить под неопубликованного/архивного родителя
- **Каскадная архивация** — архивирует тему и всех неархивных потомков (`DRAFT` и `PUBLISHED`) одной операцией; уже
  архивные не меняются
- **Откат архивации** — `restore` возвращает всю операцию архивации, а не один узел
- **Дерево тем** — `GET /api/v1/admin/topics/tree?status=PUBLISHED` и `GET /api/v1/public/topics/tree`
- **Публичное дерево без «сирот»** — показывает только темы с полностью опубликованной цепочкой предков
- **Кэширование** — Caffeine cache с TTL 10 минут, инвалидация после коммита изменений
- **Batch create** — массовое создание до 100 тем за запрос

### Вопросы (Questions)

- **9 типов вопросов**: SELF_ASSESSMENT, FREE_TEXT, SINGLE_CHOICE, MULTIPLE_CHOICE, DEFINITION_TO_TERM, TRUE_FALSE,
  FIND_ERROR, MATCHING, ORDERING
- **Уровни сложности**: INTERN, JUNIOR, JUNIOR+, MIDDLE, SENIOR
- **Варианты ответов**: опции, пары для matching, элементы для ordering
- **Статусы**: DRAFT, PUBLISHED, ARCHIVED

### Импорт контента

- **XML/CSV импорт** — загрузка вопросов и тем из файлов
- **Валидация** — проверка структуры, slug, типов вопросов
- **Batch processing** — обработка большими пакетами с jdbc batch_size=50

---

## 📁 Структура проекта

```
src/main/java/com/example/quiz/
├── content/
│   ├── topic/          — домен тем (entity, repository, service, controller)
│   ├── question/       — домен вопросов
│   └── imports/        — импорт контента из XML/CSV
├── common/             — общие компоненты (exceptions, dto, query)
└── config/             — конфигурации (CacheConfig)
```

---

## 🔧 Команды запуска

### Предварительные требования

- Java 21+
- PostgreSQL 14+
- Docker (для БД)

### 1. Запуск PostgreSQL

```bash
cd backend-quiz-engine
docker-compose up -d
```

### 2. Миграции БД

Flyway применяет миграции автоматически при запуске приложения. Вручную запускать
`mvn flyway:migrate` не нужно — Maven-плагин Flyway в проекте не подключён.

Миграции находятся в `src/main/resources/db/migration/` и полностью пересоздают схему
с нуля:

- `V1` — таблица тем, включая поля отката архивации (`archived_from_status`, `archive_operation_uuid`);
- `V2` — closure-таблица иерархии `topic_path_map` и триггеры её поддержки;
- `V3` — справочник уровней сложности;
- `V4` — вопросы;
- `V5` — структура вопросов (варианты, пары, порядок).

Полный сброс локальной БД (удаляет все данные):

```bash
docker-compose down -v
docker-compose up -d
```

При старте приложения схема будет создана заново.

Если БД уже существует и содержит старую `flyway_schema_history`, её нужно один раз
пересоздать: набор миграций полностью переписан и проверки контрольных сумм не пройдут.

### 3. Запуск приложения

```bash
# Обычный запуск
mvn spring-boot:run

# Или через IDE — класс Application
```

Приложение запустится на `http://localhost:8080`

---

## 📡 API Endpoints

### Публичное API (`/api/v1/public/`)

| Method | Path                                      | Описание                                                 |
|--------|-------------------------------------------|----------------------------------------------------------|
| `GET`  | `/topics`                                 | Все опубликованные темы без пагинации, с `questionCount` |
| `GET`  | `/topics/{slug}`                          | Тема по слагу (для breadcrumb), с `questionCount`        |
| `GET`  | `/topics/tree`                            | Дерево тем для навигации без пагинации                   |
| `GET`  | `/questions`                              | Список вопросов                                          |
| `GET`  | `/questions/{slug}`                       | Вопрос по слагу                                          |
| `GET`  | `/questions/{slug}/answer`                | Эталонный ответ и объяснение                             |
| `GET`  | `/questions/topics/{topicSlug}/questions` | Вопросы выбранной темы с пагинацией                      |

`questionCount` в публичном API — количество опубликованных вопросов **непосредственно в теме**.
В админском дереве (`/api/v1/admin/topics/tree`) счётчик включает всё поддерево.

Публичные эндпоинты возвращают тему, только если она `PUBLISHED` **и все её предки `PUBLISHED`**.
Опубликованная тема с черновым или архивным предком не попадает в список, дерево и детали —
в корне публичного дерева не бывает «сирот». В админском дереве такие темы видны в корне
с полями `parentStatus` и `orphanReason` (`PARENT_FILTERED`, `PARENT_ARCHIVED`, `PARENT_MISSING`).

### Админ API (`/api/v1/admin/`)

| Method  | Path                            | Описание                                                                             |
|---------|---------------------------------|--------------------------------------------------------------------------------------|
| `GET`   | `/topics?status=&page=&size=`   | Пагинация тем                                                                        |
| `POST`  | `/topics`                       | Создать тему                                                                         |
| `POST`  | `/topics/batch`                 | Массовое создание (до 100)                                                           |
| `PUT`   | `/topics/{uuid}`                | Обновить тему (перемещение под неопубликованного родителя запрещено для `PUBLISHED`) |
| `PATCH` | `/topics/{uuid}/publish`        | Опубликовать (все предки должны быть `PUBLISHED`)                                    |
| `PATCH` | `/topics/{uuid}/archive`        | Каскадно архивировать тему и всех неархивных потомков, вернуть `operationId`         |
| `PATCH` | `/topics/{uuid}/restore`        | Восстановить всю операцию архивации                                                  |
| `GET`   | `/topics/{uuid}/archive-impact` | Сколько опубликованных тем и вопросов скроется при архивации                         |
| `GET`   | `/topics/{uuid}`                | Тема по UUID                                                                         |
| `GET`   | `/topics/{uuid}/children`       | Прямые дочерние темы                                                                 |
| `GET`   | `/topics/tree?status=`          | Полное дерево тем                                                                    |
| `POST`  | `/questions/import`             | Импорт вопросов из XML                                                               |

---

## 📊 Actuator & Metrics

### Health Check

```bash
# Статус приложения
curl http://localhost:8080/actuator/health

# Статус БД и кэша
curl http://localhost:8080/actuator/health | jq '.details.db'
```

### Метрики кэша

```bash
# Hit ratio кэша тем
curl http://localhost:8080/actuator/metrics/cache.hitRate?tag=cache:topicTree
# Ответ: 0.956 (95.6% хитов)

# Количество evictions
curl http://localhost:8080/actuator/metrics/cache.evictions?tag=cache:topicTree

# Все метрики
curl http://localhost:8080/actuator/metrics
```

### Доступные endpoints

| Endpoint            | Описание                    |
|---------------------|-----------------------------|
| `/actuator/health`  | Статус приложения (UP/DOWN) |
| `/actuator/info`    | Метаданные                  |
| `/actuator/metrics` | Все метрики                 |
| `/actuator/cache`   | Статус кэшей                |

---

## 🧪 Тесты

Тесты интеграционные и работают против PostgreSQL (`@SpringBootTest` + Flyway).

### Вариант 1. В Docker

```
cd backend-quiz-engine

# прогнать все тесты (test_db поднимется как зависимость)
docker compose --profile test run --rm test

# остановить и удалить тестовую БД вместе с данными
docker compose --profile test down -v
```

### Вариант 2. Локальный PostgreSQL

```powershell
# создать пустую БД quiz_test (один раз)
# Flyway применит миграции при старте тестов
$env:TEST_DATASOURCE_URL = "jdbc:postgresql://localhost:5432/quiz_test"

# все тесты
mvn test

# отдельный класс
mvn test "-Dtest=AdminTopicServiceTest"
```

---

## 🔑 Ключевые решения

### Closure Table

- Иерархия хранится в `topic_path_map` (`ancestor_uuid`, `descendant_uuid`, `depth`)
- `topic.parent_uuid` — только денормализованный указатель на прямого родителя
- Триггер БД поддерживает связи при insert/update и переносит всё поддерево при смене родителя
- Поиск потомков/предков — один запрос по индексу, без рекурсии в приложении
- Циклы запрещены на уровне БД (`ERRCODE 23514`), плюс `CHECK` запрещает тему быть своим родителем

### Видимость и публикация

- `PUBLISHED`-тема обязана иметь полностью `PUBLISHED`-цепочку предков (проверка в сервисе + фильтр в публичных запросах
  через `topic_path_map`)
- Перемещение `PUBLISHED`-темы под `DRAFT`/`ARCHIVED` родителя запрещено; перемещение под `PUBLISHED` разрешено
- Публичные темы, вопросы и ответы не отдаются, если тема или любой её предок не `PUBLISHED`
- Админское дерево сохраняет такие узлы в корне и объясняет причину через `OrphanReason`

### Архивация и восстановление

- Архивация одной транзакцией переводит в `ARCHIVED` саму тему и всех неархивных потомков (`DRAFT` и `PUBLISHED`); уже
  архивные не меняются
- Все темы операции получают общий `archive_operation_uuid`, а исходный статус сохраняется в `archived_from_status`
- `restore` по любому узлу операции восстанавливает все её темы; если после восстановления цепочка предков не
  опубликована, тема возвращается в `DRAFT`
- `archive-impact` показывает, сколько опубликованных тем и вопросов будет скрыто, — для подтверждения в админке

### Кэширование

- **Caffeine** — in-memory cache, 50 записей, TTL 10 мин
- **Ключи**: `public:PUBLISHED`, `admin:DRAFT`, `admin:PUBLISHED`, `admin:ARCHIVED`
- **Invalidation**: после коммита транзакций create/update/publish/archive/restore (
  `@TransactionalEventListener(AFTER_COMMIT)`)
- **Hit ratio**: >95% при типичной нагрузке

### Безопасность

- Slug уникален глобально (VARCHAR(150), pattern `[a-z0-9_-]+`)
- Защита от циклических ссылок в иерархии (сервис + триггер БД)
- FK `ON DELETE SET NULL` — сироты становятся корнями

---

## 📝 Development

### Локальная разработка

```bash
# 1. Запустить БД
docker-compose up -d

# 2. Запустить приложение (Flyway применит миграции автоматически)
mvn spring-boot:run

# 3. Проверить
curl http://localhost:8080/actuator/health
```
