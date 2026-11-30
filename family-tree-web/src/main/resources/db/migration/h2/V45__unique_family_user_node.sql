-- 同一节点在同一家族内最多一个账号绑定；存量重复数据必须先人工核定，迁移将失败而不会自动删除账号。
CREATE UNIQUE INDEX IF NOT EXISTS uk_user_node_family_node ON family_user_node(family_id, node_id);
