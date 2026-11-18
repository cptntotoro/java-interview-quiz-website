-- Темы образуют дерево произвольной глубины.
-- parent_uuid — только указатель на прямого родителя; все связи «предок → потомок»
-- хранятся в closure-таблице topic_path_map (см. V2).

CREATE TABLE topic
(
    uuid         UUID         NOT NULL DEFAULT gen_random_uuid() PRIMARY KEY,
    slug         VARCHAR(150) NOT NULL,
    name         VARCHAR(255) NOT NULL,
    description  TEXT,
    parent_uuid  UUID,
    status       VARCHAR(20)  NOT NULL,
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ,

    -- Заполняются только при архивации: позволяют откатить всю операцию.
    archived_from_status  VARCHAR(20),
    archive_operation_uuid UUID,

    CONSTRAINT uk_topic_slug UNIQUE (slug),

    CONSTRAINT chk_topic_status
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),

    -- Тема не может быть собственным родителем.
    CONSTRAINT chk_topic_not_self_parent
        CHECK (parent_uuid IS NULL OR parent_uuid <> uuid),

    CONSTRAINT chk_topic_archived_from_status
        CHECK (archived_from_status IS NULL
               OR archived_from_status IN ('DRAFT', 'PUBLISHED')),

    -- Служебные поля архивации заполняются только вместе.
    CONSTRAINT chk_topic_archive_fields
        CHECK ((archive_operation_uuid IS NULL) = (archived_from_status IS NULL)),

    -- У неархивной темы не должно оставаться следов операции архивации.
    CONSTRAINT chk_topic_archive_only_when_archived
        CHECK (status = 'ARCHIVED' OR archive_operation_uuid IS NULL),

    CONSTRAINT fk_topic_parent
        FOREIGN KEY (parent_uuid)
            REFERENCES topic (uuid)
            ON DELETE SET NULL
);

-- Прямые дочерние темы и фильтрация по статусу.
CREATE INDEX idx_topic_parent_status
    ON topic (parent_uuid, status);

-- Пагинация и сортировка списка тем.
CREATE INDEX idx_topic_status_sort
    ON topic (status, sort_order, uuid);

-- Поиск всех тем одной операции архивации для отката.
CREATE INDEX idx_topic_archive_operation
    ON topic (archive_operation_uuid)
    WHERE archive_operation_uuid IS NOT NULL;
