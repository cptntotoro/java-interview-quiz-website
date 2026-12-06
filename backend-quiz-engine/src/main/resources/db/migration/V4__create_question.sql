-- Вопросы принадлежат теме и уровню сложности.
-- Статус управляет видимостью: DRAFT → PUBLISHED → ARCHIVED.

CREATE TABLE question
(
    uuid             UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    topic_uuid       UUID         NOT NULL,
    slug             VARCHAR(150) NOT NULL,
    question         TEXT         NOT NULL,
    reference_answer TEXT,
    explanation      TEXT,
    question_type    VARCHAR(30)  NOT NULL,
    level_id         SMALLINT     NOT NULL,
    status           VARCHAR(20)  NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL,
    updated_at       TIMESTAMPTZ  NOT NULL,
    published_at     TIMESTAMPTZ,

    -- Заполняются только при архивации: позволяют откатить операцию.
    archived_from_status  VARCHAR(20),
    archive_operation_uuid UUID,

    CONSTRAINT uk_question_slug UNIQUE (slug),

    CONSTRAINT chk_question_archived_from_status
        CHECK (archived_from_status IS NULL
               OR archived_from_status IN ('DRAFT', 'PUBLISHED')),

    -- Служебные поля архивации заполняются только вместе.
    CONSTRAINT chk_question_archive_fields
        CHECK ((archive_operation_uuid IS NULL) = (archived_from_status IS NULL)),

    -- У неархивного вопроса не должно оставаться следов операции архивации.
    CONSTRAINT chk_question_archive_only_when_archived
        CHECK (status = 'ARCHIVED' OR archive_operation_uuid IS NULL),

    CONSTRAINT fk_question_topic
        FOREIGN KEY (topic_uuid)
            REFERENCES topic (uuid),

    CONSTRAINT fk_question_level
        FOREIGN KEY (level_id)
            REFERENCES question_level (id),

    CONSTRAINT chk_question_type
        CHECK (question_type IN (
                                 'SELF_ASSESSMENT',
                                 'FREE_TEXT',
                                 'SINGLE_CHOICE',
                                 'MULTIPLE_CHOICE',
                                 'DEFINITION_TO_TERM',
                                 'TRUE_FALSE',
                                 'FIND_ERROR',
                                 'MATCHING',
                                 'ORDERING'
            )),

    CONSTRAINT chk_question_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED'))
);

-- Список вопросов темы (публичный и админский).
CREATE INDEX idx_question_topic_status_id
    ON question (topic_uuid, status, uuid);

-- Общий список по статусу.
CREATE INDEX idx_question_status_id
    ON question (status, uuid);

-- Публичная лента «сначала новые».
CREATE INDEX idx_question_public_created
    ON question (status, created_at DESC, uuid DESC);

-- Фильтрация вопросов темы по уровню.
CREATE INDEX idx_question_topic_status_level
    ON question (topic_uuid, status, level_id, uuid);

-- Фильтрация по уровню и типу.
CREATE INDEX idx_question_status_level_type
    ON question (status, level_id, question_type, uuid);

-- Сортировка админского списка и публичной ленты по времени.
CREATE INDEX idx_question_created
    ON question (created_at DESC, uuid DESC);

CREATE INDEX idx_question_updated
    ON question (updated_at DESC, uuid DESC);

-- Поиск всех вопросов одной операции архивации для отката.
CREATE INDEX idx_question_archive_operation
    ON question (archive_operation_uuid)
    WHERE archive_operation_uuid IS NOT NULL;
