-- 重复关系必须先人工核定；本迁移不自动删除族谱数据，存在重复时唯一索引创建失败。
CREATE UNIQUE INDEX IF NOT EXISTS uk_relation_family_directed
    ON family_relation(family_id, relation_type, from_node_id, to_node_id);

ALTER TABLE family_relation ADD COLUMN IF NOT EXISTS spouse_node_min BIGINT
    GENERATED ALWAYS AS (CASE WHEN relation_type = 2 THEN LEAST(from_node_id, to_node_id) END);
ALTER TABLE family_relation ADD COLUMN IF NOT EXISTS spouse_node_max BIGINT
    GENERATED ALWAYS AS (CASE WHEN relation_type = 2 THEN GREATEST(from_node_id, to_node_id) END);

CREATE UNIQUE INDEX IF NOT EXISTS uk_relation_family_spouse
    ON family_relation(family_id, relation_type, spouse_node_min, spouse_node_max);
