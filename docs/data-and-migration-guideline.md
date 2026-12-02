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
  `gmt_modified`、`creator`、`modifier`、`is_deleted`。**该基线在本仓库尚无实例**：47 个迁移脚本里 `gmt_create` / `creator` /
  `is_deleted` 命中 0，最近一次建表 V43（`menu` / `role_menu`）仍用 `create_time` / `update_time`。它是"下一张新表"的约束，
  不是"已合规"的声明。
- **存量表冻结口径**（需点名授权才能动，禁止夹进功能 PR）：`create_time` / `update_time` 为同义过渡字段，更新时必须刷新；
  操作人审计由 `operation_log` 承担；逻辑删除未启用，删除为物理删除。
- **惰性配置陷阱**：`application.yml` 已配置 `logic-delete-field: deleted`，当前无 DO 字段叫 `deleted` 所以无行为；
  新增同名字段会**静默**把该表切成逻辑删除。需要"归档 / 停用"语义时用显式 `status` 枚举（如 `family.status` V34），
  不要蹭这个配置。详见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 2 节。

## 二、SQL 语句

- 使用 `count(*)` 统计行数。
- **禁止使用 `SELECT *`**，明确写出需要的字段（MyBatis-Plus 的 `selectList(wrapper)` 若未 `select()` 列，等价于全列——
  对外查询与分页查询须显式 `select(...)`；纯管理端内部方法可暂以 `selectList(null)` 例外，属 PR 说明级豁免）。
- SQL 参数使用 `#{}`，禁止把请求入参直接拼进 SQL；动态列名 / 排序须白名单校验后再拼，禁止裸 `${}`
  （见 [security-guideline.md](security-guideline.md) §9）。
- **唯一允许的拼接例外**是 `QueryWrapper.last("LIMIT " + size + " OFFSET " + offset)`，且 `size` / `offset` 必须是服务端
  `int` 计算值、`size` 受上限常量约束（现网 `MAX_PAGE_SIZE = 100`）。
- 本仓库**无 XML mapper**：持久化统一为 MyBatis-Plus `BaseMapper` + `@TableName` / `@TableField` 注解 DO，查询结果必须落到
  DO（不得用 `Map` 接结果，红线 #17 / C4）。若日后新增 XML mapper，须显式定义 `resultMap`。
- 分页两步式：先不带 `ORDER BY` 的 `selectCount`，为 0 直接返回；再 `selectList` + `LIMIT` / `OFFSET`。

## 三、H2 与 MySQL 的方言差异

- 迁移脚本**按方言分目录双份维护**，同版本号两份文件名一致：
  `family-tree-web/src/main/resources/db/migration/h2`（47 个）与 `.../migration/mysql`（47 个），当前顶版 **V47**。
- H2 侧不使用 MySQL 特有语法：`COMMENT`、`UNSIGNED`、`ON UPDATE CURRENT_TIMESTAMP`、内联 `INDEX`；H2 用
  `ADD COLUMN IF NOT EXISTS` / `CREATE UNIQUE INDEX IF NOT EXISTS`，MySQL 用 `BIGINT UNSIGNED`、`ADD UNIQUE KEY`、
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
  1. [MysqlPersistenceIntegrationTest.java:47](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MysqlPersistenceIntegrationTest.java#L47)
     的 `LATEST_MIGRATION_VERSION`；
  2. [AGENTS.md](../AGENTS.md) §0.1 与 [tech-stack.md](tech-stack.md) 的"当前顶版"；
  3. [known-version-pitfalls.md](known-version-pitfalls.md) 第 4 节的计数；
  4. `deploy/ecs/RELEASE-SOP.md` 与 `README.md` 中的迁移版本表述。
- 迁移落库验证路径（本仓库**没有** `FlywayMigrationSmokeTest`，别在 PR 里声称跑过它）：
  - 本地快速验证：以 `SPRING_PROFILES_ACTIVE=h2` 启动，H2 侧迁移随启动全量执行；
  - CI 硬门禁：`.github/workflows/ci.yml` 的 `mysql-integration` job 在真实 MySQL 8 `services:` 上跑
    `MysqlPersistenceIntegrationTest`，并由 Python 断言 surefire 报告 `tests > 0` 且 failures / errors / skipped 均为 0
    （门控变量 `MYSQL_IT_ENABLED=true`）；
  - 生产：发布前备份 + 启动日志确认 `Successfully applied ... migrations`，见
    [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md)。

---

> 复核命令（2026-12-02 基线）：
>
> ```bash
> # 双方言数量与顶版必须一致
> for d in h2 mysql; do printf "%s %s " "$d" "$(ls family-tree-web/src/main/resources/db/migration/$d | wc -l)"; \
>   ls family-tree-web/src/main/resources/db/migration/$d | sort -V | tail -1; done
> # 六字段基线落地进度（现状应全为 0）
> grep -rn -e 'gmt_create' -e 'creator' -e 'is_deleted' family-tree-web/src/main/resources/db/migration || echo 0
> # 逻辑删除惰性配置未被触发
> grep -rn --include='*.java' 'private .*deleted' family-tree-*/src/main; grep -rn '@TableLogic' family-tree-*/src/main
> ```
