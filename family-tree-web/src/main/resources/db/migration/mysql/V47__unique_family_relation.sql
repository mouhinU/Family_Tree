-- 重复关系必须先人工核定；本迁移不自动删除族谱数据，存在重复时唯一索引创建失败。
ALTER TABLE family_relation
    ADD COLUMN spouse_node_min BIGINT UNSIGNED GENERATED ALWAYS AS (
        CASE WHEN relation_type = 2 THEN LEAST(from_node_id, to_node_id) END
    ) STORED,
    ADD COLUMN spouse_node_max BIGINT UNSIGNED GENERATED ALWAYS AS (
        CASE WHEN relation_type = 2 THEN GREATEST(from_node_id, to_node_id) END
    ) STORED,
    ADD UNIQUE KEY uk_relation_family_directed (family_id, relation_type, from_node_id, to_node_id),
    ADD UNIQUE KEY uk_relation_family_spouse (family_id, relation_type, spouse_node_min, spouse_node_max);
