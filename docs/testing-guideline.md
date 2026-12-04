# 测试要求（Testing Guideline）

> 本分册**从本仓库现有测试归纳而成**（对应 [AGENTS.md](../AGENTS.md) A11 单元测试 + G2 CI 门禁），
> 旨在固化已成型的测试风格与真实运行方式，而不是照抄理想模板。
> **真源**：测试代码与 `.github/workflows/ci.yml`；本文件与之冲突时本文件为错（AGENTS.md §0.1）。
> 维护：`@author mouhinU` · 拆分日期 2026-09-20 · **订正日期 2026-12-02（按仓库实测重写）**

---

## 1. 技术栈与规模（2026-12-02 实测，2026-12-04 随 Wave 3 整改复跑）

| 项 | 现状 |
|---|---|
| Java 测试文件 | **108 个**：`family-tree-application` 45、`family-tree-web` 37、`family-tree-domain` 13、`family-tree-infrastructure` 9、`family-tree-common` 4（2026-12-02 为 96 个 / 41·34·12·7·2，2026-12-04 第一批复跑为 103 个、第二批为 105 个，增量为 G20 / G23 / G25 / G26 / G29 / G30 / G11 整改自带用例；末 2 个来自 G26 第二批的 `FamilyGenerationApplicationServiceTest` 与 `MyNodeBindDTOTest`——后者非凑数，见 §7 的零余量棘轮；再 2 个来自 G14 参数项落地的 `AdminLogControllerTest`（web）与 `OperationLogQueryTest`（common，覆盖新增的 `common.dto.OperationLogQuery`），见台账 §5 G14；**2026-12-04 G06 首批未新建测试类**——9 个用例在既有 `VersionControlDomainServiceTest`（domain +2）与 `VersionControlApplicationServiceTest`（application +7）内增补，全量用例数为 domain **129** / application **564** / web 237 / infrastructure 50 / common 23；**G06 第二批**（创建类端点）同样未新建测试类，理由见台账 §5 G06 第二批记录；**G06 第三批**（上传 / 计数 / 查询九个端点）亦未新建测试类，只把 `AiControllerTest` 6 处、`InviteControllerTest` 8 处、`NodeDataVisibilityControllerTest` 2 处的 `Map` 取值断言改为 VO getter（原写法靠 `(Map<?, ?>)` 强转接结果，正好是 C4 禁止的形态），用例总数与文件数不变；**G06 末批**（`AuthController` 登录态六个端点）**新增 1 个类** `web.controller.user.AuthResponseWireKeyTest`（2 例，web 用例 **237 → 239**）——该批用 `@JsonProperty("isSystemAdmin")` 保住原 wire 键，而注解失效是静默故障（前端平台管理入口凭空消失），故这是四批里唯一必须新建用例的一批，理由见台账 §5 G06 末批记录） |
| 框架 | JUnit 5（Jupiter），由 `spring-boot-starter-test` 引入 |
| Mock | **Mockito 注解式**：`@ExtendWith(MockitoExtension.class)` 70 个文件、`@Mock` 70 个、`@InjectMocks` 30 个（2026-12-04 随 G06 末批复跑，G14 参数项后为 70·70·30，第二批 69·69·30、第一批 68·68·29；末批新增的序列化回归用 `JsonMapper` 而非 mock，三项不变） |
| 断言 | **JUnit `Assertions.*` 静态导入**（101 个文件，2026-12-04 随 G06 末批 +1，原 G14 参数项后 100、第二批 98、第一批 96）；**AssertJ 命中 0**，不要在新代码里凭空引入 |
| 集成测试 | `web.integration` 8 个类，全部 `@SpringBootTest`；`Testcontainers` **0** |
| 前端 | Node 原生测试：`family-tree-web/src/test/js/ft/export.test.cjs`（`node --test`） |

## 2. 命名与结构

- 测试类以 `Test` 结尾（[coding-guideline.md](coding-guideline.md) §一 1.1），与被测类**同包镜像**放在各自模块 `src/test/java`。
- 落点约定：**跨层装配 / 落库用例**统一放 `family-tree-web → com.mouhin.family.tree.web.integration`
  （现有 8 个，均依赖 Spring 上下文）；纯类单测贴着被测类所在模块。
- 测试类同样带 Javadoc，`@author Family-Tree` + `@date yyyy-MM-dd`（与仓库新建类约定一致，历史提交口径统一）。
- **`@DisplayName` / `@Nested` 并非本仓库风格**：实测 `@DisplayName` 命中 1 个文件、`@Nested` 命中 0 个。
  新增用例沿用"方法名表达意图 + 断言消息说明原因"的现状写法，不得为对齐某模板批量补 `@DisplayName`（属无价值 churn）。
- 用例遵循 **Given–When–Then** 三段式。

## 3. 分层测试策略（对齐 COLA）

- **app 层 `XxxApplicationService` 用例是主战场**（45 个测试文件，2026-12-04 随 G06 末批复跑，与 §1 的模块分布同源；原 44，G26 第二批新增 `FamilyGenerationApplicationServiceTest` 后未同步本行）：`@ExtendWith(MockitoExtension.class)` +
  `@Mock` 打桩 `domain.repository` / `domain.gateway` 端口与领域服务协作者，`@InjectMocks` 注入被测 Service，
  验证编排顺序、门禁拒绝与落库参数（`ArgumentCaptor`）。**本仓库无 `CmdExe` / `QryExe`**（
  [ADR-005](architecture-decisions.md)），不要照模板写 `XxxCmdExeTest`。
- **domain 层纯逻辑**直接 new 对象断言，无需 mock（13 个文件，2026-12-04 复跑；如世代计算、亲族解析）。
- **infrastructure 层**测转换器与仓储实现：mock `BaseMapper` 时**必须给 matcher 带具体 DO 类型**
  （`any(OperationLogDO.class)`），否则撞 MyBatis-Plus 3.5.17 的 `insert(T)` / `insert(Collection)` 重载歧义——
  见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 1 节。
- **web 层**两类：控制器薄适配（直接 new + mock app 类型，断言 `Result` 字段与 HTTP 状态语义）、
  切面与拦截器（`EndpointAccessAspectTest` / `SystemAccessAspectTest` 以 mock `ProceedingJoinPoint` /
  `HttpServletRequest` 验证放行与拒绝清单）。
- **临时文件**用 `@TempDir`（现有 2 处，如 `PhotoStorageTest`）；上传与存储边界测试严禁写真实仓库目录。
- **测试类允许字段 `@Autowired`**（`web.integration` 8 个文件 / 30 处，红线 #1 只约束 `src/main`），
  已按 [exceptions/EX-20261202-003.yml](exceptions/EX-20261202-003.yml) 登记。

## 4. 门禁类用例（必须覆盖负向路径）

本仓库的高风险面是**鉴权、家族隔离、会话写闸门、配置生效链**，对应负向用例必须在位：

- **权限 / 可见性**：非管理员、跨家族、未绑定成员三类身份都要断言**拒绝**分支（403 / 业务异常），
  且不得只靠前端隐藏入口（[security-guideline.md](security-guideline.md) §3）。
- **鉴权豁免前缀**：`/api/auth/*` 内端点须断言"实时校验成员关系"，防止重演 `/api/auth/my-node` 绕过 `FamilyStatusInterceptor` 的事故。
- **会话写闸门**：非 `GET/HEAD/OPTIONS` 冲突返回 `409` 且带 `X-Session-Lock-Remaining`；用例须在结束时断言无残留
  `session:write:*` 锁（见 §5 与 [security-guideline.md](security-guideline.md) §5）。
- **幂等与并发**：重复提交应成功且不产生重复写；乐观锁冲突须显式建测
  （`OptimisticLockPersistenceTest`、`NodeAccountProvisionConcurrencyIntegrationTest` 即此范式）。
- **Mock 打桩要真实赋值**：对普通 POJO 用 `entity.setXxx(...)` 构造状态，而不是 `when(entity.getXxx())`——
  实体是 Lombok `@Getter/@Setter`，桩不出真实语义。

## 5. 迁移与数据库验证（本仓库真实路径）

- **不存在 `FlywayMigrationSmokeTest`**，也没有 `EXPECTED_MIGRATION_COUNT` 常量：模板里那条"漏更即 `./mvnw test` 失败"是假指令，
  不得在 PR 描述中声称跑过它。
- H2 侧：迁移随应用启动全量回放，`@SpringBootTest` + `@ActiveProfiles("h2")` 的集成测试即覆盖
  （如 `MenuMigrationAndPersistenceTest`、`CrossFamilyLinkProposalPersistenceTest`、`NodeBindingMigrationTest`）。
- MySQL 侧：`MysqlPersistenceIntegrationTest` 用 `@ActiveProfiles("mysql")` +
  `@EnabledIfEnvironmentVariable(named = "MYSQL_IT_ENABLED", matches = "true")` 门控，**默认本地全量测试跳过它**；
  类内断言 `LATEST_MIGRATION_VERSION`、菜单数与授权数等真值。
- **新增迁移必须同步的四处**（与 [data-and-migration-guideline.md](data-and-migration-guideline.md) §四一致）：
  h2 + mysql 两份脚本、`MysqlPersistenceIntegrationTest` 的顶版本常量与对象断言、AGENTS.md §0.1 / tech-stack /
  known-version-pitfalls 的"当前顶版"表述、`deploy/ecs/RELEASE-SOP.md` 与 README。

## 6. 运行与验收

```bash
# 全量单测（离线，H2，MySQL 门控用例自动跳过）
./mvnw test
# 单类 / 单方法
./mvnw test -pl family-tree-application -Dtest=XxxApplicationServiceTest -Dsurefire.failIfNoSpecifiedTests=false
# 复现 CI 完整门禁
./mvnw verify -B
node --check family-tree-web/src/main/resources/static/js/ft/api.js   # 同批还有 export / modal-node / modal-biography
node --test family-tree-web/src/test/js/ft/export.test.cjs
# MySQL 落库集成（需真实 MySQL 8，CI 用 services: 提供，本机无 docker daemon 时跑不了）
MYSQL_IT_ENABLED=true ./mvnw -pl family-tree-web -am test -Dtest=MysqlPersistenceIntegrationTest \
  -Dsurefire.failIfNoSpecifiedTests=false
```

- 判定：`BUILD SUCCESS` 且各模块 `Failures: 0, Errors: 0`；预期负向路径打印的 `ERROR` 日志行不算失败。
- 本机限制：无 Docker daemon / 无 redis-server 时，MySQL 与真实 Redis 分支只能靠 CI 或
  fakeredis / 端口桩覆盖，须在 PR 里写明"未在本机验证"的项，而不是留空声称已验证。
- 端到端：行为改动补一条浏览器或 curl 记录；前端缓存须先注销 Service Worker 再测（见
  [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md) 的验收段）。

## 7. 覆盖率门禁（四模块硬阻断，零余量）

- `coverage-check` 执行绑定在 `verify` 阶段（根 [pom.xml](../pom.xml)），阈值属性
  `jacoco.minimum.line-coverage` 由**模块 pom 覆盖**：2026-12-04 实测为
  `family-tree-application` `0.7574` / `family-tree-domain` `0.4406` /
  `family-tree-infrastructure` `0.1167` / `family-tree-common` `0.0612`；
  `family-tree-web` 无覆盖项、继承根 pom 的 `0.00`，因此该模块只报告不阻断。
- **零余量棘轮**：四个阈值取自门禁设立当次的实测行覆盖率（2026-12-02 最紧处为 common `+0.0000`）；
  2026-12-04 随 G26 第二批复跑实测为 common `46/736 = 0.0625`（余量 `+0.0013`）、domain `918/2020 = 0.4545`（`+0.0139`）、
  infrastructure `393/2441 = 0.1610`（`+0.0443`）、application `4111/5242 = 0.7842`（`+0.0268`）；
  同日随 G14 参数项复跑为 common `47/737 = 0.0638`（`+0.0026`）、domain `930/2019 = 0.4606`（`+0.0200`）、
  infrastructure `395/2443 = 0.1617`（`+0.0450`）、application `4136/5281 = 0.7832`（`+0.0258`）；
  同日随 **G06 首批**（版本控制七个端点改具名 VO）复跑为 common `47/737 = 0.0638`（`+0.0026`，**未变动**，原因见下下条「只读 POJO 与 `record` 中性」）、
  domain `950/2011 = 0.4724`（`+0.0318`）、infrastructure `395/2443 = 0.1617`（`+0.0450`）、application `4194/5289 = 0.7930`（`+0.0356`）；同日 **G06 第二批**（创建类七个端点）与 **第三批**（上传 / 计数 / 查询九个端点）各在 `common` 增 5 个、9 个只读 VO，四个门禁模块数值**两度分毫未动**（web 报告值 `1086/1886 → 1084/1872 → 1075/1848`）；**G06 末批**（`AuthController` 登录态六个端点 + 私有 `establishLoginSession`）再在 `common` 增 5 个只读 VO 并在 web 新建 1 个 2 例的序列化回归，四个门禁模块数值**第三次分毫未动**（`0.0638 / 0.4724 / 0.1617 / 0.7930`，web 报告值 `1075/1848 → 1073/1832`，删掉的 `data.put` 组装行多于新增断言行）——余量以最紧的 common 为准，
  **不得当成可用预算**。在 application / domain / common 三个模块中新增未被单测覆盖的行，
  或删除已被覆盖的行，都会让 `./mvnw verify` 直接失败——改这三个模块必须配套单测。
- **实测值可升可降，余量不是"涨了就安全"**：G14 那批纯封装（把平铺参数收进 `OperatorContextDTO` 与嵌套 `record`）为 application
  增 39 行、只多覆盖 25 行，比率由 `0.7842` 回落到 `0.7832`——仍过阈，但余量被吃掉 `0.0010`。**重构同样消耗余量**，
  不只新增功能会。
- **新增 POJO 类即新增未覆盖行**：本仓库**无 `lombok.config`**（实测仓库根与各模块根均无该文件），
  JaCoCo 把 `@Getter` / `@Setter` 生成的方法计入，故 `common.dto` 每多一个字段类就多一条未覆盖行——
  实测新增 `MyNodeBindDTO` 使 common 总行数 735 → 736（单字段 Lombok 类计 **1 条**行），若不配套测试则按
  `45/736 = 0.0611` **低于阈值 `0.0612`** 即判红；补一个 common 侧单测覆盖该 getter/setter 后升到 `46/736 = 0.0625`。
  该"1 条行"规律与字段数无关：类级 `@Getter` / `@Setter` 生成的方法在 JaCoCo 里归到类声明行，故 2026-12-04 随 G14 新增的
  7 字段 `OperationLogQuery` 同样只使 common 总行数 736 → **737**（配 `OperationLogQueryTest` 后 covered 46 → 47）。反之，只含编译期常量的类（如 `FamilyTreeConsts`）
  **无可执行行、对覆盖率中性**，加常量不需要配套测试。
- **只读 POJO 与 `record` 对覆盖率中性（2026-12-04 随 G06 首批实测）**：上一条"每多一个字段类就多一条未覆盖行"只成立于
  **`@Getter` + `@Setter` 可变态 POJO**（如 `OperationLogQuery`、`MyNodeBindDTO`，各计 **1** 行）；采用 `final` 字段 + 类级 `@Getter`（无 setter）
  的响应侧 DTO/VO，以及无行为的嵌套 `record`，在 `family-tree-common/target/site/jacoco/jacoco.csv` 中**根本不成行**——
  实测 G06 首批一次新增 7 个这类 VO 后 common 仍是 `47/737`（`VersionHistoryVO`、`SnapshotVO`、`OperatorContextDTO`、
  `VersionControlDomainService$VersionDiff` 均无 CSV 行），第二批再增 5 个（`NodeCreateVO`、`FamilyCreateVO`、`RelationCreateVO`、`CreatedIdVO`、`InviteCodeVO`）后**仍是 `47/737`**，第三批再增 9 个（`UploadResultVO`、`UnreadCountVO`、`BiographyVO`、`InviteLinkVO`、`AiStatusVO`、`DataExportVO`、`TimelineEventVO`、`RelationPathVO`、`RelationPathStepVO`）后**仍是 `47/737`**——含 `List<具名 VO>` 字段的 `DataExportVO` / `RelationPathVO` 也不成行，因为泛型集合字段无字节码行为；末批再增 5 个（`AuthConfigVO`、`AuthStatusVO`、`AuthRegisterVO`、`LoginSessionVO`、`CurrentUserVO`，后两者带 `@JsonProperty("isSystemAdmin")` 键名映射注解）后**依旧 `47/737`**——注解属编译期元数据，不产生可执行行。故新增**只读**响应 VO 无需为覆盖率配套单测，新增**可变** POJO 仍须配套。
  复核：`grep -c -E "VersionHistoryVO|SnapshotVO" family-tree-common/target/site/jacoco/jacoco.csv`（输出 **0** 即中性）。
- 抬阈值属构建配置变更，须单独提交（原 0.40 → 0.55 → 0.70 阶梯在 application / domain
  两模块已提前越级达成），不得夹在功能 PR 里顺手改。
- 优先保障 **app 层用例编排 + domain 层规则 + 鉴权/迁移红线**的行与分支覆盖；核心模块（鉴权 / 亲族解析 / 迁移）以 100% 为趋势目标。
- 以"关键业务分支与门禁负向路径被覆盖"为准，不为凑数字写空断言用例。

---

> 复核命令（计数取证 2026-12-02 为 96 / 64 / 0 / 0，2026-12-04 随 Wave 3 第一批复跑为 103 / 68 / 0 / 0，随 **G26 第二批**复跑为 **105 / 69 / 0 / 0**、随 **G14 参数项**复跑为 **107 / 70 / 0 / 0**（**G06 首批**在同批既有测试类内增补 9 个用例、**第二批**新建 0 例、**第三批**新建 0 例只改 3 个测试类的断言写法，四项规模计数均不变；**末批**新建 1 个类 2 例 → **108 / 70 / 0 / 0**，`Assertions` 静态导入 100 → **101**），覆盖率阈值同日复核）：
>
> ```bash
> find family-tree-*/src/test -name '*Test.java' | wc -l                     # 108
> grep -rl --include='*.java' 'MockitoExtension' family-tree-*/src/test | wc -l # 70
> grep -rl --include='*.java' 'org.assertj' family-tree-*/src/test | wc -l       # 0
> grep -rl --include='*.java' 'FlywayMigrationSmokeTest' . | wc -l                # 0（该测试不存在）
> grep -n 'minimum.line-coverage' pom.xml family-tree-*/pom.xml                   # 根 0.00 + 四模块覆盖值（只查根 pom 会漏判，见 AGENTS.md 附录 A）
> ```
>
> 判定实跑（用现存 `target/jacoco.exec`，不重跑测试）：
> `./mvnw -o -pl family-tree-application,family-tree-domain,family-tree-infrastructure,family-tree-common org.jacoco:jacoco-maven-plugin:0.8.14:check@coverage-check -B`
