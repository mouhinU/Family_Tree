# 架构决策记录（ADR）— Family Tree

> 本分册是 [../AGENTS.md](../AGENTS.md) §0.3「项目剖面」与 Part D 的裁决真源：**为什么是这一套形状，以及什么条件下必须改**。
> 编码细则（命名 / 格式 / 日志）见 [coding-guideline.md](coding-guideline.md)；依赖与版本见 [tech-stack.md](tech-stack.md)。
> **真源优先级**（AGENTS.md §0.1）：`pom.xml` > 磁盘目录结构 > 本分册。本文件与二者冲突时本文件为错，按 AGENTS.md §2 路由回报修订。
> 修订日期 2026-12-02（原文件整体拷自另一项目、模块名与组件均不属本仓库，已重写；维护记录以 Git 提交为准）。

---

## 0. 现状快照（可复核计数，2026-12-02 实测；「审计列 / 逻辑删除 / 审计填充机制」三行于 2026-12-09 随 V48 / V49 / ADR-008 复测）

| 议题 | 实测值 | 复核命令 |
|---|---|---|
| Maven 模块 | 5 个：`family-tree-{common,domain,infrastructure,application,web}` | [pom.xml:22-26](../pom.xml#L22-L26) |
| 独立 `client` / `adapter` 模块 | **0 个** | 同上 |
| 持久化端口 / 实现 | `domain.repository` 30 个接口 / `infrastructure.persistence.repository` 30 个实现 | `ls` 两侧目录 |
| 外部服务端口 | `domain.gateway` 2 个：`AiChatGateway`、`SmsGateway` | [domain/gateway](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/gateway) |
| 领域服务带 Spring 装配注解 | **14 个**（全部在 `domain.service`；2026-12-04 前为 15 个，2026-12-05 随台账 G14 体量项余项删除 `RelationPathDomainService` 少 1。该目录现含 15 个 `.java`，第 15 个 `SettingValueNormalizer` 无装配注解） | `grep -rln -E '@(Service\|Component)' family-tree-domain/src/main \| wc -l` |
| `@Transactional` 落点 | app **94 处**真实注解且**全部**显式 `rollbackFor`（2026-12-04 复跑，原 92 处见下）；domain / infrastructure / common 各 **0**；web 侧唯一命中是 Javadoc 文本 [EndpointAccessAspect.java:30](../family-tree-web/src/main/java/com/mouhin/family/tree/web/security/EndpointAccessAspect.java#L30)。⚠ 裸 `grep '@Transactional'` 会得 app 120 行 = 94 注解 + **26 行 `@TransactionalEventListener`**（子串假命中），复核须排除（2026-12-03 修正口径、2026-12-04 随 G11 / G30 复跑取值） | `grep -rn --include='*.java' '@Transactional' family-tree-*/src/main \| grep -v TransactionalEventListener \| grep -c 'family-tree-application'` → 94 |
| 用例服务 | `application.service` **38 个** `XxxApplicationService`（2026-12-04 起，原 37 个；G11 新增 `NotificationApplicationService`）；`CmdExe` / `QryExe` 目录 **0 个** | `find family-tree-application/src/main -name '*ApplicationService*.java' \| wc -l` |
| 审计列 | **2026-12-02 快照**：47 个脚本 / 侧，`gmt_create` / `creator` / `is_deleted` 命中 **0**。**现值（2026-12-22 复测）**：**50** 个脚本 / 侧（仓库两侧等集，生产侧仍 49）、`gmt_create` 字面命中 **2** 个文件（双侧 V48），`create_time` 仍命中 **44** 个（V47 及以前的历史建表脚本，V48 只改表侧列名、不改历史脚本），34 张存量表列侧已具备 `gmt_create` / `gmt_modified` / `creator` / `modifier` | `ls family-tree-web/src/main/resources/db/migration/mysql \| wc -l`；`grep -rl 'gmt_create' family-tree-web/src/main/resources/db/migration \| wc -l` |
| 逻辑删除 | `@TableLogic` 命中 **0**；`deleted` 列 / 字段 **0** 属 2026-12-02 快照——**自 V49（2026-12-09，双侧同日落地）起为 9 张白名单内容表**（现网复测与 v106 停机记录见 AGENTS.md C1 与本文件 ADR-006 同日第二批授权条），余 25 张仍为物理删除；但 [application.yml:56-61](../family-tree-web/src/main/resources/application.yml#L56-L61) 的 `mybatis-plus.global-config.db-config.`logic-delete-field: deleted` **已配置**，2026-12-02 当刻因无同名字段而惰性——**该惰性自 V49 起结束**，9 张白名单表的 `deleteById` 当场由 DELETE 改写为 UPDATE 且查询自动追加 `is_deleted = 0`（触发点是 DO 字段名 `deleted`，见 AGENTS.md §0.3 与 [known-version-pitfalls.md](known-version-pitfalls.md) 第 2 节）。2026-12-05 随台账 G16：`MigrationConventionTest` 把"版本号 > 47 的新表六字段齐备"设为随 `verify` 的硬门禁，且按 AGENTS.md C1，新表出现 DO 字段 `deleted` 属**预期启用**、存量表出现即须评审（见本 ADR 的"禁止"与"已知隐患"） | `grep -rn 'TableLogic' family-tree-*/src/main`；`grep -rniE '\b(deleted\|is_deleted)\b' family-tree-web/src/main/resources/db/migration/mysql` |
| 历法录入标记列 | **5 列**：`family_node.birth_calendar` / `family_node.death_calendar` / `family_anniversary.anniversary_calendar` / `family_relation.marriage_calendar` / `family_relation.divorce_calendar`（另 `sys_user.birth_calendar`），取 1阳历 2阴历、NULL 未记录；**农历月日不落结构化列**，恒由阳历真值经 `cn.6tail:lunar:1.7.8` 派生（决策见 ADR-009） | `grep -rn --include='*.java' 'Calendar;' family-tree-domain/src/main`（2026-12-23 命中 **12** 处＝10 个属性声明 + `FamilyNode:126/128` 两条自拷贝，属性声明含 `FamilyNodeDetail` 的 4 个视图字段与 `FamilyRelation` 的 2 个新字段，对应上述 5 列口径）；`ls family-tree-web/src/main/resources/db/migration/mysql \| sed -n '/calendar/p'`（命中 V38、V50 与 V51 三支） |
| 实时通道 | WebSocket 1 条（`/ws/family`）；SSE（`SseEmitter`）命中 **0** | `grep -rln 'SseEmitter' family-tree-*/src/main` |
| 值对象后缀类 | **独立文件 1 个**（2026-12-04 随台账 G28 新增的 `domain.entity.AiEntryDraft`，`record` 形态 + 2 个嵌套 `record`，类注释已标「值对象」；此前为 0）；另有 `AffinityFamilyDomainService` 内嵌 2 个 `record` 形态值对象（`:297` `OriginFamilyValueObject` / `:315` `AffinityFamilyValueObject`，2026-12-02 复核仍 2） | `grep -rn "record [A-Za-z]*ValueObject" family-tree-domain/src/main` |
| 审计列填充机制 | **1 个** `MetaObjectHandler`（`infrastructure.config.AuditFieldMetaObjectHandler`）＋ **34 个** DO 的 `creator` / `modifier` 带 `FieldFill` ＋ **1 个**自定义 `ThreadLocal`（`common.util.OperatorContextHolder`）；2026-12-02 快照为 **0 / 0 / 0**（决策见 ADR-008，台账 G34） | `grep -rln 'implements MetaObjectHandler' family-tree-*/src/main`；`grep -rl 'FieldFill\.' family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/entity \| wc -l` |

---

## ADR-001 契约层（client）不建独立模块，由 `family-tree-common` 承担

- **状态**：已采纳 · **决策日期**：2026-12-02（追溯既有形态并正式记录）
- **背景**：COLA 理想结构要求 `client` 为独立 Maven 模块，承载 `XxxServiceI` + `Cmd/Qry/Response`。本仓库是单实例家族应用，唯一消费方是自己的前端。
- **决策**：不新建 `family-tree-client`。契约由 `family-tree-common` 的三个包承担：`common.dto`（请求 DTO 与 `XxxVO`）、`common.enums`、`common.result`（`Result` 包装，AGENTS.md 红线 #17 的统一返回）。
- **依据**：`family-tree-common/pom.xml` 只依赖 lombok / jackson-annotations / jakarta.validation-api / jsoup / lunar，**不依赖任何业务模块**，因此充当契约层不会引入环依赖；`common` 同时提供 `constant` / `exception` / `util` 给全层复用。
- **代价（必须知晓）**：一个模块同时是"公共库"和"契约层"，于是 **domain 依赖 `common` 时可能顺带拿到 DTO**。已发生 1 处：[FamilyTreeDomainService.java:3-4](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/service/FamilyTreeDomainService.java#L3-L4) 直接 `import com.mouhin.family.tree.common.dto.NodeDetailVO / TreeNodeVO`，即领域层返回契约对象（违反 AGENTS.md D2 的 domain 只允许引用 `constant`/`enums`/`exception`/`util`）。整改项见 [agents-md-gap-remediation.md](agents-md-gap-remediation.md) G19，**属代码改动，本批次未动**。
- **升级触发条件**：出现第二个消费方（独立服务、SDK、开放 API 网关）时抽 `family-tree-client` 模块，并同步改 AGENTS.md §0.3 第 1 行与本 ADR。

## ADR-002 adapter 物理层由 `family-tree-web` 承担，不建 `family-tree-adapter`

- **状态**：已采纳
- **决策**：表现层（controller / interceptor / filter / websocket / security / ratelimit / storage / config）全部落在 [family-tree-web/.../web](../family-tree-web/src/main/java/com/mouhin/family/tree/web)，即 COLA 的 adapter 角色；不再拆 `family-tree-adapter`。
- **依据**：`web` 模块 pom 集中了接入侧技术栈——`spring-boot-starter-webmvc`、`validation`、`websocket`、`session-data-redis`、`actuator` + `micrometer-registry-prometheus`、`aspectj`、H2 / MySQL 驱动、Flyway（[family-tree-web/pom.xml:24-94](../family-tree-web/pom.xml#L24-L94)）。拆模块只是把这批依赖换个目录名，收益为 0。
- **约束（不因合并而放宽）**：`web` 不含业务逻辑（AGENTS.md D6）；鉴权由 `LoginInterceptor` / `FamilyStatusInterceptor` / `web.security` 切面承担，**豁免前缀内端点必须自行实时校验成员关系**（红线 #16，历史事故 `/api/auth/my-node`，详见 [security-guideline.md](security-guideline.md)）。
- **升级触发条件**：出现第二套接入协议（gRPC、消息消费入口）时抽模块。

## ADR-003 端口命名：数据库用 `Repository`，外部服务用 `Gateway`

- **状态**：已采纳（**唯一口径**，AGENTS.md §0.3 / A1.7 / D3 / D5 均指向本条）
- **决策**：
  - 数据库集合的持久化端口 → `XxxRepository`（`domain.repository`）+ `XxxRepositoryImpl`（`infrastructure.persistence.repository`，标 `@Repository`）。实测 30 / 30 成对。
  - 外部服务与二方能力端口 → `XxxGateway`（`domain.gateway`）+ `XxxGatewayImpl`（`infrastructure.ai` / `infrastructure.sms`，标 `@Component` / `@Service`）。实测仅 2 个：`AiChatGateway`、`SmsGateway`。
- **理由**：COLA 5.0 理想把两类都叫 `Gateway`，但本仓库 30 个存量端口已是 `Repository` 形态且成对完整。改名是 60 个文件 + 全部引用点的纯 churn，且会把"端口类型"这一有效信息（DB vs 外部）压平。
- **禁止**：为同一张表另起第二种后缀；`Repository` 端口方法参数 / 返回值出现 DO 或 DTO；`Gateway` 用于数据库访问。
- **新增外部服务时的落地位置**：端口进 `domain.gateway`，实现进 `infrastructure.<能力>`（AI 在 `infrastructure.ai`，短信在 `infrastructure.sms`）。
- **升级触发条件**：若抽独立 SDK 或对外发布二方包，再评估是否统一到 `Gateway`，届时须一次性迁移并修订 AGENTS.md §0.3 与本条。

## ADR-004 domain 层允许 `@Service` / `@Component` 装配，禁止框架持久化 / Web 注解

- **状态**：已采纳（红线 #13 的唯一放宽处）
- **决策**：`domain.service` 的 **14 个**领域服务**允许**标 `@Service` / `@Component` 供容器装配（2026-12-04 前为 15 个，2026-12-05 随台账 G14 体量项余项经点名授权删除无调用方的 `RelationPathDomainService` 少 1；该目录现含 15 个 `.java`，第 15 个 `SettingValueNormalizer` 非领域服务、不在本条例外射程）；实体、值对象、端口接口**不得**带任何 Spring 注解。domain 侧对持久化 / Web 框架注解（`@TableName`、`@TableField`、`@Select`、`@Mapper`、`@RestController`、`@Transactional`）保持 **0 命中**。
- **理由**：这些领域服务以纯内存计算为主（世代推算、亲族解析、关系校验、GEDCOM 解析 / 生成、平台与家族配置合并规则……）；为它们加装配注解不构成对 DB / HTTP 的耦合，反而避免在 app 层手工 new 造成隐藏依赖。**口径修正（2026-12-04）**：原文"不触碰基础设施"不准确——`AffinityFamilyDomainService`（注入 4 个 `Repository`）与 `VersionControlDomainService`（注入 2 个）共 **2 / 15** 个领域服务注入持久化端口。这不违反本条：端口接口声明在 `domain.repository`，领域层编译期依赖仍闭合在 domain + common（实测 domain → `infrastructure` import **0 处**、domain → app / web import **0 处**），基础设施实现由容器在运行期注入。
- **代价（诚实记录）**：`family-tree-domain/pom.xml` 依赖 `family-tree-common`（[:25-26](../family-tree-domain/pom.xml#L25-L26)）、`spring-context`（[:31-32](../family-tree-domain/pom.xml#L31-L32)，`@Service` 所需）、`slf4j-api`（[:37-38](../family-tree-domain/pom.xml#L37-L38)，日志门面）、`tools.jackson.core:jackson-databind`（[:43-44](../family-tree-domain/pom.xml#L43-L44)）与 `lombok`（[:49-51](../family-tree-domain/pom.xml#L49-L51)，provided），domain 并非"仅依赖 JDK + common"。红线 #13 的"纯净"口径据此收窄为：**无持久化 / Web 框架注解、无 DO 引用、无反向依赖 app/web/infrastructure**，而不是"零框架依赖"。
  - **2026-12-04 随台账 G19 收窄**：原先整包引入 `spring-boot-starter`（自带 `spring-boot` 运行时与 logback 日志后端）已替换为 `spring-context` + `slf4j-api` 两枚最小编译依赖；`mvn dependency:tree` 复核 domain 的 compile / runtime 面**不含任何 `spring-boot*` 与 `logback` 制品**，Boot 相关只经 test-scope 的 `spring-boot-starter-test`（[:56-58](../family-tree-domain/pom.xml#L56-L58)）进入。收紧后 `@SpringBootTest` 集成用例（`OptimisticLockPersistenceTest` 10 例、`PrometheusEndpointIntegrationTest` 6 例）仍能装配全部 15 个领域 `@Service`，实证本条例外在最小依赖下成立。
  - **`jackson-databind` 保留在 domain 的决策（同日评估后不改）**：唯一消费者是 `VersionControlDomainService`——私有 `toJson(Object)`（:398，内部 `writeValueAsString`）被 **7 行记录点调用 10 次**（:69 / :87 / :102 / :118 / :153 / :171 / :186），另有 `readValue`（:136，`parseNodeVersion`）、`readTree`（:313 / :314，`compareVersions(String, String)`，app 层 [VersionControlApplicationService](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/VersionControlApplicationService.java) :256 / :292 两处调用）与 `writeValueAsString`（:373，`createSnapshot`）。若按 G19 处置动作抽 `Gateway` 端口把编解码下移 infrastructure，"字段差异比较"这一业务规则将随 `String` 入参一起进入基础设施层，违反 D5「不得包含业务规则」；且 JSON 序列化不属红线 #13 列举的持久化 / Web 框架注解口径。故维持依赖 + 本条"诚实记录代价"处理，不转违规登记；日后若 domain 出现第 2 个 JSON 消费者，须重估是否统一由 app 层解析后以领域对象传入。
- **禁止扩用**：不得据此给实体 / 值对象 / 端口接口加注解，也不得把 `@Transactional` 带进 domain。
- **复审触发条件**：若领域服务出现以下任一情形，本条例外不再成立——须改为无状态纯领域服务 + app 层装配：① 直接 import `infrastructure` 类型（DO / Mapper / `GatewayImpl`）；② 引入持久化或 Web 框架注解；③ 依赖 `spring-boot*` 与日志后端制品（即 `spring-boot-starter` 类整包依赖重新出现）。**注意**：注入 `domain.repository` / `domain.gateway` 声明的端口接口**不属触发情形**（编译期依赖未出 domain，现状 2 个领域服务即此形态）。

## ADR-005 事务边界 = app 层 `XxxApplicationService` 公开用例方法

- **状态**：已采纳
- **决策**：一个公开用例方法 = 一个事务单元，`@Transactional` 落在此处；写事务须显式 `rollbackFor`。不引入 `CmdExe` / `QryExe` 执行器（目录 0 个），app Service 方法自身承担编排。
- **依据**：app 层 **94 处** `@Transactional` / 38 个应用服务（2026-12-04 复跑；原记 92 处 / 37 个）；domain、infrastructure、common 三层为 0，说明事务边界事实上已经收敛在 app。（2026-12-03 复核修正：原文「115 处」是裸 `grep '@Transactional'` 的子串命中，含 23 行 `@TransactionalEventListener`；排除后为 92。）
- **残余（2026-12-03 复核后清零）**：原记「115 处中 **23 处未显式写 `rollbackFor`**」（2026-12-04 该两组裸值随 G30 / G11 变为 120 行含 26 个监听器、真实注解 94，`rollbackFor` 仍全覆盖）经逐条复跑为**假缺陷**——那 23 处全是 `@TransactionalEventListener` 被子串误匹配，真实 92 处注解**全部**带显式 `rollbackFor`（`grep -rn '@Transactional' family-tree-application/src/main | grep -v TransactionalEventListener | grep -c rollbackFor` = 92）。`@Transactional` 在 `web` 的唯一命中是 Javadoc 说明文字，非注解。本 ADR 无待闭环代码项。
- **长耗时外部调用**：含 LLM / 短信 / 外部 HTTP 的用例不得置于数据库事务内（红线 #14 / D8）。本仓库 AI 对话与短信发送属该形态，实现上已置于事务外；新增同类用例须在 PR 说明处理方式。
- **升级触发条件**：单个用例方法 >8 个协作者，或出现分支化用例（同一入口按类型走完全不同流程）时，才为该方法拆执行器；不得为不存在的第二形态先造一层。
- **监听器**：`application.listener` 内的写操作必须自行声明事务传播，不得隐式依赖外层事务（D8）。

## ADR-006 审计字段与逻辑删除：新表六字段为目标态，存量表冻结

- **状态**：已采纳（六字段的**机制拦截已于 2026-12-05 落地**；存量表的**四列审计对齐已于 2026-12-09 经用户点名授权随 V48 落地**（`gmt_create` / `gmt_modified` 更名 + `creator` / `modifier` 补列），`is_deleted` 仍按表决策未落地——见"机制落地""半问题①执行"与"授权边界"。**范围口径 2026-12-06 订正**：本行此前写"34 张存量表改造"，而 **34 是迁移集的建表口径**（= 现网 35 张 − `flyway_schema_history`；现网只读枚举实测，见 [AGENTS.md](../AGENTS.md) §0.1），**不等于改造范围**——范围须逐表判定该表是否仍在用，见台账 §4 G16）
- **决策**：
  - **新建表**一律六字段：`id`（`bigint unsigned` 自增）、`gmt_create`、`gmt_modified`（`datetime`）、`creator`、`modifier`（`varchar(64)`）、`is_deleted`（`unsigned tinyint`），逻辑删除由**全局** `mybatis-plus.global-config.db-config.logic-delete-field: deleted` 统一接管（AGENTS.md C1 / §0.3；配置项见 [application.yml:59-60](../family-tree-web/src/main/resources/application.yml#L59)，故**不得**再逐表加 `@TableLogic`——那是双份语义）。
  - **存量表**：`create_time` / `update_time` 曾视为同义过渡字段——**该口径已于 2026-12-09 作废**，V48 把 34 张表更名为 `gmt_create` / `gmt_modified`（23 张含 `update_time` 者直接更名，11 张纯追加者补列），更新时仍须刷新；`creator` / `modifier` 虽已随 V48 补列，但**无审计填充机制**（0 个 `MetaObjectHandler` / `FieldFill`）故由 DB 默认 `'sys'` 填充，其现值不代表真实操作人，行级操作人审计的真源仍是 `operation_log`（`family_id` + 操作人 + 时间 + 动作）；逻辑删除未启用（`is_deleted` 不在 V48 范围），删除为物理删除并由应用层保证引用完整性。
- **现状与差距（2026-12-02 实测，勿误读为"已合规"）**：47 个迁移脚本中 `gmt_create` / `creator` / `is_deleted` **命中 0**；最近一次建表 V43（`menu` / `role_menu`）仍用 `create_time` / `update_time`；DO 侧 `createTime` 34 个、`updateTime` 23 个、`gmtCreate` 0 个；`@TableLogic` 0 处。**即六字段基线在本仓库尚无一处实例**，它约束的是"下一个新建表"。
  > **2026-12-09 随 V48 复跑订正**（上一句起失效，保留原文以留取证链；该 48 为 V48 批当次口径，同日 V49 起两侧各 49 支）：48 个迁移脚本中 `gmt_create` / `gmt_modified` / `creator` / `modifier` 已由 V48 在 **34** 张存量表上落地（前两者为 `create_time` / `update_time` 更名，后两者为 DB 默认 `'sys' 的补列），`is_deleted` 该批命中**仍 0**（不在 V48 授权范围，见"授权边界"；同日的 V49 才按 9 张白名单内容表补该列，见"隐患已机制化"条）。DO 侧 Java 属性名**刻意保留** `createTime`（34 个）/ `updateTime`（23 个），`gmtCreate` 仍 0 个，列名由 **57** 处 `@TableField` 显式映射——即 C1"在映射层处理"分支；把属性一并改名会连带击穿 34 个转换器与全部 wire 键，属零收益 churn。`@TableLogic` 命中仍 0。
- **机制落地（2026-12-05，随台账 G16）**：该基线此前"无任何机制拦截、仅靠评审"（G16 半问题②），现由 [MigrationConventionTest](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MigrationConventionTest.java) 转为随 `./mvnw verify` 执行的**硬门禁**：扫 `classpath:db/migration/{h2,mysql}/*.sql`，对**版本号 > 47** 的每个 `CREATE TABLE` 断言六列齐备，并断言双方言脚本名集合互为等集、版本号不重复。同批在三处补可照抄的**六字段 DDL 模板 + DO 映射片段**（[data-and-migration-guideline.md §一](data-and-migration-guideline.md)、[known-version-pitfalls.md §2](known-version-pitfalls.md)、AGENTS.md C1 指针）。边界常量 `SIX_FIELD_BASELINE_VERSION = 47` 冻结存量豁免；半问题①（34 张存量表改六字段）**已于 2026-12-09 经用户点名授权执行其中四列**：[V48__legacy_audit_field_alignment.sql](../family-tree-web/src/main/resources/db/migration/mysql/V48__legacy_audit_field_alignment.sql)（双侧同名）完成 `gmt_create` / `gmt_modified` 更名、11 张纯追加表补 `gmt_modified`、34 表补 `creator` / `modifier` 并回填 `family` / `family_snapshot` 的既有 `creator_id`；`is_deleted` **该批未纳入**，同日由 [V49__enable_logic_delete_on_content_tables.sql](../family-tree-web/src/main/resources/db/migration/mysql/V49__enable_logic_delete_on_content_tables.sql) 按 9 张白名单内容表纳入（见"隐患已机制化"条）。执行证据、否决理由与复核命令见 [agents-md-gap-remediation.md](agents-md-gap-remediation.md) §4 G16「存量审计列对齐批」。
- **理由**：把存量表改成六字段属破坏性迁移（改名 + 加列 + 回填 + 全局逻辑删除语义变更），风险远高于收益；本仓库已有 `operation_log` 承担操作人审计。
- **禁止**：功能 PR 中夹带批量改名或加列；SQL 里散落 `is_deleted = 0` 条件而不让全局 `logic-delete-field` 统一接管（§0.3 原文的"全局 `@TableLogic` 生效"即此义，本仓库 `@TableLogic` 注解命中须保持 **0**，见 [known-version-pitfalls.md §2](known-version-pitfalls.md)）；把"半套删除语义"带进**存量表**——即给存量表补 `deleted` 列 / DO 字段（该表查询语义当场改变），或新表**只加列不加 DO 字段**（列在而 MyBatis-Plus 不识别，同表物理删除与逻辑删除并存）。
  > 口径订正（2026-12-05，随台账 G16）：本条原文"为个别表单独启用逻辑删除"与 AGENTS.md C1"新表必带 `is_deleted`"直接冲突——触发点是 **DO 字段名 `deleted`** 而非列名，故新表按 C1 建表即**预期地**让该表进入逻辑删除，不属被禁形态。禁的是上文的两种"半套"，不是新表本身。
- **已知隐患（2026-12-05 口径订正）**：`logic-delete-field: deleted` 在全局配置里已生效，只是 V49 之前无任何 DO 字段 / 数据列叫 `deleted` 才完全没有行为（2026-12-09 的 V48 刻意不给任何存量表加 `is_deleted` 列，该批触发面**未扩大**；**同日的 V49 则按白名单把触发面明确扩大到 9 张内容表**——这 9 张的 `deleteById` / `delete(wrapper)` 自此是 `UPDATE`，查询自动追加 `is_deleted = 0`，而 `@Select` 裸 SQL 不受改写；`MigrationConventionTest` 第 4 例把"V48 两侧均无 `is_deleted` 补列"钉成断言，防后续批次顺手加列）。触发点是 **DO 字段名**而非列名，因此——**新表**按 C1 带 `is_deleted` 且 DO 写 `deleted` 字段（配 `@TableField("is_deleted")`，红线 #7 去 `is` 前缀）属**预期启用**，其强制配套三项（列 `NOT NULL DEFAULT 0`、DO 显式映射列名、迁移头注释写明"本表启用逻辑删除"）见 [known-version-pitfalls.md §2](known-version-pitfalls.md) 与 [data-and-migration-guideline.md §一](data-and-migration-guideline.md)。真正的隐患是**存量表**：任何人给 34 张存量表之一的 DO 顺手加 `deleted` 字段，该表会被**静默**切换为逻辑删除（自动追加 `deleted = 0`），无需注解也无需评审提示；须点名授权的动作见"授权边界"。本行原文"新表若确需逻辑删除须走显式提案"与本仓库 C1 冲突（C1 把六字段定为**强制**而非可选），已按 C1 修正。参见 [known-version-pitfalls.md](known-version-pitfalls.md)。
- **隐患已机制化（2026-12-09 新增，随台账 G16 评估批）**：上述静默切换此前只有本段文字兜底，现由 [LegacyLogicDeleteGuardTest](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/LegacyLogicDeleteGuardTest.java)（**4 例**，落只报告的 `family-tree-web`）随 `./mvnw verify` 拦截——`LOGIC_DELETE_ALLOWLIST`（V49 起为 **9 张**：`family_photo`、`family_photo_tag`、`family_forum_topic`、`family_forum_reply`、`family_message`、`notification`、`family_anniversary`、`family_event`、`family_memorial_message`）之外的任何 `@TableName` DO 出现 `deleted` 字段即红；白名单表还必须在 h2 / mysql 两侧各有 `is_deleted` 的 ALTER 迁移且**两侧表集合与白名单等集**（防「只改 DO 不改库」与单侧漏改）；第 3 例反向断言**白名单表的 DO 必须声明 `deleted` 字段**（防「只加列不加字段」的半套形态，V49 之前该断言因白名单为空而空跑）；第 4 例以 `family_photo`（应判有）与 `family_node`（应判无）探针反证两个检测器均非恒真。**启用逻辑删除自此是显式决策（改白名单 + 补双侧迁移 + 处理唯一键冲突），不是反射式加字段。** 行为面由 [LogicDeletePersistenceTest](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/LogicDeletePersistenceTest.java)（4 例）锚定：`deleteById` 转 `UPDATE` 且物理行仍在、包装器删除与计数受控、非白名单表（`family_node_link`）仍物理删除、巡检裸 SQL 已排除软删行。
- **授权边界**：改存量表结构 / **给存量表**启用逻辑删除（加 `deleted` 列或 DO 字段）/ 删除列（如历史上 V39 删 `generation`）均属需点名授权的高风险动作，须配套 Flyway 冒烟测试与双侧（h2 / mysql）方言脚本；新表按 C1 建表不属本条授权范围（由 `MigrationConventionTest` 随 `verify` 拦截）。**2026-12-09 逐表评估结论：本条授权范围内的存量改造建议不立项，范围 0 张**——① `creator` / `modifier` 无操作人真源（全仓 0 个 `MetaObjectHandler` / `FieldFill` / 自定义 `ThreadLocal`，94 处 `@Transactional` 用例与 84 个仓储写方法均不收操作人）且 `operation_log` 已承担该审计，加列属伪造历史；② `is_deleted` 与 **11 张唯一键表的「删除后重建同键」复活流**直接冲突（17 表 / 23 个 `uk_`，其中 `role_menu` 的 `replaceGrants` 每次保存必全删重灌、`family_message_like` 点赞↔取消可无限往复），软删行仍占唯一键 → 重插当场 1062，安全启用须连带改唯一键，属再一次破坏性迁移；③ `gmt_modified` 无必要（11 张缺 `update_time` 的表中 10 张经逐表回查为纯追加写入，C4 在其上无射程）。「归档 / 停用」类需求按台账 G16 条件 ⑦ 走显式 `status` 枚举（范式 V34 `family.status`）。证据、命令与复跑数字见 [agents-md-gap-remediation.md](agents-md-gap-remediation.md) §4 G16「存量改造评估批」。
  > **同日推翻（2026-12-09，经用户点名授权）**：上一条的"不立项、范围 0 张"结论在同日被用户改判为**授权执行四列、`is_deleted` 仍按表决策**，落地即 V48。三点保留仍成立并决定其形态：① `creator` / `modifier` 无操作人真源（0 个 `MetaObjectHandler` / `FieldFill`），故取 DB 默认 `'sys'` 而非回填伪造历史，写入侧在补上审计填充器之前一律落 `sys`——**该列现值不代表真实操作人，行级审计真源仍是 `operation_log`**，仅 `family` / `family_snapshot` 两张由既有领域列 `creator_id` 回填；② `is_deleted` 与 11 张唯一键表的复活流冲突未解，启用须按表走 `LegacyLogicDeleteGuardTest` 白名单 + 双侧 ALTER + 再一次点名授权；③ 11 张补 `gmt_modified` 的表中仅 `family_private_message`（`markRead`）有在用 UPDATE，其余为纯追加，C4 的"更新时刷新"在其上无射程。**生产侧已执行 V48**（2026-12-09 15:39:27 CST 随 v105 停机发版，按 [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md) 先 mysqldump 备份 `family_tree_native_20261209_150929.sql.gz` 再在独占窗口内落库；现网复测 `gmt_create` / `gmt_modified` / `creator` / `modifier` 各 34、`create_time` / `update_time` 与 `is_deleted` 命中 0），`is_deleted` 仍未启用、按表另行授权。
  > **同日第二批授权（2026-12-09，经用户点名授权「删除标识开始处理，默认值 0」）**：授权对象是**逻辑删除启用**本身，落地为 V49，但**不等同于「34 张全加」**——逐表判定条件仍按本条执行，最终范围 **9 张**（mysql `TINYINT UNSIGNED NOT NULL DEFAULT 0` / h2 `TINYINT NOT NULL DEFAULT 0`，无 `@TableLogic`，靠全局 `logic-delete-field` 生效）。排除面按调用点取证：① **12 张「有删除路径 + 含唯一索引」**表不纳入（`account` / `family_relation` / `family_user_node` / `family_node_link` / `family_member` / `family_generation` / `family_timeline` / `family_message_like` / `family_setting` / `platform_setting` / `family_event_signup` / `role_menu`）——其中 11 张软删行仍占唯一键，"删除后重建同键"当场 1062；第 12 张 `family_timeline` 有删除路径，但唯一键 `(source_type, source_id, event_type)` 的 `source_id` 随源实体自增不复用（时间线仅随源删除而清理），属可再生派生数据、纳入无审计收益；`role_menu` 由 `replaceGrants` 每次保存全删重灌，启用即让授予关系表当场空化；② **11 张无删除路径**表纳入无收益（`family` / `menu` / `role` / `operation_log` / 三张 `*_history` / 两张 proposal 子表 / `family_offering` / `family_private_message`）；③ 两张「无唯一键但有删除路径」的表单独否决——`family_node`（其级联的 `family_relation` / `family_user_node` 仍物理删除，软删节点无法复原，且裸 SQL JOIN 面最大）与 `family_snapshot`（快照删除属 PII 销毁意图）；④ **不建索引**——该列区分度极低（现网内容表行数 ≤ 211），单独索引无益且推高写成本。生产侧已按 [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md) §11.3 停机路线、经点名授权随 **v106** 于 2026-12-09 20:21:46 CST 执行 V49（停机 20:20:53–20:22:41 CST＝1m48s、发版前 mysqldump 备份、复测 `schema_top=49` 与 `is_deleted` 命中 9 张），两侧顶版同为 V49、分叉闭合；**回滚不再等于切槽**——只能恢复该备份：原列的备选路径（跑 [deploy/ecs/sql/V49-reverse-logic-delete-columns.sql](../deploy/ecs/sql/V49-reverse-logic-delete-columns.sql)）已于同日经用户裁决**取消演练**（原话「V49之后不需要再回到V48」），该件与 V48 那份均入库留档但**不作为回滚路径**，见 [deploy/ecs/RELEASE-LOG.md](../deploy/ecs/RELEASE-LOG.md) v106 条。
- **审计列取值与本条的分工（2026-12-09 补，见 ADR-008）**：本条只裁决"审计列在不在、逻辑删除启不启"，不裁决"两列由谁写入"。后者原记为"无真源、恒为 DB 默认 `sys`"，**该口径自 2026-12-09 随 ADR-008 作废**：`creator` 于插入时取当前登录账号 ID、`modifier` 于有登录态的更新时被覆盖；无登录态（定时任务 / WebSocket / 迁移）仍落 `sys`，故 `modifier` 的语义是"最后一次由登录用户触发的写"。V48 之前写入的历史行不被回填，两列只对未来写入可信。
- **复审触发条件**：出现多租户需求，或需要"回收站 / 误删恢复"产品能力时，重开本条评估；或任一排除表出现"误删恢复"诉求时按白名单路径单表重开。

## ADR-007 实时通信：存量 WebSocket 保留，新增通道默认 SSE

- **状态**：已采纳
- **决策**：
  - 存量 [web/websocket](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket) 三件套（`FamilyWebSocketHandler` / `FamilyWebSocketBroadcaster` / `FamilyWebSocketHandshakeInterceptor`，端点 `/ws/family`，见 [WebSocketConfig.java:33-35](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebSocketConfig.java#L33-L35)）**保留**，属剖面允许的历史形态。
  - **不得**据此新增第二条 WebSocket 通道；新通道默认 **SSE**（当前 `SseEmitter` 命中 0，即尚无任何 SSE 通道，第一个新通道即须按 SSE 论证）；轮询仅兜底（现状 1 处：`message-carousel.js` 60s 刷新）。
  - 新增通道的设计说明必须写明：选型理由、退化方案、超时 / 重连策略（红线 #15）。
- **理由**：族谱推送是服务端 → 浏览器的单向事件流（节点新增、成员加入），SSE 复用 HTTP 与既有登录态、经 nginx / k3s 隧道无需额外 Upgrade 处理；WebSocket 只在需要双向低延迟或双工流控时才划算。
- **已注册的风险（诚实记录，勿在本批次改代码）**：
  1. **单实例广播**：`FamilyWebSocketBroadcaster.broadcastToFamily()` 只在本 JVM 的会话表内发送，无 Redis pub/sub 跨实例扇出。蓝绿切流或双槽并存期间，只连到另一槽的客户端收不到推送；**消息层**兜底是 `message-carousel.js` 的 60s 轮询，**连接层**恢复由 [websocket.js](../family-tree-web/src/main/resources/static/js/ft/websocket.js) 的指数退避重连（1s 起倍增、60s 封顶、带抖动、不放弃）与 30s 应用层心跳（10s 无 pong 即判半开重连）承担，后者于 2026-12-04 随整改清单 G18 落地。
  2. **Origin 放行**：`setAllowedOriginPatterns("*")`，握手安全完全交由 `FamilyWebSocketHandshakeInterceptor` 把关（同文件注释已说明该取舍）。收紧 Origin 属安全配置变更，需单独授权与灰度。
  3. **弱类型载荷**：广播体使用 `Map.of(...)` / `Map<String, Object>`（[FamilyWebSocketBroadcaster.java:36-44](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketBroadcaster.java#L36-L44)）。红线 #17 射程为 Controller 与层间接口返回值，此处不在其内，但它同样是"前端要解析的对外契约"。整改方向（改具名事件 payload）已入整改清单，非本批次动作。**2026-12-04 补记**：同形态在 handler 侧原有 `registered` 回执（`FamilyWebSocketHandler` register 分支），随 G18 心跳整改新增 `pong` 回执后再 +1 处（同样 `Map.of("type", …)`）；三处均属单键 / 双键控制面报文，与广播体的整改一并收口，不单独开提交。
- **升级触发条件**：出现真正的双向指令回传（协同编辑、服务端流控）时评估 WebSocket 扩容；引入跨实例扇出须与 Spring Session 外置（已上线）一并设计，避免会话与连接错配。

---

## ADR-008 审计列 `creator` / `modifier` 的操作人真源 = 会话账号经线程上下文

- **状态**：已采纳（2026-12-09，经用户点名授权，原话「creator/modifier 新增数据时,当前登录人id ,修改数据时修改modifier ,操作业务的用户ID」；台账 G34）
- **背景**：C1 的六字段与 C4 的"更新必须刷新 `modifier`"此前仅在**列**层面成立（V48 补列），写入侧无真源——全仓 0 个 `MetaObjectHandler` / `FieldFill` / 自定义 `ThreadLocal`，两列由 DB 默认值 `'sys'` 填充，故 AGENTS.md C1 / C4、[data-and-migration-guideline.md](data-and-migration-guideline.md) §一 与 [code-review-checklist.md](code-review-checklist.md) 第 34 项长期记"其现值不代表真实操作人，真源仍是 `operation_log`"。**84** 个 `domain.repository` 写方法声明与 **94** 处真实 `@Transactional` 用例均不收操作人（取证见台账 §8 G16 评估批），所以"靠调用方传参"这条路的实际起点是零。
- **决策**（三个落点，禁止第四种取值路径）：
  1. **绑定**：[OperatorAuditContextFilter](../family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/OperatorAuditContextFilter.java)（`FILTER_ORDER = 4`，在 CSRF（2）与会话写闸门（3）之后、Spring Session 包装过滤器之后，故此处会话已就绪）把 `session.getAttribute(SESSION_USER_ID)` 中**类型为 `Long`** 的值写入线程上下文，`finally` 必解绑（红线 #8）；取会话用 `getSession(false)`，不为匿名请求创建会话；注册于 [WebMvcConfig](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java)，`/*` 全路径（页面与接口都可能写库）。
  2. **载体**：[OperatorContextHolder](../family-tree-common/src/main/java/com/mouhin/family/tree/common/util/OperatorContextHolder.java)——`final` 工具类 + `private static ThreadLocal<String>`，`set(Long)` 收账号 ID（null 即解绑）、`currentOperator()` 供 infrastructure 读、`clear()` 只在 `finally` 调。**它在 `common.util` 而非 `common.dto`**，故不把契约层反向带进领域层（红线 #13 / D2 无新增射程）。
  3. **填充**：[AuditFieldMetaObjectHandler](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/config/AuditFieldMetaObjectHandler.java)（`@Component`，由 `MybatisPlusAutoConfiguration` 的 `getBeanThen(MetaObjectHandler.class, globalConfig::setMetaObjectHandler)` 自动挂载，无需另加配置）配合 **34 个** `@TableName` DO 上的 `@TableField(value = "creator", fill = FieldFill.INSERT)` / `@TableField(value = "modifier", fill = FieldFill.INSERT_UPDATE)` 落地下表语义。5 个无审计列的投影形态（`FamilyCountDO` / `InspectionSampleDO` / `NodeLunarRowDO` / `SettingRowDO` / `UserCountDO`）不带 `fill`，由 handler 的 `hasSetter` 判定跳过。
- **语义表（全仓唯一口径，逐条由用例锚住）**：

| 场景 | `creator` | `modifier` |
|---|---|---|
| 插入 + 已登录 | 当前登录账号 ID | 同 `creator`（插入即首次修改） |
| 插入 + 无登录态 | `sys` | `sys` |
| 插入 + 调用方已显式给 `creator`（回填 / 迁移） | **保留调用方值** | 登录账号 ID，否则 `sys` |
| 更新 + 已登录 | **不改写** | 覆盖为当前登录账号 ID（实体自带的旧值不得压过当前操作人） |
| 更新 + 无登录态 | 不改写 | **保留实体自带的旧值**，旧值缺失才写 `sys` |

- **为何"无登录态的更新保留旧值"而不是写 `sys`**：定时任务与系统作业写的行（巡检、生成器、`markRead` 类）若把 `modifier` 刷成 `sys`，等于用系统活动覆盖上一次人类操作人，行级审计信息不可逆丢失；而 `modifier` 一旦带 `fill` 就**无条件**出现在 `SET` 子句里（`updateStrategy` 对其无效，留 null 即违反 `NOT NULL`，见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 8 节）。两害相权取"少报"而非"错报"。
- **已知缺口（诚实记录，均不在本批修）**：
  1. **`update(null, wrapper)` 不触发 `updateFill`**（无 `et` 实体，MP 不调用填充器）——现仓 `src/main` 实测 **17 处 / 9 个仓储实现**（`FamilyMessageRepositoryImpl` 4、`FamilyNodeRepositoryImpl` 3、`ForumRepositoryImpl` 3、`NotificationRepositoryImpl` 2，`FamilyOfferingRepositoryImpl` / `FamilyRelationRepositoryImpl` / `PrivateMessageRepositoryImpl` / `CrossFamilyLinkProposalRepositoryImpl` / `FamilyGenerationRepositoryImpl` 各 1）。这些路径的 `modifier` 停留在旧值，属**可观测的少报**（不会写成错人）。改造须逐处改实体形态或在 wrapper 里显式 `set`，属独立提案；行为锚 `AuditFieldFillPersistenceTest.wrapperUpdateWithoutEntityLeavesModifierStale`（该用例先断言业务字段确实被改，避免"没写进库所以 modifier 当然没变"的空转）。
  2. **登录请求自身**：`AuthController.establishLoginSession(Long userId, …)` 在链内先 `invalidate()` 旧会话再建新会话，而过滤器在链首绑定（此刻会话尚未建立），故登录过程触发的写不落真实操作人；`LOGIN` 的真源仍是 `operation_log`。会话值确为 `Long` 已在该处核实，绑定路径不是死代码。
  3. **历史行不变**：V48 之前落库的行 `creator` / `modifier` 仍为出厂 `sys`（仅 `family` / `family_snapshot` 由既有 `creator_id` 回填），两列自此**只对未来写入可信**，不得回溯当审计结论使用。
  4. **V48 迁移脚本头注释已失真**：两侧 `V48__legacy_audit_field_alignment.sql` 顶部写有"（无 MetaObjectHandler 填充）"，**该句受 Flyway 校验和冻结，禁止改**（改一侧即 checksum mismatch、双侧一起改则校验和漂移），只在 ADR-006 / ADR-008 与本条留订正记录（同类"文档写、脚本不能改"的口径见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 4 节）。
- **未采用的替代**：① app 层逐用例把操作人传到写端口（`OperatorContextDTO` 现只承载 web→app 的 `userId` / `username` / `ipAddress` 三元组，用于 `operation_log`）——84 个端口 + 94 个用例的改动面，且新写路径必然漏传，属"靠纪律维持的机制"；② DB 默认 `CURRENT_USER()` / 触发器——应用连接恒用同一 MySQL 账号，对区分自然人无益；③ 维持现状只信 `operation_log`——该表按 `family_id` + 动作记录，回答不了"这一行是谁建的"，且 C4 已把 `modifier` 写成 MUST；④ 借 MyBatis 拦截器自行改写 SQL——与 MP 已有机制重复且绕开 `MetaObjectHandler` 的官方装配点。
- **验证**：**22 例**新增（4 个新类 21 例：`OperatorContextHolderTest` 4、`AuditFieldMetaObjectHandlerTest` 7、`OperatorAuditContextFilterTest` 5、`AuditFieldFillPersistenceTest` 5；另 `WebMvcConfigTest` 增 1 条注册顺序断言），其中持久化 5 例跑在 Flyway 迁移后的真实 H2（`MODE=MySQL`）上，单测 7 例直接驱动 handler 的 `MetaObject` 契约。**两轮假失败的教训**（首轮 3 例集成用例期望 `7` 实得 `sys`）：MP 只在 `TableInfo.isWithInsertFill()` / `isWithUpdateFill()` 为真时才调用 handler，即**必须**有 `@TableField(fill = …)`——只加 `@Component` 不登记 fill 属性会让整条机制静默不生效；口径与反证见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 8 节。
- **回滚**：本批零 schema 变更、零 wire 变更（两列自 V48 起就存在且 `NOT NULL DEFAULT 'sys'`）、零新增迁移。回滚＝revert 三个新类 + `WebMvcConfig` 的注册 + 34 个 DO 的 `fill` 属性，两列退回"由 DB 默认 `'sys'` 填充"的旧口径，已落数据不受影响。
- **复审触发条件**：① `update(null, wrapper)` 归零（缺口 ① 闭合）；② 出现需要"系统作业也要留名"的场景（须改为显式传入系统身份，而非放宽 `sys` 语义）；③ 引入第二套接入协议（无 HTTP 会话的写入口，如开放 API / 消息消费）时，须在各自的装配点显式绑定或明确落 `sys`。

---

## ADR-009 农历口径：只存"录入历法标记"，农历月日一律由阳历真值派生

- **状态**：已采纳（2026-12-22，随用户点名授权"处理批1批2批3 同时时间线，生日提醒相关的功能都按照农历排序"落地为 V50）；**2026-12-23 按本决策原样扩到婚姻侧并落地为 V51**（随用户点名授权"婚姻设置里面也需要保留阴历和阳历，填写的时候可以选择阴历还是阳历，基于选择和填写的计算对应的阴历／阳历"），未新增例外、未改口径取值
- **背景**：2026-12-22 的日期双轨只读审计实测——**只有出生侧真正双轨**（V12 起 `lunar_birth_date`、V38 起 `birth_calendar`，提醒与详情都能按阴历口径处理），忌日与纪念日只有农历展示串或干脆没有，系统无从回答"这条记录当初是按哪个历法登记的"。后果是农历录入者的生日与忌日提醒一律按阳历同月同日重复：实测 1986 年八月十五对应 09-18、1987 年同期对应 10-07，**逐年错位最多 19 天**，提醒实际年年打不准。
- **决策**：
  1. **只加一列"重复口径"**，不加 `lunar_month` / `lunar_day` / `lunar_leap` 结构化列。`family_node.death_calendar` 与 `family_anniversary.anniversary_calendar` 取 1阳历 2阴历、NULL 表示未记录，语义与 V38 的 `birth_calendar` 完全一致。**2026-12-23 的 V51 把同一列形态扩到 `family_relation.marriage_calendar` / `divorce_calendar`**——婚姻两日期自 V1 建表即有且只有阳历真值，与忌日批是同一个缺口，故沿用同一形态而非另立口径。
  2. **农历字符串与农历月日永远是派生值**，真源只有阳历日期（既有不变式的延伸，换算表与前端 lunar-javascript 同版本同表）；写入口提交的农历串一律以阳历重算纠正。
  3. **读取侧按录入历法逐年反算阳历落点**（`LunarSolarUtil.nextOccurrence(base, from, lunarBased)`），NULL 与非法码值一律回落阳历口径，故历史行无需回填即自洽。
  4. **不加索引**：三值列选择性过低，且现网 `family_node` 246 行、`family_anniversary` 不超过 78 行、`family_relation` 236 行（V51 同判据），加索引反致优化器误选（判据同 V49）。
  5. **口径依附于阳历真值**（V51 起写入侧成文）：无阳历日期即不落口径（`newRelation` 的 `dto.getMarriageDate() != null ? dto.getMarriageCalendar() : null`），增量更新只在随日期同提交且非 null 时覆盖口径、否则保留原值——库里不存在"有口径无日期"的行，也无需单独的"清空口径"动作。
- **理由**：农历月日与阳历真值之间是纯函数关系，落库即多写一份可漂移副本，须再配一致性护栏（换算表版本升级、闰月与月末退化、跨春节年份）才能安全；而"按哪个历法重复"这条信息**无法从既有数据推导**，只有它能回答，所以它才是唯一值得落库的新事实。
- **代价**：① 每次提醒计算都要做一次农历换算（当前规模下可忽略，且 `LunarSolarUtil` 无 IO）；② 农历口径的落点随年份变化，故**提醒列表不可跨日缓存同一天的日期**；③ 若将来需要"按农历月日跨年聚合"的视图（如同日多年的忌日合并），本决策不阻碍，但需另立提案。
- **被否决的方案**：给三张表补 7 列（含结构化农历月日）——按"每个构件须自证必要"复核后缩为 2 列；GEDCOM 导出写入非标准 `1 NOTE 农历…` 行——标准无该概念且会污染 remark 往返，只在导入侧按阳历补推 `lunarDeathDate`（与出生侧对称）。
- **验证锚点**：`MigrationConventionTest` 第 5 例（V50 双侧列集合与表集合等值）与第 6 例 `relationCalendarColumnsAlignAcrossBothDialects`（V51，断言列集合恰为结婚／离异两条且均只落 `family_relation`）、`LunarSolarUtilTest` 的 1986-09-18 阴历/阳历双口径落点例与平年 2 月 29 日退化例、`BirthdayReminderDomainServiceTest` 与 `DeathAnniversaryDomainServiceTest` 的阴历录入例、`PlatformInspectionRepositoryImplTest` 的 `LUNAR_DEATH_MISMATCH` / `LUNAR_UNPARSEABLE` 两例、`TimelineApplicationServiceTest` 的农历全序排序例。
- **本仓库实测的另一条结论**：**农历元组（年 → 月 → 闰月后置 → 日）对阳历日期单调**，故"时间线按农历全序排序"与按阳历排序同序，可见变化只有每行的农历展示串与缺日期行沉底——评审时不得把"按农历排序"理解为会改变跨年先后。

---

## 8. 分层与依赖方向（本仓库实现口径）

```
family-tree-web ──▶ family-tree-application ──▶ family-tree-domain ◀── family-tree-infrastructure
      │                      │      │                                          │
      │                      └──────┴────▶ family-tree-infrastructure（装配实现）│
      └────────────▶ family-tree-common（dto / enums / result 契约 + 公共库）◀──┘
```

- 依赖方向逐条取自各模块 pom（`family-tree-application` 同时依赖 `domain` 与 `infrastructure`，见 [family-tree-application/pom.xml:26-32](../family-tree-application/pom.xml#L26-L32)）。
- 层边界转换链：`web（VO 出 / DTO 入）→ application（DTO ⇄ Entity）→ infrastructure（Entity ⇄ DO）`；DO 不出 infrastructure，Entity 不出 domain，VO 只在 web 响应出现。
- 转换器集中在 `infrastructure.converter`（34 个手写 `final` 工具类，包级例外见 [exceptions/EX-20261202-001.yml](exceptions/EX-20261202-001.yml)）；**MapStruct 未引入**，凭空写 `@Mapper interface` 会编译失败（AGENTS.md D5 / Part F）。

## 9. 本分册未裁决的争议（留给后续决策）

| 争议 | 现状 | 建议处理时机 |
|---|---|---|
| app 层是否需要 `XxxServiceI` 接口 | 38 个应用服务直接以类暴露，`service.impl` 目录 0 个 | 出现第二实现 / 需 mock 编排边界 / 对外二方复用时再抽（AGENTS.md D4 已列为 SHOULD） |
| 值对象落地 | 识别标准已定（无 ID、按值比较、不可变）；实例现存 **5 个**（`domain.entity.AiEntryDraft` 与其 2 个嵌套 `record`，2026-12-04 随台账 G28 落地；`AffinityFamilyDomainService` 内嵌 `record` 2 个，见 §0 快照），`domain.gedcom` 的 `GedcomData` / `GedcomFamily` / `GedcomIndividual` 语义上是值对象但未在类注释标注 | 新概念落地时在类注释标注「值对象」；gedcom 三类的标注随该模块改动补，不单独开提交（见整改清单 G15） |
| 领域事件的订阅方落在哪一层 | `FamilyWebSocketBroadcaster` 在 **web** 侧以 `@EventListener` 直接订阅 `domain.event.*`（[FamilyWebSocketBroadcaster.java:22-42](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketBroadcaster.java#L22-L42)）。方向上不构成反向编译依赖（web 经 application 传递依赖 domain），监听器内也无数据库写操作，故暂不违规；争议在于"事件 → 前端契约"的映射是否该由 web 直接消费领域事件 | 若第二个订阅方（站内信、审计）出现，再统一改为 app 层事件分发 + web 侧纯推送适配 |
