# 测试要求（Testing Guideline）

> 本分册**从本仓库现有测试归纳而成**（对应 [AGENTS.md](../AGENTS.md) A11 单元测试 + G2 CI 门禁），
> 旨在固化已成型的测试风格与真实运行方式，而不是照抄理想模板。
> **真源**：测试代码与 `.github/workflows/ci.yml`；本文件与之冲突时本文件为错（AGENTS.md §0.1）。
> 维护：`@author mouhinU` · 拆分日期 2026-09-20 · **订正日期 2026-12-02（按仓库实测重写）**

---

## 1. 技术栈与规模（2026-12-02 实测）

| 项 | 现状 |
|---|---|
| Java 测试文件 | **96 个**：`family-tree-application` 41、`family-tree-web` 34、`family-tree-domain` 12、`family-tree-infrastructure` 7、`family-tree-common` 2 |
| 框架 | JUnit 5（Jupiter），由 `spring-boot-starter-test` 引入 |
| Mock | **Mockito 注解式**：`@ExtendWith(MockitoExtension.class)` 64 个文件、`@Mock` 64 个、`@InjectMocks` 27 个 |
| 断言 | **JUnit `Assertions.*` 静态导入**（90 个文件）；**AssertJ 命中 0**，不要在新代码里凭空引入 |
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

- **app 层 `XxxApplicationService` 用例是主战场**（41 个测试文件）：`@ExtendWith(MockitoExtension.class)` +
  `@Mock` 打桩 `domain.repository` / `domain.gateway` 端口与领域服务协作者，`@InjectMocks` 注入被测 Service，
  验证编排顺序、门禁拒绝与落库参数（`ArgumentCaptor`）。**本仓库无 `CmdExe` / `QryExe`**（
  [ADR-005](architecture-decisions.md)），不要照模板写 `XxxCmdExeTest`。
- **domain 层纯逻辑**直接 new 对象断言，无需 mock（12 个文件，如世代计算、亲族解析）。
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

## 7. 覆盖率导向（趋势值，非门禁）

- 根 pom 的 `jacoco.minimum.line-coverage` **现值 `0.00`**：JaCoCo 报告只上传不阻断（AGENTS.md A11 / G2）。
  抬阈值属构建配置变更，须单独提交并按 0.40 → 0.55 → 0.70 阶梯走，不得夹在功能 PR 里顺手改。
- 优先保障 **app 层用例编排 + domain 层规则 + 鉴权/迁移红线**的行与分支覆盖；核心模块（鉴权 / 亲族解析 / 迁移）以 100% 为趋势目标。
- 以"关键业务分支与门禁负向路径被覆盖"为准，不为凑数字写空断言用例。

---

> 复核命令（2026-12-02 基线）：
>
> ```bash
> find family-tree-*/src/test -name '*Test.java' | wc -l                     # 96
> grep -rl --include='*.java' 'MockitoExtension' family-tree-*/src/test | wc -l # 64
> grep -rl --include='*.java' 'org.assertj' family-tree-*/src/test | wc -l       # 0
> grep -rl --include='*.java' 'FlywayMigrationSmokeTest' . | wc -l                # 0（该测试不存在）
> grep -n 'minimum.line-coverage' pom.xml                                         # 0.00
> ```
