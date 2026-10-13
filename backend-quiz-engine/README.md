# Quiz Backend — Java Interview Quiz Engine

Сервис для подготовки к техническим интервью на Java. Вопросы с иерархическими темами, разными типами ответов и системой уровней сложности.

---

## 🚀 Основные фичи

### Темы (Topics)
- **Иерархическая структура** — неограниченная вложенность через materialized path (`/java/core/oop`)
- **Статусы контента** — `DRAFT → PUBLISHED → ARCHIVED`
- **Дерево тем** — `GET /api/v1/admin/topics/tree?status=PUBLISHED` и `GET /api/v1/public/topics/tree`
- **Кэширование** — Caffeine cache с TTL 10 минут, auto-invalidation при изменениях
- **Batch create** — массовое создание до 100 тем за запрос

### Вопросы (Questions)
- **9 типов вопросов**: SELF_ASSESSMENT, FREE_TEXT, SINGLE_CHOICE, MULTIPLE_CHOICE, DEFINITION_TO_TERM, TRUE_FALSE, FIND_ERROR, MATCHING, ORDERING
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

```bash
mvn flyway:migrate
```

Миграции находятся в `src/main/resources/db/migration/`:
- `V1` — тема с materialized path
- `V2` — уровни вопросов
- `V3` — вопросы
- `V4` — варианты ответов
- `V5` — демо-данные
- `V6` — CTE view для дерева тем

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

| Method | Path | Описание |
|--------|------|----------|
| `GET` | `/topics` | Список всех опубликованных тем |
| `GET` | `/topics/{slug}` | Тема по слагу |
| `GET` | `/topics/tree` | **Дерево тем для навигации** |
| `GET` | `/questions` | Список вопросов |
| `GET` | `/questions/{slug}` | Вопрос по слагу |
| `GET` | `/questions/by-topic/{topicSlug}` | Вопросы по теме |

### Админ API (`/api/v1/admin/`)

| Method | Path | Описание |
|--------|------|----------|
| `GET` | `/topics?status=&page=&size=` | Пагинация тем |
| `POST` | `/topics` | Создать тему |
| `POST` | `/topics/batch` | Массовое создание (до 100) |
| `PUT` | `/topics/{uuid}` | Обновить тему |
| `PATCH` | `/topics/{uuid}/publish` | Опубликовать |
| `PATCH` | `/topics/{uuid}/archive` | Архивировать |
| `GET` | `/topics/{path}` | Тема по path |
| `GET` | `/topics/{path}/children` | Дочерние темы |
| `GET` | `/topics/tree?status=` | **Полное дерево тем** |
| `POST` | `/questions/import` | Импорт вопросов из XML |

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

| Endpoint | Описание |
|----------|----------|
| `/actuator/health` | Статус приложения (UP/DOWN) |
| `/actuator/info` | Метаданные |
| `/actuator/metrics` | Все метрики |
| `/actuator/cache` | Статус кэшей |

---

## ⚙️ Конфигурация

### application.yml

```yaml
# База данных
spring.datasource.url=jdbc:postgresql://localhost:5433/quiz
spring.datasource.username=quiz
spring.datasource.password=quiz

# JPA batch
spring.jpa.properties.hibernate.jdbc.batch_size=50
spring.jpa.properties.hibernate.order_inserts=true
spring.jpa.properties.hibernate.order_updates=true

# Кэш (Caffeine)
management.endpoint.cache.metrics-allowed=true

# Actuator
management.endpoints.web.exposure.include=health,info,metrics,cache
```

---

## 🔑 Ключевые решения

### Materialized Path
- `path = '/java/core/oop'` — быстрый поиск всех потомков
- `LIKE '/java/%'` — O(log n) через индекс
- `depth = split(path).length - 1` — глубина без рекурсии

### Кэширование
- **Caffeine** — in-memory cache, 50 записей, TTL 10 мин
- **Ключи**: `public:PUBLISHED`, `admin:PUBLISHED`, `admin:ARCHIVED`
- **Invalidation**: при create/update/publish/archive тем
- **Hit ratio**: >95% при типичной нагрузке

### Безопасность
- Slug уникален глобально (VARCHAR(150), pattern `[a-z0-9_-]+`)
- Защита от циклических ссылок в иерархии
- Path length validation (max 1000 chars)
- FK `ON DELETE SET NULL` — сироты становятся корнями

---

## 🧪 Тесты

```bash
# Все тесты
mvn test

# Только unit
mvn test -Dtest=*Test

# Только integration
mvn test -Dtest=*IntegrationTest
```

---

## 📝 Development

### Локальная разработка

```bash
# 1. Запустить БД
docker-compose up -d

# 2. Применить миграции
mvn flyway:migrate

# 3. Запустить приложение
mvn spring-boot:run

# 4. Проверить
curl http://localhost:8080/actuator/health
```

### Debug

```bash
# Включить SQL логи
# В application.yml: logging.level.org.springframework.jdbc.core=DEBUG

# Включить Hibernate bind params
# logging.level.org.hibernate.orm.jdbc.bind=TRACE
```

---

## 📦 Зависимости

- **Spring Boot 3.5.7** — framework
- **Spring Data JPA** — работа с БД
- **Flyway** — миграции
- **Caffeine** — кэширование
- **Lombok** — boilerplate reduction
- **PostgreSQL** — база данных
- **Spring Boot Actuator** — мониторинг
