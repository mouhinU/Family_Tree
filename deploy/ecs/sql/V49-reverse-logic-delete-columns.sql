-- V49 反向件（仅回滚时用）：把本批新增的 is_deleted 列从 9 张内容表撤下。
-- 生成依据：V49__enable_logic_delete_on_content_tables.sql 的 ADD COLUMN 语句集（三方核对：
--   mysql 侧 9 条 = h2 侧 9 条 = LegacyLogicDeleteGuardTest.LOGIC_DELETE_ALLOWLIST 9 项），非手抄。
-- 用法：mysql --defaults-extra-file=/root/.my.cnf family_tree < 本文件
--   （--defaults-extra-file 必须是第一个选项，否则宿主原生 mysqld 报 unknown variable）
--
-- ⚠ 与 V48 反向件的关键差别：V48 那批是"改列名"，回滚后旧镜像读写同一条数据；
--   本批是"启用删除语义"，V49 上线期间经该 9 张表 deleteById/delete(wrapper) 落下的软删行
--   （is_deleted = 1）在 DROP COLUMN 之后会**重新出现在旧镜像的查询结果里**。
--   故执行本文件前必须先跑下面的"残留软删行盘点"，非 0 即须先与使用者确认这些删除是否要保留
--   （保留＝按 v105 语义在应用内彻底删除该行；不保留＝接受其复活），再决定是否 DROP。
--   本文件刻意不含任何 DELETE：数据销毁属独立决策，不由反向件顺带完成。
--
-- 残留软删行盘点（只读，逐表计数；执行本反向件的前置）：
--   SELECT 'family_photo' AS tbl, COUNT(*) AS soft_deleted FROM `family_photo` WHERE is_deleted = 1;
--   SELECT 'family_photo_tag' AS tbl, COUNT(*) AS soft_deleted FROM `family_photo_tag` WHERE is_deleted = 1;
--   SELECT 'family_forum_topic' AS tbl, COUNT(*) AS soft_deleted FROM `family_forum_topic` WHERE is_deleted = 1;
--   SELECT 'family_forum_reply' AS tbl, COUNT(*) AS soft_deleted FROM `family_forum_reply` WHERE is_deleted = 1;
--   SELECT 'family_message' AS tbl, COUNT(*) AS soft_deleted FROM `family_message` WHERE is_deleted = 1;
--   SELECT 'notification' AS tbl, COUNT(*) AS soft_deleted FROM `notification` WHERE is_deleted = 1;
--   SELECT 'family_anniversary' AS tbl, COUNT(*) AS soft_deleted FROM `family_anniversary` WHERE is_deleted = 1;
--   SELECT 'family_event' AS tbl, COUNT(*) AS soft_deleted FROM `family_event` WHERE is_deleted = 1;
--   SELECT 'family_memorial_message' AS tbl, COUNT(*) AS soft_deleted FROM `family_memorial_message` WHERE is_deleted = 1;

-- 反向件正文：逐表撤列，顺序与 V49 的 9 条 ADD 逐条一致（含 notification 在中间的位置）。
-- 算法口径：MySQL 8.0 的 DROP COLUMN **不支持 ALGORITHM=INSTANT**（instant 列删除自 8.1 起），
--   即 INPLACE + 表重建；本批 9 张表现网行数均 ≤211，重建是秒级。
--   该口径按官方文档推断，**未在现网实测**（本件属回滚预案，未经演练；现网版本 8.0.46）。
ALTER TABLE `family_photo` DROP COLUMN `is_deleted`;
ALTER TABLE `family_photo_tag` DROP COLUMN `is_deleted`;
ALTER TABLE `family_forum_topic` DROP COLUMN `is_deleted`;
ALTER TABLE `family_forum_reply` DROP COLUMN `is_deleted`;
ALTER TABLE `family_message` DROP COLUMN `is_deleted`;
ALTER TABLE `notification` DROP COLUMN `is_deleted`;
ALTER TABLE `family_anniversary` DROP COLUMN `is_deleted`;
ALTER TABLE `family_event` DROP COLUMN `is_deleted`;
ALTER TABLE `family_memorial_message` DROP COLUMN `is_deleted`;

-- 执行后校验（期望 9 张表均无 is_deleted、且 flyway 历史已把 49 行移除或标记）：
--   SELECT COUNT(*) FROM information_schema.columns
--    WHERE table_schema = 'family_tree' AND column_name = 'is_deleted';
--   → 0
-- 同时须按 §5 把 flyway_schema_history 中 version='49' 的行删除或置 success=0，
--   否则 v105/v106 镜像启动时 Flyway validate 会因"历史有 49、库中无该列"报错。
