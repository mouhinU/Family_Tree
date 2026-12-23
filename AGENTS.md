# AGENTS.md — 通用编码规范

> **架构基线**：统一采用 **COLA**（adapter / app / client / domain / infrastructure），并吸收传统分层的接口/impl 规约与 DDD 的领域建模能力；不再保留多套并行架构模板。
> **合并原则**：取来源规范的共同要求为基线；冲突处择一并记录理由（见附录 A）。原模板的"项目信息一律泛化"仅适用于把本规范移植到其他仓库之前；本仓库已按 §0.1 填入实际值，**§0.1 与 §0.3 是本规范生效的前提**，占位符未填或分册缺失即视为规范未落地。
> **基线**：《Java 开发手册》v1.5.0（华山版）。
> **所有 AI 生成的代码必须严格遵循本规范。**
> **文档定位**：本文件是 **Family Tree 仓库的项目真源规范**，标题沿用通用模板名不代表可泛化执行；凡项目事实以 §0.1 / §0.3 与本仓库 `pom.xml`、磁盘目录为准，附录 A 的 BW / FT / KR 仅说明历史取值来源。

---

## 0. 项目配置

### 0.1 项目信息

| 项目 | 值 |
|---|---|
| 项目名称 | Family Tree（族谱系统，`artifactId` = `family-tree`，版本 `1.0.0-SNAPSHOT`） |
| 技术栈 | Java 21 / Spring Boot 4.0.8 / MyBatis-Plus 3.5.17（`mybatis-plus-spring-boot4-starter`）/ Spring AI 2.0.0（OpenAI 模型启动器）/ Flyway（**仓库两侧与生产顶版同为 V51**：V48 已于 2026-12-09 15:39:27 CST 随 v105、V49 已于同日 20:21:46 CST 随 v106 停机发版执行，两次均由切流前的在任槽自动迁移；**V50（2026-12-22 农历口径批，纯追加 `death_calendar` / `anniversary_calendar` 两列）**已于同日 20:58:31 CST 随 v109 蓝绿零停机发版由起槽（蓝槽 8091）自动执行**，**V51（2026-12-23 婚姻双历法批，纯追加 `family_relation.marriage_calendar` / `divorce_calendar` 两列）**已于同日 21:40:54 CST 随 v110 蓝绿零停机发版由起槽（绿槽 8092）自动执行**，两批均为纯追加列、不需停机窗口）/ MySQL 8 + H2 2.3.232 / Redis（Spring Session Data Redis）/ Lombok / 无 MapStruct |
| 架构基线 | COLA 五层（adapter / app / client / domain / infrastructure），物理落点见 §0.3 |
| 包名前缀 | `com.mouhin.family.tree` |
| 模块清单 | `family-tree-common`、`family-tree-domain`、`family-tree-infrastructure`、`family-tree-application`、`family-tree-web` |
| 分册索引 | [docs/tech-stack.md](docs/tech-stack.md)、[docs/architecture-decisions.md](docs/architecture-decisions.md)、[docs/security-guideline.md](docs/security-guideline.md)、[docs/coding-guideline.md](docs/coding-guideline.md)、[docs/data-and-migration-guideline.md](docs/data-and-migration-guideline.md)、[docs/testing-guideline.md](docs/testing-guideline.md)、[docs/code-review-checklist.md](docs/code-review-checklist.md)、[docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)、[docs/exceptions/](docs/exceptions)、[docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md)（规范差异整改台账，G01~G34） |

> 真源优先级：依赖版本以根 `pom.xml` 的 `<properties>` 为准；模块与包结构以磁盘目录为准；分册内容与二者冲突时，**分册为错**，按 §2 路由表回报修订而非迁就分册。
> **迁移规模取证（2026-12-05，随台账 G16 机制批）**：`db/migration/h2` 与 `db/migration/mysql` 各 **51** 个脚本、文件名集合**完全等集**、仓库顶版 **V51**（生产侧已随 **v110** 同为 **V51**）；两侧仍各扫出 **34** 个 `CREATE TABLE` 块（合计 68）——**V48 / V49 / V50 / V51 均为纯 `ALTER` 批，不含建表**，故全部建表块仍 ≤ V47、六字段断言仍空跑（自证见 `MigrationConventionTest` 第 3 例）。第 4 例（2026-12-09 随该批补）**不是空跑**：它按集合等值断言 V48 在两侧的 34 项 `create_time` 更名、23 项 `update_time` 更名、11 项 `gmt_modified` 补列与 34 项 `creator` / `modifier` 补列，并断言两侧均无 `is_deleted` 补列——**该禁列断言按版本作用域限定在 V48（常量 `LEGACY_ALIGNMENT_VERSION = 48`），故同日 V49 为 9 张白名单内容表补 `is_deleted` 不触发它**；两侧 V49 各 9 条 `ALTER`（`is_deleted` 字面各 13 处）、表名集合等集，由 `LegacyLogicDeleteGuardTest` 第 2 例钉住。**第 5 例（2026-12-22 随 V50 农历口径批补）同样非空跑**：按集合等值断言 V50 两侧 `ADD COLUMN` 的列集合恰为 `death_calendar` 与 `anniversary_calendar`（多补任何一列即转红）、前者仅落 `family_node`、后者仅落 `family_anniversary`，且两侧表集合等集。**第 6 例（2026-12-23 随 V51 婚姻双历法批补）同样非空跑**：按集合等值断言 V51 两侧 `ADD COLUMN` 的列集合恰为 `marriage_calendar` 与 `divorce_calendar`（多补任何一列即转红）、两列均仅落 `family_relation`，且两侧表集合等集——该例的注入有效性已实测：向 mysql 侧 V51 追加一支 `bogus_calendar` 后当场转红（`expected: <[divorce_calendar, marriage_calendar]> but was: <[marriage_calendar, divorce_calendar, bogus_calendar]>`），`git checkout --` 复原并 `cmp` 逐字节等值后复绿；**首轮注入曾因 heredoc 用双引号令反引号被 shell 吃掉而写坏 SQL 却仍全绿（假绿），故注入类复证必须用引号 heredoc 并回读落盘内容**。`V47 → V48` 于 2026-12-09 随台账 G16 存量审计列对齐批推进。`grep -rn --include='*.java' 'private .*deleted' family-tree-*/src/main` 自 V49 起为 **9 个文件**（白名单 9 张内容表的 DO 各 1 处 `@TableField("is_deleted") private Integer deleted;`，命中数上升即须先扩白名单 + 补双侧迁移，不得只加字段）、`grep -rn '@TableLogic' family-tree-*/src/main` 仍 **0**（后者是"逻辑删除只经全局 `logic-delete-field` 生效"的证据，二者亦是该口径的复核命令）。新增迁移时：本段与机判表"新表六字段"行、C1 的基线常量、[docs/data-and-migration-guideline.md](docs/data-and-migration-guideline.md) §三/§四、[docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) §2/§4、[docs/tech-stack.md](docs/tech-stack.md)、[deploy/ecs/README.md](deploy/ecs/README.md)、**根 [README.md](README.md) 的三处迁移版本表述**（§技术栈 表格的 Flyway 行 = 第 15 行、§配置说明 末段「Flyway 在启动时自动执行迁移」= 第 180 行、§数据库模型 首句「共 34 张业务表，通过 N 个 Flyway 迁移版本管理」= 第 223 行；行号随文档编辑漂移，按小节定位，该三处于 2026-12-15 随本规范扩列清单时刚从 V47 口径订正为 V49、2026-12-22 订正为 V50、2026-12-23 随本批订正为 V51）与台账 G16 行的数量表述须同步，不得只改其一。
> **存量表计数的现网核验（2026-12-06 补；由"生产库已 64 张表"这一说法触发，直连只读枚举后**证伪**）**：上述 **34** 是仓库迁移脚本的去重建表数，**现网为同一口径**——生产 ECS 侧 `family_tree` 库实测 **35** 张（34 张业务表 + `flyway_schema_history`），表名与迁移集**逐名等集**，唯一差异是 [V39__drop_user_generation_rename_account.sql](family-tree-web/src/main/resources/db/migration/mysql/V39__drop_user_generation_rename_account.sql) 把 `sys_user` 改名为 `account`（故"去重创建名"含 `sys_user`、现网名含 `account`）；`flyway_schema_history` 顶版 **47 / success=1**，与当时仓库顶版一致。**（2026-12-09 分叉登记 → 同日闭合）**：仓库顶版当日先推进至 **V48**（存量审计列对齐批），生产侧当时仍停在 47 且仍叫 `create_time` / `update_time`，两侧临时不再一致；**该批已于同日 15:39:27 CST 随 v105 停机发版在生产执行并复测**——`schema_top=48`、`rows=48`、`success=48`，V48 行 `success=1` / `description=legacy audit field alignment` / `installed_on=2026-12-09 15:39:27`，列侧 `create_time` 与 `update_time` 命中 **0**、`gmt_create` / `gmt_modified` / `creator` / `modifier` 各 **34**、`is_deleted` **0**，四列齐备表 **34 / 34**，两侧重新一致；**（2026-12-22 分叉已随 v109 闭合）**：仓库顶版当日推进至 **V50**（农历口径批，双侧各 2 条纯追加 `ALTER`），**同日 20:58:31 CST 由 §11 蓝绿零停机发版 v109 的起槽（蓝槽 8091）在生产自动执行**——只读复测 `schema_top=50 / rows=50 / success=50`、V50 行 `success=1` / `description=add death and anniversary calendar`、`family_node.death_calendar` 与 `family_anniversary.anniversary_calendar` 均为 `int NULL`、表数仍 **35**；该批不改任何既有列的写入语义、不触索引与约束，故不需停机窗口，亦无需反向件（`DROP COLUMN` 即逆操作，且现网无依赖该列的写入路径）；发版台账见 [deploy/ecs/RELEASE-LOG.md](deploy/ecs/RELEASE-LOG.md) v109 段。**（2026-12-23 分叉已随 v110 闭合）**：仓库顶版当日推进至 **V51**（婚姻双历法批，双侧各 2 条纯追加 `ALTER`），**同日 21:40:54 CST 由 §11 蓝绿零停机发版 v110 的起槽（绿槽 8092）在生产自动执行**——只读复测 `schema_top=51 / rows=51 / success=51`、V51 行 `success=1` / `description=add relation calendar`、`family_relation.marriage_calendar` 与 `divorce_calendar` 均为 `int NULL`、表数仍 **35**；该批同样不改既有列的写入语义、不触索引与约束，故不需停机窗口亦无需反向件；发版台账见 [deploy/ecs/RELEASE-LOG.md](deploy/ecs/RELEASE-LOG.md) v110 段；本段的 34 / 35 表名等集结论不受影响。**故"现网另有约 30 张仓库已无建表脚本的遗留活动表"不成立**：当年把活动表从迁移集剔除时现网一并删除，两侧同步收敛；该库其余 schema 计数为 `mysql=37` / `information_schema=79` / `sys=101` / `performance_schema=110`，任两者相加亦非 64，说明该数取自别的库或别的时点。**2026-12-09 同批取到现网逐表行数**（同一只读通道；`information_schema.tables.table_rows` 属 InnoDB 估算而非精确计数）：`operation_log` 1694 / `family_node` 246 / `family_relation` 236 / `family_user_node` 215 / `family_member` 211 / `account` 204 / `family_node_history` 179 / `notification` 121，其余非空表 ≤78 行，**34 张业务表中有 14 张为 0 行**。该组数只回答「回填与停机窗口的数据量」（千行以内，成本主要在索引重建而非行数），**不回答「该表是否该改」**——逻辑删除的语义风险落在写入路径与唯一约束上，0 行的表一旦有流量同样会撞复活冲突（见台账 G16 评估批）。凡后续引用"存量表范围"，须附现网只读枚举而非仓库 grep（复核命令与 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md) 预检的 `tables=` 计数同源，在 ECS 宿主经 `workbench exec -i <实例> -r cn-shanghai` 对**宿主原生 mysqld**（`127.0.0.1:3306`，8.0.46）执行：`mysql --defaults-extra-file=/root/.my.cnf -N --database=family_tree -e "SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE() ORDER BY table_name"`。**2026-12-09 复核订正**：原记的 `docker exec family-tree-mysql …` 自 §17 批次 E （2026-12-07 15:14 CST 卸载 dockerd）起已不可执行；`--defaults-extra-file` 必须是**第一个**选项，否则报 `unknown variable`。）两侧同步点：本段、附录 A 的 G16 行、C1 的"存量表过渡口径"、[docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §2 的 G16 行与 §4「存量表改造提案」条。
> **该计数不是改造范围（2026-12-06 随用户点名澄清补）**：**34（建表口径）/ 35（现网含 `flyway_schema_history`）只回答"库里有多少张表"**，不回答"哪些表要加审计列与逻辑删除"。G16 的存量改造范围须**逐表判定**——现网枚举给的是候选集，仍要核对每张表有无在用的调用方（活动类表已下线者即便仍在库中亦不纳入），见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §4 G16。禁止把任一侧的表数直接抄成工作量。**判定已于 2026-12-09 落定**：范围＝**34 张 × 四列**（`gmt_create` / `gmt_modified` 更名 + `creator` / `modifier` 补列，V48 双侧同批），`is_deleted` 逐表决策且现不在范围内；工作量真值以该批双侧语句数计（mysql 160 / h2 171，h2 因 `MODIFY COLUMN` 拆两条而多 11 条——语义集合等值，故护栏比较集合而非行数）。
> **计数取证日期**：本文件正文内嵌的项目事实计数分三组取证：① 存量规模类（顶版迁移 V51（V47 → V48 于 2026-12-09 随台账 G16 存量审计列对齐批推进、V48 → V49 于同日随逻辑删除启用批推进、V49 → V50 于 2026-12-22 随农历口径批推进、V50 → V51 于 2026-12-23 随婚姻双历法批推进，四批均纯 `ALTER` 不含建表）、`domain.repository` 30 个、`infrastructure.converter` 34 个、显式 `LoggerFactory` **0** 文件（2026-12-02 登记 68，2026-12-05 随台账 G14 余项删死类降至 67，**同日随台账 G09 全量收敛为 0**——`src/main` 540 个 Java 文件（原 538 → 539 为同日台账 G06 载荷具名化批新增 `web.websocket.WebSocketFrame`，539 → 540 为同日台账 G17 批新增 `common.enums.SettingKeyDescriptor`，540 → 541 为 2026-12-08 台账 G11 残余批新增 `common.dto.PhotoCreateDTO`）中 `@Slf4j` **62** 个、其余类无日志需求，`org.slf4j` 显式 import 亦归零）、`@Value` 占位符 11 处）取证于 2026-12-02（`LoggerFactory` / `@Slf4j` / `src/main` 文件数与 `@author` 覆盖 **538/538** 四项复测于 2026-12-05，随同日 G06 载荷具名化批为 **539/539**、随同日 G17 批为 **540/540**、随 2026-12-08 G11 残余批为 **541/541**、随 2026-12-09 G34 审计填充器批为 **544/544**（该批新增 3 个主源文件：`common.util.OperatorContextHolder`、`infrastructure.config.AuditFieldMetaObjectHandler`、`web.filter.OperatorAuditContextFilter`；同批复测 `implements MetaObjectHandler` **1**、`FieldFill.` **68** 处 / **34** 个 DO 文件、`src/main` 自定义 `ThreadLocal` **1** 个，该三项在 2026-12-02 与 2026-12-09 上午的取证中均为 **0**）；**2026-12-22 农历口径批复测**：`src/main` Java **544 → 543**、`@author` **543/543**——净减 1 来自删去与 `common.util.LunarSolarUtil` 职能重复的 `common.util.LunarDateUtils`（删前实测 `src/main` 与 `src/test` 对该类的引用命中均为 **0**），该批其余主源改动只在既有类内增删方法。**2026-12-23 婚姻双历法批复测**：`src/main` Java 仍 **543**、`@author` 仍 **543/543**——该批双侧各 1 支 SQL 属资源件、其余 16 处改动全在既有 Java 类内增删字段与方法，无新增或删除主源文件；`infrastructure.converter` 仍 **34** 个，`MigrationConventionTest` 由 **5** 例增至 **6** 例；转换器字段矩阵经临时注入探针复测为**单向各 336 项（`toDomain` 336 / `toDO` 336）、双向合计 672 项**，2026-12-08 登记的 **332** 作废（+4 来自该次登记后各批对域实体与 DO 的字段扩列，未逐批重算，故本次一并对齐）；② 覆盖率阈值按模块为 `family-tree-application` `0.7574` / `family-tree-domain` `0.55` / `family-tree-infrastructure` `0.45` / `family-tree-common` `0.15`（后三项于 **2026-12-09** 随台账 G27 残余项单独提交上抬，上调前的 `0.4406` / `0.1167` / `0.0612` 取证于 2026-12-04；`0.00` 误记的根因是取证命令只查根 pom，模块 pom 覆盖自 `c4c1a33` 起即存在，见 A11 / G2 与台账 G17 / G27），仅 `family-tree-web` 继承根 pom 的 `0.00`；实测覆盖率随整改上抬、阈值自 2026-12-09 起按单独提交分批跟抬，2026-12-04 随台账 G26 第二批复跑为 common `0.0625` / domain `0.4545` / infrastructure `0.1610` / application `0.7842`，同日随台账 G14 参数项复跑为 common `0.0638` / domain `0.4606` / infrastructure `0.1617` / application `0.7832`，同日随台账 G06 首批（版本控制七个端点改 VO）复跑为 common `0.0638`（不变，原因见 A11 的"只读 POJO 中性"条）/ domain `0.4724` / infrastructure `0.1617` / application `0.7930`（口径与余量见 A11），同日随台账 G06 第二批（七个创建类端点改 VO，改动只落 `family-tree-web` 与 `common` 的只读 VO）复跑四模块数值**分毫未动**，同日随台账 G06 第三批（九个上传 / 计数 / 查询端点改 VO，`common` 再增 9 个只读 VO）复跑四模块数值**再次分毫未动**，同日随台账 G06 末批（`AuthController` 六个登录态端点改 VO，`common` 再增 5 个只读 VO、`family-tree-web` 新增 1 个序列化回归用例）复跑四模块数值**第三次分毫未动**（web 报告值 `1075/1848 → 1073/1832`），同日随台账 G23 夹紧字面量收尾（两个 web 控制器补类内 `static final int`）复跑四模块数值**第四次分毫未动**（web 仍 `1073/1832`），同日随台账 **G21 折行整改**（12 文件 / 18 行全部折到 ≤120 字符）复跑为 common `0.0638` / domain `0.4724`（二者不变）/ infrastructure `0.1624` / application `0.7928`——**折行会重排 JaCoCo 的行归属**：被拆开的语句若整体覆盖则分子分母同增（infra `395/2443 → 397/2445`，比率上抬），若含未覆盖分支则只增分母（application `4194/5289 → 4197/5294`，比率回落 `0.0002`），web 报告值 `1073/1832 → 1073/1833`，同日随台账 **红线 #2 分页注解默认值** 批（web 侧 24 处 / 12 文件的 `defaultValue = "<数字>"` 上收 `FamilyTreeConsts.DEFAULT_PAGE` / `DEFAULT_PAGE_SIZE` / `TIMELINE_DEFAULT_PAGE_SIZE` / `DEFAULT_REMINDER_DAYS`，并补 1 个缺省分页用例）复跑四模块数值**第五次分毫未动**（注解值与编译期常量不产生可执行行，web 报告值 `1073/1833 → 1077/1833`，+4 行来自新用例首次执行 `NotificationController.list`），同日随台账 **G06 通配符补充批**（`PhotoController` / `AvatarController` 的 `ResponseEntity<?>` 与 `DeathAnniversaryController` 的 `Result<?>` 收紧为显式类型 + 新建 `AvatarControllerTest` 2 例）复跑四模块数值**第六次分毫未动**（web `1077/1833 → 1091/1834`），同日随台账 **G18**（`websocket.js` 重连指数退避 + 心跳，同文件增 2 例）复跑四模块数值**第七次分毫未动**（web 报告值 `1091/1834 → 1094/1837`，增量全在只报告模块），同日随台账 **G28**（`AiChatGateway` 端口去泛型逃逸：`chatForEntity` 改 `chatForEntryDraft` 返回新增领域值对象 `domain.entity.AiEntryDraft`，Entity → VO 转换上收 app 层）**结束该连续**——domain `950/2011 → 953/2014`（`0.4724 → 0.4732`，新增 `AiEntryDraftTest` 3 例）、application `4197/5294 → 4224/5321`（`0.7928 → 0.7938`，`AiApplicationService` 新增 3 个转换器 + 2 个映射用例），common `0.0638` 与 infrastructure `0.1624` 未动，web 仍 `1094/1837`；同日随台账 **G19**（domain pom 的 `spring-boot-starter` 收窄为 `spring-context` + `slf4j-api`；`FamilyTreeDomainService` 的树形 / 详情返回类型从 `common.dto.TreeNodeVO` / `NodeDetailVO` 改为领域视图对象 `domain.entity.FamilyTreeNode` / `FamilyNodeDetail`，转换下沉 `FamilyTreeApplicationService`，新增 2 个字段对齐用例）复跑为 domain `963/2024 = 0.4758` / application `4291/5383 = 0.7971`，common / infrastructure / web 三项未动；同日随台账 **G14 体量项 domain 批 + application 批**（6 个 domain 方法与 14 个 application 方法抽私有步骤，新增 2 个 domain 特征化测试类 14 例 + application 7 例特征化用例，两批合并成**一次**全量 `clean verify` 复跑）为 domain `1084/1994 = 0.5436`（分子 +121、分母 −30）/ application `4439/5443 = 0.8155`（分子 +148、分母 +60），common `47/737 = 0.0638` / infrastructure `397/2445 = 0.1624` / web `1111/1843` 三项未动；**2026-12-05 随台账 G14 余项删除**（删掉零调用方的 `domain.service.RelationPathDomainService` 整类，175 行源码、JaCoCo 口径 **`1/74`**）复跑为 domain `1084/1994 → 1083/1920 = 0.5641`（分母 −74、**分子 −1**——那 1 行是类静态字段初始化，由 `FamilyIntraAlgorithmsNeverReadLinksTest` 的 `Class.forName` 触发执行，**故"死代码整类零覆盖"的原记录不准确，真源值是该 `1/74`**），common / infrastructure / application / web 四项未动；**同日随台账 G09 把 67 个显式 `LoggerFactory` 声明全量改写为 `@Slf4j`**（`src/main` 命中归零、`@Slf4j` **62** 个类、5 个零调用死字段直接删除而未加注解）复跑为 application `4439/5443 → 4435/5439 = 0.8154` / web 报告值 `1111/1843 → 1109/1841`——位移的 6 行全是**已覆盖**的 logger 字段初始化行，其中 5 行来自无 `@Slf4j` 替补的死字段类，其余 61 个类因 Lombok 仍生成同一条 `<clinit>` 初始化行而分毫不动（domain 的 7 个类全部有活调用、分母保持 `1920` 即该等价性的实证）；common `0.0638` / domain `0.5641` / infrastructure `0.1624` 三项未动；**同日随台账 G08 的 EX-001 方案 A + D（新增 `family-tree-infrastructure` 的 `ConverterRoundTripTest`：33 组成对形态 / 332 个字段映射双向断言、67 例，零改动落在 `src/main`）复跑为 infrastructure `397/2445 → 1154/2445 = 0.4720`**——分母未动、分子 +757，`infrastructure.converter` 包由「34 类中 27 类零行覆盖」变为 **32 类有行覆盖**（余 `FamilyCountConverter` / `UserCountConverter` 两个投影形态不在矩阵射程，各 `8/0`）、包内 `892/1099`，为四个门禁模块迄今最大单次跃升；common `0.0638` / domain `0.5641` / application `0.8154` 与 web 报告值 `1109/1841` 四项未动；**同日随台账 G26 第三批（残余 3 处 `@Valid` 以 null 容忍约束补齐 + timeline wire 缺省值锚）**复跑为 common `47/737 = 0.0638` / domain `1083/1920 = 0.5641` / infrastructure `1154/2445 = 0.4720` / application `4435/5439 = 0.8154` **四项再次未动**——本轮确有 `src/main` 改动（`common.dto.MyNodeBindDTO.nodeId` 加 `@Positive`、`common.dto.FamilyRelationDTO.endType` 加 `@Size(max = 20)`、web 三处签名加 `@Valid`），但 Bean Validation 约束与 `@Valid` 属编译期注解、不生成可执行行，与 `static final int` 常量和 `@JsonProperty` 标注解同族（见 A11）；web 报告值 `1109/1841 → 1121/1841`（分母未动、分子 +12，全为新用例首次执行三个端点方法体），web 用例 **250 → 255**、测试文件仍 **115**；缺 `@Valid` 的 `@RequestBody` 由 **3 → 0**（45/45，机判口径见台账 §8 G26 行）；五个模块阈值全程未动（infrastructure 实测已达阈值 `0.1167` 的 **4 倍**，抬阈值属构建配置变更须单独提交，见 A11 / G2）；**同日随台账 G06 枚举键批**（(B) 案落地：6 个设置 Map 返回值改枚举键、`PlatformSettingKeyEnum` 新增 `matchingFamilyKey()` 落 `common`、配套 `SettingKeyEnumPairingTest` 4 例）复跑为 common **`47/737 = 0.0638` → `47/738 = 0.0637` → `119/738 = 0.1612`**（阈值 `0.0612`，余量 `+0.0026 → +0.0025 → +0.1000`——该批先给**余量最紧的模块**添了 1 条未覆盖行，再由**只落 `src/test`、零改动 `src/main`** 的配对测试一次性偿还并反超，属 A11 该口径的第二次实测）/ domain `1083/1920 → 1086/1921 = 0.5653` / application `4435/5439 → 4440/5444 = 0.8156`（**分母 +1、分子 +1**——本批收尾时把 `PlatformAdminApplicationService`:437 一条 122 字符的超长行折成两行，按 A11 的 G21 教训，折行会重排 JaCoCo 的行归属；折的是**已覆盖**语句，故同增），infrastructure `1154/2445 = 0.4720` 与 web 报告值 `1121/1841` 两项未动；用例 common **23 → 27**、domain 147 / infrastructure 117 / application 577 / web 258（5 跳过）四项未动＝合计 **1126**；五个模块阈值再次全程未动；**同日随台账 G06 载荷具名化批**（websocket 出站 6 处 `Map.of` / `Map<String, Object>` 改用 `web.websocket.WebSocketFrame` 的具名信封与载荷 `record`，余 `FamilyWebSocketHandshakeInterceptor`:53 的 Spring `HandshakeInterceptor` 强制签名不可改，配套 `WebSocketFrameTest` 6 例——改动与用例**全落只报告的 `family-tree-web`**）复跑为 common `119/738 = 0.1612` / domain `1086/1921 = 0.5653` / infrastructure `1154/2445 = 0.4720` / application `4440/5444 = 0.8156` **四项分毫未动**，web 报告值 `1121/1841 → 1132/1840`（分子 +11 来自新用例首次执行两个 `@EventListener` 与私有 `broadcast`，分母 −1 因原三行 `Map` 组装塌缩为一次信封构造），用例 web **258 → 264**、合计 **1126 → 1132**、测试文件 **117 → 118**、`src/main` Java **538 → 539**、websocket 侧 `Map<String, Object>` **3 → 1** 与 `Map.of(` **4 → 0**；五个阈值第三次全程未动；同日随台账 **G23 A2 常量复用批**（`MAX_PAGE_SIZE` 的 **8 处**类内声明与 application 层 `DEFAULT_PAGE_SIZE` 的 **2 处**类内声明上收 `FamilyTreeConsts`，零行为变更、零增删用例）复跑为 common `119/738 = 0.1612` / domain `1086/1921 = 0.5653` / infrastructure `1154/2445 = 0.4720` / application `4440/5444 = 0.8156` **四项再次分毫未动**（`static final int` 编译期常量在调用点内联，与 G23 收尾批、红线 #2 批同一机制），web 报告值 `1132/1840` 未动，用例合计仍 **1132**、测试文件仍 **118**、`src/main` Java 仍 **539**；五个阈值第四次全程未动；**同日随台账 G17 门禁批**（`checkstyle:check@red-line-check` 绑 `validate` 落地 17 个检查（2026-12-06 随 `UnusedImports` 入表扩为 **18**，见 G2 与台账 §4 G17 残余收敛）、`SettingValueNormalizer.normalize` 的 5 个平铺入参改收新契约接口 `common.enums.SettingKeyDescriptor`、Spotless + google-java-format 经实测否决撤回、[Dockerfile](Dockerfile) 补 `COPY config config`、ci.yml 补失败报告上传）复跑为 common `119/738 = 0.1612` / infrastructure `1154/2445 = 0.4720` / application `4440/5444 = 0.8156` / web 报告值 `1132/1840` **四项分毫未动**，domain `1086/1921 → 1088/1923 = 0.5658`（分子 +2、分母 +2——新增的私有 `normalizeInteger` 两行被既有单测首次执行覆盖，属 A11"改动落在哪个模块就在哪个模块还债"的又一次实测；`SettingKeyDescriptor` 是纯抽象接口、JaCoCo 不成行，故 common 未动），用例合计仍 **1132**、测试文件仍 **118**、`src/main` Java **539 → 540**；五个阈值第五次全程未动；**同日随台账 G32 / G33 批**（G33 把 `FamilyPhoto.validateForCreate()` 的空标题改为归一 `DEFAULT_TITLE`、G32 给 `GlobalExceptionHandler` 补六条客户端异常 handler）复跑为 common `119/738 = 0.1612` / infrastructure `1154/2445 = 0.4720` / application `4440/5444 = 0.8156` **三项分毫未动**，domain `1088/1923 → 1098/1923 = 0.5710`（**分母不变、分子 +10**——归一让 `validateForCreate` 其后三个分支首次被执行并被新单测覆盖，属 A11"只加测试也能还债"的又一次实测；web 报告值 `1132/1840 → 1145/1853`），用例 **1132 → 1144**（domain 147 → 153 来自 `FamilyPhotoTest`、web 264 → 270 来自 `MalformedRequestTest`）、测试文件 **118 → 120**、`src/main` Java **540 未变**（两项零新增主源文件）；五个阈值第六次全程未动；**同日随台账 G33 的 web 派生补充批**（`PhotoController` 新增私有 `resolveTitle`，标题缺省时按上传文件名主干派生，7 例全在既有 `PhotoControllerTest`）复跑为 common `119/738 = 0.1612` / domain `1098/1923 = 0.5710` / infrastructure `1154/2445 = 0.4720` / application `4440/5444 = 0.8156` **四项分毫未动**（改动与用例全落只报告的 `family-tree-web`），web 报告值 `1145/1853 → 1159/1867`（分母 +14＝该私有方法的 14 条可执行行、分子同 +14＝逐行全覆盖），用例 **1144 → 1151**（web 270 → 277）、测试文件仍 **120**、`src/main` Java 仍 **540**；五个阈值第七次全程未动。**该批留一条取证教训**：首轮复跑记的是 web 276 / `1158/1867`——null 原始名用例写作 `new MockMultipartFile("file", null, …)`，而该类把 null 归一成空串，用例全绿却未触达 `PhotoController`:129；夹具改为匿名子类覆写 `getOriginalFilename()` 后该行才转 covered。**新增用例绿灯不等于目标分支被覆盖，分支锚须回查 `jacoco.xml` 的逐行 `ci`**（口径见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §8 G33 补充批留痕 ③）。**2026-12-08 随台账 G11 残余批**（`TimelineEvent → TimelineEventVO` 的转换与「类型 / 年份」组合取数分支自 `TimelineController` 下沉到 `TimelineApplicationService.listEventVOs`；`PhotoController` 上传改传新契约 `common.dto.PhotoCreateDTO`、实体组装落在 `PhotoApplicationService.savePhoto`；配套新建 `TimelineApplicationServiceTest` 6 例与 `PhotoApplicationServiceTest` 两个 savePhoto 用例改用 `ArgumentCaptor`）复跑为 common `119/738 = 0.1612` / domain `1098/1923 = 0.5710` / infrastructure `1154/2445 = 0.4720` **三项分毫未动**（新增的 `PhotoCreateDTO` 是 `final` 字段 + 类级 `@Getter` 只读 POJO，JaCoCo 不成行——A11 该口径第三次实测），application `4440/5444 = 0.8156 → 4476/5467 = 0.8187`（分母 +23＝下沉新增的 `listEventVOs` / `filterByYear` / `toEventVO` 与 `savePhoto` 组装行、分子 +36；逐行 `ci` 已回查该模块 `jacoco.xml`，下沉区段与 `PhotoController.resolveTitle` 均无未覆盖行），web 报告值 `1159/1867 → 1139/1847`（分子分母同 −20＝控制器侧删掉的转换与分支行）；用例 **1151 → 1157**（application 577 → 583）、测试文件 **120 → 121**（application 45 → 46）、`src/main` Java **540 → 541**；五个阈值第八次全程未动；**该「阈值全程未动」连续已于 2026-12-09 结束**——infrastructure / common / domain 三项阈值随台账 G27 残余项按 Part F 单独提交上抬为 `0.45` / `0.15` / `0.55`（application 与 `family-tree-web` 未动），实测与反证见 A11 与附录 A「覆盖率阈值上抬」行。**同日随台账 G16 存量改造评估批**（新增只报告模块的 `LegacyLogicDeleteGuardTest` 3 例，零 `src/main` 改动）复跑为 common `119/738 = 0.1612` / domain `1098/1923 = 0.5710` / infrastructure `1154/2445 = 0.4720` / application `4476/5467 = 0.8187` 与 web 报告值 `1139/1847` **五项分毫未动**；用例 **1157 → 1160**（web 277 → 280）、测试文件 **121 → 122**、`src/main` Java 仍 **541**；`./mvnw -B clean verify` 日志为 `BUILD SUCCESS`（`Total time 03:01`、五处 `All coverage checks have been met`、六处 `You have 0 Checkstyle violations`）——首轮同命令曾因并发 mvn 占住 `family-tree-web/target` 报 `maven-clean-plugin` 删除失败的 `BUILD FAILURE`，与门禁无关，复跑即绿（教训同「长构建的证据新鲜度」）。**同日（2026-12-09）随台账 G16 存量审计列对齐批（V48）**（双侧 160 / 171 条 `ALTER`、34 个 DO 合计新增 57 处 `@TableField`、`MigrationConventionTest` 3 → 4 例与 `MysqlPersistenceIntegrationTest` 5 → 6 例，后者受 `MYSQL_IT_ENABLED` 门控故本地计入跳过）复跑为 common `119/738 = 0.1612` / domain `1098/1923 = 0.5710` / infrastructure `1154/2445 = 0.4720` / application `4476/5467 = 0.8187` 与 web 报告值 `1139/1847` **五项再次分毫未动**——`@TableField` 属编译期注解、不生成可执行行，是 A11「标注解对覆盖率中性」口径的又一次实测；用例 **1160 → 1162**（web 280 → 282，其中 +1 是门控跳过项）、测试文件仍 **122**、`src/main` Java 仍 **541**；`./mvnw -B clean verify` 为 `BUILD SUCCESS`（`Total time 03:11`、五处 `All coverage checks have been met`、六处 `You have 0 Checkstyle violations`）。**该批首轮复跑曾假红**：本地 `family-tree-web/data/family_tree.mv.db` 残留上一版草稿 V48 的校验和，令唯一未覆写 `jdbc:h2:mem` 的 `CrossFamilyLinkProposalPersistenceTest` 5 例因 Flyway checksum mismatch 全部转红（与代码无关，移走该 gitignore 文件即绿，见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 4 节）。**同日（2026-12-09）随台账 G16 逻辑删除启用批（V49）**（双侧各 **9** 条 `ALTER ... ADD COLUMN is_deleted`、9 个 DO 各新增 1 处 `@TableField("is_deleted") private Integer deleted;`、`PlatformInspectionMapper.listAttachedOrphan` 两条 `@Select` 分支补显式 `is_deleted = 0`、`LegacyLogicDeleteGuardTest` 3 → **4** 例并新建 `LogicDeletePersistenceTest` **4** 例）复跑为 common `119/738 = 0.1612` / domain `1098/1923 = 0.5710` / infrastructure `1154/2445 = 0.4720` / application `4476/5467 = 0.8187` 与 web 报告值 `1139/1847` **五项再次分毫未动**——**可变 DO 的新增字段同样对覆盖率中性**：JaCoCo 不收录 Lombok 生成的访问器，`family-tree-infrastructure/target/site/jacoco/jacoco.csv` 里 `FamilyPhotoDO` 等 9 个类均为 `LINE 0/1`（只有 `<init>` 成行），这是 A11 只读 POJO 中性口径在 `@Getter` + `@Setter` 实体上的实测延伸；用例 **1162 → 1167**（web 282 → 287＝护栏 +1 与持久化用例 +4，门控跳过的 `MysqlPersistenceIntegrationTest` 仍占 1）、测试文件 **122 → 123**、`src/main` Java 仍 **541**（双侧迁移是 SQL、不新增主源文件）；`./mvnw -B clean verify` 为 `BUILD SUCCESS`（`Total time 03:21`、五处 `All coverage checks have been met`、六处 `You have 0 Checkstyle violations`）；五个阈值全程未动。**该批同时把本文件多处沿用已久的「11 张唯一键表」订正为真值 17 张唯一键表 / 23 个 `uk_` 索引（其中 12 张同时有删除路径，11 张属"删除后重建同键"复活流、第 12 张 `family_timeline` 有删除路径但唯一键随源实体自增不复用）**，取证命令见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §8。**同日（2026-12-09）随台账 G34 审计填充器批**（用户点名授权「creator/modifier 新增数据时当前登录人id，修改数据时修改 modifier」）把此前记为 **0** 的三项机制改为**1 个 `MetaObjectHandler`（`infrastructure.config.AuditFieldMetaObjectHandler`）/ 34 个 DO 的 68 处 `fill` / 1 个自定义 `ThreadLocal`（`common.util.OperatorContextHolder`）**，操作人绑定落在 web 侧新增的 `OperatorAuditContextFilter`（order 4，Spring Session 包装与会话写闸门之后、拦截器之前），无登录态的写仍为 DB 默认 `sys`，`update(null, wrapper)` 的 17 处 / 9 个仓储实现不经过填充（少报而非错报，缺口清单见 [docs/architecture-decisions.md](docs/architecture-decisions.md) ADR-008）；`src/main` Java **541 → 544**、`@author` **544/544**、用例 **1167 → 1189**、测试文件 **123 → 127**；「清单校验方式」表的 18 行命中数全部复跑为 **0**，机判表行数与「覆盖 11 条红线」计数未动（本批不新增机判行）。覆盖率复跑与余量见 A11 末段与台账 §8 G34 条。**2026-12-22 农历口径批（V50）复跑**：用例 **1189 → 1215**（common 38 / domain 159 / infrastructure 126 / application 593 / web 299，web 含 6 个 MySQL-only 跳过；1215 含 `MigrationConventionTest` 由 4 例增至 5 例）、测试文件 **127 → 128**（新增 `domain.service.DeathAnniversaryDomainServiceTest` 4 例）；覆盖率 common `203/729 = 0.2785`、domain `1139/1940 = 0.5871`、infrastructure `1196/2487 = 0.4809`、application `4518/5509 = 0.8201`、web 报告值 `1155/1863`，五模块 `All coverage checks have been met`，四个门禁阈值全程未动（抬阈值属构建配置变更，须单独提交，见 A11 / G2）——common 与 domain 的上抬来自 `LunarSolarUtil` 扩能与两个领域服务改动均带同批用例，infrastructure 与 application 同理，属 A11"改动落在哪个模块就在哪个模块还债"口径的又一次实测；`MigrationConventionTest` 由 4 例增至 **5 例**，单跑读数见「清单校验方式」表的新表六字段行。**2026-12-23 婚姻双历法批（V51）复跑**：用例 **1215 → 1221**（common 38 / domain 159 / infrastructure 126 / application 598 / web 300，web 含 6 个 MySQL-only 跳过；增量＝`MigrationConventionTest` 由 5 例增至 **6 例**（落 web 模块计数 299 → 300）+ `FamilyRelationApplicationServiceTest` 新增 5 例（落 application 593 → 598）；另两处改动只在既有用例内补断言（`FamilyTreeApplicationServiceTest` / `FamilyTreeDomainServiceDetailTest` 各 +4 行、用例数不变），该批**无新建测试类**）、测试文件仍 **128**；覆盖率 common `203/729 = 0.2785`**分毫未动**（DTO 与 VO 的新字段属只读 POJO 口径，见 A11 该条）、domain `1139/1940 → 1141/1942 = 0.5875`、infrastructure `1196/2487 → 1200/2491 = 0.4817`（**+4/+4 可逐行归因**：`FamilyRelationConverter` 的 `toDomain` / `toDO` 各补 2 行且全部被 `ConverterRoundTripTest` 的反射矩阵执行）、application `4518/5509 → 4535/5527 = 0.8205`、web 报告值 `1155/1863` 未动（该批 web 侧改动只落静态资源），五模块 `All coverage checks have been met` ×5、`You have 0 Checkstyle violations` ×6，四个门禁阈值全程未动（抬阈值属构建配置变更，须单独提交，见 A11 / G2）。
③ 红线命中类（方法体 >50 行 **0 个**（原 23 个，2026-12-04 随台账 G14 体量项三批收敛 22 个：web 批 −2、domain 批 −6、application 批 −14；余 1 个为 `RelationPathDomainService.findShortestPath`（88 行、整类 `1/74` 覆盖的死代码），**2026-12-05 经用户点名授权后随台账 G14 余项整类删除归零**，取证与影响面见台账 §4 G14 余项删除记录）、单行 >120 字符 **0 命中**、弱类型返回值 **0 命中**（2026-12-04 起为含 `<\?` 的全口径正则，见机判表该行告警）、web 越层 import **0 命中**（原 2 文件 / 2 行，2026-12-08 随台账 G11 残余批把两处 `domain.entity` 直引下沉 app 层后归零）、domain 框架注解 0、domain 引 `common.dto` **0 文件**（原 1 个文件：`domain.service.FamilyTreeDomainService` 以 `common.dto.TreeNodeVO` / `NodeDetailVO` 作返回类型，2026-12-04 随台账 G19 改用领域视图对象后归零）、布尔 `is` 前缀 **0 处**、≥6 参业务方法 **0 个**、字段 `@Autowired` **0 处**（原口径只判 `src/main`，2026-12-02 即为 0；测试侧 `web.integration` 的 8 个文件 / 30 处字段注解于 2026-12-05 随台账 G24 改写为 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` + 显式构造器后全仓归零，EX-20261202-003 随之 `revoked`）取证于 2026-12-03，其中布尔 `is` 前缀原为 2 处、2026-12-04 随台账 G07 整改归零；web 越层 import 原为 4 文件 / 9 行、2026-12-04 随台账 G11 整改后 `domain.repository` 直引归零，余 5 行全为 `domain.entity` 直引，其中 `VersionControlController` 的 3 行又随同日台账 G06 首批端点改造收口，现余 2 文件 / 2 行（`PhotoController`:11、`TimelineController`:9，后者行号随同日 G06 第三批新增 VO import 由 :8 下移），该 2 行又于 **2026-12-08 随台账 G11 残余批归零为 0 命中**（`PhotoController` 改传 `common.dto.PhotoCreateDTO`、`TimelineController` 改调 `listEventVOs`，web `src/main` 自此不再 import `domain.entity` / `domain.repository`）；弱类型返回值原为 32 命中 = 29 端点声明 + 3 局部变量、2026-12-04 随台账 G06 首批（`VersionControlController` 七个 `Result<Map<…>>` 端点改具名 VO）收敛为 25 命中 = 22 端点声明 + 3 局部变量，同日随 G06 第二批（`FamilyNodeController` / `FamilyController` 创建与邀请码刷新 / `FamilyRelationController` / `EventController` / `AnniversaryController` / `ForumController.postTopic` 七个端点改具名 VO）收敛为 18 命中 = 15 端点声明 + 3 局部变量，同日随 G06 第三批（`ForumController.uploadImage` / `AvatarController.upload` / `PrivateMessageController.countUnread` / `BiographyController.getBiography` / `InviteController.getInviteLink` / `AiController.status` / `DataExportController.exportData` / `RelationPathController.findPath` / `TimelineController.getTimeline` 九个端点改具名 VO，含三处方法内局部变量随之下架）收敛为 **6 命中 = 6 端点声明 + 0 局部变量**，余 6 个全在 `AuthController`；同日随 G06 末批（`AuthController.config` / `authStatus` / `register` / `login` / `loginBySms` / `me` 六个端点与私有 `establishLoginSession` 一并改具名 VO，登录态响应仅靠 `@JsonProperty("isSystemAdmin")` 保留原 wire 键）归零，Controller 层自此无红线 #17 命中；**但该命令原只列 `Map\|Object`，把 `ResponseEntity<?>` / `Result<?>` 判为合规**——2026-12-04 把 `<\?` 补入机判正则后当场命中 **3 处**（`PhotoController`:155、`AvatarController`:100、`DeathAnniversaryController`:35），同日随台账 G06 通配符补充批把三处收紧为 `ResponseEntity<byte[]>` 与 `Result<List<DeathAnniversaryApplicationService.DeathAnniversaryDTO>>` 后**扩展正则亦为 0**，「Controller 层无红线 #17 命中」自该日起才是全口径结论；单行超长原为 14 文件 / 21 行、≥6 参业务方法原为 23 个，2026-12-04 随台账 G14 参数项整改（新增 `OperatorContextDTO` 复用与嵌套 `record`）分别收敛为 **13 文件 / 20 行** 与 **0 个**，13 文件 / 20 行又随同日 G06 末批删掉 `AuthController` 两处 `data.put("data…Enabled", …)` 超长行收为 **12 文件 / 18 行**，**12 文件 / 18 行**再随同日台账 G21 折行整改（12 个文件逐处折行，不改语句语义与字面量内容）归零为 **0 命中**，方法体 >50 行原仍为 23 个、同日随台账 G14 体量项 web 批（两个 web 控制器抽私有方法）收敛为 **21 个**。三组均与「清单校验方式」表同源同口径（2026-12-09 随台账 G34 批对「清单校验方式」全部 18 行复跑：命中数与上述各批等值、仍为 **0**，且该批未新增机判行）。任一处计数变更（含新增/删除模块文件）时，须同步 §0.1、正文出现处、机判表与整改台账四处，不得只改其一。

### 0.2 COLA 核心原则（按 §0.3 剖面解释）

- 上层依赖下层，禁止反向依赖与跨层调用。
- domain 层纯净：不依赖 app / web / infrastructure，不引用持久化与 Web 框架注解（`@TableName`、`@Select`、`@RestController` 等）；**允许** `@Service` / `@Component` 作为容器装配例外（纯内存领域服务无基础设施耦合，见 ADR-004）。
- 外部服务端口定义在 domain（`XxxGateway`），实现放在 infrastructure（`XxxGatewayImpl`）；数据库端口按 §0.3 用 `Repository` / `RepositoryImpl`。
- app 层只做分发与编排，业务规则落 domain；用例事务单元见 §0.3（现状为 `XxxApplicationService` 方法，拆执行器属条件性升级）。
- DO 不越过基础设施层；转换只在层边界发生。
- 层边界转换由 infrastructure 的转换器完成：**本剖面下新代码沿用 `infrastructure.converter` 的手写 `final` 转换器**（MapStruct 未引入，凭空写 `@Mapper` 即编译失败；引入属 Part F 依赖变更，口径见 D5 / C4 / 附录 A）；现存手写转换器已按 G1 批量登记（[docs/exceptions/](docs/exceptions)）。
- 构造器注入 + 面向接口，全仓禁止字段 `@Autowired`（测试类以 `@TestConstructor` 装配，见红线 #1）。
- 一个用例对应一个事务单元；含 LLM / 外部 IO 的长耗时调用在事务外处理。

### 0.3 项目剖面（单体档例外，规范生效方式）

本仓库是**单实例家族应用**，不是多租户中台。以下 COLA 理想结构按剖面降级为"目标态"，当前形态即合规，无需为此逐条登记例外：

| 议题 | 目标态 | 本仓库现状（合规） | 升级触发条件 |
|---|---|---|---|
| `client` 契约层 | 独立 Maven 模块 | 无 `family-tree-client`，对外契约由 `family-tree-common` 的 `com.mouhin.family.tree.common.dto` / `enums` 承担 | 出现第二个消费方（独立服务、SDK、开放 API 网关）时抽模块 |
| `adapter` 物理层 | 独立 Maven 模块 | 无 `family-tree-adapter`，由 `family-tree-web` 承担（controller / interceptor / filter / websocket） | 出现第二套接入协议（gRPC / 消息消费入口）时抽模块 |
| 仓储端口命名 | 统一 `Gateway` / `GatewayImpl` | **数据库端口用 `Repository` / `RepositoryImpl`**（`domain.repository` + `infrastructure.repository`）；`Gateway` 只留给**外部服务**（如 `AiChatGateway`、短信） | 新代码沿用同表既有命名，不得同表两套并存 |
| 事务边界 | `CmdExe` / `QryExe` 执行器 | app 层 `XxxApplicationService` 方法即事务单元，`@Transactional` 落在此处（见 ADR-005） | 单方法 >8 个协作者或出现分支化用例时拆执行器 |
| 审计字段 | 六字段（含 `gmt_create` / `creator` / `is_deleted`） | **2026-12-09 起**：34 张存量表经 V48 更名为 `gmt_create` / `gmt_modified` 并补 `creator` / `modifier`（DB 默认 `'sys'`；**“无审计填充器故写入侧恒为 `sys`”仅指 V48 当刻**，该形态已于同日随台账 G34 / ADR-008 闭合：现 1 个全局 handler + 34 个 DO 的 `fill`，新写入取当前登录账号 ID，历史行与无登录态写入仍为 `sys`），`is_deleted` 自 V49（2026-12-09，仓库与生产同日落地）起仅在 9 张白名单内容表存在、余 25 张仍无该列；DO 侧 Java 属性名保留 `createTime` / `updateTime`，列名由 57 处 `@TableField` 映射（C1"在映射层处理"分支，见附录 A） | 新表一律六字段；**存量表四列对齐已于 2026-12-09 经点名授权完成，同日随 v105 停机发版在生产执行并复测双侧一致**；`is_deleted` 启用已于同日再经点名授权（"删除标识开始处理，默认值 0"）按 V49 落地于 9 张白名单内容表，仓库与生产同日均已执行（生产侧随 v106 停机发版，`installed_on=2026-12-09 20:21:46`）；`creator` / `modifier` 的取值机制属同日第三次点名授权，落点与缺口见 ADR-008（台账 G34） |
| 逻辑删除 | `is_deleted` + `@TableLogic` | 全局 `logic-delete-field: deleted` 自 V49（2026-12-09，双侧同日落地）起在 **9 张白名单内容表真生效**（`family_photo` / `family_photo_tag` / `family_forum_topic` / `family_forum_reply` / `family_message` / `notification` / `family_anniversary` / `family_event` / `family_memorial_message`），余 25 张存量表仍为物理删除；`@TableLogic` 命中 0 | **存量表**一旦引入逻辑删除，必须由全局 `logic-delete-field: deleted` 统一生效（触发点是 DO 字段名 `deleted`），禁止逐表另加 `@TableLogic`（双份语义）、禁止局部手写 `is_deleted = 0` 条件；**按 C1 新建的表**带 `is_deleted` + DO 字段 `deleted` 属该表单表预期启用，不受本条约束（见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 2 节与 ADR-006）。**该禁令自 2026-12-09 起由机制拦截而非仅靠评审**：`LegacyLogicDeleteGuardTest` 随 `./mvnw verify` 扫全部 `@TableName` 存量 DO，出现 `deleted` 字段且表不在显式白名单（现白名单 **9 张**，与 V49 双侧表集合等集）即红；同批逐表评估结论原为**存量 ALTER 范围 0 张、不立项**，**同日（2026-12-09）经用户点名授权部分推翻**：`gmt_create` / `gmt_modified` / `creator` / `modifier` 四列按 34 张执行（V48），`is_deleted` **该批仍不在范围内**；同日再经点名授权由 V49 按 **9 张白名单内容表**启用（列 `TINYINT UNSIGNED NOT NULL DEFAULT 0` + DO 字段 `deleted` + 双侧同名迁移，无 `@TableLogic`），12 张「有删除路径且含唯一索引」表（11 张复活流 + `family_timeline` 键不复用）与 `family_node` / `family_snapshot` 逐表否决，见 C1；见 C1「存量表口径」与 [docs/architecture-decisions.md](docs/architecture-decisions.md) ADR-006 的同日推翻条 |

- §1 红线中凡涉及上表议题的条款，按本剖面解释；本剖面无覆盖处仍按红线执行。
- 剖面条目**只能放宽命名与物理模块归属，不得放宽安全（#16）、SQL 绑定（#6）、返回值类型（#17）、DO 越界（#12）等正确性红线**。
- 剖面变更须同步改本表与 [docs/architecture-decisions.md](docs/architecture-decisions.md) 对应 ADR，两处不一致以本表为准并立即修 ADR。


---

## 1. 核心红线（MUST，Always-on）

> 以下 17 条为 **MUST**：无需翻分册即须遵守，命中即为缺陷。分册（Part A~G 与 `docs/`）中未列入本节的条款默认是 **SHOULD**，可在 PR 说明理由后不遵循；**MUST 不接受 PR 口头例外，偏离只能按 G1 登记**。
> 来源：《Java 开发手册》v1.5.0 共同底线 + 本仓库历史事故教训（会话写锁、成员实时撤销、CSRF 豁免前缀绕过）+ 附录 A 冲突决策。

1. **构造器注入、面向接口**，禁止字段 `@Autowired`（原口径仅约束"生产代码"：`src/main` 自 2026-12-02 命中 0；测试侧 8 个 `web.integration` 类 / 30 处字段注解已于 **2026-12-05** 改为 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` + `private final` + 显式构造器，全仓命中归零，EX-20261202-003 随之 `revoked`）。
2. **禁止魔法值**；常量全大写下划线，按功能归类维护。
3. **4 空格缩进**，单行 ≤120 **字符**（按 Unicode 码点计，非字节；中文 1 字符 = 3 字节，用 `grep -E '.{121,}'` 度量字节会虚高，机判命令见校验表），UTF-8 + LF 换行。
4. **方法体量**：方法名 ≤50 字符，方法体 ≤50 行，参数 ≤5；参数 >3 封装为 `Cmd` / `Query` / 参数对象；优先纯函数，副作用收敛到基础设施边界。**计数口径**：`record` 声明头与领域事件 `of(...)` 静态工厂属数据载体，不计入"参数 ≤5"违规；`userId` / `username` / `ipAddress` 三元组统一收进 `common.dto.OperatorContextDTO`（web 侧组装），私有辅助结构用嵌套 `record`，不为凑后缀新建空壳类（见 A3 与台账 G14）。
5. **日志统一 Lombok `@Slf4j` + 占位符 `{}`**，声明形态唯一：禁止新增显式 `LoggerFactory.getLogger`（存量 68 → 67 → **0** 已于 2026-12-05 全量收敛，EX-20261202-002 随之 revoked）。**严禁**在日志或响应中回显口令、令牌、密钥、完整手机号。
6. **SQL 参数一律 `#{}`**，禁止把请求入参拼进 SQL；动态列名 / 排序须白名单校验后再拼，禁止裸 `${}`；**禁止 `SELECT *`**。分页 `LIMIT` / `OFFSET` 仅允许由服务端 `int` 计算值派生（见 C4），请求原文不得进入该拼接。
7. **POJO 布尔属性不加 `is` 前缀**；数据库字段用 `is_`，在映射层处理。
8. **线程资源必须通过线程池提供**，使用 `ThreadPoolExecutor` 显式构造并命名线程，禁止 `Executors` 工厂；自定义 `ThreadLocal` 必须在 `finally` 中 `remove()`。（2026-12-03 实测 `src/main` 两处均 0 命中，本条为**预防性红线**：一旦出现 `Executors.` 工厂或未 `remove()` 的 `ThreadLocal` 即命中。）
9. **禁止在 `foreach` 中 `remove` / `add`**，使用 `Iterator` 或 Stream；并发场景加锁。
10. **`switch` 必须有 `default`**，每个 `case` 必须以 `break` / `continue` / `return` 终止或注释说明 fall-through；**Java 21 例外**：枚举 / 密封类型的**穷举式 `switch` 表达式**（`case X ->` 形式，编译器强制分支完备）不再要求补 `default`，强行添加属死分支；语句式 `switch` 与传统 `if` / `else` / `for` / `while` / `do` 仍**必须使用大括号**。
11. **异常必须处理**，禁止空 `catch`；禁止在 `finally` 中使用 `return`。
12. **DO 不越过基础设施层**；转换只在层边界发生，转换器统一放 `infrastructure.converter`（现存手写 `final` 转换器见 EX-20261202-001）。
13. **domain 层保持纯净**：不依赖 app / web / infrastructure，不引用持久化与 Web 框架注解（`@Service` / `@Component` 装配例外，见 §0.2 与 ADR-004）；外部服务端口在 domain 声明 `Gateway`、实现在 infrastructure，数据库端口按 §0.3 用 `Repository` / `RepositoryImpl`。
14. **长耗时外部调用不得置于数据库事务内**：含 LLM / 外部 IO 的用例应在事务外处理或异步化，并在设计文档中说明。
15. **前端实时通信**（涉及推送 / 进度 / 长连接时）：新增通道**默认 SSE**；仅在需要双向低延迟或双工流控时用 WebSocket，轮询仅作兜底。存量 WebSocket 属剖面允许（ADR-007，见 [docs/architecture-decisions.md](docs/architecture-decisions.md)），不得据此新增同类通道。任何新增通道须写明选型理由、退化方案、超时 / 重连策略。
16. **安全底线**：用户请求参数必须校验；敏感数据必须脱敏；状态变更请求必须 CSRF 校验；**任何鉴权豁免前缀（如 `/api/auth/*`）内的端点不得自行推断身份或家族归属，必须实时校验成员关系**（历史事故：`/api/auth/my-node` 绕过 `FamilyStatusInterceptor`）。详见 [docs/security-guideline.md](docs/security-guideline.md)。
17. **接口返回值必须是显式定义的类型**：对外接口（Controller / 开放 API）及层间接口（Service / Repository / Gateway）禁止以 `Object`、`Map` 及其实现类作为返回类型，也禁止 `List<Map<String, Object>>` 等弱类型嵌套；必须返回字段语义明确的 DTO / VO / 领域对象（集合元素同样需为显式类型），Controller 统一包裹 `Result`。

---

## 2. 任务路由（按改动类型查分册）

| 任务类型 | 必查章节 / 分册 |
|---|---|
| 新增或修改字段、SQL、索引、迁移 | Part C + [docs/data-and-migration-guideline.md](docs/data-and-migration-guideline.md)（新表六字段由 `MigrationConventionTest` 随 `verify` 硬拦截，模板见该分册 §一） |
| 新增接口、DTO / VO、参数校验、返回值类型 | 红线 #17 + Part A4 + Part B（声明式校验形态）+ Part D6 / D7 |
| 涉及线程、异步、定时任务 | Part A6 |
| 涉及登录、鉴权、会话、上传、用户输入、短信 | Part B + [docs/security-guideline.md](docs/security-guideline.md) |
| 新增模块、调整依赖 | Part D + Part F + [docs/tech-stack.md](docs/tech-stack.md) |
| 引入第三方库、版本升级 | Part F + [docs/tech-stack.md](docs/tech-stack.md) + 第 G1 节 |
| 架构争议、跨层调用、命名归属 | §0.3 剖面 + Part D1 / D2 + [docs/architecture-decisions.md](docs/architecture-decisions.md) |
| 聚合 / 领域事件 / 领域模型设计 | Part D3 + Part D8 |
| 前端实时通信选型 | 红线 #15 + ADR-007（[docs/architecture-decisions.md](docs/architecture-decisions.md)） |
| 命中已知版本问题（MyBatis-Plus 重载、H2 分页、多方言迁移） | [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) |
| 编写 / 运行测试 | Part A11 + [docs/testing-guideline.md](docs/testing-guideline.md) |
| 命名 / 格式 / 注释等通用规约细目 | **先查本文件 §1 红线与 Part A**；[docs/coding-guideline.md](docs/coding-guideline.md) 只补充本仓库特有形态（POJO Lombok 注解选择、类注释模板、常见反模式反例→正解），二者重叠处以本文件为准 |
| 规范偏差、例外登记、整改进度查询 | 第 G1 节 + [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md)（G01~G34 台账）+ [docs/exceptions/](docs/exceptions) |
| 发布前自检 | 代码生成检查清单 + [docs/code-review-checklist.md](docs/code-review-checklist.md) |
| 规范与代码 / pom 冲突 | 按 §0.1 真源优先级回报修订分册，不得静默按分册执行 |

> 上表路径必须真实存在：新增或重命名分册时同步改本表与 §0.1 分册索引，两处不一致以本表为准。

---

## Part A 基础编码规约

### A1 命名规约

#### A1.1 基本命名

- 命名不能以下划线 `_` 或美元符号 `$` 开头或结尾。
- 严禁拼音与英文混合，更不允许直接使用中文命名。国际通用名称（如 `hangzhou`）可视同英文。
- 杜绝不规范的缩写，避免望文不知义（反例：`AbsClass`、`condi`）。

#### A1.2 风格要求

| 元素 | 风格 | 正例 | 反例 |
|---|---|---|---|
| 类名 | UpperCamelCase | `UserService`、`ChatMessageDTO` | `userService`、`ChatmessageDto` |
| 方法名 / 参数名 / 成员变量 / 局部变量 | lowerCamelCase | `localValue`、`getHttpMessage()` | `LocalValue`、`gethttpmessage()` |
| 常量 | 全大写 + 下划线分隔 | `MAX_STOCK_COUNT` | `maxStockCount` |
| 包名 | 全小写、单数形式 | `<包名前缀>.util` | `<包名前缀>.Utils` |

- 类名例外（保持全大写后缀）：`DO` / `BO` / `DTO` / `VO` / `AO` / `PO` / `UID`。
- 抽象类以 `Abstract` 或 `Base` 开头；异常类以 `Exception` 结尾；测试类以 `Test` 结尾。
- 枚举类名带 `Enum` 后缀，枚举成员全大写下划线分隔（如 `ProcessStatusEnum.SUCCESS`）。

#### A1.3 POJO 布尔属性

- POJO 类中布尔类型变量不要加 `is` 前缀，否则部分框架解析会引起序列化错误。
- 反例：`Boolean isDeleted` → 应改为 `Boolean deleted`。

#### A1.4 接口与实现

- Service / Repository / Gateway 层：接口名不加修饰，实现类用 `Impl` 后缀（数据库端口在 infrastructure 的实现按 §0.3 同用 `Impl` 后缀）。正例：`SmsGatewayImpl` 实现 `SmsGateway`，`FamilyNodeRepositoryImpl` 实现 `FamilyNodeRepository`。
- 形容能力的接口名取形容词：`Translatable`。
- 接口方法不加 `public abstract` 等修饰符，保持简洁。

#### A1.5 各层方法命名

| 操作 | 前缀 |
|---|---|
| 获取单个对象 | `get` |
| 获取多个对象 | `list`（复数结尾，如 `listObjects`） |
| 获取统计值 | `count` |
| 插入 | `save` / `insert` |
| 删除 | `remove` / `delete` |
| 修改 | `update` |

#### A1.6 领域模型命名

- 数据对象：`xxxDO`（xxx 为数据表名）
- 数据传输对象：`xxxDTO`（xxx 为业务领域名称）
- 展示对象：`xxxVO`（xxx 为网页名称）
- 查询对象：`xxxQuery`（超过 2 个参数必须使用 Query 对象，禁止用 `Map` 传输）
- 禁止命名成 `xxxPOJO`。

#### A1.7 领域层命名（COLA domain 层）

| 概念 | 后缀 | 正例 |
|---|---|---|
| 领域实体（Entity） | 直接用业务名词，或后缀 `Entity` | `Person`、`PersonEntity` |
| 值对象（Value Object） | `ValueObject` | `GenerationalValueObject` |
| 聚合根（Aggregate Root） | 直接用业务名词，类注释中标识 | `FamilyTree` |
| 领域服务（Domain Service） | `DomainService` | `GenerationalCalculatorDomainService` |
| 网关接口（Gateway） | `Gateway` | `PersonGateway` |
| 网关实现 | `GatewayImpl` | `PersonGatewayImpl` |
| 用例执行器（Cmd / Qry） | `CmdExe` / `QryExe` | `PersonCreateCmdExe` |
| 工厂（Factory） | `Factory` | `PersonFactory` |
| 领域事件（Domain Event） | `Event`（过去式） | `PersonAddedEvent` |
| 转换器（Converter） | `Converter` / `Assembler` | `PersonConverter` |

> 端口命名结论（本仓库唯一口径，见 §0.3）：**数据库集合的持久化端口用 `Repository` / `RepositoryImpl`**（`domain.repository` 声明、`infrastructure.repository` 实现）；**外部服务与二方能力端口用 `Gateway` / `GatewayImpl`**（如 `AiChatGateway`、短信网关）。新代码不得为同一张表另起第二种后缀；参数与返回值必须是领域对象。

#### A1.8 设计模式命名

- 使用设计模式时在命名中体现：`OrderFactory`、`LoginProxy`、`ResourceObserver`。

#### A1.9 变量命名细节

- 表示类型的名词放在词尾：`startTime`、`workQueue`、`nameList`。
- 避免子父类成员变量同名，避免不同代码块局部变量同名。

### A2 常量定义

- 禁止魔法值：所有常量必须预先定义，不允许直接出现在代码中。
- `long` / `Long` 赋值时使用大写 `L`，不用小写 `l`（避免与数字 `1` 混淆）。
- 按功能归类维护常量，不要用一个常量类维护所有常量。正例：`CacheConsts`、`ConfigConsts`。
- 变量值仅在固定范围内变化时，使用 `enum` 类型定义。
- 常量复用层次：跨应用共享 → 应用内共享 → 子工程内共享 → 包内共享 → 类内共享。

### A3 代码格式

- **缩进**：4 个空格，禁止 tab 字符。
- **大括号**：左大括号前不换行，左大括号后换行，右大括号前换行，右大括号后有 `else` 不换行，终止的右大括号后必须换行；空大括号直接写 `{}`。
- **空格**：
  - 左小括号和字符之间无空格，右小括号和字符之间无空格。
  - `if` / `for` / `while` / `switch` / `do` 等保留字与括号之间加空格。
  - 任何二目、三目运算符左右两边各一个空格。
  - 注释双斜线与注释内容之间有且仅有一个空格。
  - 方法参数逗号后必须加空格。
- **单行字符数**不超过 120 个（按字符而非字节，口径同红线 #3；2026-12-03 实测超标 14 文件 / 21 行，2026-12-04 随台账 G14 参数项整改复跑为 13 文件 / 20 行，同日随台账 G06 末批再收为 12 文件 / 18 行，同日随台账 **G21 折行整改归零（0 命中）**，命令见「清单校验方式」表），超出换行时第二行缩进 4 个空格，运算符和点号与下文一起换行。
- **单方法行数** ≤50 行（红线 #4，MUST；确需超出按 G1 登记而非 PR 口头说明。2026-12-03 实测超标 23 个方法，2026-12-04 随参数项整改复跑仍 **23 个**，同日随台账 G14 体量项 web 批（`TimelineController.getTimeline` 抽私有 `loadEvents`、`RelationPathController.findPath` 抽私有 `buildAdjacency` / `bfsParents` / `tracePath`）收敛为 **21 个**（application 14 / domain 7 / web 0），同日随 domain 批（`FamilyTreeDomainService` 的 `buildTree` / `buildNodeDetail` / `buildSubTree` 抽私有 `buildContext` / `attachBloodSpouses` / `attachSatelliteSpouses` / `attachFormerSpouses` / `collectChildNodes`、`FamilyNodeDomainService.syncDescendantGenerations` 抽 `buildChildAdjacency` / `buildSpouseAdjacency` / `applyDescendantGeneration`、`GenerationRepairDomainService.repair` 抽 `buildAdjacency` / `seedAnchors` / `propagateLevels`、`GedcomGeneratorDomainService.buildFamilyMap` 抽 `attachSpouseFamilies` / `attachChildrenToFamilies`）与 application 批（14 个方法逐个抽私有步骤）收敛为 **1 个**（domain 1 / application 0 / web 0；余量为死代码 `RelationPathDomainService.findShortestPath`，见台账 §4 G14 余项），**2026-12-05 该余项经用户点名授权后整类删除，本指标归零为 0 命中**（删除连带把 `domain.service` 的领域服务由 15 个减为 14 个、显式 `LoggerFactory` 由 68 文件减为 67 文件（该形态其后于同日随台账 G09 全量收敛为 0）、domain 用例由 146 减为 145，见 ADR-004 与台账同一轮记录），命令见「清单校验方式」表）。**2026-12-05 起该指标由 Checkstyle 的 `MethodLength` 随 `validate` 硬拦截**（台账 G17，见 G2 节；规则集与命令块 ② 在 HEAD 上同为 0 命中，互证而非互相替代）。注意两者口径不同：`MethodLength` 由 `countEmpty=false` 忽略空行、按声明块结束计数，而 awk 只认 `    (public|protected|private)…(` 到 `^    \}$` 的形态，结构上看不到续行拼接或其他缩进形态的块——awk 是**下限口径**，门禁为真判据。
- **参数个数** ≤5（红线 #4）：≥6 参声明中 `record` 头与领域事件 `of()` 静态工厂属数据载体、不计违规；**业务方法**须封装为 `Cmd` / `Query` / 参数对象（本仓库复用 `common.dto.OperatorContextDTO` 承接 `userId` / `username` / `ipAddress` 三元组）。2026-12-03 实测业务方法 23 个，2026-12-04 随台账 G14 参数项整改归零，命令见「清单校验方式」表。
- 不同逻辑、不同语义的代码之间插入一个空行分隔，不要插入多个空行。
- IDE 编码设置 UTF-8，换行符使用 Unix 格式（LF）。

### A4 OOP 规约

- **接口返回值类型**：对外接口与层间接口一律返回显式声明的 DTO / VO / 领域对象，禁止 `Object`、`Map`（含 `HashMap` / `Hashtable`）及 `List<Map<...>>` 等弱类型结构；集合元素也必须是具名类型。Controller 统一包裹 `Result<VO>`（见 D6），Gateway 参数与返回值必须是领域对象（见 D3）。确需动态结构的例外按 G1 登记。
- 使用类名（而非对象引用）访问静态变量和静态方法。
- 所有覆写方法必须加 `@Override` 注解。
- 可变参数必须放在参数列表最后，避免使用 `Object` 类型。
- 不允许修改已有接口方法签名；过时接口加 `@Deprecated` 并说明替代方案。
- 不能使用过时的类或方法。
- `equals` 比较：使用常量或确定有值的对象调用 `equals`，推荐使用 `Objects.equals()`。
- 整型包装类之间的值比较，全部使用 `equals`。
- 浮点数等值判断：基本类型不用 `==`，包装类型不用 `equals`，使用误差范围或 `BigDecimal`。
- `BigDecimal` 禁止使用 `new BigDecimal(double)`，使用 `new BigDecimal("0.1")` 或 `BigDecimal.valueOf(0.1)`。
- DO 类属性类型必须与数据库字段类型匹配（`bigint` → `Long`）。
- POJO 类属性必须使用包装数据类型；RPC 方法返回值和参数必须使用包装数据类型；局部变量推荐使用基本数据类型。
- DO / DTO / VO 等 POJO 类不要设定任何属性默认值。
- 构造方法里禁止加入业务逻辑，初始化逻辑放在 `init` 方法中。
- POJO 类必须写 `toString` 方法，继承时加 `super.toString`。
- 禁止 POJO 类中同时存在 `isXxx()` 和 `getXxx()`。
- 循环体内字符串连接使用 `StringBuilder.append`。
- 类内方法顺序：公有 / 保护方法 > 私有方法 > getter / setter。
- setter 中不加业务逻辑，getter / setter 保持纯粹。

### A5 集合处理

- 覆写 `equals` 必须覆写 `hashCode`；Set 存储对象和 Map 键必须同时覆写两者。
- `ArrayList.subList` 不可强转为 `ArrayList`；对原集合的增加 / 删除会导致 `subList` 遍历异常。
- `keySet()` / `values()` / `entrySet()` 返回的集合不可添加元素。
- `Collections.emptyList()` / `singletonList()` 等返回不可变集合，不可修改。
- 集合转数组使用 `toArray(new String[0])`，不用无参 `toArray()`。
- `addAll()` 的输入集合参数必须进行 NPE 判断。
- `Arrays.asList()` 返回的对象不可 `add` / `remove` / `clear`。
- 泛型通配符：`<? extends T>` 不能 `add`，`<? super T>` 不能 `get`（PECS 原则）。
- 禁止在 `foreach` 循环里进行 `remove` / `add`，使用 `Iterator` 方式，并发时加锁。
- `Comparator` 实现必须满足自反性、传递性、一致性。
- 集合初始化时指定初始大小。`HashMap` 初始容量 = (元素个数 / 0.75) + 1。
- 使用 `entrySet` 遍历 Map（JDK8+ 使用 `Map.forEach`），不用 `keySet`。
- 注意 Map K / V 是否允许 `null`：`ConcurrentHashMap` 不允许 `null`。
- 利用 Set 唯一性去重，避免 `List.contains` 遍历。

### A6 并发处理

- 单例对象及其方法必须保证线程安全。
- 创建线程 / 线程池时指定有意义的线程名称。
- 线程资源必须通过线程池提供，不允许自行显式创建线程。
- 线程池不允许使用 `Executors` 创建，必须通过 `ThreadPoolExecutor` 明确参数。
- `SimpleDateFormat` 线程不安全，定义为 `static` 时必须加锁；JDK8+ 推荐使用 `DateTimeFormatter`。
- 必须回收自定义的 `ThreadLocal` 变量，使用 `try-finally` 调用 `remove()`。
- 锁粒度从严：无锁数据结构 > 锁区块 > 锁方法体 > 对象锁 > 类锁。
- 多资源加锁必须保持一致的加锁顺序，避免死锁。
- `lock.lock()` 必须在 `try` 代码块之外，`lock` 与 `try` 之间不能有可能抛异常的代码。
- `tryLock` 方式必须先判断当前线程是否持有锁。
- 并发修改同一记录必须加锁：乐观锁（冲突率 < 20%）或悲观锁（资金相关），乐观锁重试次数 ≥ 3。
- 定时任务使用 `ScheduledExecutorService`，不用 `Timer`。
- 双重检查锁实现延迟初始化时，目标属性声明为 `volatile`。
- `ThreadLocal` 使用 `static` 修饰。

**线程池配置示例**（JDK 内置实现，本仓库未引入 Guava，不得在示例中使用 `ThreadFactoryBuilder`）：

```java
private static final ThreadPoolExecutor FAMILY_ASYNC_EXECUTOR = new ThreadPoolExecutor(
    4,                                     // corePoolSize
    8,                                     // maximumPoolSize
    60L, TimeUnit.SECONDS,                 // keepAliveTime
    new LinkedBlockingQueue<>(1024),       // 有界队列，禁止无界
    runnable -> {
        Thread thread = new Thread(runnable);
        thread.setName("family-tree-async-" + thread.threadId());
        thread.setDaemon(false);
        return thread;
    },
    new ThreadPoolExecutor.CallerRunsPolicy()
);
```

- 需要虚拟线程时用 `Executors.newVirtualThreadPerTaskExecutor()` 仅适用于**无并发上限的短任务**且仍须包成受控门面；批量业务任务仍按上面显式构造，避免失控并发。

### A7 控制语句

- `switch` 块内每个 `case` 必须以 `break` / `continue` / `return` 终止，或注释说明 fall-through；语句式 `switch` 必须有 `default` 且放在最后。**穷举式 `switch` 表达式**（枚举 / 密封类型，配合 `case X ->`）由编译器保证分支完备，**不要求** `default`（见红线 #10 的 Java 21 例外），再补一个 `default` 属死分支。
- `switch` 变量为 `String` 且来自外部参数时，必须先做 `null` 判断（`String` 无穷举完备性，`null` 会直接落空）。
- `if` / `else` / `for` / `while` / `do` 语句中必须使用大括号。
- 高并发场景避免"等于"判断作为中断条件，使用区间判断。
- 表达异常分支时少用 `if-else`，超过 3 层的 `if-else` 使用卫语句、策略模式或状态模式。
- 条件判断中不执行复杂语句，将结果赋值给有意义的布尔变量。
- 不在表达式中插入赋值语句。
- 循环体内考量性能：定义对象、获取连接等操作移至循环体外。
- 避免取反逻辑运算符。
- 接口入参保护：批量操作接口必须限制入参大小。

### A8 注释与 Javadoc

> **策略决策**：公共 / 库级别类应补齐完整 Javadoc；普通 / 内部类为推荐。`@author` / `@date` 可选，鼓励以 Git 提交元数据为主（见附录 A）。

- 类、类属性、类方法注释使用 `/** Javadoc */` 格式，不用 `//`。
- 所有抽象方法必须用 Javadoc 注释，说明功能、参数、返回值、异常。
- 方法内部单行注释在被注释语句上方另起一行，使用 `//`；多行注释使用 `/* */`。
- 所有枚举类型字段必须有注释。
- 聚合根需在类注释中显式标识（`聚合根`）。
- 推荐用中文注释，专有名词保持英文。
- 代码修改时注释同步修改。
- 谨慎注释掉代码，无用代码直接删除。
- 特殊标记格式：
  - `// TODO (作者, 日期, [预计处理时间]) 描述`
  - `// FIXME (作者, 日期, [预计处理时间]) 描述`

### A9 异常处理

- 可通过预检查规避的 `RuntimeException` 不用 `catch` 处理（如 `NullPointerException`、`IndexOutOfBoundsException`）。
- 异常不用于流程控制。
- `catch` 时区分稳定代码和非稳定代码，尽可能区分异常类型。
- 捕获异常必须处理，不能空 `catch`；不想处理则抛给调用者。最外层必须处理异常并转化为用户可理解的内容。
- `try` 块在事务代码中，`catch` 后如需回滚必须手动回滚。
- `finally` 块必须关闭资源对象和流对象（推荐 `try-with-resources`）。
- 禁止在 `finally` 中使用 `return`。
- 捕获异常与抛出异常必须完全匹配，或捕获异常是抛异常的父类。
- RPC / 二方包调用必须使用 `Throwable` 拦截。
- 方法返回值可为 `null`，但必须注释说明；防止 NPE 是调用者的责任。
- 使用 `Optional` 防止 NPE。
- 避免直接 `new RuntimeException()`，使用有业务含义的自定义异常。
- 遵循 DRY 原则，抽取共性校验方法。

**自定义业务异常示例**：

```java
public class BusinessException extends RuntimeException {
    private final String errorCode;

    public BusinessException(String errorCode, String errorMessage) {
        super(errorMessage);
        this.errorCode = errorCode;
    }

    public BusinessException(String errorMessage) {
        this("BIZ_ERROR", errorMessage);
    }
}
```

### A10 日志规约

- **日志声明形态唯一**：类上加 Lombok `@Slf4j`（自动生成字段 `log`），**禁止**再写显式 `LoggerFactory.getLogger` 声明。存量 68 → 67 个文件已于 **2026-12-05 全量收敛为 0**（EX-20261202-002 随之 revoked）；纯字段注入的 `Logger` 变量、子系统集成需自定义 Logger 名等确属例外时，走 G1 的单类 Javadoc 登记，不得静默新增。
- `@Slf4j` 底层仍是 SLF4J 门面，故**不得**直接依赖 Log4j / Logback API。
- 日志文件至少保存 15 天。
- 日志输出使用占位符：`log.debug("Processing trade with id: {} and symbol: {}", id, symbol)`。
- `trace` / `debug` / `info` 级别输出必须进行日志级别开关判断。
- 避免重复打印日志，设置 `additivity=false`。
- 异常日志包含案发现场信息和堆栈信息：`log.error(params + "_" + e.getMessage(), e)`。
- 生产环境禁止输出 `debug` 日志；有选择地输出 `info` 日志。
- `error` 级别只记录系统逻辑出错、异常或重要错误信息。
- 尽量用英文描述日志错误信息。
- **严禁**在日志或响应中回显口令、令牌、密钥等敏感信息。

### A11 单元测试

- 遵循 AIR 原则：Automatic（自动化）、Independent（独立性）、Repeatable（可重复）。
- 全自动执行，非交互式，使用 `assert` 验证，不用 `System.out`。
- 测试用例之间不互相调用，不依赖执行顺序。
- 测试粒度至多是类级别，一般是方法级别。
- 测试代码写在 `src/test/java` 目录下。
- 覆盖率目标：语句覆盖 70%、核心模块（鉴权 / 亲族解析 / 迁移）100%。**覆盖率门禁已是硬门禁，但只覆盖四个模块**：`coverage-check` 执行绑定在 `verify` 阶段（根 [pom.xml](pom.xml)），阈值由模块 pom 覆盖，**2026-12-09 上调后**为 `family-tree-application` `0.7574` / `family-tree-domain` `0.55` / `family-tree-infrastructure` `0.45` / `family-tree-common` `0.15`（上调前 `0.4406` / `0.1167` / `0.0612`，取证 2026-12-04；application 与 web 本轮未动），`family-tree-web` 无覆盖项仍为根 pom 的 `0.00`（只报告）。
- **零余量棘轮的实际后果（写代码前必读）**：四个阈值取自门禁设立当次（2026-12-02）的实测行覆盖率，此后阈值只随单独提交上抬，故当前实测略高于阈值——2026-12-04 台账 G26 第二批后为 common `46/736 = 0.0625`（阈值 `0.0612`，余量 +0.0013）、domain `918/2020 = 0.4545`（+0.0139）、application `4111/5242 = 0.7842`（+0.0268）、infrastructure `393/2441 = 0.1610`（+0.0443）；同日台账 G14 参数项后为 common `47/737 = 0.0638`（+0.0026）、domain `930/2019 = 0.4606`（+0.0200）、application `4136/5281 = 0.7832`（+0.0258）、infrastructure `395/2443 = 0.1617`（+0.0450）；同日台账 G06 首批后为 common `47/737 = 0.0638`（+0.0026，**未变动**，原因见下条「只读 POJO 与 record 中性」）、domain `950/2011 = 0.4724`（+0.0318）、application `4194/5289 = 0.7930`（+0.0356）、infrastructure `395/2443 = 0.1617`（+0.0450）；同日台账 G06 第二批只在 `family-tree-web` 换返回类型、在 `common` 增 5 个只读 VO，四个门禁模块数值未动（web 报告值 `1086/1886 → 1084/1872`）；同日台账 G06 第三批同样只换返回类型、在 `common` 增 9 个只读 VO，四个门禁模块数值仍**分毫未动**（web `1084/1872 → 1075/1848`，删掉的 `Map` 组装行多于新增的 VO 构造行）；同日台账 G06 末批把 `AuthController` 六个登录态端点与私有 `establishLoginSession` 改具名 VO（`common` 再增 5 个只读 VO，web 新增 1 个 2 例的序列化回归），四个门禁模块数值**第三次分毫未动**（web `1075/1848 → 1073/1832`，删掉的 `data.put` 行多于新增断言行）——删掉无测试的弱类型死代码会**同时缩小分母并抬高比率**。**实测值可升可降**：G14 那批纯封装把 application 的分母推高 39 行、分子只增 25 行，比率反而回落 `0.7842 → 0.7832`——仍过阈，但说明**余量会被"无新测试的改动"直接吃掉**。**纯折行也算这种改动（2026-12-04 台账 G21 实测）**：把 12 文件 / 18 行超长语句折到 ≤120 字符、零语义改动，infra 由 `395/2443` 变 `397/2445`（`0.1617 → 0.1624`，语句整体覆盖故分子分母同增）、application 由 `4194/5289` 变 `4197/5294`（`0.7930 → 0.7928`，拆出的行含未覆盖分支、只推分母）、web 报告值 `1073/1832 → 1073/1833`，而 common / domain 因无折行点保持不变，同日随台账 **红线 #2 分页注解默认值** 批（web 侧 24 处 / 12 文件的 `defaultValue = "<数字>"` 上收 `FamilyTreeConsts.DEFAULT_PAGE` / `DEFAULT_PAGE_SIZE` / `TIMELINE_DEFAULT_PAGE_SIZE` / `DEFAULT_REMINDER_DAYS`，并补 1 个缺省分页用例）复跑四模块数值**第五次分毫未动**（注解值与编译期常量不产生可执行行，web 报告值 `1073/1833 → 1077/1833`，+4 行来自新用例首次执行 `NotificationController.list`），同日随台账 **G06 通配符补充批**（`PhotoController` / `AvatarController` 的 `ResponseEntity<?>` 与 `DeathAnniversaryController` 的 `Result<?>` 收紧为显式类型 + 新建 `AvatarControllerTest` 2 例）复跑四模块数值**第六次分毫未动**（web `1077/1833 → 1091/1834`）；同日的台账 G23 收尾（两个 web 控制器补类内 `static final int`）则四模块与 web 数值**第四次分毫未动**——编译期常量在调用点内联、不产生可执行行；同日 **G18**（`websocket.js` 重连指数退避 + 心跳，同文件增 2 例）复跑为**第七次分毫未动**（web `1091/1834 → 1094/1837`，增量全在只报告模块）；**该连续随 Wave 4 的 G28 / G19 两批结束**：G28 把 `AiChatGateway` 端口从 `<T> T chatForEntity(...)` 改为返回领域值对象 `domain.entity.AiEntryDraft`（新增 `AiEntryDraftTest` 3 例，`AiApplicationService` 侧 3 个转换器 + 2 个映射用例）后复跑为 domain `950/2011 → 953/2014`（`0.4724 → 0.4732`）、application `4197/5294 → 4224/5321`（`0.7928 → 0.7938`）；G19 再把 [family-tree-domain/pom.xml](family-tree-domain/pom.xml) 的 `spring-boot-starter` 收窄为 `spring-context` + `slf4j-api`，并以领域视图对象 `domain.entity.FamilyTreeNode` / `FamilyNodeDetail` 替换 `common.dto` VO 返回（`FamilyTreeApplicationService` 新增 4 个私有转换器 + 2 个字段对齐用例）后复跑为 domain `963/2024 = 0.4758`（余量 `+0.0352`）/ application `4291/5383 = 0.7971`（`+0.0397`），common `47/737 = 0.0638`（`+0.0026`）、infrastructure `397/2445 = 0.1624`（`+0.0457`）与 web 报告值 `1094/1837` 两批均未动；同日随台账 **G14 体量项 web 批**（两个 web 控制器抽私有方法、新建 2 类 6 例，零改动落在门禁模块）复跑，G19 后的四模块数值**再次分毫未动**，web 报告值由 `1094/1837` 升到 `1111/1843`（增量全在只报告模块）——**这正是把体量整改优先落 `family-tree-web` 的理由**。该理由兑现后，落在门禁模块的 **domain 批 + application 批**（6 个 domain 方法 + 14 个 application 方法抽私有步骤，配套 2 个新 domain 测试类 14 例与 application 7 例特征化用例）**必然改写四模块数值**：两批合并一次全量 `clean verify` 复跑为 domain `963/2024 → 1084/1994 = 0.5436`（余量 `+0.0352 → +0.1030`，分子因新单测上抬、分母因拆分删掉未覆盖行而缩 30 行）与 application `4291/5383 → 4439/5443 = 0.8155`（`+0.0397 → +0.0581`），common `0.0638` 与 infrastructure `0.1624` 与 web 报告值 `1111/1843` 未动——**拆分本身不保证比率上抬，上抬来自"配套单测覆盖到了原先未测的分支"**。**最省余量的补测是「只加 `src/test`、零改动落 `src/main`」**：2026-12-05 随台账 G08 的 EX-001 方案 D 新增 `family-tree-infrastructure` 的 `ConverterRoundTripTest`（33 组 / 332 个字段映射双向断言，67 例）后，infrastructure 由 `397/2445 = 0.1624` 升至 `1154/2445 = 0.4720`——**分母一字未动**（测试类不计入被测行），分子 +757，另三个门禁模块与 web 报告值全部不变；**2026-12-05 随台账 G06 枚举键批第二次实测同一机制**：该批在 `common` 新增 `PlatformSettingKeyEnum.matchingFamilyKey()`，先把最紧模块推成 `47/737 → 47/738 = 0.0637`（余量只剩 `+0.0025`，且**该分母无法靠 domain / application 的测试偿还**），随后只落 `src/test` 的 `SettingKeyEnumPairingTest`（4 例）把 common 抬到 `119/738 = 0.1612`（余量 `+0.1000`）——**"改动落在哪个模块"决定欠谁的债，补测也必须落在同一个模块**；这与"改 domain / application 必先配套单测"是同一条约束的正向用法。**2026-12-05 随台账 G17 批第三次实测同一机制，这次是正向**：`SettingValueNormalizer.normalize` 的 5 个平铺入参改收 `common.enums.SettingKeyDescriptor`，domain 新增的私有 `normalizeInteger` 两行**被既有单测首次执行**，domain `1086/1921 → 1088/1923 = 0.5658`，而 common 因新契约是纯抽象接口（JaCoCo 不成行，见下条）保持 `119/738 = 0.1612`——**欠哪个模块的债由"改动落在哪个模块"决定，这条对新增行与新增接口同样成立**。**2026-12-09 阈值分批上抬（台账 G27 残余项，按 Part F 单独提交，非功能 PR 夹带）**：infrastructure `0.1167 → 0.45`、common `0.0612 → 0.15`、domain `0.4406 → 0.55`；application 保持 `0.7574`（其实测 `0.8187` 是四模块最高，但相对余量只有 `1.08×`、用例基数最大，本轮不动）、`family-tree-web` 仍继承根 `0.00` 只报告。上调后余量为 common `+0.0112`（可容 **55** 条新增未覆盖行）/ domain `+0.0210`（**73** 条）/ infrastructure `+0.0220`（**119** 条）/ application `+0.0613`（**442** 条），G2 阶梯的 `0.55` 档在 domain 达成。**非空转已反证**：`./mvnw -o -B -pl family-tree-domain jacoco:check@coverage-check -Djacoco.minimum.line-coverage=0.99` 输出 `Rule violated ... expected minimum is 0.99` + BUILD FAILURE，去掉该覆盖参数即回绿。**余量以最紧的 common 为准，不得当成可用预算**：在 common / domain / application 中新增未被测试覆盖的行会直接吃掉余量并让 `./mvnw verify` 失败，删除被覆盖的行同样失败。改这三个模块的代码须配套单测，或按 Part F 单独提交阈值调整；不得在功能 PR 里顺手改阈值。**2026-12-09 随台账 G34 审计填充器批**（3 个新主源类 + 4 个新测试类 21 例 + `WebMvcConfigTest` 新增 1 条装配断言 + 存量 34 个 DO 加 68 处 `@TableField(fill = …)`）复跑为 common `119/738 → 128/747 = 0.1714`（余量 `+0.0112 → +0.0214`，可容新增未覆盖行由 **55** 条增至 **106** 条——该模块新落的 `OperatorContextHolder` 9 行由自身 4 例单测逐行覆盖）、infrastructure `1154/2445 → 1175/2466 = 0.4765`（余量 `+0.0220 → +0.0265`，可容 **119 → 145** 条；handler 的 21 行由 7 例覆盖）、domain `1098/1923 = 0.5710` 与 application `4476/5467 = 0.8187` **两项未动**（该批零改动落这两模块），web 报告值 `1139/1847 → 1155/1863`（过滤器 5 例 + 装配断言 + 持久化填充 5 例全在 web）；用例 **1167 → 1189**（common 27 → 31 / infrastructure 117 → 124 / web 287 → 298，domain 153 与 application 583 未动）、测试文件 **123 → 127**、`src/main` Java **541 → 544**、`@author` **544/544**；`./mvnw -B clean verify` 为 `BUILD SUCCESS`（`Total time 09:09`、五处 `All coverage checks have been met`、六处 `You have 0 Checkstyle violations`）；五个阈值全程未动。**该批对 A11 的两点印证**：① 34 个 DO 的 68 处 `fill` 属编译期标注解，不改任何模块分母（“标注解对覆盖率中性”第四次实测）；② `src/main` 新增行落在 common / infrastructure 两个门禁模块，欠的债只能在同模块用单测偿还——本批的 handler 与 holder 各由其本模块测试覆盖，故两模块的比率同时上抬而非回落。
- **可变 DO 的新增字段对覆盖率亦中性（2026-12-09 随 V49 实测）**：JaCoCo 不收录 Lombok 生成的 getter / setter，`family-tree-infrastructure` 的 34 个 `@TableName` DO 在 `jacoco.csv` 中每类仅 `<init>` 成 1 行（如 `FamilyPhotoDO` = `LINE 0/1`），故给存量 DO 加字段（V49 的 9 处 `deleted`）不改分母也不改分子——与下一条同源，只是把口径从只读 POJO 扩到 `@Getter` + `@Setter` 实体。复核：`grep -E ",(FamilyPhotoDO|NotificationDO)," family-tree-infrastructure/target/site/jacoco/jacoco.csv`。
- **只读 POJO 与 `record` 对覆盖率中性（2026-12-04 实测）**：`final` 字段 + 类级 `@Getter`（无 setter）的响应侧 DTO/VO，以及无行为的嵌套 `record`，在 `family-tree-common/target/site/jacoco/jacoco.csv` 中**根本不成行**——实测 G06 首批新增 7 个这类 VO 后 common 仍是 `47/737`，第二批再增 5 个（`NodeCreateVO` / `FamilyCreateVO` / `RelationCreateVO` / `CreatedIdVO` / `InviteCodeVO`）后仍 `47/737`，第三批增 9 个（`UploadResultVO` / `UnreadCountVO` / `BiographyVO` / `InviteLinkVO` / `AiStatusVO` / `DataExportVO` / `TimelineEventVO` / `RelationPathVO` / `RelationPathStepVO`）后**仍是 `47/737`**，末批增 5 个（`AuthConfigVO` / `AuthStatusVO` / `AuthRegisterVO` / `LoginSessionVO` / `CurrentUserVO`，后两者带 `@JsonProperty("isSystemAdmin")` 键名映射注解）后**依旧 `47/737`**——标注解不产生可执行行；**纯抽象接口（无 `default` 方法体）同理不成行**——2026-12-05 随台账 G17 新增 `common.enums.SettingKeyDescriptor` 后 common 仍是 `119/738`，故接口化重构对覆盖率中性；`OperatorContextDTO` 与 `VersionControlDomainService.VersionDiff` 亦无 CSV 行。产生未覆盖行的是 **`@Getter` + `@Setter` 可变 POJO**（如 `OperationLogQuery`、`MyNodeBindDTO`，各计 1 行）与含逻辑的方法。故新增只读响应 VO 无需为覆盖率配套单测，但**新增可变态 POJO 仍须配套**；复核命令：`grep -c -E "VersionHistoryVO|SnapshotVO" family-tree-common/target/site/jacoco/jacoco.csv`（输出 0 即中性）。
- **Bean Validation 约束与 `@Valid` 对覆盖率同样中性，但必须配套 wire 用例（2026-12-05 实测）**：`MyNodeBindDTO.nodeId` 加 `@Positive`、`FamilyRelationDTO.endType` 加 `@Size(max = 20)` 后 common 仍是 `47/737`，三处签名补 `@Valid` 后 web 报告值分母未动——二者都是编译期注解，不生成可执行行。但**中性不等于不需要测**：`@Valid` 只在 Spring 参数解析链上生效，直接调用 Controller 方法签名的单测会把约束全部绕过（假绿），故校验类改动须用 `MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler())` 断 HTTP 状态码与 `jsonPath`，并配 `verifyNoInteractions` 证明请求未抵达 app 层；加约束时还须补一条"合法缺省形态仍通过"的正向例（`@Positive` / `@Size` 对 `null` 放行，这正是 PUT 部分更新与"空值即解绑"语义不被打断的前提）。范式见 `web.controller.user.RequestBodyValidationTest`，口径见 [docs/testing-guideline.md](docs/testing-guideline.md) §4 末两条与 §7 的 G26 第三批复跑记录。
- 抬阈值属构建配置变更，需单独提交；**2026-12-09 已完成一次上抬**（infrastructure `0.45` / common `0.15` / domain `0.55`，application 与 web 未动，实测与反证见上一条与台账 G27 残余节）。G2 的 0.40 → 0.55 → 0.70 阶梯在 application / domain 两模块**已提前达成**，剩余缺口在 common（阈值 `0.15`、实测 `0.1612`）与 web（无阈值）。详见 [docs/testing-guideline.md](docs/testing-guideline.md)。
- 遵循 BCDE 原则：Border（边界值）、Correct（正确输入）、Design（结合设计）、Error（错误输入）。
- 数据库相关测试使用程序插入数据，设定自动回滚机制。
- 高风险变更需配套负向用例与回归对照。

### A12 其它重要规约

- 正则表达式利用预编译功能，不在方法体内定义 `Pattern`。
- 使用 `System.currentTimeMillis()` 获取毫秒数，不用 `new Date().getTime()`。
- 日期格式化年份用小写 `y`（`yyyy-MM-dd HH:mm:ss`），JDK8+ 推荐 `DateTimeFormatter`。
- 任何数据结构的构造或初始化都应指定大小，避免无限增长。
- 及时清理不再使用的代码段或配置信息。
- **未使用的 import 自 2026-12-06 起由 Checkstyle `UnusedImports` 随 `validate` 硬拦截**（`src/main` 命中由 7 处收敛为 0，见 G2 与台账 §4 G17 残余收敛）；`processJavadoc=true`，仅在 Javadoc `{@link}` 中引用的类型算已使用。
- 不要在视图模板中加入复杂逻辑。
- `Math.random()` 返回 `double`（0 ≤ x < 1），获取整数随机数用 `Random.nextInt()` / `nextLong()`。

---

## Part B 安全规约

- 用户个人页面 / 功能必须进行权限控制校验（水平权限 + 垂直权限）。
- 用户敏感数据必须脱敏展示（如手机号 `137****0969`）。
- SQL 参数严格使用参数绑定（`#{}`），禁止字符串拼接 SQL。
- 用户请求参数必须做有效性验证（防 SQL 注入、ReDoS、内存溢出等）。
- 参数校验的**声明式形态为默认**：`@RequestBody` 端点一律带 `@Valid`，请求 DTO 按列宽与业务边界加 Bean Validation 约束（现仓 45 / 45 全覆盖，见台账 G26）；约束取值须区分两类——「静默失效型」（无约束即无任何校验，如 `endType` 超长会落进 MySQL 1406 变 500）必须补，「null 容忍型」（`@Positive` / `@Size` 对 `null` 放行）用于 PUT 部分更新与"空值即解绑"语义，**禁止为此类字段加 `@NotNull`**；`@RequestParam` 的分页 / 数量默认值走 `FamilyTreeConsts` 常量，不得写字面量也不得借全局常量改值（wire 口径见 A3 与台账 G23 / G26）。
- 禁止向 HTML 输出未经安全过滤或转义的用户数据。
- 表单 / AJAX 提交必须执行 CSRF 安全验证。
- 短信 / 邮件 / 支付等平台资源必须实现防重放机制（数量限制、疲劳度控制、验证码）。
- 用户生成内容必须实现防刷和违禁词过滤。
- 涉及鉴权、令牌、口令、上传 / 解析、对外响应的改动，须查阅 `docs/security-guideline.md` 并做高风险确认。

---

## Part C 数据层规约

### C1 建表规约

- 是 / 否字段使用 `is_xxx`（`unsigned tinyint`，1 是 0 否），POJO 中映射时去掉 `is` 前缀；逻辑删除字段统一命名为 `is_deleted`（见下方基础字段）。
- 表名、字段名只用小写字母和数字，禁止数字开头，禁止两个下划线中间只有数字。
- 表名不用复数名词。
- 禁用保留字（`desc`、`range`、`match`、`delayed` 等）。
- 索引命名：主键 `pk_字段名`、唯一索引 `uk_字段名`、普通索引 `idx_字段名`。
- 小数类型用 `decimal`，禁止 `float` / `double`。
- 等长字符串用 `char`；`varchar` 不超过 5000，超过用 `text` 独立表。
- **新表必备基础字段（6 个）**：华山版基线三字段 + 本规范扩展三字段（仅约束**新建表**，存量表见下方过渡口径）。
  - `id`：必为主键，类型 `bigint unsigned`，单表时自增、步长为 1；本仓库为单实例，不使用分布式 ID。
  - `gmt_create`：类型 `datetime`，"现在时"表示主动创建，记录插入时间。
  - `gmt_modified`：类型 `datetime`，"过去分词"表示被动更新，记录最后更新时间；更新记录时必须同步维护（见 C4）。
  - `creator`：创建人标识，类型 `varchar(64)`（存 `sys_user` 账号 ID）；与 `gmt_create` 同时写入，插入后不得修改。
  - `modifier`：最后修改人标识，类型 `varchar(64)`；与 `gmt_modified` 同时刷新，每次记录变更都必须更新（见 C4）。
  - `is_deleted`：逻辑删除标记，类型 `unsigned tinyint`，1 表示删除、0 表示未删除（华山版正例）；POJO 中映射为 `deleted`，不加 `is` 前缀（见红线 #7）。**该映射名正是全局 `logic-delete-field: deleted` 的触发名**：新表 DO 写字段 `deleted` + `@TableField("is_deleted")` 即**预期**启用该表逻辑删除，无需 `@TableLogic`；故列必须 `NOT NULL DEFAULT 0`，否则历史行会被 `deleted = 0` 过滤成"查不到"（口径见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 2 节）。
- **六字段自 2026-12-05 起为硬门禁，不再只靠评审**（台账 G16 机制批）：[family-tree-web/src/test/.../integration/MigrationConventionTest.java](family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MigrationConventionTest.java) 随 `./mvnw verify` 扫 `classpath:db/migration/{h2,mysql}/*.sql`，对**版本号 > 47** 的每个 `CREATE TABLE` 断言六列齐备，并断言双方言脚本名互为等集、版本号不重复；基线号由常量 `SIX_FIELD_BASELINE_VERSION = 47` 冻结，**新增迁移无需改该测试**，把边界抬到自己的版本号即属规避红线。可直接照抄的两侧 DDL 模板与 DO 映射片段在 [docs/data-and-migration-guideline.md](docs/data-and-migration-guideline.md) §一。
- **存量表口径（2026-12-09 起四列已对齐；`is_deleted` 同日按 V49 启用在 9 张白名单内容表、生产侧已于同日 20:21:46 CST 随 v106 停机发版执行并复测；V48 已于同日 15:39:27 CST 随 v105 停机发版在生产执行并复测双侧一致，勿在功能 PR 中夹带任何后续改动）**：存量表**建表口径**经现网只读枚举核验为 **34 张业务表**（生产库另有 `flyway_schema_history`，共 35；与仓库迁移集逐名等集，仅 `sys_user` 已由 V39 改名 `account`——见 §0.1"存量表计数的现网核验"与该段下条"该计数不是改造范围"）。本条各项禁令按表逐张适用。
  - 存量时间列**已由 V48（2026-12-09，经点名授权）更名为 `gmt_create` / `gmt_modified`**（34 张 `create_time` 全改、23 张 `update_time` 全改、余 11 张纯追加表按 C4 补 `gmt_modified` 并收紧为 `NOT NULL DEFAULT CURRENT_TIMESTAMP`），"同义过渡字段"口径自该日起作废；**此后禁止在任何功能 PR 中夹带改名 / 加列 / 类型对齐**，此类改动一律需单独提案与点名授权。**现网列级核验（2026-12-09 直连只读枚举，命令见台账 §8）**：34 张业务表 `create_time` 命中 **34**、`update_time` **23**，而 `gmt_create` / `gmt_modified` / `creator` / `modifier` / `is_deleted` 命中**均为 0**——即本条六个基础字段在线上表侧的齐备数为 **0 / 35**（含 `flyway_schema_history`；`id` 命中 34，该第三方表无 `id`）。仓库两侧各 47 支迁移脚本（V48 之前）同样无一处该五列（`creator` 字面命中 22 处全为业务列 `creator_id` / `creator_name`），两侧口径一致、无漂移。**该组 34 / 23 与"五列各 0、齐备数 0 / 35"是 V48 执行前（生产顶版 47）的快照真值，不得再当作现网现值引用**：V48 于同日 15:39:27 CST 随 v105 停机发版在生产执行后，现网复测为 `gmt_create` / `gmt_modified` / `creator` / `modifier` 各命中 **34** 张、`create_time` / `update_time` 与 `is_deleted` 命中 **0**、四列齐备表 **34 / 34**、`creator` 与 `modifier` 均为 `NOT NULL DEFAULT 'sys'`（各 34 / 34），且 `family.creator` 已由既有领域列 `creator_id` 回填（id 1/2/3 → creator 1/2/3）；仓库侧同为各 34 张、`is_deleted` 仍 0，两侧脚本各 48 支等集——**双侧自该刻起一致**（该组 48 / 0 为 15:39 时刻快照，同日 20:21:46 CST V49 执行后两侧同为各 49 支、`is_deleted` 9 张）。复核命令见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §8。
  - 存量表的 `creator` / `modifier` 列**已随 V48 补上**；**“无操作人真源”只在 V48 当刻成立**——当时全仓 0 个 `MetaObjectHandler` / `FieldFill` / 自定义 `ThreadLocal`，两列由 DB 默认值 `'sys'` 填充（用户选定的出厂值）。**该形态已于同日随台账 G34 / ADR-008 闭合**：现 1 个全局 handler + 34 个 DO 的 68 处 `fill`，插入写当前登录账号 ID、有登录态的更新覆盖 `modifier`；V48 之前的历史行、无登录态的写（定时任务 / WebSocket / 登录请求自身）与 `update(null, wrapper)` 的 17 处仍为旧值或 `sys`，故**这两列不构成完整审计真源**——行级"谁改的"没有真源，操作人审计的真源仍是 `operation_log`（`family_id` + 操作人 + 时间 + 动作）；仅 `family` / `family_snapshot` 两张由既有领域列 `creator_id` 回填。填充器落地后，历史行仍不得当审计结论使用，也不得再为其另加操作人列；新表若同时需要行级审计与操作日志，须在 ADR 中说明理由。**此处的“无真源”仅指 V48 当刻无全局填充机制（0 个 `MetaObjectHandler` / `FieldFill`，该形态已于同日随台账 G34 闭合）**，不等于库中无任何操作人列——现网另有 **8 张表**自带业务语义的操作人列：`creator_id`（`family` / `family_snapshot`）、`creator_name`（`family_snapshot`）、`operator_id`（`family_node_history` / `family_node_link_proposal_event` / `family_relation_history`）、`operator_name`（`family_node_history` / `family_relation_history`）、`confirmed_by`（`family_node_link`）、`reviewed_by`（`family_node_link_proposal`）；它们是"谁创建 / 谁确认 / 谁审核"的**领域字段**，不参与 C1 通用审计列的语义，故不构成"加 `creator` / `modifier` 有现成真源可回填"的反证。`operation_log` 现网列实测为 `user_id` / `username` / `family_id` / `operation_type` / `operation_desc` / `target_type` / `target_id` / `ip_address` / `create_time`（无 `update_time`，纯追加）。
  - `is_deleted` 自 V49（2026-12-09，仓库与生产同日落地）起仅在下列 9 张白名单内容表启用（该 9 张的删除经 UPDATE 完成），余 25 张存量表未启用、删除仍为物理删除并由应用层保证引用完整性；一旦引入逻辑删除，必须由**全局** `logic-delete-field: deleted` 统一生效（见 §0.3 与 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 2 节），禁止在 SQL 里散落 `is_deleted = 0`，也禁止逐表另加 `@TableLogic`（该注解现命中 0，全局配置已接管，再加属双份语义）。给存量表补 `deleted` 列 / DO 字段会让该表查询语义当场改变，属需点名授权的破坏性迁移（见 [docs/architecture-decisions.md](docs/architecture-decisions.md) ADR-006）；此禁令**不适用**于按本条新建的表——新表出现 DO 字段 `deleted` 是预期启用。**存量侧的静默启用自 2026-12-09 起由 [LegacyLogicDeleteGuardTest](family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/LegacyLogicDeleteGuardTest.java)（4 例）随 `./mvnw verify` 硬拦截**（台账 G16 评估批）：① 无白名单存量 DO 不得出现 `deleted` 字段；② 白名单表必须在 h2 / mysql 两侧各有 `is_deleted` 的 ALTER 迁移，且两侧表集合与白名单等集；③ 白名单表的 DO 必须声明 `deleted` 字段（反向拦截"只加列不加字段"的半套形态）；④ 探针类反证两个检测器均非恒真；DO 计数常量 `TABLE_BOUND_DATA_OBJECT_COUNT = 34` 作扫描下界防空转。**同批逐表判定的原结论是存量 ALTER 不立项（范围 0 张），同日经用户点名授权部分推翻（四列 34 张执行；`is_deleted` 当时仍判不纳入，同日再经点名授权由 V49 按 9 张白名单表纳入，见下条）**——34 表现网全在用（无闲置表可剔除），但 **V48 当刻**的 `creator` / `modifier` 无操作人真源（当时全仓 0 个 `MetaObjectHandler` / `FieldFill` / 自定义 `ThreadLocal`，该三项已于同日随台账 G34 闭合为 1 / 34 个文件 / 1，见上一条与本文件 §0.1；而写路径有 **94** 处真实 `@Transactional` 用例（应用层该串命中 120，须扣除 26 条 `@TransactionalEventListener`，口径同台账 §8）与 **84** 个 `domain.repository` 写方法声明均不收操作人），`is_deleted` 与「有删除路径且含唯一索引」表的**「删除后重建同键」复活流**直接冲突（现网只读枚举实测为 **17 张唯一键表 / 23 个 `uk_` 索引**，其中 **12 张有删除路径**（11 张属该复活流，`family_timeline` 的 `uk_timeline_source_event` 随源实体自增不复用）；原记"11 张唯一键表"系与"11 张无删除路径表"数字巧合误抄，2026-12-09 订正；`role_menu` 属每次保存必删必重灌），且 11 张缺 `update_time` 的表中 10 张为纯追加写入（唯一例外 `family_private_message.markRead`，属独立的 C4 时间列缺口）；归档类需求按条件 ⑦ 走显式 `status` 枚举（范式 V34），证据与复核见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) G16 与 [docs/architecture-decisions.md](docs/architecture-decisions.md) ADR-006。
  - **V49 逻辑删除启用批（2026-12-09 同日经点名授权"删除标识开始处理，默认值 0"落地，双侧同日执行）**：范围＝**9 张内容表**（`family_photo`、`family_photo_tag`、`family_forum_topic`、`family_forum_reply`、`family_message`、`notification`、`family_anniversary`、`family_event`、`family_memorial_message`），mysql 侧 `TINYINT UNSIGNED NOT NULL DEFAULT 0`（h2 无 `UNSIGNED` / `COMMENT` 故用 `TINYINT NOT NULL DEFAULT 0`），DO 侧新增 9 处 `@TableField("is_deleted") private Integer deleted;`——**字段名 `deleted` 即全局 `logic-delete-field` 的触发点，故该 9 张表的 `deleteById` / `delete(wrapper)` 当场由 DELETE 改写为 UPDATE 且查询自动追加 `is_deleted = 0`，不需也不得加 `@TableLogic`**。逐表排除依据（`information_schema` 只读枚举 + 调用点取证）：① **12 张「有删除路径 + 含唯一索引」**表不纳入（其中 11 张属「删除后重建同键」复活流——软删行仍占唯一键，重建同键当场 1062；第 12 张 `family_timeline` 有删除路径（`TimelineApplicationService.removeEvent` → `TimelineEventRepositoryImpl.removeById`）但 `uk_timeline_source_event` 的 `source_id` 仅在源实体删除时随之清理、自增 ID 不复用，软删无冲突亦无审计收益，属可再生派生数据；表清单：`account`、`family_relation`、`family_user_node`、`family_node_link`、`family_member`、`family_generation`、`family_timeline`、`family_message_like`、`family_setting`、`platform_setting`、`family_event_signup`、`role_menu`）；② **11 张无删除路径**的表纳入无收益（`family`、`menu`、`role`、`operation_log`、三张 `*_history`、两张 proposal 子表、`family_offering`、`family_private_message`）；③ `family_node` 单独否决——其级联的 `family_relation` / `family_user_node` 仍物理删除，软删节点无法复原，且裸 SQL JOIN 面最大；④ `family_snapshot` 单独否决——快照删除属 PII 销毁意图，须物理删除。**裸 SQL 旁路已闭合**：MyBatis-Plus 不改写 `@Select`，故 [PlatformInspectionMapper](family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/mapper/PlatformInspectionMapper.java) 的 `listAttachedOrphan` 两条分支补显式 `p.is_deleted = 0` / `fr.is_deleted = 0`；全仓 `src/main` 无 XML mapper、无 `DELETE FROM` 字面（14 处 `@Delete` 命中全为 `@DeleteMapping` HTTP 动词）。行为回归由 [LogicDeletePersistenceTest](family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/LogicDeletePersistenceTest.java)（4 例）与 `LegacyLogicDeleteGuardTest`（4 例）锁定。**生产执行属破坏性迁移，已于同日经点名授权随 v106 完成**：按 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md) §11.3 走 §6 停机路线，停机 20:20:53–20:22:41 CST＝1m48s，V49 `installed_on=2026-12-09 20:21:46`、`success=1`，发版前备份与回滚口径见 [deploy/ecs/RELEASE-LOG.md](deploy/ecs/RELEASE-LOG.md) v106 条。
  - **V50 农历口径批（2026-12-22 双侧同日提交，随用户点名授权"处理批1批2批3 同时时间线，生日提醒相关的功能都按照农历排序"落地）**：范围＝**2 张表各 1 列**（`family_node.death_calendar`、`family_anniversary.anniversary_calendar`，取 1阳历 2阴历、NULL 未记录，与 V38 的 `birth_calendar` 同口径），mysql 侧带 `COMMENT`、h2 侧按 §三方言差异去列注释。**刻意不建 `lunar_month` / `lunar_day` / `lunar_leap` 结构化列**——农历月日恒可由阳历真值经 `cn.6tail:lunar` 换算表推出（与前端 lunar-javascript 同版本同表），加列即多写一份可漂移副本、须另配护栏；**亦不加索引**（三值列选择性过低，现网 `family_node` 246 行、`family_anniversary` 不超过 78 行，判据同 V49）。纯追加列、不改任何既有列的写入语义，故**不占停机窗口**、无需反向件（`DROP COLUMN` 即逆操作且现网无依赖该列的写入路径）；历史行无需回填即自洽——NULL 一律按阳历同月同日重复。护栏＝`MigrationConventionTest` 第 5 例（双侧列集合与表集合等值）+ `ConverterRoundTripTest` 的反射字段矩阵（新增 DO 字段自动纳入双向断言）。行为面裁决见 [docs/architecture-decisions.md](docs/architecture-decisions.md) ADR-009。
  - **V51 婚姻双历法批（2026-12-23 双侧同日提交，随用户点名授权"婚姻设置里面也需要保留阴历和阳历，填写的时候可以选择阴历还是阳历，基于选择和填写的计算对应的阴历／阳历"落地）**：范围＝**1 张表 2 列**（`family_relation.marriage_calendar`、`family_relation.divorce_calendar`，取 1阳历 2阴历、NULL 未记录，与 V38 的 `birth_calendar`、V50 的两列同一口径），mysql 侧带 `COMMENT`、h2 侧按 §三方言差异去列注释。**刻意不落 `lunar_marriage_date` / `lunar_divorce_date`**——该表从未存过农历文本，农历串恒可由阳历真值经 `LunarSolarUtil` 推出（与 V50 同论）。**亦不加索引**（三值列选择性过低，现网 `family_relation` 236 行，判据同 V49 / V50）。纯追加列、不改任何既有列的写入语义，故**不占停机窗口**、无需反向件；**已随同日 21:40:54 CST 的 v110 蓝绿零停机发版由起槽（绿槽 8092）自动执行**，复测 `schema_top=51 / rows=51 / success=51`。**写入侧口径（`FamilyRelationApplicationService`）**：`newRelation` 先 `BirthCalendarEnum.validateCode` 再按"有阳历真值才落口径"取值（`dto.getMarriageDate() != null ? dto.getMarriageCalendar() : null`，故无日期即无孤儿口径）；`applyEditableFields` 仅在请求传入日期非 null 时同写口径，且口径为 null 时**保留原值**（增量回填语义，不接受"清空口径"这一独立动作）。护栏＝`MigrationConventionTest` 第 6 例 `relationCalendarColumnsAlignAcrossBothDialects`（双侧列集合与表集合等值）+ `FamilyRelationApplicationServiceTest` 新增 5 例（有日期落口径、无日期不落孤儿口径、非法码拒绝更新、未带口径保留原值、日期与口径同写覆盖）+ 前端 `modal-node.js` 的 `FT.birthCalendar.buildField` / `buildDatePayload` 复用配偶关系弹窗。行为面裁决见 [docs/architecture-decisions.md](docs/architecture-decisions.md) ADR-009。
  - **现网列级类型偏差清单（2026-12-09 只读枚举取证）**：C1 的 `bigint unsigned` / `datetime` / `NOT NULL DEFAULT 0` 等类型要求**仅约束新建表**，以下存量偏差不得在功能 PR 中顺手对齐——`family_message_like` 与 `notification` 的主键 `id` 为 **signed `bigint`**（余 32 张为 `bigint unsigned`）；`family_message_like` 与 `family_offering` 的时间列共 **4 个**为 **`timestamp`** 而非 `datetime`（V48 前为 3 个：两张表的 `create_time` 加 `family_offering` 的 `update_time`；第 4 个是 V48 给 `family_message_like` 新补的 `gmt_modified`，按该表既有类型取 `TIMESTAMP` 而非本批其余 10 张所用的 `DATETIME`，属该表的类型对齐刻意延后）；`create_time` 有 **15 / 34** 张可空、`update_time` 有 **13 / 23** 张可空——**原记 10 / 23 为错**：迁移前整库 dump 复算该 23 列为 10 个 `NOT NULL` + 13 个可空，即把 `NOT NULL` 计数误写成可空计数；V48 后现网 `gmt_modified` 可空 **13 / 34**，且该 13 张**全部落在 23 张更名集内**（`nullable_subset_of_renamed=True`），故本批新补的 11 张 `gmt_modified` 全为 `NOT NULL DEFAULT CURRENT_TIMESTAMP`，与本批设计一致、不属 V48 缺陷（可空使"从未更新"与"未知"不可区分，读侧须按 NULL 处理）；`operation_log` 的时间列（V48 后名为 `gmt_create`）无 `CURRENT_TIMESTAMP` 默认，由写入方显式赋值；`flyway_schema_history` 属第三方表、不纳入 C1 射程。**本清单的列名与可空性取证于 V48 执行前的生产现网（顶版 47）**：V48 已随 v105 于 2026-12-09 15:39:27 CST 在生产执行，故现网与仓库两侧的时间列名均为 `gmt_create` / `gmt_modified`（更名保留原类型与可空性，故"可空"偏差在两侧同样存在，仅 11 张新补的 `gmt_modified` 为 `NOT NULL DEFAULT CURRENT_TIMESTAMP`）；`ON UPDATE CURRENT_TIMESTAMP` 只在 mysql 侧可表达，h2 无该子句——两侧在"更新时自动刷新"上存在**已知方言差异**，不得据此写出依赖自动刷新的业务假设。复核命令见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §8「G16 评估批复跑口径」。
- 表命名遵循"业务名称_表的作用"：`family_node_link`、`platform_setting`。

### C2 索引规约

- 业务唯一字段必须建唯一索引。
- **超过三个表禁止 `JOIN`**；`JOIN` 字段类型必须一致且需有索引。
- `varchar` 索引必须指定长度（一般 20，区分度达 90% 以上）。
- 禁止左模糊 / 全模糊搜索，走搜索引擎。
- `ORDER BY` 利用索引有序性，放在组合索引最后。
- 利用覆盖索引避免回表。
- 组合索引区分度最高的在最左边。
- 防止字段类型隐式转换导致索引失效。

### C3 SQL 语句

- 使用 `count(*)` 统计行数，不用 `count(列名)` 或 `count(常量)`。
- `sum()` 注意 NPE：使用 `IFNULL(SUM(column), 0)`。
- 使用 `ISNULL()` 判断 NULL 值。
- 分页查询先判断 `count` 是否为 0，为 0 直接返回。
- **禁止使用外键和级联**。
- **禁止使用存储过程**。
- 数据订正先 `SELECT` 确认再执行。
- `IN` 操作控制在 1000 个元素以内。

### C4 ORM 映射

- **禁止使用 `SELECT *`**，明确写出需要的字段。
- POJO 布尔属性不加 `is`，数据库字段加 `is_`，在映射层处理。
- 结果映射口径（本仓库无 XML mapper，全量为 MyBatis-Plus `BaseMapper` + `@TableName` / `@TableField` 注解 DO）：DO 必须由 `resultMap` 语义等价的结构化映射承载，**禁止**用 `resultType` 直接接裸 `Map` / `JSONObject`；若日后新增 XML mapper，必须显式定义 `resultMap`，不得用 `resultClass` 直接返回。
- SQL 参数使用 `#{}`，**禁止 `${}`**（防 SQL 注入）。
- 不允许 `HashMap` / `Hashtable` 作为查询结果输出；查询结果必须映射到显式定义的 DO / DTO（见红线 #17）。
- **分页拼接的允许边界**（红线 #6 的唯一 SQL 拼接例外）：`QueryWrapper.last("LIMIT " + size + " OFFSET " + offset)` 仅当 `size` / `offset` 为服务端 `int` 计算值且 `size` 受上限常量约束时允许，该上限常量为 `FamilyTreeConsts.MAX_PAGE_SIZE`（全仓唯一定义点，2026-12-05 起原 8 处类内声明已上收，不得再新增同名类内常量）；请求原文（字符串、未校验数值）必须先转 `int` 并夹到区间内再拼，否则视为注入。先 `selectCount`（不带 `ORDER BY`）再 `selectList`，`count` 为 0 直接返回。
- 创建时写入 `gmt_create` / `creator`，更新记录时必须同时刷新 `gmt_modified` / `modifier`；存量表的时间列自 V48（2026-12-09）起**亦为 `gmt_create` / `gmt_modified`**（见 C1「存量表口径」），同样必须在更新时刷新；`creator` / `modifier` 自 2026-12-09（台账 G34 / ADR-008）起由**全局审计填充器** `infrastructure.config.AuditFieldMetaObjectHandler` 写入：DO 字段须带 `@TableField(value = "creator", fill = FieldFill.INSERT)` 与 `@TableField(value = "modifier", fill = FieldFill.INSERT_UPDATE)`（存量 34 张已补齐），无登录态时仍落 DB 默认 `'sys'`；`update(null, wrapper)`（现 **17** 处 / **9** 个仓储实现）不经过填充，故两列**不构成完整审计真源**（语义见 C1、ADR-006 同日推翻条与 ADR-008）。**新写 DO 必须登记 `fill`**——不登记则 handler 完全不被调用（见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 8 节），业务代码不得手工 set 这两列、也不得为个别表另写第二个 handler（全局装配点唯一，后注册者覆盖前者）。
- 不写大而全的更新接口，只更新有改动的字段。
- `@Transactional` 不滥用，考虑回滚方案（缓存、搜索引擎、消息补偿等）。
- 层边界转换器集中在 `infrastructure.converter`（MapStruct **尚未引入**，不得凭空使用其注解，见 D5 与附录 A 的"层间转换"行）；手写 `final` 工具类按 G1 路径 3 做包级登记（[EX-20261202-001](docs/exceptions/EX-20261202-001.yml)），不得散落到 domain / app / web，也不得为个别类另起第二套转换形态。

---

## Part D COLA 架构与工程结构

> 架构基线固定为 COLA。传统分层的接口 / impl 规约与 DDD 的领域建模能力已融入以下各节，不再作为独立模板存在。层职责以 `docs/architecture-decisions.md` 为准。

### D1 模块结构与术语映射

| COLA 术语 | 本仓库物理模块 | 真实包 |
|---|---|---|
| adapter | `family-tree-web`（**无独立 adapter 模块**，见 ADR-002） | `com.mouhin.family.tree.web.{controller,interceptor,filter,websocket,security,ratelimit,storage,config}` |
| app | `family-tree-application` | `com.mouhin.family.tree.application.{service,listener}` |
| client | **无模块**，契约由 `family-tree-common` 承担（见 ADR-001） | `com.mouhin.family.tree.common.{dto,enums,result}` |
| domain | `family-tree-domain` | `com.mouhin.family.tree.domain.{entity,repository,gateway,service,event,gedcom}` |
| infrastructure | `family-tree-infrastructure` | `com.mouhin.family.tree.infrastructure.{persistence,converter,ai,sms,config}` |
| common | `family-tree-common`（被全局依赖，不依赖任何业务模块） | `com.mouhin.family.tree.common.{constant,enums,exception,result,util}` |

**依赖方向**：`web` → `application` → `domain` ← `infrastructure`；`application` 另依赖 `infrastructure`（装配实现）与 `common`；契约由 `common` 的 `dto` / `enums` / `result` 承担，被 `web` 与 `application` 依赖；`common` 被所有层依赖，自身不依赖任何业务模块。

### D2 分层职责与依赖方向

| 层级（COLA 角色） | 本仓库模块 | 职责 | 依赖方向 |
|---|---|---|---|
| adapter（表现层） | `family-tree-web` | 处理 HTTP 请求 / 响应，参数校验与会话管理，调用 app 层接口，返回 `Result<VO>`。不包含业务逻辑。 | → app |
| app（应用层） | `family-tree-application` | 实现用例，编排领域对象，控制事务边界，权限校验，DTO ↔ 领域对象转换。不包含业务规则。 | → domain + infrastructure |
| domain（领域层） | `family-tree-domain` | 核心业务逻辑（实体、聚合根、领域服务、持久化端口 `Repository`、外部服务端口 `Gateway`、领域事件）。 | 仅依赖 common |
| infrastructure（基础设施层） | `family-tree-infrastructure` | 实现 `Repository` / `Gateway` 端口，操作数据库（Mapper + DO），DO ↔ 领域对象转换。不含业务规则。 | → domain（实现其接口） |
| client（契约角色） | `family-tree-common` 的 `dto` / `enums` / `result`（**无独立模块**，见 ADR-001） | 对外与跨层契约：请求 DTO、响应 VO、`Result` 包装、枚举常量。 | 被 web / app 依赖 |
| common（公共模块） | `family-tree-common` | 通用工具、常量、枚举、异常基类，以及上行的契约对象（DTO / VO / `Result`）。 | 被所有层依赖 |

- 上层依赖下层，禁止反向依赖与跨层调用。
- `common` 同时承担"公共库"与"契约层"两个角色，因此 **domain 依赖 `common` 时只允许引用 `constant` / `enums` / `exception` / `util`，禁止引用 `common.dto`**（会把契约耦合反向带进领域层；原 1 处违规于 2026-12-04 随 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) 的 G19 整改闭环，现 `src/main` 与 `src/test` 均 0 命中）。
- 依赖方向的变更必须评审并沉淀到 [docs/architecture-decisions.md](docs/architecture-decisions.md)。

### D3 domain 层规范（融合 DDD 领域建模）

**纯净性约束**：

- 不依赖 app / web / infrastructure；不引用持久化与 Web 框架注解（`@TableName`、`@TableField`、`@Select`、`@Mapper`、`@RestController`、`@Transactional` 等），不引用 DO。
- **装配注解例外**：领域服务允许 `@Service` / `@Component`（纯内存计算不触碰基础设施，容器装配不构成架构耦合，见 ADR-004）；实体、值对象、端口接口**不得**加任何 Spring 注解。
- 允许依赖 `family-tree-common` 的 `constant` / `enums` / `exception` / `util`，**禁止**依赖 `common.dto`（见 D2 与 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) 的 G19；2026-12-04 随该条整改，`src/main` 与 `src/test` 命中归零）。
- 端口接口分两类，定义在对应包，参数和返回值均为领域对象，严禁出现 DO 或 DTO：
  - 持久化端口 `XxxRepository` 在 `domain.repository`（本仓库 30 个），实现 `XxxRepositoryImpl` 在 `infrastructure.persistence.repository`；
  - 外部服务端口 `XxxGateway` 在 `domain.gateway`（本仓库 `AiChatGateway`、`SmsGateway`），实现 `XxxGatewayImpl` 在 `infrastructure.ai` / `infrastructure.sms`。**端口不得以泛型类型令牌把调用方的 VO 类型回传给自己**（原 `AiChatGateway.<T> T chatForEntity(String, String, Class<T>)` 让 `common.dto.AiSmartEntryVO` 出现在 domain 与 infrastructure 源码中，2026-12-04 随台账 G28 删除，改为返回领域值对象 `domain.entity.AiEntryDraft`，Entity → VO 转换在 app 层 `AiApplicationService` 完成）。
- 命名口径唯一，禁止同表两套后缀混用（见 §0.3 与 ADR-003）。

**实体与聚合根**：

- 属性为 `private`，使用 `@Getter` + `@Setter`（禁止 `@Data`）；基于 ID 重写 `equals` / `hashCode`。
- 业务校验方法体现在实体中（如 `validateForCreate()`），禁止只有 getter / setter 的贫血实体。
- 状态修改通过业务方法完成，而非直接 setter。
- 聚合根在类注释中显式标识，是唯一对外暴露的入口。

**值对象**：

- 不可变：`final` 类 + `final` 属性 + 无 setter；以业务概念命名（如 `LunarDate`、`RelationPath`）。
- **不强制 `ValueObject` 后缀**（本仓库实测：`domain.entity.AiEntryDraft` 为 1 个独立值对象文件，2026-12-04 随台账 G28 落地，含 2 个嵌套 `record`；另有 `domain.service.AffinityFamilyDomainService` 内嵌 2 个 `record` 形态值对象；为凑后缀而造类属反向动机，见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) 的 G15）；识别标准是"无 ID、按值比较、不可变"，而非名字。
- 出现第一个真正需要不可变语义的概念时再落地，并在类注释中标注"值对象"。

**领域视图对象（查询结果的承载形态）**：

- 查询用例需要返回跨实体组装的结构（树形、明细）时，用 `domain.entity` 下的**领域视图对象**承载，而非 `common.dto` 的 VO（红线 #13 / D2 的 `common.dto` 禁令，2026-12-04 随台账 G19 落地：`FamilyTreeNode` 承接树形、`FamilyNodeDetail` 承接明细，`FamilyTreeDomainService` 只返回这两个类型，`FamilyTreeApplicationService` 再转 `TreeNodeVO` / `NodeDetailVO`）。
- 该类对象**按实体形态书写**（`@Getter` + `@Setter`、字段在构建过程中增量填充），因此**不适用**上一节值对象的不可变要求；判定口径是"是否随构建增删字段"，不可变才走 `record` / `final`。
- 领域视图对象不得携带序列化注解与展示语义（如 `@JsonProperty` 改键名、格式化后的文案），键名映射属 VO 职责。

**领域服务**：

- 处理跨实体 / 聚合的业务逻辑，无状态。
- 方法命名体现业务意图（如 `FamilyTreeDomainService.buildTree()`）。

**领域事件**：

- 放在 `domain.event` 包，实现 `DomainEvent` 标记接口。
- 命名使用过去式（如 `FamilyTreeUpdatedEvent`）。
- 跨聚合通信通过领域事件，避免直接调用。

**聚合设计原则**：

- 外部只能通过聚合根访问聚合内的实体。
- 聚合内保持强一致性，事务边界控制在单个聚合内。
- 跨聚合的最终一致性通过领域事件或 app 层协调实现。
- 聚合根负责校验自身及内部实体的业务不变量。

### D4 app 层规范（用例编排与事务）

- Service 只做分发与编排，业务规则落 domain；`CmdExe` / `QryExe` 为**条件性升级**而非现状要求（本仓库现存 0 个，触发条件见 §0.3 与 ADR-005（[docs/architecture-decisions.md](docs/architecture-decisions.md)））。
- 每个公开方法对应一个用户用例，`@Transactional` 落在该用例方法上即为事务单元；写事务方法须显式 `rollbackFor`，长耗时外部调用置于事务外（见 D8 / 红线 #14）。
- 主要职责：参数校验、权限检查、调用领域服务与端口、DTO ↔ 领域对象转换、发布领域事件。
- 禁止直接引用 Mapper 或 DO，必须经 `domain.repository` / `domain.gateway` 端口；不包含业务规则。
- 构造器注入，禁止 `@Autowired` 字段注入。
- 接口 + `impl` 为 **SHOULD**：本仓库 app 层现存 `application/service/XxxApplicationService` 直接以类暴露（`service.impl` 目录 0 个），沿用即可；仅当出现第二实现、需 mock 编排边界或对外二方复用时才抽接口，**不得**为凑分层新增空接口。

### D5 infrastructure 层规范（技术实现与转换）

- 端口实现类后缀按端口类型对齐：持久化端口 → `XxxRepositoryImpl`（`infrastructure.persistence.repository`），外部服务端口 → `XxxGatewayImpl`（`infrastructure.ai` / `infrastructure.sms`）；持久化实现类标 `@Repository`，外部服务实现类标 `@Component` / `@Service`。
- DO 放在 `infrastructure.persistence.entity`，Mapper 放在 `infrastructure.persistence.mapper`；DO 属性类型必须与数据库字段类型匹配（`bigint` → `Long`）。
- **MapStruct 尚未引入**（根 pom 无该依赖）：不得在新代码里凭空使用 `@Mapper interface` + `Mappers.getMapper`，引入属依赖变更，须走 Part F。当前统一沿用现有手写转换器形态。
- 手写转换器放在 `infrastructure.converter`（现存 34 个，已按 EX-20261202-001 包级登记；字段完整性自 2026-12-05 起由 `family-tree-infrastructure` 的 `ConverterRoundTripTest` 参数化回归锁定——33 组成对形态、336 个字段映射双向断言（2026-12-23 复测，67 例，2026-12-08 登记值 332）），使用 `final` 工具类提供 `toDomain()` / `toDO()` / `toDomainList()` 静态方法，**不得**在类内重复写单条 Javadoc 例外声明。
- 不得包含业务规则，只负责技术实现与外部适配。
- 分页按 C4 的口径执行（先不带 `ORDER BY` 的 `selectCount`，再 `selectList` + 服务端 `int` 派生的 `LIMIT` / `OFFSET`）；H2 严格模式与 MySQL 的方言差异见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)。

### D6 adapter 角色规范（本仓库 `family-tree-web`，接口适配与统一返回）

- Controller 负责 HTTP 请求 / 响应、参数校验、会话管理，调用 app 层，不包含业务逻辑；鉴权与成员状态由 `LoginInterceptor` / `FamilyStatusInterceptor` / `web.security` 切面承担，豁免前缀内端点必须自行实时校验（红线 #16）。
- Controller 注入 app 层类型（现状为具体 `ApplicationService`，接口化按 D4 的 SHOULD 执行）。
- 统一返回 `Result<VO>`；`VO` 必须是字段语义明确的具名对象，禁止 `Object` / `Map` 及其弱类型嵌套（见红线 #17）；错误码与错误信息由全局异常处理器生成，HTTP 状态码语义须与错误类型对齐。
- **全局异常处理器按「一型一条」生效**：任何可达的 Spring MVC 客户端错误异常（参数绑定、请求体解析、内容类型、上传形态）都必须在 `web.config.GlobalExceptionHandler` 有显式 `@ExceptionHandler`，**缺条即落兜底 `Exception` 分支变成 500「系统内部错误」+ ERROR 全栈**，把用户笔误伪装成系统故障（同族缺陷已累计三批踩中，台账 G32）。建条前先测该型在本仓是否可达——无 `@Validated` 即无 `ConstraintViolationException`、无 `@RequestHeader` 即无 `MissingRequestHeaderException`、无异步端点即无 `AsyncRequestTimeoutException`，不可达不建条；处理条只回固定文案、不回显请求原值（红线 #5）。
- **非 JSON 响应豁免**（2026-12-04 补）：视图名、二进制 / 文件流、监控抓取文本、重定向类端点**不套 `Result`**，须在方法 Javadoc 标明豁免类型；本仓库实测 8 处（`HomeController`:30/45 视图、`PhotoController`:186 与 `AvatarController`:98 图片流、`InviteController`:90 二维码、`DataExportController`:93 导出下载、`PrometheusController`:39 Prometheus 文本、`ShortLinkController`:32 重定向；行号取证于 2026-12-05——`PhotoController` / `AvatarController` / `DataExportController` 三处随台账 G09 删除各文件的 `LoggerFactory` import 与字段行后各上移 2 行，此前记录 :155/:100/:95，再早为 G06 第三批后的 :154/:104/:94/:100；**`PhotoController` 一处又于 2026-12-06 随台账 G33 的 web 派生补充批由 :153 下移到 :186**——该批在 `getPhoto` 之前插入了常量 :54 与私有 `resolveTitle` :117-142）。豁免**只免**"包裹 `Result`"，**不免**红线 #17 的显式返回类型要求（`ResponseEntity<byte[]>` 合规；`ResponseEntity<Object>` 与 `ResponseEntity<?>` 均违规——通配符形态 2026-12-04 前在 `PhotoController` / `AvatarController` 存在 2 处，因机判正则只列 `Map|Object` 而漏判，补入 `<\?` 分支后同日收紧）。筛查命令见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §8 的 G31 行（9 命中 = 上述 8 处 + `MenuController`:38 的 `ResponseEntity<Result<…>>` 误判）。
- 批量操作接口必须限制入参大小；查询参数超过 2 个必须使用 Query 对象。
- 涉及 SSE / WebSocket / 轮询的通信通道，按红线 #15 选型并在设计说明中记录理由、退化方案与超时 / 重连策略。

### D7 契约与领域模型分布

**层间转换链**：`web（VO 出 / DTO 入）` → `application（领域对象 ⇄ DTO / VO）` → `infrastructure（领域对象 ⇄ DO）`。DO 不越过 infrastructure，Entity 与领域视图对象不越过 domain，VO 只出现在 web 响应与 `common.dto` 契约中（domain 侧对 `common.dto` 的引用自 2026-12-04 起为 0，见 D2 / D3 与台账 G19）。

| 模型 | 说明 | 所在层 / 模块（真实包） |
|---|---|---|
| DO | 与数据库表一一对应 | `family-tree-infrastructure` → `infrastructure.persistence.entity` |
| Mapper | MyBatis-Plus 数据访问接口 | `family-tree-infrastructure` → `infrastructure.persistence.mapper` |
| Entity | 领域实体，含业务校验方法 | `family-tree-domain` → `domain.entity` |
| 值对象 | 不可变、按值比较（无强制后缀，见 D3） | `family-tree-domain` → `domain.entity`（如 `AiEntryDraft`） |
| 领域视图对象 | 查询用例组装出的树形 / 明细结构，可变、无 ID（见 D3） | `family-tree-domain` → `domain.entity`（`FamilyTreeNode`、`FamilyNodeDetail`） |
| Repository / Impl | 持久化端口 / 实现 | `domain.repository` / `infrastructure.persistence.repository` |
| Gateway / Impl | 外部服务端口 / 实现 | `domain.gateway` / `infrastructure.ai`、`infrastructure.sms` |
| DTO | 请求入参契约 | `family-tree-common` → `common.dto`（承担 client 角色，见 ADR-001） |
| VO | 展示层响应契约 | `family-tree-common` → `common.dto`（`XxxVO`） |
| `Result` | 统一响应包装 | `family-tree-common` → `common.result` |
| Query | 查询对象（>2 参数禁止用 Map） | 随接收层 |
| Converter | DO ↔ 领域对象转换 | `family-tree-infrastructure` → `infrastructure.converter` |

### D8 事务与并发

- 事务边界在 app 层：一个 `XxxApplicationService` 公开用例方法代表一个事务单元（`CmdExe` 拆分见 §0.3 与 ADR-005，属条件性升级）。
- 聚合内并发修改由 infrastructure 层通过乐观锁 / 悲观锁实现。
- 跨聚合事务通过领域事件和最终一致性解决；监听器内的写操作须明确自身事务传播，不得隐式依赖外层事务。
- 含 LLM / 短信 / 外部 HTTP 的用例不得置于数据库事务内；建议 >200ms 的外部调用异步化或在事务外处理，并在设计文档中说明处理方式（本仓库 AI 对话与短信发送即为该形态）。
- 所有 Spring Bean 构造器注入、面向接口；domain 层保持纯净（`@Service` 装配例外见 D3）。

### D9 分层异常处理

| 层级 | 异常处理方式 |
|---|---|
| infrastructure 层 | 不吞异常：`catch` 后转为带业务含义的持久化异常向上抛（本仓库基类 `BusinessException`，见 A9）。**堆栈只记录一次**：仓储实现内部不重复打 `error`，除非能补上 SQL / 参数摘要（口令、令牌、完整手机号一律脱敏，见红线 #5 与 A10） |
| domain 层 | 业务校验失败抛出 `BusinessException`（携带错误码），不捕获后静默 |
| app 层 | 编排用例，捕获领域异常后向上抛出或处理；**用例失败日志落在此层**（含入参摘要，禁止回显敏感字段），避免与 infra 重复打印同一堆栈 |
| adapter 层（`family-tree-web`） | 不继续往上抛异常，由全局处理器统一转化为 `Result`（错误码 + 错误信息）；HTTP 状态码语义须与错误类型对齐（D6） |
| client 角色（`common.result`） | 异常处理成错误码 + 错误信息返回，不在契约里携带堆栈 |

> 现状核查：本仓库全局异常处理器位于 `family-tree-web`（`Result` 见 `common.result`），领域异常基类位于 `family-tree-common` 的 `common.exception`；任何一层都不得空 `catch`（红线 #11）。

### D10 依赖注入

- 所有 Spring Bean 使用构造器注入（配合 Lombok `@RequiredArgsConstructor`），面向端口类型编程。
- app 层注入 `domain.repository` 的 `Repository` 端口、`domain.gateway` 的 `Gateway` 端口与领域服务；adapter 层（`family-tree-web`）注入 app 层类型（现状为具体 `ApplicationService`，接口化按 D4 的 SHOULD 执行）。
- 禁止字段 `@Autowired`（红线 #1，**含测试代码**：`@SpringBootTest` 集成测试以类级 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` 让容器解析唯一构造器，需指定 Bean 名时把 `@Qualifier` 写在构造参数上；2026-12-05 随台账 G24 收口，EX-20261202-003 已 `revoked`）；domain 层不引用 infrastructure 注解（红线 #13）。
- Bean 装配与框架配置集中在 `family-tree-infrastructure/config` 与 `family-tree-web/config`；业务代码不通过 `ApplicationContext` 手工取 bean（隐藏依赖，违反面向接口）。

---

## Part E 设计规约

- 存储方案和数据结构设计必须评审通过并沉淀文档。
- 状态超过 3 个使用状态图表达。
- 调用链路涉及对象超过 3 个使用时序图表达。
- 充分评估异常流程与业务边界。
- 类设计遵循单一职责原则。
- 优先使用聚合 / 组合而非继承。
- 依赖倒置：依赖抽象类与接口。
- 开闭原则：对扩展开放，对修改关闭。
- 共性业务抽取公共模块，避免重复代码（DRY）。

---

## Part F 构建与依赖

- 依赖版本统一在根 `pom.xml` 的 `<properties>` + `<dependencyManagement>` 中管理（父 POM 为 `spring-boot-starter-parent:4.0.8`）。
- 子模块 POM 不指定版本号，继承父 POM；本仓库内部模块统一用 `${family-tree.version}`。
- 禁止同一 `GroupId` + `ArtifactId` 出现不同 `Version`。
- **SNAPSHOT 口径（本仓库现状）**：不得依赖**外部** `SNAPSHOT` 制品；仓库自身版本为 `1.0.0-SNAPSHOT` 属开发期常态，发布产物由 `release.yml` 按 `v*`  tag 出镜像，镜像 tag 策略与上线口径见 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md)，不得为消除该行版本声明而把 `pom.xml` 版本改动夹进功能 PR。
- 同族依赖使用统一版本变量（如 `${mybatis-plus.version}`、`${spring-ai.version}`、`${lunar.version}`、`${embedded-redis.version}`）。
- **谨慎变更框架 / JDK 版本**；重大变更需提交变更提案（含影响评估、回退计划、测试覆盖）并获得架构 / 负责人审批。Spring Boot 4 / MyBatis-Plus `spring-boot4-starter` / H2 严格模式已知坑见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)。
- 依赖清单以 [docs/tech-stack.md](docs/tech-stack.md) 为准；该文件与 `pom.xml` 冲突时以 `pom.xml` 为真源并回报修订（§0.1）。

---

## Part G 项目级扩展机制

### G1 例外登记

红线（§1）允许例外，但必须留痕。三种路径：

1. **PR 说明 + reviewer 批准**：适用于方法长度、通信选型、接口返回动态结构等**单点、一次性**例外。新代码优先走这条，避免为局部问题制造永久台账。
2. **Javadoc 登记 + 理由**：适用于**个别类**的架构层例外（如某个类确需自定义 Logger 名、或某个转换器确需偏离 `infrastructure.converter` 集中形态），格式：

```java
/**
 * 例外登记（红线 #12）：手写 Converter。
 * 理由：<填写具体原因>
 */
```

3. **`docs/exceptions/` 批量登记（按包 / 按形态）**：适用于**存量规模已超出手工逐类标注**的形态性例外——`_template.yml` 的 `scope` 字段写到包或类粒度（如 `family-tree-infrastructure → infrastructure.converter`）即可覆盖整批，附命中计数与收敛计划，不必为 34 个转换器各写一段 Javadoc。记录按 [`_template.yml`](docs/exceptions/_template.yml) 填写（`affected_rule` 指向本文件红线编号或分册章节，`expiry` 到期未复审即视为失效）。本仓库已登记：
   - `EX-20261202-001`：`infrastructure.converter` 包级手写 `final` 转换器 34 个（替代 MapStruct，因该依赖未引入，见 D5）；其 `alternative` ③ 原写"已由仓储层单测覆盖字段映射"，**2026-12-05 经 JaCoCo 复测为 34 类中 27 类零行覆盖，该表述失实已修正**，等价合规措施改为 `ConverterRoundTripTest` 的参数化双向回归（33 组成对形态 / 336 个字段映射，2026-12-23 复测，落地时 2026-12-08 为 332，实测无漏映射）；命中数 34 未变，按上一条口径不触发重新签字。
   - `EX-20261202-002`：显式 `LoggerFactory` 声明的存量文件，2026-12-02 登记 68 个、2026-12-05 随台账 G14 余项删除死类降至 67 个，**同日经用户点名授权全量改写为 `@Slf4j` 后命中 0，该记录已按自身回滚条款转为 `status: revoked`**（见 [docs/exceptions/EX-20261202-002.yml](docs/exceptions/EX-20261202-002.yml) 与台账 G09）；红线 #5 自此为无条件单一形态。
   - `EX-20261202-003`：`web.integration` 测试类字段 `@Autowired`，2026-12-02 登记 8 个文件 / 30 处（当时口径"红线 #1 仅约束生产代码，`src/main` 命中 0"），**2026-12-05 经用户点名授权（"Autowired注解全部修复，不要存在多种方式"）把 8 个类改写为 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` + `private final` + 显式构造器，全仓 `src/main` 与 `src/test` 命中均为 0，该记录已按自身回滚条款转为 `status: revoked`**（见 [docs/exceptions/EX-20261202-003.yml](docs/exceptions/EX-20261202-003.yml) 与台账 G24）；红线 #1 自此为无条件单一形态。
   - `EX-20261205-001`：红线 #17 的**层间端口** `Map` 返回 **17 个方法声明 / 11 个文件**（① 设置键值合并 6 处，键域已随台账 G06 枚举键批收紧为枚举；② 批量计数 / 绑定索引 `Map<Long, Long>` 11 处），登记理由与撤销测算见 [docs/exceptions/EX-20261205-001.yml](docs/exceptions/EX-20261205-001.yml)。**该记录已于 2026-12-05 经用户点名选定「签字」路径批准**（`status: approved`，`reviewer` 记「莫道 / 审批人 / 2026-12-05」，`expiry: 2027-06-30`）：批准仅覆盖当次实测的 17 处 / 11 文件，计数上升即超出批准范围、须重新签字。计数口径由该记录 `alternative` ④ 的接口感知命令锁定（去掉 `grep -v '='` 会虚报到 39 命中 / 19 文件，多出者属局部变量与形参续行）。

   前三条记录已于 **2026-12-04 由莫道统一签字批准**（`status: approved`，`reviewer` 字段记「莫道 / 审批人 / 2026-12-04」；2026-12-02 由规范修订批次代拟时为 `draft`）：批准仅覆盖**登记时的命中数与理由**，命中数变化时须同步 `scope` 计数与本文对应行，计数上升即视为超出原批准范围、须重新签字。**现存已批准的有效例外共两条**（EX-001 与 EX-20261205-001）：EX-002 于 **2026-12-05** 因显式 `LoggerFactory` 命中收敛到 0、EX-003 于同日因测试侧字段 `@Autowired` 收敛到 0，各自依其自身回滚条款改为 `revoked`；两条记录保留仅作历史追溯，不再构成红线 #5 与红线 #1 的豁免来源。**第四条 EX-20261205-001 亦于 2026-12-05 经用户点名批准**（见上），红线 #17 的层间端口 `Map` 残余自此按「已豁免」而非「待批例外」处理。

- 例外不得成为默认路径；**新增**同类例外应优先修订基线或触发 §0.3 的升级条件，而非持续豁免。
- 台账记录必须写清"现状计数 + 收敛动作 + 复核时间"，计数变化时同步更新，否则记录视为失效。

### G2 CI 检查现状与阶梯

**当前 `.github/workflows/ci.yml` 实际门禁**（真源，勿凭记忆增删）：

| Job | 实际命令 | 说明 |
|---|---|---|
| `build-and-test` | `node --check`（4 个前端脚本 api/export/modal-node/modal-biography）+ `node --test family-tree-web/src/test/js/ft/export.test.cjs` + `./mvnw verify -B` | 全量单测 + JaCoCo 报告上传（`if: always()`）+ **失败时上传 `surefire-reports` 与 `checkstyle-result.xml`**（`if: failure()`，2026-12-05 随台账 G17 补，使红跑可在无 Actions 日志权限时定位）；**覆盖率是硬阻断**：`verify` 的 `coverage-check` 按模块 pom 阈值判定（application `0.7574` / domain `0.55` / infrastructure `0.45` / common `0.15`，2026-12-09 上调，口径见 A11），`family-tree-web` 无覆盖项、继承根 pom `0.00` 故只报告。2026-12-04 以现存 `target/jacoco.exec` 实跑四模块，均输出 `All coverage checks have been met`。**同一命令内还跑一道代码门禁**（pom 绑定执行，见下方"红线机判门禁"条）：`validate` 的 `checkstyle:check@red-line-check`。**无需** `fetch-depth: 0`（原为 Spotless 的 `ratchetFrom` 而加，该半已于同日否决移除） |
| `mysql-integration` | `./mvnw -pl family-tree-web -am test -Dtest=MysqlPersistenceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false` + Python 断言 surefire 报告 `tests > 0` 且 `failures / errors / skipped == 0` | 真实 MySQL 8 `services:` + Flyway 迁移落库，防止"测试只在 H2 跑过"与被跳过冒充通过；门控变量 `MYSQL_IT_ENABLED=true` |
| `image-smoke` | `docker build -t family-tree:ci .` → 以 `SPRING_PROFILES_ACTIVE=h2` + 宿主 redis 起容器 → 轮询 `/api/auth/status` 直到 200 → `grep` 首页含"家族记忆"且断言 `loggedIn:false` | 验证的是**发布产物**本身（distroless 镜像、静态资源、匿名入口）；`SPRING_TASK_SCHEDULING_ENABLED=false` 关掉定时任务避免 CI 噪声 |
| `release.yml` | `v*` tag 触发镜像构建发布（GHCR，含 `latest`） | 见 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md) |
| `qodana_code_quality.yml` | JetBrains Qodana（`qodana.yaml`，`profile: qodana.starter`，`projectJDK: 21`，`pr-mode: false`） | **非硬门禁**：`workflow_dispatch` / PR / push 到 main 触发，且需要 `QODANA_TOKEN`；缺 token 时该工作流失败不等于代码有问题 |
| CodeRabbit | `coderabbit.yaml`（`profile: assertive`、`path_filters` 排除 `docs/**`、启用 yamllint / shellcheck / gitleaks） | 其 `path_instructions` 已声明按本 AGENTS.md 评审 Java（命名、Javadoc、分层、`#{}`、`ThreadPoolExecutor`、`ThreadLocal.remove` 等）；属评审建议，不替代 §1 红线 |

- **红线机判门禁（2026-12-05 起生效，台账 G17）**：根 [pom.xml](pom.xml) 新增**一道**绑定执行，**全量 `src/main` 无豁免**（不含 `src/test`）：
  - `checkstyle:check@red-line-check`（`validate`）：规则集 [config/checkstyle/checkstyle.xml](config/checkstyle/checkstyle.xml) 与「清单校验方式」表**同口径**（只收录当前命中已归零、可稳定机判的项），共 **18 个检查**（G17 当批落地 17 个；第 18 项 `UnusedImports` 于 2026-12-06 随该形态清理归零后入表）：Checker 级 5 个（`NewlineAtEndOfFile` / `LineLength` / `RegexpMultiline` 的 CRLF / `FileTabCharacter` / `RegexpSingleline` 的行尾空白）+ TreeWalker 级 13 个（`MethodName` / `MethodLength` / `ParameterNumber` / `UnusedImports` 与 9 个带 `id` 的 `RegexpSinglelineJava`）。覆盖红线 **#1 / #3（行长、LF、无 Tab、无行尾空白）/ #4（方法名长度、方法体、参数）/ #5 / #6（`SELECT *`）/ #7 / #8 / #11（`printStackTrace`）/ #17** 与 §0.3 的 `@TableLogic`、G23 A2 的分页常量单点，另含 A12「及时清理不再使用的代码段」的 import 侧（`UnusedImports`，`processJavadoc=true` 故仅被 Javadoc `{@link}` 引用的类型不算无用导入）。**该第 18 项不属 §1 红线，故「清单校验方式」表的 18 行与「覆盖 11 条红线 / 其中 10 行已由同口径门禁拦截」两处计数不因它改变。** 判定形态为 `severity=warning` + pom `violationSeverity=warning`，故 `checkstyle.failOnViolation` 是唯一开关（首跑量测用 `-Dcheckstyle.failOnViolation=false` 只报告）；`severity=error` 会把命中归入插件的 errors 桶、该桶由 `failsOnError` 控制而无法只报告。**已用故意违规的探针文件反证其确实拦截**，18 个检查**每一类命中均实际产出**（`MethodLength` 须用单语句 53 行的探针才触发——语句压缩成 11 行的探针不会命中，属该检查按行计的口径；`UnusedImports` 由 2026-12-06 注入 `import java.util.LinkedList;` 的探针反证，输出 `[WARN] …:10:8: 无用导入 - java.util.LinkedList 。 [UnusedImports]` 与 `[ERROR] … (red-line-check) on project family-tree-domain: You have 1 Checkstyle violation` →  BUILD FAILURE，探针已还原）。规则集不收录的项及原因写在 [config/checkstyle/checkstyle.xml](config/checkstyle/checkstyle.xml) 头注释；`domain.event` 的 9 个 `of(...)` 静态工厂按 A3 属数据载体，由 [config/checkstyle/suppressions.xml](config/checkstyle/suppressions.xml) 包级豁免 `ParameterNumber`。
  - **镜像构建前提**：该门禁绑 `validate`，而 [Dockerfile](Dockerfile) 的 `mvn package` 会经过 `validate`，故构建上下文必须 `COPY config config`（已随本批补入，否则镜像构建当场失败）。
- **Spotless + google-java-format 已评估并否决（2026-12-05，台账 G17）**：用户选定的该形态曾完整落地并实测，结论是**它自身会制造红线违规**——对改动集跑 GJF(AOSP) 后， pristine HEAD 工作树为 `0 文件 / 0 行 >120 字符、0 个方法 >50 行`，格式化副本变成 **1 文件 / 7 行 >120** 与 **8 个方法 >50 行**（另有本批 18 个内容文件被重排后出现 **7 个方法 >50 行**）；原因是 GJF 把多行 Javadoc 合并成单物理行（实测 214 字符）并重排 MyBatis 长 SQL 字符串拼接，而 **GJF 无列宽配置项**（AOSP 固定 100 列、4 空格；GOOGLE 风格 2 空格直接撞红线 #3）。全仓收敛需 churn **623 个文件**（`spotless:apply` 实际改写数），与"格式化不掩盖语义改动"的初衷相反。故 pom 的 Spotless 执行与 ci.yml 的 `fetch-depth: 0` 已撤回，格式化类红线改由上述 `LineLength` + `FileTabCharacter` + 行尾空白三项承担。
- **PMD 经评估维持不排期（2026-12-09，随台账 G17 残余 ③ 收口）**：本轮不引入。再议触发条件有三——① 出现 **Checkstyle 规则集表达不了、且已在台账归零为 0 命中**的具体缺陷类别（当前唯一候选是红线 #13 的跨层 import，需按模块路径作用域判定；该场景首选 **ArchUnit** 断言落 `src/test` 随 `verify` 生效，作用域天然按模块且不需新增构建插件，ArchUnit 现亦未引入）；② 需要 CI 输出人类可读的缺陷模式清单（`cpd` 重复代码）作为评审输入；③ Checkstyle 规则集扩到无法维护。代价须一并计入：PMD 若绑 `validate` 会**同时成为镜像构建门禁**（[Dockerfile](Dockerfile) 的 `mvn package` 经 `validate`，同 G17 的 `COPY config config` 教训），且需要 `pmd:bagging` 生成基线压制存量命中 + 故意违规探针反证非空转（G17 的验收口径），属一次完整的 Part F 单独提交。
- **仍无门禁的格式与结构红线**：#2 魔法值（`MagicNumber` 在存量业务代码大面积命中）、#3 的 **4 空格缩进形态**（GJF 否决后无自动格式化器，且 Checkstyle 的 `Indentation` 在存量上大面积误报，未收录）、#4 的"参数 >3 须封装为 Cmd/Query"（属语义判断）、#6 的裸 `${}`、#9 集合并发、#10 控制语句与大括号、#12 转换器集中度、#13 跨层 import（需按模块路径作用域）、#14 事务时长、#15 通信选型、#16 安全底线——这些**仍靠评审、CodeRabbit 与人肉自检**，PR 描述不得声称"CI 已拦截"。
- 建议阶梯（按序抬升，每步单独提交）：① 三个 CI job（`build-and-test` / `mysql-integration` / `image-smoke`）保持全绿为硬门禁 → ② ~~加 `spotless:check` 只覆盖新增模块（先 `ratchetFrom` 存量不动）~~ **2026-12-05 以 Checkstyle 单道门禁落地**（原设想的 Spotless + GJF 经实测会新增红线违规，已否决，见上） → ③ 覆盖率阈值按 A11 的 0.40 → 0.55 → 0.70（**application / domain 两模块已提前越级达成**，见 A11；剩余缺口在 common 与 web） → ④ 高风险改动（鉴权 / 家族隔离 / 配置生效链）加独立测试标签与 CI job 提供快速信号。
- 迁移类改动需配套 Flyway 冒烟测试；迁移计数在多处同步时须保持一致（见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)）。

### G3 规范维护

- 项目特有经验沉淀到 `docs/` 分册，不修改本基线。
- 基线修订需说明变更原因、影响范围，并同步更新附录 A 决策记录。
- 高风险改动的例外与决策须记录审批人与日期。

---

## 代码生成检查清单

AI 生成代码时，逐条自检。

**命名与结构**

1. 命名是否符合驼峰规范？常量是否全大写下划线分隔？
2. POJO 布尔属性是否避免了 `is` 前缀？
3. 领域模型后缀是否符合 DO / DTO / VO / Query / Entity 与 §0.3 端口口径（数据库 `Repository`、外部服务 `Gateway`）？`CmdExe` / `QryExe` 仅在触发 §0.3 升级条件时才要求。
4. 包名是否全小写单数、无拼音英文混合？
5. 实现类是否按 `Impl` 后缀分层？adapter 是否只注入 app 层公开类型（接口化按 D4 的 SHOULD，不为凑分层造空接口）？
6. 对外接口返回值是否为显式定义的 DTO / VO / 领域对象（含集合元素）？是否避免了 `Object` / `Map` 及弱类型嵌套（见红线 #17）？

**格式与注释**

7. 是否 4 空格缩进、单行 ≤120 **字符**（非字节，命令块 ①）、UTF-8 + LF？
8. 方法名 ≤50 字符、方法体 ≤50 行（命令块 ②，排除 `^    @` 注解行）、参数 ≤5？
9. 公共类是否补齐 Javadoc？抽象方法是否有注释？枚举字段是否有注释？聚合根是否标识？
10. `switch` 是否有 `default`（穷举式 `switch` 表达式按红线 #10 豁免）？`case` 是否终止或注释？`if` / `for` 是否带大括号？
11. TODO / FIXME 是否按 `作者, 日期, [预计处理时间]` 格式？

**编码安全**

12. 是否存在魔法值？
13. `equals` / `hashCode` 是否成对覆写？集合操作是否处理 NPE？`foreach` 中是否有 `remove` / `add`？
14. `BigDecimal` 是否避免 `double` 构造？包装类型比较是否用 `equals`？
15. 线程池是否使用 `ThreadPoolExecutor` 并命名线程？`ThreadLocal` 是否在 `finally` 中 `remove()`？
16. 异常是否被正确处理？是否存在空 `catch`？`finally` 中是否有 `return`？
17. 日志是否使用 `@Slf4j` + 占位符？是否避免敏感信息回显？
18. SQL 是否使用 `#{}` 参数绑定？是否避免 `SELECT *`？动态列名是否白名单校验？
19. 安全校验是否到位（权限、参数校验、脱敏、CSRF、SQL 注入防护）？入参校验是否走 `@Valid` + Bean Validation 的声明式形态（PUT 部分更新与空值解绑端点只用 null 容忍型约束，见 Part B）？

**数据与架构**

20. **新建表**是否包含 `id`、`gmt_create`、`gmt_modified`、`creator`、`modifier`、`is_deleted` 六个基础字段（含类型与语义）？索引命名是否规范？（存量表按 C1 过渡口径，不得在功能 PR 中夹带改名 / 加列）该六字段自 2026-12-05 起由 `MigrationConventionTest` 随 `./mvnw verify` 硬拦截（模板见 [docs/data-and-migration-guideline.md](docs/data-and-migration-guideline.md) §一），新增迁移**无需**改该测试、只需照抄模板；`is_deleted` 对应 DO 字段 `deleted` 会经全局 `logic-delete-field` 让该表进入逻辑删除，须同时核对列 `NOT NULL DEFAULT 0` 与显式 `@TableField("is_deleted")`（见 C1 与 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 2 节）。
21. ORM 映射是否为结构化映射（本仓库为 MyBatis-Plus `BaseMapper` + `@TableName` / `@TableField`，无 XML mapper）？是否避免用 `Map` 接结果？更新是否同步刷新时间列与操作人审计（存量与新建统一为 `gmt_create` / `gmt_modified`，自 V48 起；存量 DO 的 Java 属性名仍为 `createTime` / `updateTime`，靠 `@TableField` 映射列名——新写 DO 须用 `gmtCreate` / `gmtModified` 属性名以免再引入映射例外，`creator` / `modifier` 自 2026-12-09 起由全局 `AuditFieldMetaObjectHandler` 填充（见 C4 / ADR-008），新建 DO 须登记 `fill = FieldFill.INSERT / INSERT_UPDATE`，历史行与无登录态写入仍为 `'sys'`）？
22. DO 是否未越界？层间转换是否集中在 `infrastructure.converter`（MapStruct 尚未引入，沿用 EX-20261202-001 包级登记，新写转换器不得散落到 domain / app / web）？
23. 依赖方向是否正确？是否存在反向依赖或 domain 依赖 infrastructure？
24. 长耗时外部调用是否置于数据库事务外？
25. 是否使用构造器注入？是否存在字段 `@Autowired`？

**领域层设计（COLA 必查）**

26. 领域模型是否放在 domain 层？DO 与领域对象是否分离？
27. 实体是否通过业务方法修改状态，而非直接 setter？是否为贫血实体？
28. 值对象是否不可变（`final` 类 + `final` 属性 + 无 setter）并在类注释标注？（不强制 `ValueObject` 后缀，识别标准是"无 ID、按值比较、不可变"，见 D3）
29. 两类端口是否定义在 domain、实现在 infrastructure（`domain.repository` → `infrastructure.persistence.repository`，`domain.gateway` → `infrastructure.ai` / `infrastructure.sms`）？参数和返回值是否为领域对象（不含 DO / DTO）？
30. 用例方法是否只做编排（不含业务规则），事务边界是否落在 app 层 `XxxApplicationService` 公开方法且写事务显式 `rollbackFor`？
31. 跨聚合通信是否通过领域事件（避免直接调用）？
32. 聚合根是否唯一对外暴露，事务边界是否控制在单聚合内？
33. 领域对象转换是否通过 `infrastructure.converter` 登记的转换器完成？

**提交前**

34. 单元测试是否遵循 AIR / BCDE？覆盖率是否达标（注意 A11：四个模块的阈值是**硬门禁**，2026-12-09 上调后余量以最紧的 common 为准（`+0.0112`，可容 55 条新增未覆盖行），超出即让 `./mvnw verify` 失败；仅 `family-tree-web` 继承根 pom `0.00` 只报告）？高风险改动是否有负向用例？
35. 依赖版本是否由根 `pom.xml` 的 `<properties>` / `<dependencyManagement>` 管理？是否引入了**外部** `SNAPSHOT` 依赖（Part F 口径）？
36. 高风险改动是否已按 G1 登记例外 / 完成审批？框架或 JDK 版本变更是否提交提案？

### 清单校验方式（可机判项）

> 以下命令在仓库根目录执行，路径须排除 `target/`（生成物）。**取证日期分五批**：首表 8 行为 2026-12-02 实测，2026-12-03 新增的 6 行（行长口径、方法体量、弱类型返回值、domain 框架注解、domain 引 DTO、web 越层 import）单独标注日期，2026-12-04 补入 2 行（覆盖率门禁真值为末行、参数计数行紧随方法体量行），2026-12-05 补入 1 行（新表六字段与双方言对偶，紧随覆盖率行之前），2026-12-09 补入 1 行（存量表逻辑删除静默启用护栏，紧随新表六字段行之后），复核时以当次输出为准。命中数为 0 才是"当前合规"，非 0 项要么修掉、要么按 G1 登记，不得静默。
> **覆盖率**：18 行机判项覆盖 17 条红线中的 **11 条**（#5 与 #11 仅部分覆盖，#2 魔法值 / #9 集合并发 / #10 控制语句 / #14 事务时长 / #15 通信选型 / #16 安全底线无稳定机判口径，依赖评审；参数计数行与方法体量行同属红线 #4，不新增覆盖）。末行属 A11 构建事实校验、新表六字段行属 Part C 数据规约校验、存量逻辑删除护栏行属 §0.3 剖面与 Part C 校验，三者均不新增红线覆盖。
> **与 Checkstyle 门禁的关系（2026-12-05 随台账 G17）**：18 行中的 **10 行**（`is` 前缀、字段 `@Autowired`、`SELECT *`、`Executors` 工厂、显式 `LoggerFactory`、`printStackTrace`、单行 >120、方法体 >50、≥6 参业务方法、弱类型返回值）已由 [config/checkstyle/checkstyle.xml](config/checkstyle/checkstyle.xml) 以**同口径**在 `./mvnw validate` 起硬拦截，另加 `LineLength` 未覆盖的 CRLF / Tab / 行尾空白三项；其余 8 行（裸 `${}`、转换器集中度、domain 框架注解、domain 引 `common.dto`、web 越层 import、新表六字段、存量逻辑删除护栏、覆盖率真值）仍只有本表命令可复核（新表六字段与覆盖率各有自己的测试/插件门禁，见 G2）。**本表命令仍是评审与取证入口**——门禁给出的是"红/绿"，本表给出的是命中数与落点，两者不可互相取代。

| 检查项（清单编号） | 命令 | 基线（取证日期） |
|---|---|---|
| 布尔属性 `is` 前缀（#2 / 红线 #7） | `grep -rn --include='*.java' -E 'private +(Boolean\|boolean) +is[A-Za-z0-9_]+;' family-tree-*/src/main` | **0 处**（原 **2 处真违规**：`TimelineEvent.isNew` / `TimelineEventDO.isNew`，2026-12-04 随台账 G07 改名为 `newlyAdded` 并在 DO 侧显式 `@TableField("is_new")` 保留列名）；注意加字段限定，裸写会误命中私有方法（2026-12-02 取证为 2） |
| 字段 `@Autowired`（#25 / 红线 #1） | `grep -rln --include='*.java' '@Autowired' family-tree-*/src` | **0 命中**（`src/main` 自 2026-12-02 即 0；测试侧原 8 个 `web.integration` 文件 / 30 处字段注解于 **2026-12-05** 随台账 G24 改写为 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` 构造器注入后归零，EX-20261202-003 转 `revoked`。分侧复核命令 `grep -rln --include='*.java' '@Autowired' family-tree-*/src/main`（0）与 `.../src/test`（0）） |
| `SELECT *`（#18 / 红线 #6） | `grep -rni --include='*.java' 'select \*' family-tree-*/src/main` | 0（2026-12-02） |
| SQL 里裸 `${}`（#18 / 红线 #6） | `grep -rn --include='*.java' '\${' family-tree-*/src/main \| grep -v '@Value'` | 0（现存 11 处全为 Spring `@Value` 占位符，非 SQL；2026-12-02） |
| `Executors` 工厂建线程池（#15 / 红线 #8） | `grep -rn --include='*.java' 'Executors\.' family-tree-*/src/main` | 0（红线 #8 为预防性条款，命中即违规；2026-12-03 复核） |
| 显式 `LoggerFactory`（#17 / 红线 #5） | `grep -rln --include='*.java' 'LoggerFactory.getLogger' family-tree-*/src/main` | **0 命中**（形态已统一为 Lombok `@Slf4j`，`src/main` 62 个类标注解、`org.slf4j` 显式 import 亦为 0；演进：2026-12-02 登记 68 → 2026-12-05 随台账 G14 余项删死类 67 → 同日随台账 G09 全量改写归零，EX-20261202-002 转 `revoked`。复核命令另有 `grep -rln --include='*.java' '@Slf4j' family-tree-*/src/main`） |
| `printStackTrace`（#16 / 红线 #11） | `grep -rn --include='*.java' 'printStackTrace' family-tree-*/src/main` | 0（2026-12-02） |
| 转换器集中度（#22 / 红线 #12） | `ls family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter \| wc -l` | 34 个（全部集中在 `infrastructure.converter`，EX-20261202-001；2026-12-02）。字段映射不由该命令判定，改由 `ConverterRoundTripTest` 断言（33 组 / 单向 336 个字段、双向合计 672，2026-12-05 落地、2026-12-23 复测，见台账 §4 G08） |
| 单行 >120 **字符**（#7 / 红线 #3） | **禁用** `grep -E '.{121,}'`（BSD grep 按字节，中文 1 字符 = 3 字节会虚高到 91 文件 / 263 行）；改用下方命令块 ① | **0 文件 / 0 行**（2026-12-03 为 14 文件 / 21 行 → 13 文件 / 20 行（同日 G14 参数项）→ 12 文件 / 18 行（同日 G06 末批删掉 `AuthController` 两处超长 `data.put` 行）→ **0 / 0**（同日 G21 逐处折行，12 个文件命中清零）） |
| 方法体 >50 行（#8 / 红线 #4） | 下方命令块 ②（输出 `文件:起始行(体量)`）；签名正则**须排除 `^    @` 注解行**，否则 `@GetMapping` / `@Value` 会被当签名导致行号偏移、误报 | **0 命中**（application 0 / domain 0 / web 0；2026-12-03 取证 23 个 = application 14 / domain 7 / web 2，2026-12-04 随 G14 参数项整改复跑仍 23，同日随体量项 web 批收敛为 21、domain 批再收敛为 **15**、application 批收敛为 **1**；余 1 个 `RelationPathDomainService:34(88)` 为**零调用方死代码**（整类 JaCoCo `1/74`），**2026-12-05 经用户点名授权整类删除后本项归零、命令块 ② 输出为空**，取证链见台账 §4 G14 余项删除记录） |
| ≥6 参**业务方法**（#4 / 红线 #4） | 命令见 [docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §8 的「G14 参数个数」计数块（该 awk 为该指标唯一真源，须保留 `index(sig," record ")` 排除口径） | 业务方法 **0 个**（≥6 参声明 24 处全为数据载体：`record` 头 15 + 领域事件 `of()` 工厂 9；原 23 个业务方法于 2026-12-04 随台账 G14 参数项整改封装归零；声明总数 23 → 24 是同日台账 G28 新增的 `domain.entity.AiEntryDraft.AiDraftNode`（13 参 record 头），业务方法计数仍 0） |
| 弱类型返回值（#6 / 红线 #17） | `grep -rn --include='*.java' -E 'public +(Result\|ResponseEntity)<(\?\|(PageResult<)?(Map\|Object))\|List<Map<' family-tree-web/src/main/java/com/mouhin/family/tree/web/controller \| wc -l`（与台账 G06 的 `--include='*Controller.java'` 全仓口径**同为 0**，因本仓库无 `web/controller` 之外的 Controller；`<\?` 分支为 2026-12-04 补入，见基线列告警） | **0 命中**（2026-12-03 取证为 32 命中 = 29 端点 + 3 局部；2026-12-04 随台账 G06 首批收敛为 25、第二批收敛为 18、第三批收敛为 6、末批 `AuthController` 六端点改具名 VO 后**归零**；`Result<Map` 字面在 controller 目录亦由 17 行 / 10 文件降到 **0**）。⚠ `(PageResult<)?` 分支不可省，否则 `Result<PageResult<Map<String, Object>>>`（原 `TimelineController:58`）会漏判。⚠ `<\?` 分支同样不可省：原命令只列 `Map\|Object`，把 `ResponseEntity<?>` / `Result<?>` 判为合规，2026-12-04 补入该分支后当场命中 **3 处**（`PhotoController`:155、`AvatarController`:100、`DeathAnniversaryController`:35），同日随台账 G06 通配符补充批收紧后归零——「Controller 层红线 #17 归零」自本日起才是全口径结论，此前仅指原命令口径。残余弱类型不在本命令口径内（**2026-12-05 口径订正**）：原记「app/domain 7 处」由 `grep 'public Map<'` 派生，而 **Java 接口方法声明不带 `public`**，致 5 个仓储计数端口结构性漏判；改用台账 §8 的接口感知命令（须带 `grep -v '='`）后为 **17 个方法声明 / 11 文件**，分两组——① 设置键值合并 **6 处**（`FamilySettingDomainService`:32、`PlatformSettingDomainService`:37/:55、`FamilySettingApplicationService`:53、`PlatformSettingApplicationService`:144/:153），键域已随台账 G06「枚举键批」收紧为 `Map<FamilySettingKeyEnum, String>` / `Map<PlatformSettingKeyEnum, String>`（全仓 `Map<String, String>` 由此 **33 → 5 处**、双查 `.getCode()` **10 → 0**）；② 批量计数 / 绑定索引 `Map<Long, Long>` **11 处**（端口 5 处 `FamilyNodeRepository`:137/:145、`FamilyMemberRepository`:80/:88、`FamilyRelationRepository`:134 ＋ infrastructure 实现 5 处 ＋ `FamilyUserNodeApplicationService`:156）。两组的 #17 字面残余已按 G1 路径 3 批量登记为 [docs/exceptions/EX-20261205-001.yml](docs/exceptions/EX-20261205-001.yml)（**`status: approved`，2026-12-05 经用户点名签字，`expiry: 2027-06-30`**；批准只覆盖签字当次的 **17 个声明 / 11 文件**，计数上升即须重新签字），websocket 的 7 行 / 3 文件 `Map<String, Object>` 与 `Map.of(...)` **经复核不属 #17 射程**——#17 判返回类型，而该处全为 `void` 方法内的序列化实参、私有方法形参与 Spring 强制签名（属处置动作 ⑤ 的载荷具名化质量项，见台账 §3 G06 残余口径复核）；**该质量项已于 2026-12-05 落地**：出站 6 处改用 `web.websocket.WebSocketFrame` 的具名信封与载荷 `record`（零 wire 变更，帧形状由 `WebSocketFrameTest` 6 例的整帧字符串断言锚住），余 **1 处**即 `FamilyWebSocketHandshakeInterceptor`:53 的 Spring `HandshakeInterceptor` 强制签名，不得改（见台账 §3 G06「载荷具名化批」） |
| domain 层框架注解（红线 #13，自检清单无对应可判项） | `grep -rn --include='*.java' -E '@(TableName\|TableField\|Select\|Mapper\|RestController\|Transactional)' family-tree-domain/src/main \| wc -l` | 0（`@Service` / `@Component` 属 ADR-004 允许，不在本命令口径内；2026-12-03） |
| domain 引用 `common.dto`（#23 / D2） | `grep -rln --include='*.java' 'family\.tree\.common\.dto' family-tree-domain/src/main` | **0 命中**（原 1 个文件 = `domain.service.FamilyTreeDomainService`，台账 G19 登记；2026-12-04 随该服务的 `buildTree` / `buildSubTreeForNode` / `buildNodeDetail` 改返回 `domain.entity.FamilyTreeNode` / `FamilyNodeDetail`、由 app 层转 VO 而归零，`src/test` 侧同步归零） |
| web 越层 import domain 内部类型（#23 / 红线 #13） | `grep -rn --include='*.java' 'com\.mouhin\.family\.tree\.domain\.\(repository\|entity\)' family-tree-web/src/main` | **0 命中**（原 4 文件 / 9 行；2026-12-04 随台账 G11 整改后 **repository 直引归零**、余 5 行全为 entity 直引；同日随台账 G06 首批再收 `VersionControlController`:6/:7/:8 三行，余 `PhotoController`:11、`TimelineController`:9；该 2 行于 **2026-12-08 随台账 G11 残余批归零**——`PhotoController` 改传 `common.dto.PhotoCreateDTO`、`TimelineController` 改调 `TimelineApplicationService.listEventVOs`，转换与取数分支下沉 app 层。注意本命令口径仅 `src/main`，`src/test` 侧仍有 26 行 `domain.entity` 直引（测试可直接构造领域实体，不属红线 #13 射程） |
| 新表六字段与双方言对偶（清单 20 / C1，2026-12-05 随台账 G16 补行） | `grep -c 'CREATE TABLE' family-tree-web/src/main/resources/db/migration/*/*.sql \| awk -F: '{s+=$2} END {print s}'`（块数只作规模对照）；真判据是 `MigrationConventionTest` 单跑：`./mvnw -o -B -pl family-tree-web -am test -Dtest=MigrationConventionTest -Dsurefire.failIfNoSpecifiedTests=false`（`-am` 不可省，否则上游模块取 `~/.m2` 陈旧 jar 而编译失败） | `Tests run: 6, Failures: 0, Errors: 0`（两侧各 **51** 脚本（2026-12-23 随 V51 复测）、名集合等集、68 个建表块全为 V47 及以前，故"新表六列"断言当前**空跑**属预期——由第 3 例 `auditColumnDetectorFlagsBaselineEraScript` 用 V43 反证探测器非恒真；**下一个 > V47 的新表**才触发该拦截，评审须看到该新表用例或另建探针复现。**第 4 例 `legacyAuditColumnAlignmentCoversBothDialectsEqually` 不是空跑**（2026-12-09 随 V48 补）：按集合等值断言 34 项 `create_time` 更名、23 项 `update_time` 更名、11 项 `gmt_modified` 补列差集、`creator` / `modifier` 两侧补列等集，并断言 V48 批内**无** `is_deleted` 补列（该禁列断言按版本作用域限定在 V48，故同日 V49 为 9 张白名单内容表补 `is_deleted` 不触发它，口径见 §0.1 与 C1）；**缺 V48 时 `scriptLines` 直接抛 `IllegalStateException`，故"漏一侧"当场转红（2026-12-09 实测反证：移走 mysql 侧 V48 → `Tests run: 4, Failures: 1, Errors: 1` + `缺少 V48 迁移脚本：mysql`，还原后 4/0/0；首轮曾假绿，因 `target/classes` 仍留旧脚本副本，反证须同时清该副本，见台账 §4 G16 护栏自证条）；**第 5 例 `calendarColumnAdditionsAlignAcrossBothDialects` 亦非空跑**（2026-12-22 随 V50 补）：断言 V50 两侧的 `ADD COLUMN` 列集合恰为 `death_calendar` 与 `anniversary_calendar`、前者仅落 `family_node`、后者仅落 `family_anniversary`、两侧表集合等集——该断言与一个**非空且指定**的集合等值，故探测器若恒假即当场转红，无需另设反证。**第 6 例 `relationCalendarColumnsAlignAcrossBothDialects` 亦非空跑**（2026-12-23 随 V51 补）：断言 V51 两侧的 `ADD COLUMN` 列集合恰为 `marriage_calendar` 与 `divorce_calendar`、两列均仅落 `family_relation`、两侧表集合等集；注入一支 `bogus_calendar` 实测转红、复原后复绿（首轮双引号注入被 shell 吃掉而假绿，注入复证须回读落盘 SQL） |
| 存量表逻辑删除静默启用护栏（C1 / §0.3，2026-12-09 随台账 G16 评估批补行） | `./mvnw -o -B -pl family-tree-web -am test -Dtest=LegacyLogicDeleteGuardTest -Dsurefire.failIfNoSpecifiedTests=false`（**须带 `-am`**：不带时上游模块取自 `~/.m2` 的陈旧 jar，本轮即因此编译失败于 `PhotoCreateDTO` 找不到符号） | `Tests run: 4, Failures: 0, Errors: 0`（34 个 `@TableName` DO 中**恰白名单 9 张**声明 `deleted` 字段且与 V49 双侧表集合等集，正反双向拦截；第 4 例以 `family_photo`（应判有）与 `family_node`（应判无）探针反证两个检测器均非恒真，注入 `FamilyPhotoDO.deleted` 时首例如期报 `FamilyPhotoDO -> family_photo` 并已还原） |
| 覆盖率门禁真值（#34 / A11） | `grep -n 'minimum.line-coverage' pom.xml family-tree-*/pom.xml`（**必须带上 `family-tree-*/pom.xml`**：只查根 pom 会漏掉模块覆盖，正是 2026-12-02 把门禁误记为 `0.00` 的根因） | 根 `0.00` + 四个模块覆盖：application `0.7574` / common `0.15` / domain `0.55` / infrastructure `0.45`；`family-tree-web` 无覆盖项、继承根值（2026-12-04 为 `0.0612` / `0.4406` / `0.1167`，**2026-12-09 上调后复测**） |

**命令块 ①（单行 >120 字符，按码点计）**

```bash
find family-tree-*/src/main -name '*.java' | xargs python3 -c \
'import sys
R=[open(p,encoding="utf-8").read().splitlines() for p in sys.argv[1:]]
H=[sum(1 for l in r if len(l)>120) for r in R]
print("files=",sum(1 for h in H if h),"lines=",sum(H))'
```

**命令块 ②（方法体 >50 行，输出 `文件:起始行(体量)`）**

```bash
find family-tree-*/src/main -name '*.java' | while read -r f; do
  awk -v F="$f" '
    /^    (public|protected|private)[A-Za-z0-9_<>, \[\]\.]* [A-Za-z0-9_]+\(/ { if (!s) s=NR }
    /^    \}$/ { if (s && NR-s+1>50) {printf "%s:%d(%d)\n", F, s, NR-s+1}; s=0 }
  ' "$f"
done | sort -t: -k1,1 -k2,2n
```

- 不可机判项（如"是否贫血实体""聚合根是否唯一暴露"）依赖评审判断，AI 生成代码时须在 PR 描述里逐条说明落点，而不是留空。
- 新增 / 删除任一命令行时，须同步本表说明里的"18 行 / 11 条"计数与 §0.1 取证日期句（见 §0.1 真源优先级下方注）。

---

## 附录 A 决策与基线变更记录

> 记录通用模板三来源规范的分歧取舍，以及本仓库落地时新增 / 修正的基线约束，避免后续反复争论。
> **缩写说明**：BW / FT / KR 是模板来源项目的代号（原模板遗留，本仓库不含这三个项目），只用于说明"当初为何这样取值"；**可执行口径一律以"本仓库落地口径"列与 §0.3 剖面为准**，不得把三来源当作依赖或真源。

| 维度 | 来源分歧 | 本仓库落地口径 | 理由 |
|---|---|---|---|
| 日志方案 | BW / FT：`SLF4J` + `LoggerFactory` 显式声明；KR：优先 `@Slf4j` | 全仓一律 Lombok `@Slf4j`：2026-12-02 曾按 EX-20261202-002 包级豁免存量 68 个文件，**2026-12-05 经用户点名授权（"不要存在多种方式"）批量改写为 0 命中，例外记录转 `revoked`**；`src/main` 现 `@Slf4j` 62 个类 | 取值先取 KR 的现代写法、以豁免换取零 churn；实测该豁免会让两种形态长期并存且无法复核，用户要求收口后一次性 churn 67 文件（纯机械替换、零语义改动、编译与回归同批验证）比持续双轨更便宜 |
| `@author` / `@date` | BW / FT：所有类必须添加；KR：可选，鼓励 Git 元数据 | 可选；公共类须完整 Javadoc。**注意**：本仓库既有约定是"新建 Java 类补 `@author Family-Tree` + `@date`"（历史提交一致），沿用之，不反向批量删除 | 避免无意义 churn，同时保持仓库内既有风格一致 |
| 方法体长度 | BW / FT：推荐 ≤80 行；KR：目标 ≤50 行 | 红线 #4 为 **MUST**：≤50 行 / 参数 ≤5 / 方法名 ≤50 字符；**超出只能走 G1 登记**（PR 口头说明不算豁免） | 从严取值；§1 分级制生效后"目标"与"红线"不能并存两种语气 |
| 依赖注入 | BW：Controller 注入接口（未强制构造器）；FT / KR：强制构造器注入 | 强制构造器注入，**全仓唯一形态**：`src/main` 字段 `@Autowired` 命中 0（2026-12-02 起）；测试侧 `web.integration` 原 8 个文件 / 30 处字段注解于 **2026-12-05 经用户点名授权**改写为类级 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` + `private final` + 显式构造器，全仓命中归零、EX-20261202-003 转 `revoked` | 可测试性与依赖可见性更好；取值先按"红线只管生产代码"豁免测试装配，实测该豁免让两种注入形态长期并存且新测试无从判依，收口成本低于持续双轨 |
| 层间转换 | BW：未规定；FT：`final` 工具类 Converter；KR：优先 MapStruct | **MapStruct 尚未引入**（根 pom 无该依赖）：现状统一手写 `final` 转换器并集中在 `infrastructure.converter`（34 个，EX-20261202-001）；引入 MapStruct 属依赖变更，须走 Part F。**2026-12-09 措辞订正**：原 §0.2 与 C4 写作"新代码优先 MapStruct"，与本行及 D5 的 pom 事实直接冲突（照该表述写代码即编译失败），已统一改写为"沿用 `infrastructure.converter` 手写 `final` 形态" | 不得在代码里凭空使用未声明依赖的注解（会编译失败）；红线不得要求一种在本仓库编译不过的形态 |
| 架构风格 | BW：传统分层；FT：DDD；KR：COLA | 统一采用 COLA 骨架（物理落点见 D1 / D2），按 §0.3 单体剖面解释；吸收传统分层的 Query 对象规约与 DDD 的实体 / 值对象 / 聚合 / 领域事件 | 一套骨架可避免多模板并存导致的规则分裂 |
| 端口命名 | KR 理想结构统一 `Gateway`；本仓库历史用 `Repository` | **数据库端口 `Repository` / `RepositoryImpl`，外部服务端口 `Gateway` / `GatewayImpl`**（§0.3、A1.7、D3 唯一口径） | 新代码不得为同一张表另起第二种后缀 |
| 事务边界 | KR：`CmdExe` / `QryExe` 一个执行器一个事务；本仓库：`XxxApplicationService` 方法 | 现状即合规（`CmdExe` 目录 0 个）；单方法 >8 个协作者或出现分支化用例时才拆执行器（§0.3、ADR-005） | 为不存在第二形态的代码先造一层，属反向动机 |
| 审计字段 / 逻辑删除 | 华山版六字段 + `is_deleted` + `@TableLogic`；本仓库存量三字段、物理删除 | 新表一律六字段；存量表的同义过渡口径**已于 2026-12-09 作废**：V48 把 34 张表的 `create_time` / `update_time` 更名为 `gmt_create` / `gmt_modified` 并补 `creator` / `modifier`（DB 默认 `'sys'`），逻辑删除不在该批范围（§0.3、C1、ADR-006 同日推翻条）。**同日 V49 再经点名授权把逻辑删除按 9 张白名单内容表启用（纯追加列带默认值 0，全局 `logic-delete-field: deleted` 生效、无 `@TableLogic`），双侧同日落地——生产侧随 v106 于 2026-12-09 20:21:46 CST 停机发版执行**。**机制化（2026-12-05，随台账 G16）**：新表六字段与双方言对偶由 `family-tree-web` 的 `MigrationConventionTest` 随 `./mvnw verify` 硬拦截（基线常量 `SIX_FIELD_BASELINE_VERSION = 47`）；"全局 `@TableLogic`"的表述统一订正为"全局 `logic-delete-field: deleted` 接管、`@TableLogic` 命中保持 0"，且新表出现 DO 字段 `deleted` 属**预期启用**、不属"为个别表单独启用"的禁止形态（见 C1、§0.3 逻辑删除行与 ADR-006 的口径订正） | 改存量表属破坏性迁移，需单独授权，不得夹进功能 PR；机制拦截落地前该基线只存在于文档、无一处实例，故先补门禁再谈存量改造 |
| 自检清单 | BW 14 项；FT 22 项；KR 31 条（在分册） | 合并去重为 36 项（其中 8 项领域层设计为 COLA 必查），并补"清单校验方式"小节：**18 项**可机判命令（8 项取证 2026-12-02，6 项 2026-12-03 补入，2 项 2026-12-04 补入，1 项 2026-12-05 随台账 G16 补入，1 项 2026-12-09 随台账 G16 评估批补入），覆盖 17 条红线中的 **11 条**，余 6 条依赖评审 | 覆盖全部来源检查点，去除重复表述；2026-11-30 新增接口返回值检查项；2026-12-03 扩容机判表（见本表末尾 2026-12-03 各行）；2026-12-04 补覆盖率门禁真值行（见本表末行）与参数计数行（G14 参数项闭环，见下表）；2026-12-05 补新表六字段行（G16 机制批，属 Part C 数据规约校验，不新增红线覆盖）；2026-12-09 补存量逻辑删除护栏行（G16 评估批，属 §0.3 剖面与 Part C 校验，同样不新增红线覆盖） |
| 文档形态 | BW / FT：全文内嵌；KR：红线 + `docs/` 分册 | 红线 Always-on（§1，MUST）+ 分册按需（默认 SHOULD）+ 任务路由表；分册与本仓库 pom / 目录冲突时，分册为错（§0.1） | 兼顾"必须遵守"与"按需细查"，并给出真源优先级避免文档漂移 |
| 接口返回值类型（2026-11-30 新增） | 三份来源规范仅约束"查询入参 >2 个禁用 `Map`""ORM 不用 `HashMap` 接结果"，未统一约束对外接口返回值 | 对外接口与层间接口（含 Repository）禁止 `Object` / `Map` 及弱类型嵌套，必须返回显式定义的 DTO / VO / 领域对象；集合元素同样需为具名类型 | 弱类型返回值破坏接口契约可读性，无法在编译期校验字段，且与契约层定位冲突；动态结构走 G1 例外登记 |
| 时间字段命名（2026-11-30 修正） | 华山版：`gmt_create` / `gmt_modified`（现在时主动创建 / 过去分词被动更新）；三份来源规范简化为 `create_time` / `update_time` 且未写语义 | 回归华山版定义：新表统一 `gmt_create` / `gmt_modified`（`datetime`），补充语义说明；历史 `create_time` / `update_time` 曾视为同义过渡字段，**该过渡已于 2026-12-09 结束**——V48 经点名授权把 34 张存量表统一更名为 `gmt_create` / `gmt_modified`（DO 的 Java 属性名保留 `createTime` / `updateTime`，由 57 处 `@TableField` 映射），本仓库两侧自此同名、不再存在「同义字段」分支 | 与文档声明的基线《Java 开发手册》v1.5.0 保持一致；明确语义可避免把"更新时间"当创建时间等误用 |
| 基础字段扩展（2026-11-30 新增） | 华山版强制三字段并给出 `is_deleted` 正例，未定义创建 / 修改人字段 | 扩展为六个必备字段：`creator` / `modifier`（`varchar(64)`）、`is_deleted`（`unsigned tinyint`，1 删除 0 未删除） | 满足审计与逻辑删除的通用需求；类型统一避免各项目自行发挥，`is_deleted` 沿用华山版正例 |
| 六字段机制化（2026-12-05 新增，随台账 G16） | C1 / §0.3 / ADR-006 三处原文仅写"新表一律六字段"，实测**无任何机制拦截**（G16 半问题②）；同时 §0.3 与 ADR-006 的"必须全局 `@TableLogic` 生效"与 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 2 节"`@TableLogic` 命中须为 0，全局 `logic-delete-field` 已接管"直接冲突；ADR-006"禁止为个别表单独启用逻辑删除"又把 C1 强制的新表形态判成违规 | ① 新增 `family-tree-web` 的 `MigrationConventionTest`（3 例，随 `./mvnw verify`）：对**版本号 > 47** 的每个 `CREATE TABLE` 断言六列齐备 + 双方言脚本名互为等集 + 版本号不重复，基线常量 `SIX_FIELD_BASELINE_VERSION = 47` 冻结存量豁免；② 冲突处按 §0.1 真源优先级判**分册与 ADR 为错**：统一为"全局 `logic-delete-field` 接管、`@TableLogic` 保持 0、新表出现 DO 字段 `deleted` 属预期启用"，三处（§0.3 逻辑删除行、C1 两个 bullet、ADR-006 决策/禁止/已知隐患/授权边界）同日对齐；③ **未执行**存量表的 ALTER（半问题①；此前提作的"34 张"是**建表口径**而非改造范围——范围须逐表判定哪些仍在用，见 §0.1 下条。现网 2026-12-06 只读枚举实测 `family_tree` = **35** 张（34 业务表 + `flyway_schema_history`），"生产库 64 张含已剔除活动表"一说已证伪），须另行点名授权 + 停机窗口 + 双侧库同步 + 备份回滚，方案落台账 §4 G16 | 机制化前"下一个新建表"是否合规完全取决于评审是否读到 C1；实测双方言 47/47 脚本名完全等集、68 个建表块，故扫描成本可忽略。**反证已做**：注入缺列的 `V48` 探针 → 门禁按方言报缺 5 列；补齐 → 绿；只留 mysql 半边 → 等集断言失败。踩坑记录：删探针后 `target/classes` 仍留旧副本导致首轮反证假绿，须同时清 `target/classes`（同 ADR "package 不带 clean 复用旧字节码"族）；该测试放 `family-tree-web` 因该模块继承根 pom 阈值 `0.00` 只报告，不动四个门禁模块数值 |
| G16 存量改造评估与逻辑删除护栏（2026-12-09 新增，随台账 G16 评估批） | C1 / §0.3 / ADR-006 三处只写「改存量表需点名授权」，无一处机制能发现存量 DO 悄悄出现 `deleted` 字段；同时台账 G16 条件 ④「DO 加字段 = 该表查询语义当场改变」与条件 ①「历史值语义须先定义」在 2026-12-05 登记时只给了禁令、未给逐表证据 | ① 新增 `LegacyLogicDeleteGuardTest`（3 例，落只报告的 `family-tree-web`）把该禁令转为 `./mvnw verify` 硬拦截，并给「白名单 + 双侧 ALTER 迁移」留唯一合法路径；② 逐表评估后**存量 ALTER 结论为不立项、范围 0 张**（34 表全在用；`creator` / `modifier` 无真源且 `operation_log` 已承担操作人审计；`is_deleted` 与「有删除路径 + 含唯一索引」的 12 张表冲突（11 张属"删除后重建同键"复活流，第 12 张 `family_timeline` 有删除路径但唯一键随源自增不复用、属派生数据）（现网实测 17 张唯一键表 / 23 个 `uk_`，原记 11 张系误抄）；10/11 张缺 `update_time` 的表为纯追加写入）——**同日经用户点名授权部分推翻，四列按 34 张执行，见下一行**；③ 归档语义改用显式 `status` 枚举（范式 V34）而非借审计列；④ 机判表补第 18 行（不新增红线覆盖） | 「不立项」是量化结论而非回避：否决理由逐条落到调用点与 SQL 形态上，护栏保证未来任何一张表被启用逻辑删除时是**显式决策**（改白名单 + 补双侧迁移）而非反射式加字段。生产 ALTER 与发版仍需点名授权，本轮零 `src/main` 改动、无产物 delta，故未发版 |
| V48 存量审计列对齐批（2026-12-09 新增，同日经用户点名授权推翻上一行的"不立项"） | 上一行判"不立项"的核心依据是 `creator` / `modifier` 无操作人真源（加列即伪造历史）与 `is_deleted` 撞唯一键复活流；用户改判后仍须回答"无真源时这两列写什么"，而 ADR-006 与 `data-and-migration-guideline.md` §一末条又禁止"只加列不加 DO 字段"的半套形态 | ① 双侧同名 [V48__legacy_audit_field_alignment.sql](family-tree-web/src/main/resources/db/migration/mysql/V48__legacy_audit_field_alignment.sql)：34 × `create_time` 更名 + 23 × `update_time` 更名 + 11 × 补 `gmt_modified`（四段式：`ADD NULL` → `UPDATE` 回填 `COALESCE(gmt_create, CURRENT_TIMESTAMP)` → 收紧 `NOT NULL DEFAULT CURRENT_TIMESTAMP`）+ 34 × 补 `creator` / `modifier`（`VARCHAR(64) NOT NULL DEFAULT 'sys'`，用户选定出厂值）+ 2 × 由既有 `creator_id` 回填 `family` / `family_snapshot`；mysql 160 条 / h2 171 条语句（h2 无 `MODIFY COLUMN`，拆 `SET DEFAULT` + `SET NOT NULL`），h2 另无 `ON UPDATE CURRENT_TIMESTAMP` 与 `COMMENT`；② **`is_deleted` 刻意不纳入**——加列而 DO 无 `deleted` 字段正属被禁的半套形态，且复活流冲突未解；③ DO 侧 Java 属性名**保留** `createTime` / `updateTime`，只加 57 处 `@TableField`（34 + 23），避免击穿 34 个转换器与全部 wire 键；唯一一处 SQL 字面列名 `RoleMapper`:25 改为 `gmt_create AS create_time` 保自动映射（`map-underscore-to-camel-case` 为真）；④ `MigrationConventionTest` 第 4 例把 V48 的双侧覆盖集合钉成等集断言（含"两侧均无 `is_deleted`"），`MysqlPersistenceIntegrationTest` 新增 `legacyAuditColumnsAlignedOnRealMysql` 在真实 MySQL 上查 `information_schema` | "授权推翻"不等于"上一行的证据作废"：三点否决理由仍成立，故本批只动**列名与补列**、不动删除语义，并把"两列现值不代表操作人"写进 C1 与 ADR-006 防误用。**行为中性已实测**：新列全带 DB 默认、无 DO 字段改名、`logic-delete-field` 触发面未扩大，`LegacyLogicDeleteGuardTest` 未改即绿。**生产侧已执行（上一行的"待点名授权"已于同日闭合）**：V48 经用户点名授权后随 **v105 停机发版**上线——停机 2026-12-09 15:38:21–15:40:22 CST（2m01s；该批改名会击穿仍在写的 v104，按 §11.3"含破坏性 Flyway 迁移的版本禁用蓝绿重叠"走 §6 停机路线），备份 `family_tree_native_20261209_150929.sql.gz`，`installed_on=2026-12-09 15:39:27`，复测见 C1 与 [deploy/ecs/RELEASE-LOG.md](deploy/ecs/RELEASE-LOG.md) 的 v105 条；反向脚本 [deploy/ecs/sql/V48-reverse-audit-column-renames.sql](deploy/ecs/sql/V48-reverse-audit-column-renames.sql)（57 条 RENAME，由 V48 程序化派生并断言为其精确逆）已入库但**未经演练**，且**该演练已于同日经用户裁决取消**（原话「V49之后不需要再回到V48」）——该件与 V49 那份均转为留档、**不作为回滚路径**（裁决全文见下一行的 V49 批与 [docs/architecture-decisions.md](docs/architecture-decisions.md) ADR-006 的 V49 授权边界条）；蓝槽仍持 `v104-local` 且 `replicas=0`，**未恢复发版前备份前不得 scale up**（原「未先执行反向脚本或恢复备份」两选一自该裁决起只剩后者一条）；本地 `family-tree-web/data/family_tree.mv.db` 若留有草稿 V48 的校验和会因 checksum mismatch 让 `CrossFamilyLinkProposalPersistenceTest` 转红（该点是唯一不覆写 `jdbc:h2:mem` 的 h2 用例），删该文件即解，见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 4 节 |
| V49 逻辑删除启用批（2026-12-09 新增，同日再经用户点名授权） | V48 批把 `is_deleted` 判为"不在范围内"，理由是复活流与 PII 销毁；用户随后以"删除标识开始处理，默认值0"点名授权启用，但该授权不能等同于"34 张全加"——G16 逐表判定条件仍然有效，且 `LegacyLogicDeleteGuardTest` 的白名单分支此前是空集（第 2 例空跑） | ① 双侧同名 [V49__enable_logic_delete_on_content_tables.sql](family-tree-web/src/main/resources/db/migration/mysql/V49__enable_logic_delete_on_content_tables.sql) 各 9 条 `ALTER TABLE ... ADD COLUMN is_deleted`（mysql `TINYINT UNSIGNED NOT NULL DEFAULT 0`、h2 `TINYINT NOT NULL DEFAULT 0`，纯追加列带默认值故无需四段式回填）；② 9 个 DO 加 `@TableField("is_deleted") private Integer deleted;`，**不加 `@TableLogic`**，由全局 `logic-delete-field` 统一生效；③ `LOGIC_DELETE_ALLOWLIST` 由空集扩为 9 张并加 `LOGIC_DELETE_ALLOWLIST_SIZE = 9` 防空跑，护栏新增"白名单 ↔ DO 声明"等集断言；④ `PlatformInspectionMapper.listAttachedOrphan` 两条 `@Select` 分支补显式 `is_deleted = 0`（MP 不改写裸 SQL）；⑤ 新增 `LogicDeletePersistenceTest`（4 例：`deleteById` 转 UPDATE、`delete(wrapper)` 与 `selectCount` 受控、非白名单表仍物理删除、巡检样本排除软删照片）；⑥ `MysqlPersistenceIntegrationTest` 顶版常量 48 → 49，"`is_deleted` 命中 0"断言改为"9 张且列形态为 `tinyint unsigned NOT NULL DEFAULT 0`"（该用例受 `MYSQL_IT_ENABLED` 门控，CI `mysql-integration` job 才跑真 MySQL） | 范围取 9 而非 34：逐表核对删除路径与唯一键后，12 张「含唯一索引 + 有删除路径」表排除（11 张属复活流冲突，`family_timeline` 属可再生派生数据且唯一键不复用）、11 张因无删除路径排除、`family_node`（级联不可复原）与 `family_snapshot`（PII 销毁）单独否决。**不建索引**：`is_deleted` 区分度极低（现网内容表行数 ≤ 211），单独索引无益，且会推高写入成本。**行为变更已锚定**：该 9 张表的删除语义当场由物理改逻辑，属 §0.3 剖面"白名单 + 双侧迁移 + 点名"唯一合法路径，而非静默启用。生产侧已随 v106 于同日 20:20:53–20:22:41 CST 停机执行（`installed_on=2026-12-09 20:21:46`，复测 `schema_top=49 / rows=49 / success=49`、`is_deleted` 命中 9 张），两侧顶版同为 V49、分叉闭合。**反向件演练已于同日经用户裁决取消**（原话「V49之后不需要再回到V48」）：V48 `7166d33e…` 与 V49 `11ad6b14…` 两份逆向脚本入库留档、不再在隔离副本演练，也**不作为回滚路径**；v106 之后的回滚只有一条——恢复发版前备份 `family_tree_native_20261209_201834.sql.gz`（否则 V49 窗口内的软删行会重新可见），见 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md) §11.3 与 [deploy/ecs/RELEASE-LOG.md](deploy/ecs/RELEASE-LOG.md) v105 / v106 条 |
| V50 农历口径批（2026-12-22 新增，随用户点名授权"处理批1批2批3 同时时间线，生日提醒相关的功能都按照农历排序"） | 日期双轨审计的实测结论是**只有出生侧真正双轨**（V12 起 `lunar_birth_date`、V38 起 `birth_calendar`），忌日与纪念日仅有农历展示串或干脆没有，无从回答"这条记录当初按哪个历法登记"，于是提醒计算一律按阳历同月同日重复——实测 1986 年八月十五对应 09-18、1987 年同期对应 10-07，农历录入者逐年错位最多 **19 天** | 给 `family_node` 与 `family_anniversary` 各补一条"重复口径"列（双侧同批、纯 `ALTER`、不含建表；**已随同日 v109 蓝绿零停机发版由起槽在生产执行**，复测 `schema_top=50 / rows=50 / success=50`），并把提醒与详情、时间线、GEDCOM、巡检一并按录入历法处理 | **否决掉的更宽方案**：曾拟补 7 列（含 `lunar_month` / `lunar_day` / `lunar_leap` 结构化列），按"每个构件须自证必要"复核后缩为 2 列——农历月日恒由阳历真值经换算表推出，落库即多写一份可漂移副本且须另配护栏；另实测确认**农历元组（年、月、闰后置、日）对阳历日期单调**，故"时间线按农历排序"与按阳历排序同序，可见变化只是每行的农历展示串与缺日期行沉底，若需要"农历月日跨年聚合视图"属另一议题、未在本批射程 |
| V51 婚姻双历法批（2026-12-23 新增，随用户点名授权"婚姻设置里面也需要保留阴历和阳历，填写的时候可以选择阴历还是阳历，基于选择和填写的计算对应的阴历／阳历"） | V50 批只把"录入历法"口径落到 `family_node.death_calendar` 与 `family_anniversary.anniversary_calendar`，`family_relation` 的结婚／离异两条日期仍无从回答"当初按哪个历法登记"，展示一律按阳历回显 | 给 `family_relation` 补 `marriage_calendar` / `divorce_calendar` 两条"重复口径"列（双侧同批、各 2 条纯追加 `ALTER`、不建索引、不回填；**已随同日 v110 蓝绿零停机发版由起槽（绿槽 8092）在生产执行**，复测 `schema_top=51 / rows=51 / success=51`）；写入侧沿用"阳历为唯一真值、只存重复口径"：`newRelation` 先 `BirthCalendarEnum.validateCode` 再"有阳历真值才落口径"，`applyEditableFields` 日期与口径同写、无口径则保留原值 | 与 V50 同论**刻意不落 `lunar_marriage_date` / `lunar_divorce_date`**——该表从未存过农历文本，农历串恒由 `LunarSolarUtil` 从阳历推导，加列即多写一份可漂移副本；亦不加索引（三值列选择性过低，现网 `family_relation` 236 行） |
| 审计列操作人真源（2026-12-09 新增，随台账 G34 / ADR-008） | C1 与 §0.3 在 V48 批写“两列无真源、由 DB 默认 `'sys'` 填充，补上填充器之前不得当审计结论”，而用户点名授权“新增数据时写当前登录人 id、修改数据时写 modifier”。落地需拿到操作人，但 app 层 **84** 个 `domain.repository` 写方法声明与 **94** 处真实 `@Transactional` 用例均不收操作人，逐方法改签名属全站重构 | ① 真源取**会话**而非方法签名：新增 `web.filter.OperatorAuditContextFilter`（order 4，在 Spring Session 包装与会话写闸门之后、MVC 拦截器之前）读 `SESSION_USER_ID` 写入 `common.util.OperatorContextHolder`（`ThreadLocal`，`finally` 中 `clear()`，满足红线 #8）；② 新增 `infrastructure.config.AuditFieldMetaObjectHandler` 实现 `MetaObjectHandler`，由 `MybatisPlusAutoConfiguration` 的 `getBeanThen` 全局装配（装配点唯一，故不得再写第二个）；③ 34 个存量 DO 与新表模板补 `@TableField(value = "creator", fill = FieldFill.INSERT)` 与 `@TableField(value = "modifier", fill = FieldFill.INSERT_UPDATE)`；④ 无登录态保留旧值或落 `sys`、`update(null, wrapper)` 不填充，取“少报不错报” | 三项否决理由：改 84 个签名改动面最大且与既有事务单元冲突；本仓库身份真源是 `HttpSession` 的 `SESSION_USER_ID` 而非 Spring Security 的 `SecurityContext`；逐表 AOP 会造出 C4 禁止的第二套转换形态。**已知代价**：`modifier` 语义变为“最后一次由登录用户触发的写”，V48 之前的历史行不变。**验证**：22 例（4 个新测试类 21 例 + `WebMvcConfigTest` 1 条装配断言）+ 真实 h2 落库断言列值；两条静默陷阱（未登记 `fill` 则不回调、登记后绕过判空策略致 H2 23502）已入 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) 第 8 节。**反向件与本批无关**：该批零 schema 变更、零 wire 变更。**生产侧已随 v107 于 2026-12-10 08:05:56 CST 按 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md) §11.2 蓝绿零停机上线**（零迁移 delta，故不触发 §11.3 禁令、不需 `repair`；登记见 [deploy/ecs/RELEASE-LOG.md](deploy/ecs/RELEASE-LOG.md) v107 段）；但**现网登录态写入的 `creator` 真值尚未取证**（切流后 5 张内容表 `<>sys` 命中 0、`operation_log` 末行属无登录态哨兵，该读数与 DB 默认 `sys` 不可区分），正证待真实用户写操作后复核 |
| SNAPSHOT 条款（2026-12-02 修正） | 模板原文"线上不依赖 `SNAPSHOT` 版本"，与本仓库 `1.0.0-SNAPSHOT` 自相矛盾 | 改为"不得依赖**外部** SNAPSHOT"；仓库自身 SNAPSHOT 与发布 tag / 镜像策略见 Part F | 按原文逐字执行即违规，属"照做就错"的模板遗留 |
| CI 门禁表述（2026-12-02 修正） | 模板原文"提交前门禁：`test` + `checkstyle:check` + `spotless:check`" | 实际门禁是 `./mvnw verify` + 前端 `node --check` / `node --test` + `mysql-integration`（MySQL 8 + Flyway）；本仓库**未配置** Checkstyle / Spotless / PMD（G2）。**该行状态已于 2026-12-05 随台账 G17 改变**（Checkstyle 现为硬门禁，见下一行；PMD 于 **2026-12-09** 决策为"经评估不排期"而非待办，见 G2 的 PMD 决策条与台账 G17 残余 ③；Spotless 经实测否决），本行保留仅记录 2026-12-02 当时的模板修正 | 不得让规范声称存在并不存在的拦截能力，否则评审会误信"已过门禁"；同理，门禁真正生效后也不得继续写"无门禁" |
| 红线机判门禁落地（2026-12-05 新增，随台账 G17） | G2 原写"未配置 Checkstyle / Spotless"，而 §1 红线是 MUST——无机判拦截时"当前合规"只在取证当刻为真，新代码可静默重新引入；用户选定的落地形态是 Checkstyle **+** Spotless + google-java-format | ① 落地 [config/checkstyle/checkstyle.xml](config/checkstyle/checkstyle.xml)（当批 17 个检查，口径与「清单校验方式」表同源、只扫 `src/main`、只收录已归零项；现扩为 18 个，第 18 项 `UnusedImports` 于 2026-12-06 入表，见 G2）+ [suppressions.xml](config/checkstyle/suppressions.xml)（仅 `domain.event` 的 9 个 `of(...)` 工厂豁免 `ParameterNumber`，属 A3 明文的数据载体），绑 `validate` 为硬门禁，`severity=warning` + `violationSeverity=warning` 使 `checkstyle.failOnViolation` 成为唯一开关；② **Spotless + GJF 经完整落地实测后否决并撤回**：GJF(AOSP) 在改动集上**新增**红线违规（单行 >120 字符 7 行 / 方法体 >50 行 8 个；且本批 18 个内容文件被重排后另有 7 个方法 >50 行），GJF 无列宽配置项、合并多行 Javadoc 与重排 MyBatis 长 SQL 拼接，全仓收敛需 churn 623 文件；格式化类红线改由 `LineLength` + `FileTabCharacter` + 行尾空白三项承担，`fetch-depth: 0` 随之撤回；③ [Dockerfile](Dockerfile) 补 `COPY config config`（`package` 亦经 `validate`）；④ ci.yml 补 `if: failure()` 上传 `surefire-reports` 与 `checkstyle-result.xml`，使红跑无需 Actions 读权限也能定位 | 门禁必须"先证其真的拦截再宣称存在"：当批 17 个检查逐一用故意违规探针反证命中（第 18 项 `UnusedImports` 另于 2026-12-06 入表时反证，见 G2）（`MethodLength` 须单语句 53 行探针才触发，压缩写法不命中，属按行计数口径）。GJF 的否决来自 A/B 实测而非偏好——pristine HEAD 与被格式化副本在同一门禁下对比，命中数从 0 变 7 行 / 8 个即证据。**踩坑**：`FileTabCharacter` 只能挂 Checker（挂 TreeWalker 报 "TreeWalker is not allowed as a parent"）且无 `message` 属性，两者写错时该检查会静默不产出命中、首轮的 "0 命中" 是假阴性，须复测；XML 属性值内不能写字面 `<`（用 `&lt;`） |
| 已知版本陷阱位置（2026-12-02 修正） | 模板把具体版本坑写在正文附录 | 迁出为 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)，§2 路由表指向该文件 | 具体版本问题是本仓库事实而非通用基线，属分册内容（G3"项目特有经验沉淀到 docs"） |
| `switch` 穷举表达式（2026-12-03 修正） | 华山版基线（Java 8 时代）"每个 `switch` 必须有 `default`"；本仓库 JDK 21 已大量使用 `case X ->` 穷举式 `switch` 表达式 | 红线 #10 与 A7 增加例外：枚举 / 密封类型的**穷举式 `switch` 表达式**由编译器完备性保证，不要求 `default`；语句式 `switch` 与 `String` 入参仍要求 | 原口径下补 `default` 是死分支（编译器已拒绝漏分支），且本仓库 `AvatarController.getAvatar` 等既有写法会被自己判违规；红线不能与编译期保障对立 |
| 行长度量口径（2026-12-03 修正） | 华山版与模板均写"单行 ≤120 字符"，未定义度量单位；实测时误用 `grep -E '.{121,}'` | 红线 #3 明确按 **Unicode 码点（字符）** 计，非字节；机判命令改用 Python（见校验表命令块 ①），并记录旧命令的虚高值 | BSD/macOS `grep` 的 `.` 按字节匹配，中文 1 字符 = 3 字节：同批代码字节口径报 91 文件 / 263 行，字符口径为 **14 文件 / 21 行**（该行为 2026-12-03 快照，2026-12-04 随台账 G14 参数项整改复跑为 **13 文件 / 20 行**，同日随台账 G06 末批为 **12 文件 / 18 行**，同日随台账 G21 逐处折行后为 **0 文件 / 0 行**），差 12 倍会导致整改清单严重失真 |
| 机判表扩容（2026-12-03 新增） | 原「清单校验方式」仅 8 行，红线 #4（方法体量）、#13（domain 纯净）、#17（弱类型返回值）无命令，只能靠评审 | 扩为 14 行并逐条给出可复现命令与 2026-12-03 基线（方法体量 23、弱类型返回 32 = 29 端点 + 3 局部变量、domain 框架注解 0、domain 引 `common.dto` 1 文件、web 越层 import 4 文件 9 行） | 红线是 MUST，无机判口径时"当前合规"无法复核；命令块 ② 特意排除 `^    @` 注解行——含注解的旧命令实测虚报到 26 |
| 覆盖率门禁表述（2026-12-04 修正） | §0.1 / A11 / G2 / 清单 34 均写阈值 `0.00`、"只上传不阻断""达标是趋势而非阻断" | 阈值由**模块 pom** 覆盖：application `0.7574` / common `0.0612` / domain `0.4406` / infrastructure `0.1167`，仅 `family-tree-web` 继承根 pom `0.00`；`coverage-check` 绑 `verify`，四模块为**零余量硬阻断**（该行登记的是 2026-12-04 的真值订正，阈值数值已于 2026-12-09 上抬，见下一行） | 2026-12-02 取证命令 `grep -n 'minimum.line-coverage' pom.xml` 只查根 pom，漏掉四个模块覆盖（该覆盖自 `c4c1a33` 起即存在），导致全文六处同源表述集体失真；实跑 `jacoco:check@coverage-check` 四模块均输出 `All coverage checks have been met`，证明门禁生效。修正后 AI 生成代码须按 A11 的"新增未覆盖行即让 `./mvnw verify` 失败"约束配套单测，而不是把覆盖率当趋势值 |
| 覆盖率阈值上抬（2026-12-09 新增，随台账 G27 残余 / G17 残余 ②） | G2 阶梯只写「0.40 → 0.55 → 0.70 按序抬升，每步单独提交」，但四模块阈值自 2026-11-30 设立后全程未动，与 A11 反复记录的实测上抬（infrastructure 一度达阈值的 **4 倍**）脱节——阈值不跟抬，门禁对新增未覆盖行的保护强度就停在设立当日的画像 | infrastructure `0.1167 → 0.45`、common `0.0612 → 0.15`、domain `0.4406 → 0.55`；**application 保持 `0.7574`**（实测 `0.8187`，相对余量仅 `1.08×` 且用例基数最大）、**`family-tree-web` 仍不加门禁**（继承根 `0.00`，只报告）。各 pom 行内注释同步改写为「上调日期 + 当次实测」 | 取值按实测下调取整并留可计量的头寸：上调后 common 仍可容 **55** 条新增未覆盖行、domain **73** 条、infrastructure **119** 条（算法 `covered/thr − 总行数`）。抬幅刻意小于 G08 / G26 攒出的增量，避免把 A11 的「新增未覆盖行即红」变成「任何改动即红」。**全量 `./mvnw -B clean verify` rc=`0` / `BUILD SUCCESS` / 3:44，五处 `All coverage checks have been met`**（CSV 数值与 2026-12-08 逐项等值，本轮零 `src/main` 改动）；非空转反证用 `-Djacoco.minimum.line-coverage=0.99` 触发 `Rule violated` + BUILD FAILURE。踩坑：`-D` 用户属性能覆盖 pom 属性，反证须写在**单模块 `jacoco:check`** 上而非重跑全量 |
| 规范文件间接线（2026-12-03 修正） | 正文以纯文本写"见整改清单 G19 / G15"（无链接），[docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) 未入 §0.1 分册索引与 §2 路由表，ADR-005 全文零引用，[docs/coding-guideline.md](docs/coding-guideline.md) 入索引但路由表 0 次 | G15 / G19 改为指向台账的真链接；台账补入 §0.1 索引与 §2 路由；§0.3 事务边界行与 D4 / D8 补 ADR-005 指针；§2 新增"通用规约细目"与"规范偏差 / 例外 / 整改进度"两行，并声明与 Part A 重叠处以本文件为准 | §2 尾注与 §0.1 索引要求"路径必须真实存在且被路由"，未接线的分册等于不存在；ADR-005 是本仓库事务边界的真源决策却无引用，读者会以为未落 ADR |
| 文档定位声明（2026-12-03 新增） | 标题沿用通用模板名《AGENTS.md — 通用规范》，容易被当作可跨仓库移植的模板执行 | §0 开头补"本文件是 Family Tree 仓库的项目真源规范"，并声明 §0.1 / §0.3 已填实际值、占位符未填即规范未落地的前提；附录 A 的 BW / FT / KR 仅作历史取值说明 | 本仓库已按项目事实改写 §0.1 / §0.3 / G1 / G2，若仍标榜"通用"，读者会把三个来源代号当依赖或真源，与 §0.1 真源优先级冲突 |
| Controller 返回类型豁免（2026-12-04 新增） | D6 与红线 #17 原文只写"Controller 统一包裹 `Result`"，未给非 JSON 响应留出口；实测按"返回类型不以 `Result` 开头"筛出 9 处，逐条复核后 **0 处**属真违规、**8 处**属合理例外、**1 处**（`MenuController:38` 的 `ResponseEntity<Result<List<MenuVO>>>`）属正则误判 | D6 增加「非 JSON 响应豁免」条：视图名 / 文件流 / 监控抓取文本 / 重定向四类可不套 `Result`，须在方法 Javadoc 标明豁免类型，且**豁免只免 `Result` 包裹、不免红线 #17 的显式返回类型**；台账另存筛查命令（[docs/agents-md-gap-remediation.md](docs/agents-md-gap-remediation.md) §8 的 G31 行），**机判表不新增该行** | 照字面执行会把 `/api/metrics` 的 Prometheus 文本、GEDCOM 下载流包成 `Result`，直接破坏监控抓取与下载；该判定需人工分类，进机判表只会制造假精度并连带改动"15 行 / 11 条"计数（G31 决策当次为 15 行，2026-12-04 随参数计数行扩为 16 行，见台账 G31） |
| 参数计数入机判表（2026-12-04 新增） | 红线 #4 的"参数 ≤5"此前只在正文写、无命中数，G14 参数项整改前只在台账 §8 留一条 awk；两个口径（**≥6 参声明总数** vs **扣除 `record` 头与 `of()` 工厂后的业务方法数**）易被混用，12-02 的"24 个"与 12-03 的"23 个"即同一批代码的两种说法 | 机判表新增「≥6 参**业务方法**」一行，基线 **0 个**，命令以台账 §8 的 G14 计数块为唯一真源；A3 补参数条目写明 `record` / `of()` 工厂属数据载体不计违规；`OperatorContextDTO` 作为 `userId` / `username` / `ipAddress` 三元组的默认封装载体（web → app 传参） | 整改归零后若无机判口径，新代码重新引入 6 参方法无法复核；该 awk 可稳定复现（本行新增当次复跑 `>=6 total=23 record=14 of=9 业务方法=0`；同日台账 G28 后为 `total=24 record=15`，以机判表该行与台账 §8 为准），与 G31 的"需人工分类"性质不同，故值得入表 |
| domain 依赖剖面收窄（2026-12-04 新增，随台账 G19） | §0.3 剖面只放宽命名与物理模块归属，未规定 domain 的**编译依赖粒度**；原文写"domain 仅依赖 common"，实测却整包引入 `spring-boot-starter`（带 `spring-boot` 运行时与 logback 后端），且 `FamilyTreeDomainService` 直接返回 `common.dto.TreeNodeVO` / `NodeDetailVO`，与 D2「domain 禁引 `common.dto`」冲突 | [family-tree-domain/pom.xml](../family-tree-domain/pom.xml) 的 `spring-boot-starter` 替换为 `spring-context`（`@Service` 所需）+ `slf4j-api`（日志门面），`jackson-databind` 保留（理由见 ADR-004）；树形 / 详情改用领域视图对象 `domain.entity.FamilyTreeNode` / `FamilyNodeDetail`，VO 组装下沉到 `FamilyTreeApplicationService` 私有转换器；D3 新增「领域视图对象」条写明其可变形态不受值对象不可变要求约束、且不得携带序列化注解 | 红线 #13 的"纯净"此前只判注解与反向依赖，未判依赖粒度与契约类型引用；不收紧则 domain 可持续经 `common.dto` 拿到展示契约，而"为凑不可变把增量构建树硬改成 `record`"属反向动机。**验证**：`grep -rln --include='*.java' 'family\.tree\.common\.dto' family-tree-domain/src` = 0；domain 的 compile / runtime 依赖树无 `spring-boot*` 与 logback |
| 端口泛型逃逸修复（2026-12-04 新增，随台账 G28） | D3 要求 `Gateway` 参数与返回值均为领域对象，而 `AiChatGateway.<T> T chatForEntity(String, String, Class<T>)` 把调用方（app / web 侧）的 VO 类型当参数传回——`AiSmartEntryVO` 因此同时出现在 `domain.gateway`、`infrastructure.ai` 与 `application` 源码；修复需改接口签名，与 A4「不允许修改已有接口方法签名」冲突 | 删除泛型方法，改为 `AiEntryDraft chatForEntryDraft(String systemPrompt, String userPrompt)`（新增 `domain.entity.AiEntryDraft` 及其 2 个嵌套 `record`，端口以 JSON 反序列化出领域对象），`AiApplicationService` 新增 `toSmartEntryVO` / `toAiNodeVO` / `toAiRelationVO` 做领域 → VO；对外 JSON wire 键名不变 | A4 属 Part A 的 SHOULD，而 D3 / A1.7 的端口契约是红线 #13 射程；保留签名即保留违规通道（下一个调用方可继续传新 VO）。**未采用**"保留泛型但只允许 domain 类型"的折中：运行期无法强制，且 `Class<T>` 令牌本身仍是展示层入口。唯一实现方 2 个（`SpringAiChatGatewayImpl` / `DisabledAiChatGatewayImpl`）、调用方 1 个（`AiApplicationService`），改动面可控；`record` 无 `-parameters` 亦可反序列化（组件名在 class 文件里），已用 `AiEntryDraftTest` 3 例锁定 |
| 客户端错误异常须建条（2026-12-06 新增，随台账 G32） | D6 原文只写"HTTP 状态码语义须与错误类型对齐"，未说明该 advice 的生效机制是**一型一条、缺条即兜底**；本地实跑六型畸形请求（截断 JSON、非数字路径变量、以 JSON 打 `multipart` 端点、multipart 缺部件、缺必需 `@RequestParam`、不支持的内容类型）**全部返回 500「系统内部错误」+ ERROR 全栈**，日志共 10 次命中 | D6 补"建条"要求（含"不可达即不建条"的前置测量）；`GlobalExceptionHandler` 新增六条 `@ExceptionHandler`（400×5 + **415**×1，均只回固定文案、`@ExceptionHandler` 总数 8 → 14）+ `MalformedRequestTest` 6 例（standalone MockMvc 断状态码与文案 + `verifyNoInteractions` 证明未抵达 app 层）；`@Validated` / `@RequestHeader` / 异步端点三族经实测全仓 **0 命中**故**不建条**。**建条前须用 `javap` 核实继承链**：`MissingServletRequestParameterException` 确为 `ServletRequestBindingException` 子类，而 `MissingServletRequestPartException` 直接继承 `jakarta.servlet.ServletException` 与之只是兄弟，故二者**必须各建一条** | 500 让客户端误以为"重试可能成功"、把用户笔误计入系统故障率与告警；同族缺陷在 G26（`HandlerMethodValidationException`）与既有 405 条之后第三次以"漏一条"方式踩中，只写进分册表格不足以让生成代码时想起该机制。**反证**：临时删掉 :146 的 `@ExceptionHandler(MissingServletRequestPartException.class)` 一行，对应用例当场由 400 变 500 转红（该首轮回归即以此失败暴露出"同父类"的误判），恢复后 6 例转绿 |

## 附录 B 已知版本陷阱（已迁出）

> 原附录 B 的四条（MyBatis-Plus `BaseMapper` 重载歧义、H2 严格模式分页、Flyway 迁移计数同步、H2 / MySQL 双方言四段式）已整体移至 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)，并按本仓库实际版本（MyBatis-Plus 3.5.17 / Spring Boot 4.0.8 / H2 2.3.232 / Flyway 仓库两侧与生产顶版同为 V51——生产侧的 V48 已随 v105、V49 已随 v106 于 2026-12-09 两次停机发版执行，V50（2026-12-22 农历口径批）为纯追加列、已于同日 20:58:31 CST 随 v109 蓝绿零停机由起槽自动执行，V51（2026-12-23 婚姻双历法批）同为纯追加列、已于同日 21:40:54 CST 随 v110 蓝绿零停机由起槽（绿槽 8092）自动执行）复核。
> 2026-12-02 取证时该文件又补三条本仓库实测事实：MyBatis-Plus 全局 `logic-delete-field: deleted` 已配置但惰性（**触发点是 DO 字段名**，故按 C1 新建的表出现 `deleted` 属预期启用，存量表出现即须评审；`@TableLogic` 命中须保持 0，关联 §0.3、C1 与 ADR-006）、Boot 4 默认 Jackson 3 包名 `tools.jackson`、`mvnw package` 不带 `clean` 会复用旧字节码。**红线涉及版本行为时以该文件为唯一落点，本处只保留指针。**
> 迁出理由见附录 A 最后一行；本处只保留指针，不得在正文重新内嵌版本细节，避免两处漂移。
