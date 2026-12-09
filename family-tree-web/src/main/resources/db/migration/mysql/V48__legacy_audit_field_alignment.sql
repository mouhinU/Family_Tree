-- G16 存量表审计字段对齐（Part C / C1、§0.3 审计字段行、ADR-006）
-- 范围：34 张业务表（不含 flyway_schema_history）。经现网只读枚举核验与 @TableName 清单等集。
-- 语义：
--   1) create_time/update_time 更名为 gmt_create/gmt_modified，仅改名，保留各表原有类型与可空性；
--   2) 11 张纯追加表补 gmt_modified，先可空、按 gmt_create 回填历史值，再收紧为 NOT NULL；
--   3) 全表补 creator/modifier（VARCHAR(64)，历史行归为 'sys'）。
-- 不含 is_deleted：按 [0.3 / C1 / ADR-006] 口径，只加列而 DO 无 deleted 字段属被禁止的「只加列不加字段」半套形态
--   （列存在而 MyBatis-Plus 不识别，同表物理删除与逻辑删除语义并存）；且 11 张唯一键表的「删除后重建同键」复活流
--   与逻辑删除直接冲突。该列按表逐个启用，走 LegacyLogicDeleteGuardTest 白名单 + 双侧 ALTER 迁移 + 点名授权。
-- 零行为变更前提：本批不改数据、不启用逻辑删除；DO 侧仍用 createTime/updateTime 属性 + @TableField 新列名映射，
--   Java 字段名与领域/VO 的 wire 键均不变，creator/modifier 暂由 DB 默认值 'sys' 承接（无 MetaObjectHandler 填充）。
-- 需点名授权执行；生产执行前按 deploy/ecs/RELEASE-SOP.md 做 mysqldump 备份。

-- 1) 时间列更名（34 张 create_time / 23 张 update_time）
ALTER TABLE `account` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_anniversary` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_event` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_event_signup` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_forum_reply` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_forum_topic` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_generation` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_member` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_memorial_message` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_message` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_message_like` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_node` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_node_history` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_node_link` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_node_link_proposal` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_node_link_proposal_event` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_node_link_proposal_vote` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_offering` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_photo` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_photo_tag` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_private_message` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_relation` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_relation_history` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_setting` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_snapshot` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_timeline` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `family_user_node` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `menu` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `notification` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `operation_log` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `platform_setting` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `role` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `role_menu` RENAME COLUMN create_time TO gmt_create;
ALTER TABLE `account` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_anniversary` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_event` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_forum_topic` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_generation` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_member` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_message` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_node` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_node_link` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_node_link_proposal` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_node_link_proposal_vote` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_offering` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_photo` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_relation` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_setting` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_timeline` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `family_user_node` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `menu` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `notification` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `platform_setting` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `role` RENAME COLUMN update_time TO gmt_modified;
ALTER TABLE `role_menu` RENAME COLUMN update_time TO gmt_modified;

-- 2) 纯追加表补 gmt_modified（11 张，三步：可空新增 -> 回填 -> 收紧）
ALTER TABLE `family_event_signup` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_event_signup` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_event_signup` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_forum_reply` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_forum_reply` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_forum_reply` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_memorial_message` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_memorial_message` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_memorial_message` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_message_like` ADD COLUMN gmt_modified TIMESTAMP NULL;
UPDATE `family_message_like` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_message_like` MODIFY COLUMN gmt_modified TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_node_history` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_node_history` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_node_history` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_node_link_proposal_event` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_node_link_proposal_event` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_node_link_proposal_event` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_photo_tag` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_photo_tag` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_photo_tag` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_private_message` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_private_message` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_private_message` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_relation_history` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_relation_history` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_relation_history` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `family_snapshot` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `family_snapshot` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `family_snapshot` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;
ALTER TABLE `operation_log` ADD COLUMN gmt_modified DATETIME NULL;
UPDATE `operation_log` SET gmt_modified = COALESCE(gmt_create, CURRENT_TIMESTAMP) WHERE gmt_modified IS NULL;
ALTER TABLE `operation_log` MODIFY COLUMN gmt_modified DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP;

-- 3) 操作人审计列与逻辑删除标记（34 张）
ALTER TABLE `account` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `account` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_anniversary` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_anniversary` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_event` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_event` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_event_signup` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_event_signup` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_forum_reply` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_forum_reply` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_forum_topic` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_forum_topic` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_generation` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_generation` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_member` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_member` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_memorial_message` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_memorial_message` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_message` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_message` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_message_like` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_message_like` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_history` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_history` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link_proposal` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link_proposal` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link_proposal_event` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link_proposal_event` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link_proposal_vote` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_node_link_proposal_vote` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_offering` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_offering` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_photo` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_photo` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_photo_tag` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_photo_tag` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_private_message` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_private_message` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_relation` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_relation` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_relation_history` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_relation_history` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_setting` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_setting` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_snapshot` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_snapshot` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_timeline` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_timeline` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_user_node` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `family_user_node` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `menu` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `menu` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `notification` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `notification` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `operation_log` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `operation_log` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `platform_setting` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `platform_setting` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `role` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `role` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';
ALTER TABLE `role_menu` ADD COLUMN creator VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '创建人标识，存 account.id；历史行归为 sys';
ALTER TABLE `role_menu` ADD COLUMN modifier VARCHAR(64) NOT NULL DEFAULT 'sys' COMMENT '最后修改人标识，存 account.id；历史行归为 sys';

-- 4) 自带领域 creator_id 的表：把创建人 id 落进审计列（列名与类型均不改动，避免动 Family.creatorId 领域语义）
UPDATE `family` SET creator = CAST(creator_id AS CHAR) WHERE creator_id IS NOT NULL;
UPDATE `family_snapshot` SET creator = CAST(creator_id AS CHAR) WHERE creator_id IS NOT NULL;

