-- Path формируется как '/slug1/slug2/slug3' где slug1 — slug родителя, slug2 — slug темы и т.д.

CREATE TABLE topic
(
    uuid         UUID         NOT NULL PRIMARY KEY DEFAULT gen_random_uuid(),
    slug         VARCHAR(150) NOT NULL,
    name         VARCHAR(255) NOT NULL,
    description  TEXT,
    parent_uuid  UUID,
    path         VARCHAR(1000) NOT NULL DEFAULT '',
    status       VARCHAR(20)  NOT NULL,
    sort_order   INTEGER      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ  NOT NULL,
    updated_at   TIMESTAMPTZ  NOT NULL,
    published_at TIMESTAMPTZ,

    CONSTRAINT uk_topic_slug UNIQUE (slug),
    CONSTRAINT chk_topic_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),

    CONSTRAINT fk_topic_parent FOREIGN KEY (parent_uuid)
        REFERENCES topic (uuid)
        ON DELETE SET NULL
);

-- Индекс для быстрого поиска всех дочерних тем (LIKE '/java/%')
CREATE INDEX idx_topic_path ON topic (path);

-- Индекс для поиска тем по родителю и статусу
CREATE INDEX idx_topic_parent_status ON topic (parent_uuid, status);

-- Индекс для пагинации и сортировки по статусу
CREATE INDEX idx_topic_status_sort ON topic (status, sort_order, uuid);
