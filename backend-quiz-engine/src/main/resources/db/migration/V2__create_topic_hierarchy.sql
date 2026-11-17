-- Closure-таблица: единственный источник истины об иерархии тем.
-- Для каждой пары «предок → потомок» хранится одна строка с расстоянием depth.
-- depth = 0 — тема и есть предок самой себя, 1 — прямой ребёнок, 2 — внук и т.д.

CREATE TABLE topic_path_map
(
    ancestor_uuid   UUID NOT NULL REFERENCES topic (uuid),
    descendant_uuid UUID NOT NULL REFERENCES topic (uuid),
    depth           INT  NOT NULL DEFAULT 0,

    PRIMARY KEY (ancestor_uuid, descendant_uuid)
);

CREATE INDEX idx_tpm_descendant
    ON topic_path_map (descendant_uuid);

CREATE INDEX idx_tpm_ancestor
    ON topic_path_map (ancestor_uuid, depth);

-- Автоматически поддерживает closure-таблицу при изменении parent_uuid.
-- INSERT: тема становится потомком самой себя и всех предков родителя.
-- UPDATE: всё поддерево переносится к предкам нового родителя.
-- Дополнительно запрещает циклы для прямых SQL-правок и импорта.
CREATE OR REPLACE FUNCTION update_topic_path_map()
    RETURNS TRIGGER AS
$$
BEGIN
    IF TG_OP = 'INSERT' THEN
        -- связь темы с самой собой
        INSERT INTO topic_path_map (ancestor_uuid, descendant_uuid, depth)
        VALUES (NEW.uuid, NEW.uuid, 0);

        -- все предки родителя становятся предками новой темы
        IF NEW.parent_uuid IS NOT NULL THEN
            INSERT INTO topic_path_map (ancestor_uuid, descendant_uuid, depth)
            SELECT ancestor_uuid, NEW.uuid, depth + 1
            FROM topic_path_map
            WHERE descendant_uuid = NEW.parent_uuid;
        END IF;

        RETURN NEW;
    END IF;

    IF TG_OP = 'UPDATE' AND OLD.parent_uuid IS DISTINCT FROM NEW.parent_uuid THEN
        IF NEW.parent_uuid = NEW.uuid THEN
            RAISE EXCEPTION 'Тема не может быть собственным родителем: %', NEW.uuid
                USING ERRCODE = '23514';
        END IF;

        -- цикл: новый родитель уже находится в поддереве перемещаемой темы
        IF NEW.parent_uuid IS NOT NULL AND EXISTS (
            SELECT 1
            FROM topic_path_map
            WHERE ancestor_uuid = NEW.uuid
              AND descendant_uuid = NEW.parent_uuid
              AND depth > 0
        ) THEN
            RAISE EXCEPTION 'Нельзя переместить тему % внутрь собственного поддерева', NEW.uuid
                USING ERRCODE = '23514';
        END IF;

        -- 1. убрать связи «внешние предки → поддерево»
        WITH subtree AS (
            SELECT descendant_uuid
            FROM topic_path_map
            WHERE ancestor_uuid = OLD.uuid
        )
        DELETE
        FROM topic_path_map
        WHERE descendant_uuid IN (SELECT descendant_uuid FROM subtree)
          AND ancestor_uuid NOT IN (SELECT descendant_uuid FROM subtree);

        -- 2. навесить всё поддерево на предков нового родителя
        IF NEW.parent_uuid IS NOT NULL THEN
            INSERT INTO topic_path_map (ancestor_uuid, descendant_uuid, depth)
            SELECT ancestor.ancestor_uuid,
                   descendant.descendant_uuid,
                   ancestor.depth + descendant.depth + 1
            FROM topic_path_map ancestor
                     JOIN topic_path_map descendant ON descendant.ancestor_uuid = OLD.uuid
            WHERE ancestor.descendant_uuid = NEW.parent_uuid;
        END IF;
    END IF;

    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_topic_path_map
    AFTER INSERT OR UPDATE
    ON topic
    FOR EACH ROW
    EXECUTE FUNCTION update_topic_path_map();
