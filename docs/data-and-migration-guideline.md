# 数据库与迁移规范（MySQL / H2 / Flyway）

> 对应 [AGENTS.md](../AGENTS.md) Part C（C1 建表 / C2 索引 / C3 SQL / C4 ORM 映射）的项目侧细目。
> DO ↔ Entity 的层边界转换链见 [architecture-decisions.md](architecture-decisions.md) §8；迁移相关的实测版本行为以
> [known-version-pitfalls.md](known-version-pitfalls.md) 第 3~5 节为唯一落点，本分册只写约定，不重述版本细节。
> **真源优先级**（AGENTS.md §0.1）：迁移目录与列定义以磁盘为准，本文件与磁盘冲突时本文件为错。
> 维护：`@author mouhinU` · 拆分日期 2026-09-20 · **订正日期 2026-12-02（按本仓库实测重写）**

---

## 一、建表规约

- 表名、字段名只用小写字母和数字，不用复数名词，禁用保留字（`desc` / `range` / `read` 等——历史事故：通知中心裸用 `read`
  别名在 MySQL 报语法错，已改为 `is_read`）。
- 索引命名：主键 `pk_字段名`、唯一索引 `uk_字段名`、普通索引 `idx_字段名`（实测如 `uk_relation_family_directed`、
  V35 的 `idx_log_family_time`——注意该名称未含表名，属存量偏差，新索引仍按 `idx_字段名` 口径命名）。
- **新建表必备六字段**（AGENTS.md C1 / [ADR-006](architecture-decisions.md)）：`id`（`bigint unsigned` 自增）、`gmt_create`、
  `gmt_modified`、`creator`、`modifier`、`is_deleted`。**该基线至今无建表实例**：自该门禁设立（2026-12-05）起，两侧新增的 V48 / V49 均为纯 `ALTER` 批，49 个迁移脚本中最近一次建表仍是 V43（`menu` / `role_menu`），
  当年按 `create_time` / `update_time` 建表；`is_deleted` 在 V48 亦**刻意不建该列**（见下两条与 §一末条），直至 V49 才以 **ALTER** 形态为 9 张白名单内容表补上。
  V48（2026-12-09，台账 G16 存量对齐批）把 34 张存量表的时间列更名为 `gmt_create` / `gmt_modified` 并补 `creator` /
  `modifier`，故该列名组合自 V48 起在仓库脚本里以 **ALTER** 形态存在。"下一张新表必须自带六字段"仍是硬约束，
  而**存量侧 `is_deleted` 按表决策**——V49（2026-12-09，台账 G16 逻辑删除启用批）只为 9 张无唯一键复活冲突的内容表补该列，其余 25 张仍缺，属逐表判定结果而非遗漏。
- **该约束自 2026-12-05 起是硬门禁，不再只靠评审**：[MigrationConventionTest](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MigrationConventionTest.java)
  （随 `./mvnw verify` 执行）扫 `classpath:db/migration/{h2,mysql}/*.sql`，对**版本号 > 47** 的每个 `CREATE TABLE` 断言六列齐备，
  并断言双方言脚本名集合互为等集、版本号不重复。基线号以常量 `SIX_FIELD_BASELINE_VERSION = 47` 冻结，V47 及以前的存量表
  按下一条口径继续豁免。**新增迁移时无需改该测试**；只有"下一个新表"会被拦。
- **六字段模板**（照抄即可过门禁，两侧同版本号两份都要写）：

  ```sql
  -- migration/mysql/V{n}__add_xxx.sql
  CREATE TABLE IF NOT EXISTS family_xxx (
      id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
      -- 业务列 ...
      gmt_create   DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '插入时间',
      gmt_modified DATETIME         NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '最后更新时间',
      creator      VARCHAR(64)      DEFAULT NULL COMMENT '创建人账号 ID（sys_user 账号）',
      modifier     VARCHAR(64)      DEFAULT NULL COMMENT '最后修改人账号 ID',
      is_deleted   TINYINT UNSIGNED NOT NULL DEFAULT 0 COMMENT '1 已删除 0 未删除',
      PRIMARY KEY (id)
  ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='...';
  ```

  ```sql
  -- migration/h2/V{n}__add_xxx.sql（同义，差异见 §三：无 UNSIGNED / 列级 COMMENT / ON UPDATE / 内联 KEY）
  CREATE TABLE IF NOT EXISTS family_xxx (
      id           BIGINT AUTO_INCREMENT PRIMARY KEY,
      gmt_create   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
      gmt_modified TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
      creator      VARCHAR(64)  DEFAULT NULL,
      modifier     VARCHAR(64)  DEFAULT NULL,
      is_deleted   TINYINT      NOT NULL DEFAULT 0
  );
  ```

  DO 侧按红线 #7 去 `is` 前缀并显式映射列名（范式同 `TimelineEventDO.newlyAdded` ↔ `is_new`）：

  ```java
  @TableField("is_deleted")
  private Integer deleted;
  ```

  审计两列的取值自 2026-12-09 起由全局填充器负责（[ADR-008](architecture-decisions.md)），**新表 DO 必须带 `fill`**——
  不登记 `fill` 时 MyBatis-Plus 根本不调用 handler，该列只能落 DB 默认值：

  ```java
  @TableField(value = "creator", fill = FieldFill.INSERT)
  private String creator;
  @TableField(value = "modifier", fill = FieldFill.INSERT_UPDATE)
  private String modifier;
  ```

  `FieldFill` 的两条静默语义（不登记即不回调、登记后不再判空，故 handler 必须保证有值）见
  [known-version-pitfalls.md](known-version-pitfalls.md) 第 8 节。业务代码不得手工 set 这两列，也不得为个别表
  另写第二个 `MetaObjectHandler`（全局装配点只有一个，后注册者覆盖前者）。

  三处不可省略的语义：① `is_deleted` 必须 `NOT NULL DEFAULT 0`——该列名一旦以 DO 字段 `deleted` 出现，
  MyBatis-Plus 全局 `logic-delete-field: deleted` 即**自动**给该表所有查询追加 `is_deleted = 0`、把 `deleteById` 改成
  `UPDATE`（无需 `@TableLogic`），若历史行是 `NULL` 会被整体过滤成"查不到"；② H2 侧无 `ON UPDATE`，`gmt_modified`
  必须由 app 层在更新时写入（AGENTS.md C4），两侧行为差异属评审项；③ `creator` 插入后不得改写、`modifier` 每次变更
  刷新——这两列自 2026-12-09 起由全局 handler 自动完成（见下条与 [ADR-008](architecture-decisions.md)），业务代码不得再手写赋值。
- **存量表口径（2026-12-09 随 V48 更新，同日 V49 补逻辑删除）**：34 张业务表的 `create_time` / `update_time` 已更名为 `gmt_create` /
  `gmt_modified`（23 张纯更名 + 11 张纯追加表按 §三"四段式"补列并按 `gmt_create` 回填后收紧 `NOT NULL`），并全表补
  `creator` / `modifier`（`varchar(64) NOT NULL DEFAULT 'sys'`）。三点仍成立：① **V48 已于 2026-12-09 15:39:27 CST 随 v105 停机发版在生产执行**，
  现网复测为 `gmt_create` / `gmt_modified` / `creator` / `modifier` 各 34 张、`create_time` / `update_time` 与
  `is_deleted` 命中 0，与当时仓库两侧一致（**该 `is_deleted` 命中 0 是 V49 执行前的生产快照**；V49 已于同日 20:21:46 CST 随 v106 在生产执行并复测，见下条 V49 批）；② **0 个 `MetaObjectHandler` / `FieldFill`** 是 V48 当刻的取证（故当时两列恒为默认值 `'sys'`）——
  **该形态已于同日随台账 G34 / ADR-008 结束**：现 1 个 handler + 34 个 DO 的 `fill`，插入写当前登录账号 ID、
  有登录态的更新覆盖 `modifier`；无登录态（定时任务 / WebSocket / 登录过程自身）仍落 `sys`，故 `modifier` 语义是
  "最后一次由登录用户触发的写"；`update(null, wrapper)` 的 17 处不填充（少报，见 ADR-008 缺口 ①）；
  V48 之前的历史行仍为 `sys`，**行级"谁改的"没有真源**、不受影响，动作级审计真源仍是 `operation_log`；
  ③ 逻辑删除**自 V49（2026-12-09，双侧同日落地）起仅在 9 张白名单内容表启用**，余 25 张仍为物理删除；生产侧的 V49 已随 v106 于同日 20:21:46 CST 停机发版执行。
  此后**禁止在功能 PR 中夹带任何时间列改名**，也禁止再为个别表补 `is_deleted`——扩表须走 §一末条的白名单路径（改
  `LegacyLogicDeleteGuardTest` 的 `LOGIC_DELETE_ALLOWLIST` + 双侧同名 ALTER + DO 字段）并另行点名授权（ADR-006）。
- **V49 逻辑删除启用批（2026-12-09，同日经点名授权“删除标识开始处理，默认值 0”）**：双侧同名
  `V49__enable_logic_delete_on_content_tables.sql` 各 9 条 `ALTER TABLE ... ADD COLUMN is_deleted`（mysql
  `TINYINT UNSIGNED NOT NULL DEFAULT 0`、h2 `TINYINT NOT NULL DEFAULT 0`），表集＝`family_photo`、`family_photo_tag`、
  `family_forum_topic`、`family_forum_reply`、`family_message`、`notification`、`family_anniversary`、`family_event`、
  `family_memorial_message`。要点：① **纯追加列带默认值，无需 §三“四段式”回填**（不会出现 `NULL` 历史行）；
  ② **不建索引**——该列区分度极低（现网内容表行数 ≤ 211），单独索引无益且推高写成本；③ DO 侧同步加 9 处
  `@TableField("is_deleted") private Integer deleted;`，**不得加 `@TableLogic`**（全局 `logic-delete-field` 已接管，
  加注解属双份语义）；④ MyBatis-Plus **不改写 `@Select` 裸 SQL**，故该 9 张表若出现在 raw SQL 里必须手写
  `is_deleted = 0`——本轮唯一命中是 `PlatformInspectionMapper.listAttachedOrphan` 的两条分支；⑤ 排除依据现网只读枚举
  取证为 **17 张唯一键表 / 23 个 `uk_` 索引，其中 12 张同时有删除路径（11 张属"删除后重建同键"复活流，第 12 张 `family_timeline` 的键随源实体自增不复用）**（原记“11 张唯一键表”系与“11 张无删除路径表”
  数字巧合误抄，已订正）；⑥ **生产侧已执行**——该批随 **v106** 于 2026-12-09 20:21:46 CST 走 [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md) §6 停机路线落地（属 §11.3 破坏性迁移禁令的第二次触发，停机 1m48s），复测 `schema_top=49 / rows=49 / success=49`、`is_deleted` 命中 9 张，两侧顶版同为 V49；**本版回滚不再是切槽而是数据层复原**（V49 窗口内的软删行对 v105 及更早产物会重新可见），须先跑 [deploy/ecs/sql/V49-reverse-logic-delete-columns.sql](../deploy/ecs/sql/V49-reverse-logic-delete-columns.sql) 或恢复发版前备份——**两份反向件（V48 `7166d33e…` / V49 `11ad6b14…`）的隔离副本演练已于 2026-12-09 经用户裁决取消（原话「V49之后不需要再回到V48」）**，文件仍入库留档但不演练、不作为回滚路径，故 **v106 之后的回滚只有一条：恢复发版前备份 `family_tree_native_20261209_201834.sql.gz`**，见 [deploy/ecs/RELEASE-LOG.md](../deploy/ecs/RELEASE-LOG.md) v106 条。
- **V50 农历口径批（2026-12-22 双侧同批入库，mysql / h2 各 2 条 `ALTER`）**：`family_node.death_calendar` 与 `family_anniversary.anniversary_calendar`，语义取 1阳历 2阴历、NULL 未记录，与 V38 的 `birth_calendar` 同口径同判据。要点：① **纯追加列、无默认值依赖**，历史行天然自洽（NULL 即"未记录"，读取侧按阳历同月同日重复），故不需 §三"四段式"回填、不需停机窗口；② **不建索引**——三值列选择性过低（现网 `family_node` 246 行、`family_anniversary` 不超过 78 行），判据同 V49；③ **刻意不建 `lunar_month` / `lunar_day` / `lunar_leap` 结构化列**：农历月日恒可由阳历真值经 `cn.6tail:lunar:1.7.8` 换算表推出（与前端 lunar-javascript 同版本同表），落库即多写一份可漂移副本、须另配一致性护栏，收益不抵成本（本仓库的既有不变式是"阳历为唯一真值、农历一律派生"，见 [architecture-decisions.md](architecture-decisions.md) ADR-009）；④ DO 侧只加普通字段（`FamilyNodeDO.deathCalendar` / `FamilyAnniversaryDO.anniversaryCalendar`），由 `map-underscore-to-camel-case` 自动映射，不需 `@TableField`；⑤ 该两列与逻辑删除无关，`family_anniversary` 的 `is_deleted` 仍按 V49 口径；⑥ 双侧脚本名与语句集合的等集由 `MigrationConventionTest` 第 5 例拦截（列集合恰为这两条、各只落一张表），生产侧已于 2026-12-22 20:58:31 CST 随 **v109** 蓝绿零停机发版由起槽在启动时自动执行（复测 `schema_top=50 / rows=50 / success=50`）。
- **V51 婚姻双历法批（2026-12-23 双侧同批入库，mysql / h2 各 2 条 `ALTER`）**：`family_relation.marriage_calendar` 与 `family_relation.divorce_calendar`，语义与取值口径完全承接 V50（1阳历 2阴历、NULL 未记录按阳历回显），把"录入历法"记号从节点侧扩到婚姻的两个日期。要点：① 与 V50 同一判据的四条全部沿用——纯追加列不需回填与停机窗口、不建索引（现网 `family_relation` 236 行、三值列选择性过低）、刻意不落 `lunar_marriage_date` / `lunar_divorce_date`（该表此前既无历法列也无农历列，农历串从未落库，`LunarSolarUtil` 读时派生即够，与 `family_node` 因存在"只有农历无阳历"的历史行而保留 `lunar_birth_date` 是两回事）、DO 侧只加普通字段靠 `map-underscore-to-camel-case` 映射；② **写入侧口径**：`FamilyRelationApplicationService.newRelation` 先 `BirthCalendarEnum.validateCode` 再"有阳历真值才落口径"（无日期即丢口径、不留孤儿），`applyEditableFields` 仅在日期非 null 时同写口径且口径为 null 时保留原值（增量回填语义，无"单独清空口径"动作）；`cloneRelation` 与 `toDTO` 同步补齐两列以免版本回滚丢字段；③ 读取面 `FamilyNodeDetail.SpouseRelation` 与 `NodeDetailVO.SpouseRelation` 各加两字段供详情弹窗回显；④ 双侧脚本名与语句集合的等集由 `MigrationConventionTest` 第 6 例 `relationCalendarColumnsAlignAcrossBothDialects` 拦截（列集合恰为这两条、均只落 `family_relation`），注入一支 `bogus_calendar` 实测转红、复原复绿（首轮双引号 heredoc 令反引号被 shell 吃掉而**假绿**，注入复证须回读落盘 SQL）；⑤ 生产侧已于 2026-12-23 21:40:54 CST 随 **v110** 蓝绿零停机发版由起槽（绿槽 8092）在启动时自动执行（复测 `schema_top=51 / rows=51 / success=51`、两列均 `int NULL`）。
- **惰性配置陷阱**（口径已按 C1 订正，2026-12-05）：`application.yml` 配置的 `logic-delete-field: deleted` 当前无行为，
  触发点是 **DO 字段名**而非列名。因此——新表按 C1 带 `is_deleted` 且 DO 写 `deleted` 字段，属**预期启用**逻辑删除，
  不受本条限制；本条禁止的是两种"半套"形态：**给存量表补 `deleted` 列 / 字段**（该表查询语义当场改变，须走 ADR-006
  的显式提案与点名授权），以及**只加列不加 DO 字段**（列存在而 MyBatis-Plus 不识别，同一张表物理删除与逻辑删除并存）。
  需要"归档 / 停用"而非"删除"的业务语义时，仍用显式 `status` 枚举（如 `family.status` V34），不要借审计列表达。
  详见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 2 节。

## 二、SQL 语句

- 使用 `count(*)` 统计行数。
- **禁止使用 `SELECT *`**，明确写出需要的字段（MyBatis-Plus 的 `selectList(wrapper)` 若未 `select()` 列，等价于全列——
  对外查询与分页查询须显式 `select(...)`；纯管理端内部方法可暂以 `selectList(null)` 例外，属 PR 说明级豁免）。
- SQL 参数使用 `#{}`，禁止把请求入参直接拼进 SQL；动态列名 / 排序须白名单校验后再拼，禁止裸 `${}`
  （见 [security-guideline.md](security-guideline.md) §9）。
- **唯一允许的拼接例外**是 `QueryWrapper.last("LIMIT " + size + " OFFSET " + offset)`，且 `size` / `offset` 必须是服务端
  `int` 计算值、`size` 受上限常量约束（现网 `FamilyTreeConsts.MAX_PAGE_SIZE = 100`，2026-12-05 起原 8 处类内声明已上收该常量，见 [agents-md-gap-remediation.md](agents-md-gap-remediation.md) §5 G23）。
- 本仓库**无 XML mapper**：持久化统一为 MyBatis-Plus `BaseMapper` + `@TableName` / `@TableField` 注解 DO，查询结果必须落到
  DO（不得用 `Map` 接结果，红线 #17 / C4）。若日后新增 XML mapper，须显式定义 `resultMap`。
- 分页两步式：先不带 `ORDER BY` 的 `selectCount`，为 0 直接返回；再 `selectList` + `LIMIT` / `OFFSET`。

## 三、H2 与 MySQL 的方言差异

- 迁移脚本**按方言分目录双份维护**，同版本号两份文件名一致：
  `family-tree-web/src/main/resources/db/migration/h2`（51 个）与 `.../migration/mysql`（51 个），当前仓库顶版 **V51**
  （**仓库两侧与生产顶版同为 V51**——V48 随 v105、V49 随 v106 于 2026-12-09 两次停机发版执行，V50 系 2026-12-22 入库的纯追加列批、同日 20:58:31 CST 随 v109 蓝绿零停机由起槽自动执行，V51 系 2026-12-23 入库的纯追加列批、同日 21:40:54 CST 随 v110 蓝绿零停机由起槽（绿槽 8092）自动执行）。
- H2 侧不使用 MySQL 特有语法：`COMMENT`、`UNSIGNED`、`ON UPDATE CURRENT_TIMESTAMP`、内联 `INDEX`；收紧非空用
  `ALTER TABLE t ALTER COLUMN c SET NOT NULL` 而非 MySQL 的 `MODIFY COLUMN`（V48 两侧脚本即按此分写，
  故两侧语句**条数不等而语义等集**——`MigrationConventionTest` 按"表集合等集"而非行数比对）。H2 侧的 `ADD COLUMN IF NOT EXISTS` 属**存量口径**（取证 2026-12-23：h2 目录共 142 条 `ADD COLUMN`，其中 27 条
  带 `IF NOT EXISTS`、分布在 V2…V47 的 19 个文件里），而 V48 / V49 / V50 / V51 四批改列脚本**一律裸写**
  `ADD COLUMN`（各 79 / 10 / 2 / 2 条，命中数 0）。裸写不是疏漏：`MigrationConventionTest` 的补列正则取
  `ADD COLUMN` 后的第一个标识符作列名，写成 `IF NOT EXISTS` 会被解析成列名 `IF`，按"列集合等值"的断言当场转红
  （Flyway 每个版本号只执行一次，裸写不产生重复执行风险；MySQL 侧更不允许，见
  [RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md) §5「这一版要不要 `repair`」记录的 1064 事故）。新建表仍可 `CREATE TABLE IF NOT EXISTS`，
  索引可写 `CREATE UNIQUE INDEX IF NOT EXISTS`，MySQL 用 `BIGINT UNSIGNED`、`ADD UNIQUE KEY`、
  生成列需 `STORED`。
- H2 2.3.232 严格模式：`selectCount` 不能带 `ORDER BY`；标识符大小写敏感，故列名一律小写裸写（现状脚本未加引号，
  加引号会锁定大小写，属需评审的变更）。
- 改存量表（加非空列 / 加默认值）统一走**四段式**（先 `ADD COLUMN ... NULL` → `UPDATE` 回填 → 先删后建索引 →
  `MODIFY` / `ALTER COLUMN` 收紧），完整写法与证据见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 5 节。

## 四、Flyway 迁移实践（项目约定）

- 命名 `V{n}__{snake_case_描述}.sql`，严格递增不跳号、不复用旧版本号；**一次改动同时提交 h2 + mysql 两份**。
- **已落库的迁移文件严禁就地修改**（含改注释、改空白）：checksum 变化会让生产 Flyway `validate` 直接失败。
  需要修正历史结果时另起新版本号；确需订正历史脚本属高风险动作，按发布 SOP 走点名授权。
- 布尔标记列在迁移里用 `BOOLEAN`（H2）/ `TINYINT(1) unsigned`（MySQL）并在 DO 侧映射为去掉 `is` 前缀的
  `Boolean`（红线 #7）。
- 迁移内**不得硬编码明文密钥 / 口令**；种子口令以 BCrypt 哈希写入（见 [security-guideline.md](security-guideline.md) §2）。
- **新增迁移必须同步的版本断言点**（漏改任一处即"测试通过但生产版本对不上"）：
  1. [MysqlPersistenceIntegrationTest.java:48](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MysqlPersistenceIntegrationTest.java#L48)
     的 `LATEST_MIGRATION_VERSION`（现值 `"50"`）；
  2. [AGENTS.md](../AGENTS.md) §0.1 与 [tech-stack.md](tech-stack.md) 的"当前顶版"；
  3. [known-version-pitfalls.md](known-version-pitfalls.md) 第 4 节的计数；
  4. `deploy/ecs/RELEASE-SOP.md`、`deploy/ecs/README.md` 与**根 `README.md`** 中的迁移版本表述（根 README 三处：
     §技术栈 表格的 Flyway 行、§配置说明 末段的自动迁移说明、§数据库模型 首句的版本数量；此三处曾长期滞后于
     V48 / V49，2026-12-15 才订正，故列清单时不得只写「README.md」以免与本分册同目录的 ECS README 混淆）。
- **`MigrationConventionTest` 不是版本断言点，但是"批次护栏"落点**：它只以常量 `SIX_FIELD_BASELINE_VERSION = 47` 划"冻结边界"，不写顶版本号，
  故单纯新增一支迁移**无需改该测试**（V49 补 `is_deleted` 不触发它——其禁列断言按版本作用域限定在 `LEGACY_ALIGNMENT_VERSION = 48`）；反过来，若有人把边界常量抬到自己的版本号来"让门禁闭嘴"，即为规避红线，评审须拒。
  但**当某一批改的是存量表、需要"两侧覆盖同一集合"的证明时，必须在该类补一例**：第 4 例钉 V48 的更名与补列集合（2026-12-09），第 5 例钉 V50 的列集合与表归属（2026-12-22），第 6 例钉 V51 的列集合与表归属（2026-12-23）；只写脚本不补例，"双侧同批"就只剩文件名等集一层，少写一侧语句不会被发现。
- 迁移落库验证路径（本仓库**没有** `FlywayMigrationSmokeTest`，别在 PR 里声称跑过它）：  - 本地快速验证：以 `SPRING_PROFILES_ACTIVE=h2` 启动，H2 侧迁移随启动全量执行；
  - CI 硬门禁：`.github/workflows/ci.yml` 的 `mysql-integration` job 在真实 MySQL 8 `services:` 上跑
    `MysqlPersistenceIntegrationTest`，并由 Python 断言 surefire 报告 `tests > 0` 且 failures / errors / skipped 均为 0
    （门控变量 `MYSQL_IT_ENABLED=true`）；
  - 生产：发布前备份 + 启动日志确认 `Successfully applied ... migrations`，见
    [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md)。

---

> 复核命令（2026-12-02 基线，2026-12-05 随台账 G16 机制批补末条）：
>
> ```bash
> # 双方言数量与顶版必须一致
> for d in h2 mysql; do printf "%s %s " "$d" "$(ls family-tree-web/src/main/resources/db/migration/$d | wc -l)"; \
>   ls family-tree-web/src/main/resources/db/migration/$d | sort -V | tail -1; done
> # 六字段基线落地进度（建表口径：V47 及以前为 0，版本号 > 47 的新建表必须六列齐备并由 MigrationConventionTest 拦截；
#   V48 / V49 / V50 / V51 均为存量 ALTER 批，故该 grep 命中者是 V48 的改名补列、V49 的 9 条 is_deleted ADD COLUMN、V50 的 2 条 *_calendar ADD COLUMN 与 V51 的 2 条 *_calendar ADD COLUMN，无建列实例）
> grep -rn -e 'gmt_create' -e 'creator' -e 'is_deleted' family-tree-web/src/main/resources/db/migration || echo 0
> # 逻辑删除启用面（基线：'private .*deleted' = 9 个文件，且须与 LOGIC_DELETE_ALLOWLIST / V49 表集等集；'@TableLogic' = 0）
> grep -rln --include='*.java' 'private .*deleted' family-tree-*/src/main | sort; grep -rn '@TableLogic' family-tree-*/src/main
> # 白名单 / 双侧迁移 / 裸 SQL 旁路的硬护栏（随 ./mvnw verify 执行，单跑须带 -am）
> ./mvnw -o -B -pl family-tree-web -am test -Dtest='LegacyLogicDeleteGuardTest,LogicDeletePersistenceTest' -Dsurefire.failIfNoSpecifiedTests=false
> # 六字段与双方言成对约束的硬门禁（随 ./mvnw verify 执行，单跑命令）
> ./mvnw -o -B -pl family-tree-web test -Dtest=MigrationConventionTest -Dsurefire.failIfNoSpecifiedTests=false
> ```
