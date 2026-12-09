-- G16 存量表逻辑删除启用批（Part C / C1、§0.3 逻辑删除行、ADR-006）
-- 与 mysql 侧同名脚本的表集合必须等集，由 LegacyLogicDeleteGuardTest 随 ./mvnw verify 拦截。
-- 范围：9 张「有删除路径 + 无唯一索引 + 删除非数据销毁语义」的内容表。逐表判定依据见
--   docs/agents-md-gap-remediation.md G16 与本批 AGENTS.md §0.3 逻辑删除行。
-- 语义：为每张表补 is_deleted（NOT NULL DEFAULT 0），DO 侧同时新增 deleted 字段
--   （@TableField("is_deleted")），由 application.yml 的全局 logic-delete-field: deleted 生效：
--   该表全部 MyBatis-Plus 查询自动追加 is_deleted = 0、deleteById/delete(wrapper) 改写为 UPDATE。
--   不新增逐表逻辑删除注解（AGENTS.md §0.3 禁令，与全局配置构成双份语义）。
-- 方言差异（data-and-migration-guideline.md §三）：H2 无 UNSIGNED、无列级 COMMENT，故取 TINYINT。
-- 历史行取值：ADD COLUMN ... NOT NULL DEFAULT 0 由 H2 直接以 0 回填既有行，无需四段式回填。
-- 刻意排除的表与理由（mysql 侧同名脚本头注释逐条列出，摘要）：12 张唯一键表的删除后重建同键冲突、
--   11 张无删除路径表的死列、family_node 的级联物理删除与裸 SQL JOIN 面、family_snapshot 的 PII 销毁意图。
-- 裸 SQL 侧同步：PlatformInspectionMapper 涉及本批表的语句在同批显式补 is_deleted = 0。

ALTER TABLE family_photo ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE family_photo_tag ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE family_forum_topic ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE family_forum_reply ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE family_message ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE notification ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE family_anniversary ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE family_event ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
ALTER TABLE family_memorial_message ADD COLUMN is_deleted TINYINT NOT NULL DEFAULT 0;
