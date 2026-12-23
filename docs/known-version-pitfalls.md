# 已知版本陷阱（本仓库实测）

> 从 [AGENTS.md](../AGENTS.md) 附录 B 迁出（附录 A"已知版本陷阱位置"行记录迁出理由）。
> **适用范围**：仅当前版本组合生效——Java 21 / Spring Boot 4.0.8 / MyBatis-Plus 3.5.17（`mybatis-plus-spring-boot4-starter`）/ Flyway（**仓库两侧与生产顶版同为 V51**——V48 随 v105、V49 随 v106 于 2026-12-09 停机执行，V50 系 2026-12-22 入库的农历口径纯追加批、同日 20:58:31 CST 随 v109 蓝绿零停机由起槽自动执行，V51 系 2026-12-23 入库的婚姻双历法纯追加批、同日 21:40:54 CST 随 v110 蓝绿零停机由起槽（绿槽 8092）自动执行）/ MySQL 8 + H2 2.3.232 / Redis（Spring Session Data Redis）。任一版本变动都须重新核对，不得把本文当作永恒规律。
> **复核时间**：2026-12-02；第 8 节（`FieldFill`）取证于 2026-12-09，反编译对象为 `~/.m2` 内 `mybatis-plus-core-3.5.17.jar`。真源优先级见 AGENTS.md §0.1：`pom.xml` > 磁盘目录 > 本文件。

## 1. MyBatis-Plus 3.5.x `BaseMapper` 重载导致 Mockito 歧义

| 项 | 内容 |
|---|---|
| 现象 | `BaseMapper` 在 3.5.17 同时提供 `insert(T)` / `insert(Collection<T>)`（`updateById` 同理）。测试里写 `when(mapper.insert(any()))` 时，编译器无法判定重载，报"reference to insert is ambiguous" |
| 处理 | matcher 必须带上具体 DO 类型：`any(OperationLogDO.class)`，或显式泛型 `ArgumentMatchers.<FamilyRelationDO>any()` |
| 证据 | [OperationLogRepositoryImplTest.java:140](../family-tree-infrastructure/src/test/java/com/mouhin/family/tree/infrastructure/persistence/repository/OperationLogRepositoryImplTest.java#L140)、[RepositoryConstraintTest.java:129](../family-tree-infrastructure/src/test/java/com/mouhin/family/tree/infrastructure/persistence/repository/RepositoryConstraintTest.java#L129) |
| 反例 | 为绕开歧义而给仓储加"单条专用方法"或把 mock 换成 `Object` — 属为测试污染生产签名，不接受 |

## 2. MyBatis-Plus 全局 `logic-delete-field`：V49 起在 9 张表真生效（新增字段即静默生效）

| 项 | 内容 |
|---|---|
| 现状 | [application.yml:56-61](../family-tree-web/src/main/resources/application.yml#L56) 配置了 `mybatis-plus.global-config.db-config.logic-delete-field: deleted`（+ `logic-delete-value: 1` / `logic-not-delete-value: 0`） |
| 现象 | 该配置在 **V49 之前完全无行为**：2026-12-02 实测 `deleted` 与 `@TableLogic` 命中均为 0，2026-12-09 随 V48 存量对齐批复测仍为 0（**V48 刻意不给任何存量表加 `is_deleted` 列**，见其脚本头注释）。**同日 V49 起该配置在 9 张白名单内容表真生效**（`family_photo` / `family_photo_tag` / `family_forum_topic` / `family_forum_reply` / `family_message` / `notification` / `family_anniversary` / `family_event` / `family_memorial_message`），其余 25 张存量表仍为物理删除。一旦有人给某个 DO 加名为 `deleted` 的字段，MyBatis-Plus 会**无需 `@TableLogic` 注解**就把该表判定为逻辑删除表：`deleteById` 变成 `UPDATE`，所有查询自动追加 `is_deleted = 0`。**关键边界（V49 实测）**：该改写只覆盖 `BaseMapper` 与 `Wrapper` 路径，**`@Select` 注解的裸 SQL 一律不改写**——本轮全仓唯一命中是 `PlatformInspectionMapper.listAttachedOrphan`（两条 `UNION` 分支须手写 `p.is_deleted = 0` / `fr.is_deleted = 0`，否则软删行仍被巡检判为孤儿）；`.apply()` / `.exists()` 片段搭在包装器上，自动继承谓词。 |
| 风险 | 静默改变语义——迁移脚本若同时加了列但默认值与 `logic-not-delete-value` 不一致（例如 `DEFAULT NULL`），历史行会被过滤成"查不到"；分库两侧（h2 / mysql）任一漏加列即出现方言级差异 |
| 处理 | ① **存量表**的逻辑删除启用面自 2026-12-09 起＝`LegacyLogicDeleteGuardTest.LOGIC_DELETE_ALLOWLIST` 的 **9 张**（V49，双侧同名 ALTER），§0.3 已登记；**再给任何存量表补 `deleted` 列 / 字段仍属全局破坏性变更**，须按该白名单路径（改常量 + 双侧迁移 + DO 字段）并另行点名授权；12 张「有删除路径 + 含唯一索引」表明确排除（其中 11 张因"删除后重建同键"复活流冲突——`role_menu` 属每次保存必删必重灌，启用即当场失效；第 12 张 `family_timeline` 有删除路径但唯一键随源实体自增不复用，属可再生派生数据，纳入无审计收益），`family_node`（级联子表仍物理删除，软删不可复原）与 `family_snapshot`（PII 销毁意图）单独否决，见 [architecture-decisions.md ADR-006](architecture-decisions.md)。② **新表**按 AGENTS.md C1 必带 `is_deleted`，其 DO 字段名 `deleted` 会经本配置**预期地**启用该表逻辑删除——这不是事故，但有三项强制配套：列 `NOT NULL DEFAULT 0`、DO 侧 `@TableField("is_deleted")`（红线 #7 去 `is` 前缀）、同支迁移头注释写明"本表启用逻辑删除"。**只加列不加 DO 字段**才是缺陷（列在而 MP 不识别，同表物理删除与逻辑删除并存）。③ 需要"归档 / 停用"而非"删除"的语义时用显式业务状态枚举（如 `status`），不要借审计列表达 |
| 判定命令 | `grep -rln --include='*.java' 'private .*deleted' family-tree-*/src/main`（2026-12-05 实测 **0**，2026-12-09 随 V49 为 **9 个文件**）——口径已按 C1 修正为：**命中文件集合必须与 `LOGIC_DELETE_ALLOWLIST` 及双侧 V49 表集合等集**，超出即须评审 + 点名授权，新表出现属预期但须核对上述三项配套；`grep -rn '@TableLogic' family-tree-*/src/main` 仍须为 0（全局配置已接管，逐表再加属双份语义）。新表六列齐备由 [MigrationConventionTest](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MigrationConventionTest.java) 随 `./mvnw verify` 拦截；存量侧的静默启用与"只加列不加字段"的半套形态双向由 [LegacyLogicDeleteGuardTest](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/LegacyLogicDeleteGuardTest.java)（4 例）拦截，行为面由 `LogicDeletePersistenceTest`（4 例）锚定 |
| 关联红线 | AGENTS.md §0.3"逻辑删除"行、红线 #7（POJO 布尔属性不加 `is` 前缀 → DB `is_deleted` 映射为 `deleted`，而 `deleted` 正是本配置的触发名，命名时须一并考虑） |

## 3. H2 2.3.232 严格模式：`selectCount` 不得携带 `ORDER BY`

| 项 | 内容 |
|---|---|
| 现象 | 复用带 `orderBy*` 的包装器做 `selectCount` 时，H2 严格模式直接报错（MySQL 侧只是宽容，不代表正确） |
| 处理 | 分页拆成两步：**先无条件 / 无排序的 `selectCount`**，`0` 直接返回；再 `selectList` + `.last("LIMIT " + size + " OFFSET " + offset)`。排序只加在列表查询上 |
| 证据 | [UserRepositoryImpl.java:98](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/UserRepositoryImpl.java#L98)（注释即为此约束）；分页写法见 [FamilyMemberRepositoryImpl.java:65](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/FamilyMemberRepositoryImpl.java#L65)、[HistoryRepositoryImpl.java:57](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/HistoryRepositoryImpl.java#L57) |
| 关联红线 | AGENTS.md 红线 #6 / C4：`.last()` 拼接是**唯一允许的 SQL 拼接例外**，`size` / `offset` 必须是服务端 `int` 计算值且 `size` 受上限常量约束（现网口径：`MAX_PAGE_SIZE = 100`，见 [PlatformAdminApplicationService.java:83](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/PlatformAdminApplicationService.java#L83)、[CrossFamilyLinkProposalApplicationService.java:71](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/CrossFamilyLinkProposalApplicationService.java#L71)）；请求原文不得直接进入拼接 |

## 4. Flyway 双向言目录与"迁移计数四处同步"

| 项 | 内容 |
|---|---|
| 现状 | 迁移脚本按方言分目录双份维护：`family-tree-web/src/main/resources/db/migration/h2`（51 个）与 `.../migration/mysql`（51 个），仓库顶版 **V51**（V48＝34 张存量表的审计列对齐批、V49＝9 张内容表的逻辑删除启用批、V50＝`family_node` 与 `family_anniversary` 各 1 条录入历法列的农历口径批、V51＝`family_relation` 的结婚／离异两条录入历法列的婚姻双历法批，四批均纯 `ALTER`、不含建表）；**仓库两侧与生产顶版同为 V51**（V48 于 2026-12-09 15:39:27 CST 随 v105、V49 于同日 20:21:46 CST 随 v106 走 §6 停机路线执行，复测 `schema_top=49 / rows=49 / success=49`、`is_deleted` 命中 9 张；V50 与 V51 均为纯追加列，不需停机，已分别于 2026-12-22 20:58:31 CST 随 v109、2026-12-23 21:40:54 CST 随 v110 蓝绿零停机由起槽自动执行，复测 `schema_top=50 / rows=50 / success=50` 与 `schema_top=51 / rows=51 / success=51`）|
| 现象 | 迁移计数 / 顶版本号在多处硬编码，新增一次迁移就要动多处；漏改任一处即出现"测试通过但生产版本对不上"或反之 |
| 处理 | 新增迁移须同时提交 h2 + mysql 两份、文件名与版本号一致，并同步以下四处：① 测试期望的顶版本常量与断言；② 版本区间显示名；③ 最终版本断言；④ 幂等注释与文档中的"当前顶版"表述 |
| 证据 | [MysqlPersistenceIntegrationTest.java:48](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MysqlPersistenceIntegrationTest.java#L48)（`LATEST_MIGRATION_VERSION = "51"`（`:48` 行），2026-12-09 先随 V48、同日再随 V49 上抬，2026-12-22 随 V50 上抬为 50，2026-12-23 随 V51 上抬为 51）＋ [AGENTS.md §0.1](../AGENTS.md)（"Flyway 仓库两侧与生产顶版同为 V51"）＋ [data-and-migration-guideline.md §三](data-and-migration-guideline.md)＋ `deploy/ecs/RELEASE-SOP.md`、`deploy/ecs/README.md` 与**根 `README.md` 的三处迁移版本表述**（§技术栈 表格的 Flyway 行、§配置说明 末段的自动迁移说明、§数据库模型 首句的版本数量——此三处曾滞后到 2026-12-15 才随 V49 订正，勿与 ECS 侧 README 混为一谈）。该常量只在 `MYSQL_IT_ENABLED=true` 的 CI job 生效，本机 H2 全量跑不覆盖（2026-12-22 随 V50 批实测：`./mvnw -o clean verify` 全绿仍漏改该常量，`MysqlPersistenceIntegrationTest` 的 6 例在本机整类跳过），**故顶版上抬必须与它同批改，且不得以"本地 verify 绿"为已改证据**。**2026-12-23 补证**：CI run `51352199469` 的 `MySQL 8 集成测试` job `158651480423` 于 **2026-12-23 22:11:00–22:12:25 CST** 在批次 ③ 的 push 提交 `4c30816` 上 `completed success`，且该 job 末步「确认 MySQL 集成测试实际执行且未跳过」按 surefire XML 断言 `tests` 大于 0 且 `failures` / `errors` / `skipped` 均为 0——该步正是为本条「整类跳过冒充通过」而设，故 V51 批的常量 `"51"` 有当次执行证据（V50 批当时缺此一步，只由 `acb0485` 同批携带） |
| 注意 | **已落库的迁移文件严禁就地修改**（含改注释、改空白）：会改变 checksum，导致生产 Flyway `validate` 失败。历史脚本需要修正时另起新版本号，或按发布 SOP 走授权订正流程。**本机同样会踩（2026-12-09 V48 起草过程中实测命中）**：`family-tree-web/data/family_tree.mv.db` 是 `CrossFamilyLinkProposalPersistenceTest`——8 个 `@ActiveProfiles("h2")` 集成用例中**唯一不覆写 `jdbc:h2:mem` 的那个**（2026-12-09 随 V49 批新增 `LogicDeletePersistenceTest`，该数由 7 变 8）——落下的文件库，会跨 `mvn clean` 存活。草稿态脚本被它应用过之后，正式脚本再跑即报 `FlywayValidateException: Migration checksum mismatch for migration version 48`，该类的 5 例以 `ParameterResolution Failed to resolve parameter` / `Failed to load ApplicationContext` 转红，**其余 6 个集成用例全绿**。故症状是"单类红 + 容器加载失败"而非断言失败：先 `grep -n 'Caused by.*Flyway' surefire 输出` 确认，再决定是否动代码；处置是删（或移开）该 gitignored 文件，勿改脚本迁就旧库。**V49 起该坑换了两种机制前兆（同族根因＝classpath 副本落后于 `src`）**：两个护栏都扫 `classpath:db/migration/<方言>/*.sql`（`MigrationConventionTest` 与 `LegacyLogicDeleteGuardTest` 各经 `PathMatchingResourcePatternResolver` / 自己的 classpath 读取），所以 `target/classes` 里残留旧副本时报的不是 checksum 而是「缺脚本」——前者抛 `IllegalStateException: 缺少 V49 迁移脚本：<方言>`（[MigrationConventionTest.java:270](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MigrationConventionTest.java#L270)），后者第 2 例断言 `<方言> 侧没有为表 X 声明 is_deleted 列的迁移，白名单不能只有 DO 侧字段`。遇到这两种红先 `find family-tree-*/target -name 'V49*'` 与 `src` 比对，再 `test-compile` 复跑，不要误读为守卫用例写错或迁移真的缺失 |

## 5. H2 与 MySQL 的 DDL 语法差异（双方言四段式）

改存量表（加非空列 / 加默认值）时，两种方言无法用一条 DDL 同时满足"H2 空库直接建"与"MySQL 存量行需回填"，本仓库统一采用四段式：

1. `ADD COLUMN ... NULL`（先允许空，MySQL 存量行不报错）；
2. `UPDATE ... SET` 按业务规则回填历史数据；
3. 需要索引时**先删后建**（重建含新列的索引，避免旧索引残留）；
4. `MODIFY COLUMN ... NOT NULL DEFAULT ...`（MySQL）／H2 侧对应 `ALTER COLUMN ... SET NOT NULL` 语法，各自写在方言目录里。

同一逻辑列在两侧的名字、类型、默认值必须逐字段对齐，否则"测试库跑通、生产库列缺失"。列名还须避开两侧保留字——历史事故：通知中心用裸 `read` 作别名在 MySQL 报语法错（已改为 `is_read`，见 [NotificationDO.java:62](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/entity/NotificationDO.java#L62)）。

## 6. Spring Boot 4 装配口径

| 场景 | 现象 | 处理 |
|---|---|---|
| ORM 启动器 | 误用 `mybatis-plus-spring-boot3-starter` 时自动配置不生效（Boot 4 的装配元数据与命名空间已切换） | 只允许 `mybatis-plus-spring-boot4-starter`，版本由根 pom `${mybatis-plus.version}` 管（[pom.xml:34](../pom.xml#L34)、[:77](../pom.xml#L77)） |
| JSON | Boot 4 默认切到 **Jackson 3**（包名 `tools.jackson.*`）；照搬旧示例写 `com.fasterxml.jackson.databind.ObjectMapper` 会编译失败或混用两套序列化器 | 以 `src/main` 实测为准（`tools.jackson` 6 个文件、`com.fasterxml.jackson` 0 个）；`spring.jackson.*` 配置仍写在 yml 里，但 `JsonMapper` 注入按 Jackson 3 类型 |
| 命名空间 | Boot 4 / Java 21 全面 `jakarta.*`；照旧写 `javax.servlet.*` / `javax.annotation.*` 的示例代码编译不过 | 拦截器、Filter、`@PostConstruct` 等一律 `jakarta` |
| JSON | Boot 4 默认切到 **Jackson 3**（包名 `tools.jackson.*`）；照旧写 `com.fasterxml.jackson.databind.ObjectMapper` 会编译失败 | 源码 import 实测全为 `tools.jackson`（6 个文件，`com.fasterxml.jackson` 0 个）。**但 fat jar 里 Jackson 2（`jackson-databind 2.21.5`）与 Jackson 3（`3.1.5`）同时存在**——Spring AI 2.0.0 与 common 的 `jackson-annotations 2.21` 仍拉 2.x，所以"Jackson 2 已出类路径"是错的；新代码按 Jackson 3 写，排查序列化问题时两套都要看。复核：`unzip -l family-tree-web/target/*.jar \| grep 'BOOT-INF/lib/jackson'` |
| 启动器坐标 | Boot 4 与 3.x 的 starter 不同名：本仓库用 `spring-boot-starter-webmvc` / `spring-boot-starter-aspectj`，**没有** `spring-boot-starter-web` / `-aop` 声明（`~/.m2` 里那个 `-aop` 只是 2.3.0 历史残留） | 新增依赖按 [tech-stack.md §3](tech-stack.md) 的实际坐标写，不得照抄 3.x 示例 |
| Session | 会话外置后（v71 起）自动配置排除项写错会让应用退回 JVM 内存会话，表现为"切流即全员登出" | 以 `spring.session.data-redis` 相关配置 + Redis 键实际 TTL 为证据判定，不得凭"启动没报错"下结论 |
| 参数校验 | Spring Framework 7（Boot 4.0.8）把**处理器方法参数**的校验挪进了 `HandlerMethodValidator`：`@Valid` 标注在裸 `List<XxxDTO>` 请求体上时，元素级约束抛出的是 `org.springframework.web.method.annotation.HandlerMethodValidationException`，**不是** `MethodArgumentNotValidException`。若 `@RestControllerAdvice` 只处理后两者，元素校验失败会落进兜底 `Exception` 分支 → 返回 **500「系统内部错误」**而不是 400 | 见到"合法注解却返 500"先查异常类型，不要怀疑校验器没跑。本仓库 [GlobalExceptionHandler.java:86-95](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/GlobalExceptionHandler.java#L86) 已为该异常单独建条（聚合 `getParameterValidationResults()` 的字段消息 → 400），删除即让 `FamilyGenerationController` 的批量辈分端点回到 500；复核：`RequestBodyValidationTest` 的 `generationOutOfRangeElementRejectedBeforeService` 等三用例（修复前实测 500） |
| 参数绑定 / 请求体解析 | 同一族缺陷的另外五个入口：非数字的路径变量抛 `MethodArgumentTypeMismatchException`、截断或类型不符的 JSON 抛 `HttpMessageNotReadableException`、缺必需 `@RequestParam` 抛 `MissingServletRequestParameterException`、multipart 缺文件部件抛 `MissingServletRequestPartException`、以非 multipart 请求打上传端点抛 `MultipartException`，五者**都不属于** `MethodArgumentNotValidException` 体系；advice 缺条时同样落兜底 → **500 + ERROR 级堆栈**（2026-12-06 本地验证电池实测命中并逐类取证，见台账 G32）。⚠ 易踩的继承陷阱：`MissingServletRequestParameterException` 是 `ServletRequestBindingException` 的子类，而 **`MissingServletRequestPartException` 直接继承 `jakarta.servlet.ServletException`，与该父类只是兄弟**（`javap` 实测），故一条 `@ExceptionHandler(ServletRequestBindingException.class)` 覆盖不到它 | [GlobalExceptionHandler.java:105-110](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/GlobalExceptionHandler.java#L105)、:120-124、:133-137、:146-150、:158-162 各建一条 → 400；[:170-174](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/GlobalExceptionHandler.java#L170) 处理 `HttpMediaTypeNotSupportedException` → 415。日志刻意**不落** `HttpMessageNotReadableException.getMessage()`：Jackson 的异常文本会夹带请求原文片段（可能含口令 / 手机号，红线 #5）。**通用口径**：凡 MVC 参数解析链会抛的客户端异常，新增端点形态（`@PathVariable` 新类型、`@RequestPart`、表单绑定）时都要确认 advice 已覆盖，判据是"笔误请求应得 4xx 而非 500"；按异常族建条前先用 `javap` 核实继承链，不得凭类名推断父子关系。复核：`MalformedRequestTest` 6 例 + 删条探针（台账 §4 G32 反证） |
| Lettuce 握手黑洞 | **该挂起受 `spring.data.redis.timeout`（命令超时）封顶，并非"无限 park"**——2026-12-08 一次性进程实测（Spring Data Redis 4.0.7 / Lettuce 6.8.2，本机回环起一个"接受 TCP 但永不回 RESP"的 `ServerSocket`，守护线程里跑 `factory.getConnection().set(...)`，6s 看门狗）：现值 `timeout: 500ms` → **1.06–1.16s** 抛 `RedisConnectionFailureException`；把 `commandTimeout` 去掉（Lettuce 默认 60s）→ **超 6s 仍挂**。故"无限 park"的旧观察实际是**没有显式 `timeout` 时的 60s 默认值**，而 `connect-timeout` 只经 `SocketOptions.connectTimeout` 管 **TCP 建连**（`javap` 实测 Boot `LettuceConnectionConfiguration` 的字节码），管不到握手响应 | 排障口径改为："卡住无日志"先测该请求是否 ≈1.1s 内抛出——是则黑洞已被 `timeout` 兜住；若挂到 60s 说明 `timeout` 在配置链上丢了（profile 覆盖 / 环境变量）。要把最坏值再压到 ≈0.6s 需 `ClientOptions.timeoutOptions(TimeoutOptions.builder().timeoutCommands().connectionTimeout().build())`（实测 613ms），但 Boot 4.0.8 **无对应属性**、只能加 `LettuceClientConfigurationBuilderCustomizer` 且会**整体替换** Boot 生成的 `ClientOptions`（连带丢掉 `connect-timeout` 派生的 `SocketOptions`），代价大于 0.55s 收益故**未采纳**。现值见 [application.yml:41-44](../family-tree-web/src/main/resources/application.yml#L41)；复现件在 `/tmp/lt-probe/BlackHoleProbe.java`（不入库，一次性探针） |
| Lettuce 连接池 | `spring.data.redis.lettuce.pool.*`（`max-active: 16` / `max-idle: 8` / `min-idle: 2` / `max-wait: 2000ms`）**当前完全惰性**：Boot 的 `isPoolEnabled` 在 `pool.enabled` 未显式设置时回退到 `COMMONS_POOL2_AVAILABLE`，而根 pom 与五个模块 pom 均**未声明** `commons-pool2`（`dependency:tree` 实测只有 `spring-boot-starter-data-redis:4.0.8` + `lettuce-core:6.8.2.RELEASE`），故连接工厂跑的是 **shared 单连接形态**，池上限与 `max-wait: 2000ms` 从未生效过 | 别把该块当既成事实引用（如"Redis 最多 16 条连接"是错的）。要启用须按 Part F 单独提案：引入 `commons-pool2`（版本进根 pom `<properties>`）+ `client-type: pool`，属依赖变更不得夹进功能 PR；反之若确定不启用，删除该块比留空更符合"及时清理不再使用的配置"（A12）。复核：`./mvnw -o -B -pl family-tree-infrastructure dependency:tree -Dincludes=org.apache.commons:commons-pool2`（无输出即未引入） |

## 7. 构建产物：`package` 不带 `clean` 会复用旧字节码

`./mvnw package` 在未 `clean` 时可能保留 `target/classes` 里的旧 class，打出的 jar 与源码不一致——本仓库已出现过"镜像内容 = 旧逻辑"的发版事故。发版链路必须：

- `./mvnw clean package`（含全量单测）；
- 用 jar 内 class 的 `mtime` / `javap` 核字节码确实含本次改动；
- 同一镜像 tag 换内容时，运行侧需 `scale 0 → 1` 强制重建 Pod / 容器，否则节点仍跑旧镜像层。

详见 [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md)。

## 8. MyBatis-Plus 3.5.17 `FieldFill`：不登记 `fill` 就不回调，登记了就不再判空

两条语义都在本批实测踩到（2026-12-09，随台账 G34 / ADR-008 落地 `creator` / `modifier` 审计填充器时），均由反编译 `~/.m2` 内的 `mybatis-plus-core-3.5.17.jar` 取证，不是推测：

| 现象 | 根因（真源在 MP 源码，非本仓库配置） | 处理 |
|---|---|---|
| 写了 `@Component` 的 `MetaObjectHandler`，插入后 `creator` 仍是数据库默认值 `sys`——**填充器一次都没被调用** | `MybatisParameterHandler` 只在 `TableInfo.isWithInsertFill()` / `isWithUpdateFill()` 为真时才调 `insertFill` / `updateFill`，而这两个标志**仅由字段上的 `@TableField(fill = …)` 派生**。只在 yml 或 handler 里做文章永远不会生效 | 每个要填充的字段必须显式写 `fill`：`creator` 用 `FieldFill.INSERT`、`modifier` 用 `FieldFill.INSERT_UPDATE`。本批 34 个 DO 各补 2 处（共 68 处注解）；复核命令见台账 §8 G34 |
| 加了 `fill` 之后，未绑定操作人的插入报 `NULL not allowed for column "CREATOR"`（H2 23502） | `TableFieldInfo.getInsertSqlPropertyMaybeIf` / `getInsertSqlColumnMaybeIf` / `getSqlSet` 在 `withInsertFill` / `withUpdateFill` 为真时**直接返回无条件片段**，跳过 `<if test="… != null">` 判空，故 `insertStrategy` / `updateStrategy` 对带 `fill` 的列**无效**——handler 留 null，SQL 就写 `creator = null` | handler 必须**保证有值**：本仓库 `AuditFieldMetaObjectHandler` 在插入时无登录态写 `sys`（与列的 `NOT NULL DEFAULT 'sys'` 同值），更新时无登录态则保留实体自带旧值、旧值缺失才写 `sys`。带 `fill` 的列**不能依赖数据库默认值兜底**，默认值只在完全不带该列时生效 |
| `update(null, wrapper)` 后 `modifier` 没变，且无报错 | 该形态没有 `et` 实体参数，`MybatisParameterHandler` 的 `updateFill` 分支拿不到待填充对象，**静默不填充**（wrapper 里手写 `set` 是唯一出路） | 属已知缺口而非本表要修的坑：现仓 17 处 / 9 个仓储实现，逐处清单、影响与升级路径见 ADR-008 缺口 ①，行为锚 `AuditFieldFillPersistenceTest.wrapperUpdateWithoutEntityLeavesModifierStale` |

- **`ThreadLocal` 侧的配套约束**（红线 #8）：填充器读的线程上下文由 [OperatorAuditContextFilter](../family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/OperatorAuditContextFilter.java) 绑定、**必在 `finally` 解绑**——Tomcat 线程池复用线程时残留的操作人会把下一个用户的写标成上一个人的账号，且这种污染在功能测试里看不出来。异步 / `@TransactionalEventListener` / 虚拟线程内不继承该绑定（`OperatorContextHolderTest.workerThreadDoesNotInheritTheBinding` 锁住），故这类写入落 `sys` 属**预期**。
- **不要顺手做的事**：① 为个别表另写第二个 `MetaObjectHandler`（全局装配点只有一个 `globalConfig.setMetaObjectHandler`，后注册者覆盖前者）；② 给 `creator` / `modifier` 去掉 `fill` 改回"业务代码手工 set"（正是本批消除的形态，C4 的 MUST 又回到靠纪律）；③ 为绕过 null 违规而把列改成可空（历史行的 `NULL` 与"系统写入"将不可区分）。

## 9. 命中即停：不要在文档或代码里"顺手修"这些

- 迁移文件校验和、已上线表结构、`is_deleted` / 逻辑删除启用属破坏性变更，需点名授权（AGENTS.md §0.3、C1；本文第 2 节）。
- 覆盖率阈值、Checkstyle / Spotless 引入属构建配置变更，须单独提交（AGENTS.md G2 / A11）。**2026-12-05 实测补充**：Checkstyle 已按该规矩单独落地（`maven-checkstyle-plugin 3.2.2` + checkstyle 10.12.0，绑 `validate`），两处插件级踩坑记录在案——① 判定桶：规则集 `severity=error` 时命中落入插件的 errors 桶、由 `failsOnError` 而非 `failOnViolation` 控制，于是"只报告"模式失效；须 `severity=warning` + pom `violationSeverity=warning`，让 `checkstyle.failOnViolation` 成为唯一开关。② 容器归属：`FileTabCharacter` 只能挂 Checker（挂 TreeWalker 报 `TreeWalker is not allowed as a parent of FileTabCharacter`）且**没有** `message` 属性；写错时该检查不产出命中，首轮"0 命中"属假阴性，须用故意违规的探针复测。另 checkstyle 10.x 已移除 `LineSeparator` 模块（LF 判定改用 Checker 级 `NewlineAtEndOfFile(lineSeparator=lf)` + `RegexpMultiline` 匹配 `\r`）且 `LineLength` 上移 Checker 级、`MethodName` 的长度上限并入 `format` 正则表达。Spotless + google-java-format 同批**否决**（GJF 无列宽配置项、重排 Javadoc 与长 SQL 拼接会新增 >120 行与 >50 行方法），见台账 G17。
