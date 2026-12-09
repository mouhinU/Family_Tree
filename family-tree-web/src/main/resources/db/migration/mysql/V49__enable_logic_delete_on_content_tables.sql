-- G16 存量表逻辑删除启用批（Part C / C1、§0.3 逻辑删除行、ADR-006）
-- 范围：9 张「有删除路径 + 无唯一索引 + 删除非数据销毁语义」的内容表。逐表判定依据见
--   docs/agents-md-gap-remediation.md G16 与本批 AGENTS.md §0.3 逻辑删除行。
-- 语义：为每张表补 is_deleted（TINYINT UNSIGNED NOT NULL DEFAULT 0），DO 侧同时新增 deleted 字段
--   （@TableField("is_deleted")），由 application.yml 的全局 logic-delete-field: deleted 生效：
--   该表全部 MyBatis-Plus 查询自动追加 is_deleted = 0、deleteById/delete(wrapper) 改写为 UPDATE。
--   不新增逐表逻辑删除注解（AGENTS.md §0.3 禁令，与全局配置构成双份语义）。
-- 不加索引：列只有 0/1 两个取值且现网这批表均在千行以内，选择性过低，加索引反致优化器误选。
-- 历史行取值：ADD COLUMN ... NOT NULL DEFAULT 0 由 MySQL 直接以 0 回填既有行，无需四段式回填。
-- 刻意排除的表与理由（详见 AGENTS.md C1「存量表口径」的逐表判定）：
--   1) 12 张「有删除路径且有唯一索引」的表（account / family_relation / family_user_node / family_node_link /
--      family_member / family_generation / family_timeline / family_message_like / family_setting /
--      platform_setting / family_event_signup / role_menu）：软删后重建同键即撞 1062，role_menu 的
--      「每次保存必删必灌」当场失效；
--   2) 11 张无删除路径的表（family / menu / role / operation_log 与三张 history、两张 proposal 子表、
--      family_offering、family_private_message）：列无写入方即死列，归档语义按 V34 走显式 status 枚举；
--   3) family_node：其级联删除的 family_relation / family_user_node 因唯一键冲突仍为物理删除，
--      软删节点无法复原为可用节点，且该表是裸 SQL JOIN 面最大者（PlatformInspectionMapper 13 条语句）；
--   4) family_snapshot：快照载荷含全族 PII，用户删除快照的意图即数据销毁，软删反而长期留存 PII。
-- 裸 SQL 侧同步：PlatformInspectionMapper 涉及本批表的语句在同批显式补 is_deleted = 0
--   （MyBatis-Plus 不重写 @Select，缺该条件会让平台巡检计数与主站查询口径不一致）。
-- 生产执行需点名授权 + 停机窗口（本批改写入语义，非纯加列，见 deploy/ecs/RELEASE-SOP.md §11.3）。

ALTER TABLE `family_photo` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `family_photo_tag` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `family_forum_topic` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `family_forum_reply` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `family_message` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `notification` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `family_anniversary` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `family_event` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
ALTER TABLE `family_memorial_message` ADD COLUMN `is_deleted` TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '逻辑删除：1已删 0未删';
