# 代码生成检查清单（AI Self-Check Checklist）

> 本分册是 [AGENTS.md](../AGENTS.md) 末章「代码生成检查清单（36 项）」的**提交前执行版**：
> 先判风险级决定动作，再逐条自检。红线以 AGENTS.md §1 为准，本文件只列可勾选的检查点，不新增约束。
> 维护：`@author mouhinU` · 拆分日期 2026-09-20 · **订正日期 2026-12-02（去除他项目残留：Milvus RAG、MapStruct 优先、`CmdExe`/`QryExe`、考试门禁）** · **复核日期 2026-12-05（台账 G17：Checkstyle 红线机判门禁上线，自检项部分转 CI 断言，见下文「自测」第 4 步）**

## 风险分级（先判级，再决定动作）

| 级别    | 典型改动 | 必做动作 |
|-------|---|---|
| **高** | 鉴权 / 会话 / CSRF / 成员权限模型、家族隔离与可见性、SQL 拼接面、Flyway 迁移链（尤其改历史脚本）、删除 / 清理 / 部署脚本、框架或依赖大版本、覆盖率阈值与门禁配置 | 执行前复述影响面（含 namespace / deployment / 版本等具体落点）并**获用户点名确认**（[security-guideline.md](security-guideline.md) §13）；补负向用例 + 迁移验证；给出回滚方案 |
| **中** | 新增 / 修改 app 层用例、DTO / VO 与返回值类型、三级配置生效链接入、推送通道、前端交互链路 | 相关单测全绿 + `./mvnw test`；行为改动补一条手工 E2E 记录；涉前端须 bump 对应 `?v=` |
| **低** | 命名、注释、日志级别、文案、前端样式 | 走下方逐条自检即可 |

## 提交前工作流

1. **定位分册**：按 AGENTS.md §2 任务路由表找到对应维度。
2. **定分层落点**：新增 / 移动类先过 [architecture-decisions.md](architecture-decisions.md)（§8 依赖方向 + 对应 ADR）。
3. **编码**：遵循 [coding-guideline.md](coding-guideline.md) 与 §1 红线。
4. **自测**：`./mvnw verify` 全绿（**不要只跑 `test`**：覆盖率是 `verify` 的 `coverage-check` 硬阻断，`test` 只跑用例与 `validate` 阶段的 Checkstyle）。Checkstyle 自 2026-12-05 起已机判红线 #1 / #3 / #4 / #5 / #6 / #7 / #8 / #11 / #17 与 `@TableLogic`、分页常量单点，2026-12-06 起再含 A12 的未使用 import（共 18 个检查，口径见 AGENTS.md G2「红线机判门禁」与台账 §4 G17 残余收敛），故本清单的格式与结构自检项**多数会被 CI 当场拦下**，但仍应先本地跑以免占用一次红跑；#2 魔法值 / 缩进 / #10 控制语句 / #13 跨层 import / #16 安全底线**仍无门禁**，只在评审与下列清单里判。涉库按 [testing-guideline.md](testing-guideline.md) §5 走 H2 集成 + （CI 侧）MySQL 门控用例。
5. **高风险先确认**：命中上表"高"级别的，在第 1 步落地前即向用户确认。
6. **逐条自检**：过本文件 A–F 清单。
7. **写变更说明**：套用下一节模板。

## 变更说明模板

```
类型：feat / fix / refactor / docs / test / chore
影响层：web(adapter) / application(app) / common(client 角色) / domain / infrastructure / docs / migration
变更点与动机：<做了什么，为什么>
风险级别：高 / 中 / 低（高 → 附回滚方案与授权记录）
验证：./mvnw test <结果> ；迁移落库 <h2 启动 / MYSQL_IT_ENABLED=true 的 Y/N> ；手工 E2E <场景与结论>
例外：命中的红线编号 + G1 登记路径（PR 说明 / Javadoc / docs/exceptions/EX-*.yml）
关联：<issue / PR 链接>
```

---

## 逐条自检清单

### A. 编码规范类

1. 命名是否驼峰、常量是否全大写下划线、类名后缀是否符合 DO / DTO / VO / Query / Entity 与 §0.3 端口口径（数据库 `Repository`、外部服务 `Gateway`）？（[coding-guideline.md](coding-guideline.md) §一、AGENTS.md A1.7）
2. 是否存在魔法值？常量是否按功能归类且全大写下划线？（§二 / 红线 #2）
3. 是否 4 空格缩进、单行 ≤120 字符、UTF-8 + LF？（§三 / 红线 #3）
4. POJO 布尔属性是否去掉了 `is` 前缀（DB 用 `is_xxx`，映射层处理）？是否同时存在 `isXxx()` 与 `getXxx()`？（§一 1.3 / 红线 #7）
5. 集合操作是否处理 NPE？`foreach` 中是否有 `remove` / `add`？`equals` / `hashCode` 是否成对覆写？（§五 / 红线 #9）
6. 公共类是否补齐 Javadoc、抽象方法是否有注释、枚举字段是否有注释、聚合根是否在类注释显式标识？（§七）
7. 日志是否统一 `@Slf4j`（字段 `log`）+ 占位符 `{}`？是否又出现显式 `LoggerFactory.getLogger`（基线 **0**：2026-12-02 登记 68 → 2026-12-05 随 G14 余项删死类 67 → 同日随 G09 全量改写归零，[EX-20261202-002](exceptions/EX-20261202-002.yml) 已 `revoked`）？（§九 / 红线 #5）
   - 唯一允许的 `org.slf4j.LoggerFactory` 调用点是**按名取子系统 Logger**（如测试里 `(Logger) LoggerFactory.getLogger(SomeImpl.class)` 挂 ListAppender 断言日志），那不是类内声明形态；`import org.slf4j.Logger;` 若被改写为 `@Slf4j` 会连带 `ch.qos.logback.classic.Logger` 的强转编译失败。
8. 是否存在空 `catch`、`finally` 中 `return`、`printStackTrace`、裸 `new RuntimeException`？（§八 / 红线 #11）
9. `switch` 是否有 `default` 且各 `case` 终止？`if` / `for` / `while` / `do` 是否都带大括号？（§一 / AGENTS.md A7）
10. TODO / FIXME 是否写成 `// TODO (作者, 日期, [预计处理时间])`？（§七）

### B. 架构 / 分层类（COLA，按 §0.3 单体剖面判定）

11. 依赖方向是否单向：`web → application → domain ← infrastructure`，`common` 不反向依赖业务模块？（[architecture-decisions.md](architecture-decisions.md) §8）
12. 领域模型是否在 `domain.entity`？DO 是否未越过 `infrastructure.persistence.entity`？VO 是否只出现在 web 响应？（[ADR-001~004](architecture-decisions.md) / AGENTS.md D7）
13. 两类端口是否定义在 domain、实现在 infrastructure（`domain.repository` → `infrastructure.persistence.repository`；`domain.gateway` → `infrastructure.ai` / `infrastructure.sms`），参数与返回值是否为领域对象（不含 DO / DTO）？（[ADR-003](architecture-decisions.md) / AGENTS.md D3）
14. 层边界转换是否集中在 `infrastructure.converter` 的手写 `final` 工具类？**MapStruct 未引入**，不得凭空写 `@Mapper interface` + `Mappers.getMapper`（会编译失败，须走 Part F）。新转换器散落他层即违红线 #12。新增/修改转换器时须同步在 `ConverterRoundTripTest` 的 `CONVERSION_PAIRS` 矩阵补一行（成对 `toDomain` / `toDO` 形态），否则该转换器的字段映射不在双向回归覆盖内（见 [docs/exceptions/EX-20261202-001.yml](exceptions/EX-20261202-001.yml) 的 alternative ③ 与 AGENTS.md D5）。
15. app 层用例方法是否只做编排（业务规则落 domain）、事务是否落在 `XxxApplicationService` 公开方法且写事务显式 `rollbackFor`？（[ADR-005](architecture-decisions.md) / AGENTS.md D4）
16. 长耗时外部调用（LLM / 短信 / 外部 HTTP）是否置于数据库事务之外？（红线 #14 / AGENTS.md D8）
17. 是否全部构造器注入 + `final`，**全仓**（`src/main` 与 `src/test`）无字段 `@Autowired`？集成测试以类级 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` + 显式构造器装配（基线 **0 命中**：`src/main` 2026-12-02 起 0，测试侧 8 文件 / 30 处随 [台账 G24](agents-md-gap-remediation.md) 于 2026-12-05 归零，[EX-20261202-003](exceptions/EX-20261202-003.yml) 已 `revoked`）？（AGENTS.md D10 / 红线 #1）
18. domain 层是否保持纯净（无 `@TableName` / `@Select` / `@RestController` / `@Transactional`；`@Service` / `@Component` 装配例外）？是否误引用 `common.dto`（只允许 `constant` / `enums` / `exception` / `util`）？（[ADR-004](architecture-decisions.md) / AGENTS.md D2）
19. 新增推送通道是否默认 SSE 并写明选型理由、退化方案、超时 / 重连策略？是否顺手新增了第二条 WebSocket（禁止，红线 #15 / [ADR-007](architecture-decisions.md)）？
20. 线程池是否 `ThreadPoolExecutor` 显式构造 + 命名线程 + 有界队列？自定义 `ThreadLocal` 是否在 `finally` 中 `remove()`？（§六 / 红线 #8）

### C. 契约与返回值类

21. Controller 是否统一返回 `Result<VO>`，`VO` 是否为具名类型（禁 `Object` / `Map` / `List<Map<...>>`，含集合元素）？（红线 #17 / AGENTS.md D6）
22. 查询参数 >2 个是否封装 Query 对象？写操作入参是否用 DTO 且带参数校验？批量接口是否限制入参大小？（§一 1.6 / AGENTS.md D6）
    - **入参校验的可判部分**：`@RequestBody` 参数是否带 `@Valid`（不带则 DTO 上的约束**全部静默失效**，比无约束更危险）；
      复核 `grep -rn --include='*.java' '@RequestBody' family-tree-*/src/main | grep -vc '@Valid'` 应为 **0**（基线 45 / 45，2026-12-05 随台账 G26 第三批收口）。
      PUT 部分更新与"空值即解绑"端点（`FamilyRelationController.update`、`AuthController.updateMyNodeId`）**只允许 null 容忍型约束**（`@Positive` / `@Size`），出现 `@NotNull` 即为破坏前端语义。
23. 状态变更端点是否沿用仓库口径（操作类走 POST，查询走 GET）？HTTP 状态码语义是否与错误类型对齐（401 / 403 / 404 / 405 / 409 / 500）？
24. 接口签名是否避免了破坏性修改（已有接口方法未改签名，过时方法加 `@Deprecated` 并说明替代）？（§四）

### D. 安全类

25. 是否存在 SQL 拼接 / 裸 `${}` / 未走白名单的动态列名 / `SELECT *`？分页 `LIMIT` / `OFFSET` 是否由服务端 `int` 派生且受 `FamilyTreeConsts.MAX_PAGE_SIZE` 上限（2026-12-05 起为唯一来源，不得再新增类内声明）？（[security-guideline.md](security-guideline.md) §9 + [data-and-migration-guideline.md](data-and-migration-guideline.md) §二）
26. 是否在日志或响应中回显口令 / 令牌 / 密钥 / 完整手机号 / 身份证号？敏感字段是否脱敏（`maskPhone`）？（§7）
27. 鉴权门禁是否落在服务端？鉴权豁免前缀（`/api/auth/*`）内的端点是否**实时校验成员关系**而非自行推断身份 / 家族？（§1 防线顺序 + §3 + 红线 #16）
28. 状态变更请求是否走 CSRF 校验（豁免是否仍是精确路径 `equals`，未改成 `startsWith`）？短信 / 邀请码等平台资源是否有防重放（限流、疲劳度、有效期、一次性消费）？（§4 / §6）
29. 上传 / 解析 / 导出是否有边界（大小、MIME、扩展名、路径穿越、配额、角色校验）？（§8）
30. 用户生成内容是否过滤（XSS / 违禁词），未转义用户数据是否被直出 HTML？（§7 / §12 已登记缺口）

### E. 数据库 / 迁移类

31. 新建表是否含 `id` / `gmt_create` / `gmt_modified` / `creator` / `modifier` / `is_deleted` 六字段（类型与语义）？存量表是否被误夹进功能 PR 改名 / 加列？**存量 DO 是否新增了 `deleted` 字段**（经全局 `logic-delete-field` 会让该表查询静默追加 `deleted = 0`、`deleteById` 静默变 UPDATE；2026-12-09 起由 `LegacyLogicDeleteGuardTest` 随 `verify` 拦截，启用须白名单 + 双侧 `is_deleted` 迁移 + 唯一键复活流处理。**2026-12-09 同日 V49 已按该路径为 9 张白名单内容表启用**，故该项的判据不再是「白名单为空」而是「新增者是否在该 9 张之内」——白名单外的存量 DO 出现 `deleted` 仍属破坏性变更）？（AGENTS.md C1 / [ADR-006](architecture-decisions.md)）**该项自 2026-12-05 起由 `MigrationConventionTest` 随 `./mvnw verify` 硬拦截**（只判版本号 > 47 的 `CREATE TABLE`，模板见 [data-and-migration-guideline.md](data-and-migration-guideline.md) §一），评审不再靠人肉数列；同时须核对 `is_deleted` 的 DO 侧配套：字段名 `deleted` + `@TableField("is_deleted")` + 列 `NOT NULL DEFAULT 0`，且**不得**另加 `@TableLogic`（全局 `logic-delete-field` 已接管，见 [known-version-pitfalls.md](known-version-pitfalls.md) §2）。
32. 迁移是否 h2 + mysql **两份同时提交**、文件名与版本号一致、无 MySQL 特有语法落在 h2 侧、遵循四段式改列？（[data-and-migration-guideline.md](data-and-migration-guideline.md) §三 / §四）**两侧脚本名等集与版本号不重复同样由 `MigrationConventionTest` 拦截**；若某侧故意缺失（如仅 MySQL 需要的语法），须先修订该分册口径而非把测试改松。
33. 是否同步了顶版本的多处断言（`MysqlPersistenceIntegrationTest.LATEST_MIGRATION_VERSION`、AGENTS.md §0.1、tech-stack、known-version-pitfalls、RELEASE-SOP / README）？**已落库脚本是否被就地改动**（checksum 变化即生产 `validate` 失败）？注意 `MigrationConventionTest` **不在**该同步点清单内——它以常量 `SIX_FIELD_BASELINE_VERSION = 47` 冻结边界、不写顶版本号（现值 `"51"` 只在 `MysqlPersistenceIntegrationTest`），新增迁移无需改它；但**若该批需要双侧集合等值护栏，须在该类新增一例**（V48 批第 4 例、V50 批第 5 例、V51 批第 6 例即为此），否则"两侧同批"只剩文件名等集这一层保护；把 `SIX_FIELD_BASELINE_VERSION` 抬到自己的版本号属规避门禁，评审须拒（[data-and-migration-guideline.md](data-and-migration-guideline.md) §四）。**同步点自查取证口径（2026-12-23 随 V51 批补）**：该常量所在类受 `@EnabledIfEnvironmentVariable(MYSQL_IT_ENABLED)` 门控，本机 `./mvnw clean verify` 整类跳过，**"本地全绿"不能作为"常量已改"的证据**——须 `grep -rn 'LATEST_MIGRATION_VERSION = ' family-tree-web/src/test` 读到当次新值，或跑一次 `MYSQL_IT_ENABLED=true` 的 CI job。V51 批的 50→51 由代码 commit `5ab120c` 同批携带（V50 批亦已于 `acb0485` 同步，无欠账）。**该口径的完整证据链已在 V51 批走通一次**：本机 `grep` 读到 `"51"` 之外，CI run `51352199469` 的 `MySQL 8 集成测试` job `158651480423` 于 **2026-12-23 22:11:00–22:12:25 CST** 在批次 ③ 的 push 提交 `4c30816` 上 `completed success`，且该 job 末步「确认 MySQL 集成测试实际执行且未跳过」按 surefire XML 断言 `tests` 大于 0 且 `failures` / `errors` / `skipped` 均为 0，即 CI 侧的 success 才是该断言"确被执行"的判据，别把本机整类跳过的全绿当数。
34. 更新是否刷新时间列与操作人审计（`gmt_modified` + `modifier`；存量 34 表的时间列自 V48（2026-12-09）起亦名为 `gmt_modified`，DO 属性名保留 `createTime` / `updateTime` 由 57 处 `@TableField` 映射）？**审计两列自 2026-12-09（台账 G34 / [ADR-008](architecture-decisions.md)）起由全局填充器自动写入**：存量 34 张 DO 与新表均带 `@TableField(..., fill = FieldFill.INSERT / INSERT_UPDATE)`，插入写当前登录账号 ID、有登录态的更新覆盖 `modifier`。评审须核对三点：① **新建表的 DO 字段必须登记 `fill`**——不登记即不回调（该表两列只能落 DB 默认 `'sys'`）；② 业务代码**不得再手工 set 这两列**，也不得为个别表另写第二个 handler（全局装配点唯一，后注册者覆盖前者）；③ 无登录态的写（定时任务 / WebSocket / 登录请求自身）仍为 `sys`，且 `update(null, wrapper)` 的 17 处不经过填充，故 `modifier` 是「最后一次由登录用户触发的写」而非「任何改动」——**行级取值仍不构成完整审计真源**，动作真源是 `operation_log`。是否只更新有改动的字段？（AGENTS.md C4 / [known-version-pitfalls.md](known-version-pitfalls.md) §8）存量侧实测口径（2026-12-09，台账 G16 评估批）：11 张无 `update_time` 的表中 10 张为纯追加写入、0 处 `update`，故本项在其上无射程；唯一有 UPDATE 路径的是 `family_private_message.markRead`（无时间列可刷，属已知缺口而非新增违规）。

### F. 方法、测试与产物类

35. 方法名 ≤50 字符、方法体 ≤50 行、参数 ≤5（>3 封装对象）、是否避免 `boolean` 开关参数与取反条件？（[coding-guideline.md](coding-guideline.md) §十 / 红线 #4）
36. 核心逻辑是否优先纯函数、副作用是否收敛到 infrastructure 边界？（§十 / AGENTS.md 红线 #4）
37. 关键业务分支与门禁负向路径是否都有单测（Given–When–Then）？mock matcher 是否带具体 DO 类型以避开 `BaseMapper` 重载歧义？（[testing-guideline.md](testing-guideline.md) §3 / §4）
38. `./mvnw test` 是否全绿（`Failures: 0, Errors: 0`）？前端脚本是否过 `node --check`、导出测试是否过 `node --test`？（§6）
39. 依赖版本是否由根 `pom.xml` 的 `<properties>` / `<dependencyManagement>` 管理、子模块不写版本、同族依赖统一版本变量、未引入**外部** SNAPSHOT？（AGENTS.md Part F / [tech-stack.md](tech-stack.md)）
40. 发版产物是否 `clean package`（不带 `clean` 会复用旧字节码）、jar 内字节码是否核对、前端 `?v=` 是否四页同步 bump、Service Worker 缓存是否先清再测？（[known-version-pitfalls.md](known-version-pitfalls.md) 第 7 节）
41. 命中红线例外是否已按 G1 登记（PR 说明 / Javadoc / `docs/exceptions/EX-*.yml` 含现状计数 + 收敛动作 + 复核时间）？框架或 JDK 版本变更是否走了 Part F 提案？

---

> 本清单与 AGENTS.md「清单校验方式」小节的可机判命令配套使用：命中数非 0 的项要么修掉，要么登记，不得静默。
> 不可机判项（是否贫血实体、聚合根是否唯一暴露、事务边界是否合理）须在 PR 描述里写明落点与判断，而不是留空。
