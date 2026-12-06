# 测试要求（Testing Guideline）

> 本分册**从本仓库现有测试归纳而成**（对应 [AGENTS.md](../AGENTS.md) A11 单元测试 + G2 CI 门禁），
> 旨在固化已成型的测试风格与真实运行方式，而不是照抄理想模板。
> **真源**：测试代码与 `.github/workflows/ci.yml`；本文件与之冲突时本文件为错（AGENTS.md §0.1）。
> 维护：`@author mouhinU` · 拆分日期 2026-09-20 · **订正日期 2026-12-02（按仓库实测重写）**

---

## 1. 技术栈与规模（2026-12-02 实测，2026-12-04 随 Wave 3 整改复跑，2026-12-05 随 G14 余项删除复跑，2026-12-05 随 G16 机制批复跑，2026-12-05 随 G06 枚举键批与载荷具名化批复跑，2026-12-06 随 G32 / G33 批与 G33 的 web 派生补充批复跑）

| 项 | 现状 |
|---|---|
| Java 测试文件 | **120 个**（2026-12-05 随台账 G16 机制批 **115 → 116**、同日 **G06 枚举键批 116 → 117**、同日 **G06 载荷具名化批 117 → 118**，增量分别是 `web.integration.MigrationConventionTest`、`common.enums.SettingKeyEnumPairingTest` 与 `web.websocket.WebSocketFrameTest`；**2026-12-06 随台账 G32 / G33 批 118 → 120**，增量是 `domain.entity.FamilyPhotoTest`（6 例，锁空标题归一与长度上限）与 `web.config.MalformedRequestTest`（6 例，锁畸形请求的 4xx 状态码与文案）；**同日 G33 的 web 派生补充批未新建测试类**——7 例全在既有 `web.controller.PhotoControllerTest`（13 → **20**），故文件数仍 **120**）：`family-tree-application` 45、`family-tree-web` **43**、`family-tree-domain` **17**、`family-tree-infrastructure` **10**、`family-tree-common` **5**（2026-12-02 为 96 个 / 41·34·12·7·2，2026-12-04 第一批复跑为 103 个、第二批为 105 个，增量为 G20 / G23 / G25 / G26 / G29 / G30 / G11 整改自带用例；末 2 个来自 G26 第二批的 `FamilyGenerationApplicationServiceTest` 与 `MyNodeBindDTOTest`——后者非凑数，见 §7 的零余量棘轮；再 2 个来自 G14 参数项落地的 `AdminLogControllerTest`（web）与 `OperationLogQueryTest`（common，覆盖新增的 `common.dto.OperationLogQuery`），见台账 §4 G14；**2026-12-04 G06 首批未新建测试类**——9 个用例在既有 `VersionControlDomainServiceTest`（domain +2）与 `VersionControlApplicationServiceTest`（application +7）内增补，全量用例数为 domain **129** / application **564** / web 237 / infrastructure 50 / common 23；**G06 第二批**（创建类端点）同样未新建测试类，理由见台账 §3 G06 第二批记录；**G06 第三批**（上传 / 计数 / 查询九个端点）亦未新建测试类，只把 `AiControllerTest` 6 处、`InviteControllerTest` 8 处、`NodeDataVisibilityControllerTest` 2 处的 `Map` 取值断言改为 VO getter（原写法靠 `(Map<?, ?>)` 强转接结果，正好是 C4 禁止的形态），用例总数与文件数不变；**G06 末批**（`AuthController` 登录态六个端点）**新增 1 个类** `web.controller.user.AuthResponseWireKeyTest`（2 例，web 用例 **237 → 239**）——该批用 `@JsonProperty("isSystemAdmin")` 保住原 wire 键，而注解失效是静默故障（前端平台管理入口凭空消失），故这是四批里唯一必须新建用例的一批，理由见台账 §3 G06 末批记录）；**同日 G23 夹紧字面量收尾**（`FamilyController` / `OperationLogController` 各补类内 `MAX_PAGE_SIZE` / `DEFAULT_PAGE_SIZE`）同样**未新建用例**——纯常量替换、夹紧结果逐值不变，且改动只落报告口径的 `family-tree-web`，规模四项仍为 **108 / 70 / 0 / 0**；**同日 G21 手工折行**（12 文件 / 18 行 → **0**）亦**未新建用例**——零语义改动由「字面量序列对照 `git show HEAD:`」+ 全量 `verify` 自证，但**它动了覆盖率**（见 §7）；**同日红线 #2 分页注解默认值批**新建 **1 例**（`NotificationControllerTest.listFallsBackToDefaultPageAndSizeWhenParamsOmitted`，web 用例 **239 → 240**）——它不是凑数：注解里的 `"" + 常量` 是编译期拼接，常量改名或换值后 Spring 若未解析成 1 / 20，只有运行期断言能发现；**同日 G06 通配符补充批**新建 **1 个类 2 例** `web.controller.user.AvatarControllerTest`（web 用例 **240 → 242**、文件 **108 → 109**）——其中「路径遍历返 400 且空体」一例是 `ResponseEntity<?>` → `ResponseEntity<byte[]>` 收紧时唯一的行为变化（原纯文本正文 `"Invalid path"` 被删），没有它该分支回归无锚；**同日 G18 实现缺陷批**新建 **0 类 2 例**（在既有 `web.websocket.FamilyWebSocketHandlerTest` 内补 `pingRepliesPongWithoutRegister` 与 `unknownTypeGetsNoReply`，web 用例 **242 → 244**、文件数仍 **109**）——前端 `websocket.js` 的退避与心跳不在 JUnit 射程，故由该两类用例锚住服务端 `ping`→`pong` 契约，客户端曲线另以本机 Node 桩取证（见台账 §4 G18）；**同日 Wave 4 的 G28 + G19 两批**新建 **1 类 3 例** `domain.entity.AiEntryDraftTest`（domain 文件 13 → 14、用例 **129 → 132**；该类锁定 Jackson 3 对无 `-parameters` 编译的 `record` 反序列化与按值相等——端口改用领域值对象承载后，这是唯一能保证「网关返回值不为 null 乱型」的锚），另在既有 `AiApplicationServiceTest`（8 → **10** 例）与 `FamilyTreeApplicationServiceTest`（4 → **6** 例）内增补转换器断言，application 用例 **564 → 568**、文件数不变；`FamilyTreeNode` / `FamilyNodeDetail` 两个领域视图对象未单独立类，其字段对齐由 `FamilyTreeApplicationServiceTest` 新增的 2 例覆盖；**同日 G14 体量项 web 批**新建 **2 类 6 例**（`RelationPathControllerTest` 锁定 BFS 的连通 / 不连通 / 自环三态并断言"不连通时既不查节点名也不发审计事件"，`TimelineControllerTest` 逐分支锁定抽出的私有 `loadEvents`），web 文件 38 → **40**、用例 **244 → 250**，四个门禁模块数值未动（见 §7）；**同日 G14 体量项 domain 批**新建 **2 类 14 例**（`FamilyNodeDomainServiceSyncTest` 6 例锁定后代辈分级联与配偶同步、`FamilyTreeDomainServiceTreeShapeTest` 8 例锁定树形挂载与血亲 / 侧室 / 前配偶三种配偶朝向），domain 文件 14 → **16**、用例 **132 → 146**——**两类均不用 Mockito**（domain 服务无协作者，直接喂集合），故 `MockitoExtension` 计数未动；这条是「拆 >50 行的领域算法前必须先有特征化用例」的正例：domain 余量 `+0.0352` 折合约 71 行，无锚硬拆会把比率往下推；**同日 application 批**新建 **0 类 7 例**（在既有 `FamilyRelationApplicationServiceTest` 内补 `createRelation_*` 特征化用例，锁定亲子 / 夫妻 / 收养三类的校验顺序、同家族约束、既有关联去重与事件载荷），application 文件数仍 **45**、用例 **568 → 575**；该批其余 13 个方法沿用既有覆盖，拆后 domain 与 application 数值**双双上抬**（见 §7），非零改动；**2026-12-05 随 G14 体量项余项删除 `RelationPathDomainService`**，`FamilyIntraAlgorithmsNeverReadLinksTest` 的 `Class.forName` 断言随之改为按算法名断言，domain 用例 **146 → 145**（测试文件数仍 **114**、domain 仍 **16**，`@Service` 领域服务 15 → **14**）；**2026-12-05 随台账 G08 增量（EX-20261202-001 的等价合规措施）新增 1 类 67 例** `infrastructure.converter.ConverterRoundTripTest`，测试文件 **114 → 115**、infrastructure 用例 **50 → 117**——该类不是凑数：它以反射矩阵把 33 组 `toDomain` / `toDO` 的 332 个字段映射双向断言，`matrix_coversEveryPairedConverter` 在矩阵数量（33 组 / 31 类）与实测不符时直接失败，故「新增成对转换器未配测」这条 EX-001 的残余风险自此有了机器锚；断言按字段名配对，投影型（`FamilyCount` / `UserCount` 的 → `Map`）与聚合型（`InspectionConverter.toFinding`）无成对形态、不在射程；**同日 G26 第三批 + timeline wire 缺省值锚**新建 **0 类 5 例**（`RequestBodyValidationTest` +4：`nodeId=0` 与超长 `endType` 的负向例断 400 且服务零调用、不带 `endType` 的部分更新 PUT 断 200、合法创建体断抵达 app 层；`TimelineControllerTest` +1：无参 `GET /api/timeline` 断 `page=1` / `size=50`），测试文件数仍 **115**、web 用例 **250 → 255**——这 5 例都属「注解改动唯一能被证明的形态」：`@Positive` / `@Size` / `@Valid` 与 `defaultValue = "" + 常量` 都是编译期物化，单元测试直接调用方法签名即可通过，故一律走 MockMvc + `@ControllerAdvice` 的 wire 层断言（见 §4 末条）；**2026-12-05 随台账 G16 机制批新增 1 类 3 例** `web.integration.MigrationConventionTest`（web 文件 **40 → 41**、用例 **255 → 258**、全仓文件 **115 → 116**）——它扫 `classpath:db/migration/{h2,mysql}/*.sql` 断言"版本号 > 47 的 `CREATE TABLE` 六列齐备 + 双方言脚本名互为等集 + 版本号不重复"，是 C1 六字段从"只写在文档"变为机器锚的那一步；**它不启 Spring 容器**（纯资源解析，无需数据库），故 Mockito 三项计数与 `@SpringBootTest` 类数 **8** 均未动；选 `family-tree-web` 落点是因为该模块继承根 pom 阈值 `0.00` 只报告，新增测试类不改四个门禁模块数值（见 §7 的同口径连续记录）；**同日 G06 枚举键批（(B) 案落地）新建 1 类 4 例** `common.enums.SettingKeyEnumPairingTest`（common 文件 4 → **5**、用例 **23 → 27**、全仓文件 **116 → 117**）——该类不是凑数：本批把设置默认层改由 `PlatformSettingKeyEnum.matchingFamilyKey()` 派生后，「家族键 ↔ 同名平台键构成双射」这条**生效链前提**在 domain / app 侧均无锚，且该新方法给余量最紧的 `common` 添了 1 条未覆盖行（`0.0638 → 0.0637`），必须由 `common` 自己的用例偿还；4 例分别锁双射与计数、`findByCode` 的去空白与跨域失败关闭、`listAll` 的声明序与副本语义、每键 label / description / 默认值与 `valueType` 声明的区间形态自洽。本批其余测试改动为**改型不新增**：domain `PlatformSettingDomainServiceTest`（11 例）与 `FamilySettingDomainServiceTest`（20 例）各 +1 例、application 三个测试类改枚举键局部变量并把原「平台键不泄漏」的字符串断言替换为规模锁 + 1 例未登记行跳过回归、`CrossFamilyLinkProposalApplicationServiceTest`:115 的桩改键型（用例数不变，application 仍 **577**、domain 仍 **147**）；**同日 G06 载荷具名化批新建 1 类 6 例** `web.websocket.WebSocketFrameTest`（web 文件 41 → **42**、用例 **258 → 264**、全仓文件 **117 → 118**，四个门禁模块数值分毫未动）——该类**断整帧 JSON 字符串而非 getter**：出站帧的键名由 `record` 组件名派生，改个字段名就静默换掉 wire 键（前端 `data.nodeName` 读到 `undefined` 只是不弹 toast、无报错），getter 断言恰好会放行这种故障，故唯一有效的锚是逐字符比对 `{"type":"NODE_CREATED","data":{"nodeId":7,"nodeName":"张三","userId":3}}`。6 例＝3 种出站帧形状 + `PONG_FRAME` 单字段常量 + 经 `FamilyWebSocketBroadcaster`（mock `FamilyWebSocketHandler`）的端到端出站 + null 操作符仍下发帧（后者锁的是本批**唯一行为变化**：原 `Map.of` 遇 null 抛 NPE 被 `catch` 吞掉→整帧丢失，`record` 允许 null 字段→帧照发） |
| 框架 | JUnit 5（Jupiter），由 `spring-boot-starter-test` 引入 |
| Mock | **Mockito 注解式**：`@ExtendWith(MockitoExtension.class)` **74** 个文件、`@Mock` **74** 个（2026-12-05 随 G06 载荷具名化批各 **72 → 73**——新增的 `WebSocketFrameTest` 以 `@Mock FamilyWebSocketHandler` 捕获出站帧；**2026-12-06 随 G32 批各 73 → 74**——`MalformedRequestTest` 以 `@Mock PhotoApplicationService` + `@Mock PhotoStorage` 断 `verifyNoInteractions`；同批的 `FamilyPhotoTest` 不用 Mockito，故仅这两项 +1）、`@InjectMocks` 30 个（2026-12-04 随 G06 末批复跑为 70·70·30，第二批 69·69·30、第一批 68·68·29；末批新增的序列化回归用 `JsonMapper` 而非 mock，三项不变；**随 G14 体量项 web 批**（`RelationPathControllerTest` / `TimelineControllerTest` 各以 `@ExtendWith(MockitoExtension.class)` + `@Mock` 建桩）前两项 **70 → 72**，`@InjectMocks` 仍 **30**——该批用构造器直接 new 控制器；**随后 domain 批 + application 批三项未动**：domain 服务无协作者，两个新类不引 Mockito） |
| 断言 | **JUnit `Assertions.*` 静态导入**（**113** 个文件，2026-12-06 以 `grep -rl --include='*.java' 'import static org.junit.jupiter.api.Assertions' family-tree-*/src/test \| wc -l` 复测——本行原记 **110** 已落后三项：§7 末的复核命令当时已按实测记 **112**（G08 的 `ConverterRoundTripTest` 与 G16 的 `MigrationConventionTest` 各 +1）而未回填本行，2026-12-06 再随 G33 批的 `FamilyPhotoTest` +1；`MalformedRequestTest` 不含 `Assertions.*`（全部断言由 MockMvc 的 `status()` / `jsonPath()` 匹配器与 `verifyNoInteractions` 承担），故不在该口径内，勿按"新建两个测试类"机械 +2）；**AssertJ 命中 0**（同表复核命令 `grep -rl --include='*.java' 'org.assertj' family-tree-*/src/test \| wc -l`），不要在新代码里凭空引入 |
| 集成测试 | `web.integration` **9 个类**（2026-12-05 随台账 G16 前为 8 个），其中 **8 个** `@SpringBootTest`；第 9 个 `MigrationConventionTest` 是**该包内唯一不启容器**的纯 classpath 资源扫描用例，勿据包名误推它需要数据库或容器；`Testcontainers` **0** |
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
- **domain 层纯逻辑**直接 new 对象断言，无需 mock（16 个文件，2026-12-05 复跑与 §1 的模块分布对齐；原 13，增量来自台账 G14 体量项 domain 批新增 2 个特征化测试类与 G28 的 `AiEntryDraftTest`）：如世代计算、亲族解析。
- **infrastructure 层**测转换器与仓储实现：mock `BaseMapper` 时**必须给 matcher 带具体 DO 类型**
  （`any(OperationLogDO.class)`），否则撞 MyBatis-Plus 3.5.17 的 `insert(T)` / `insert(Collection)` 重载歧义——
  见 [known-version-pitfalls.md](known-version-pitfalls.md) 第 1 节。转换器**字段完整性**不逐个写用例，
  统一由 `ConverterRoundTripTest` 的反射矩阵双向断言（33 组 / 332 个字段映射，2026-12-05 随台账 G08 增量落地，
  出处见该模块 `src/test`，例外依据 [EX-20261202-001](exceptions/EX-20261202-001.yml)）；新增成对转换器须补入其矩阵。
- **web 层**两类：控制器薄适配（直接 new + mock app 类型，断言 `Result` 字段与 HTTP 状态语义）、
  切面与拦截器（`EndpointAccessAspectTest` / `SystemAccessAspectTest` 以 mock `ProceedingJoinPoint` /
  `HttpServletRequest` 验证放行与拒绝清单）。
- **临时文件**用 `@TempDir`（现有 2 处，如 `PhotoStorageTest`）；上传与存储边界测试严禁写真实仓库目录。
- **测试类同样构造器注入**（红线 #1 全仓生效，2026-12-05 随 [台账 G24](agents-md-gap-remediation.md) 收口）：`@SpringBootTest` 集成测试在类上标
  `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)`，协作者声明为 `private final` 并由**单个显式构造器**接收；
  需指定 Bean 名时把 `@Qualifier("beanName")` 写在构造参数上。原 `web.integration` 8 个文件 / 30 处字段 `@Autowired` 已改写归零，
  [exceptions/EX-20261202-003.yml](exceptions/EX-20261202-003.yml) 依其回滚条款转 `revoked`。**不用** Lombok `@RequiredArgsConstructor`：
  `family-tree-web/pom.xml` 未声明 `annotationProcessorPaths`，测试编译不依赖注解处理器更稳。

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
- **注解契约只能在 wire 层断**：`@Valid` + Bean Validation 约束、`@RequestParam(defaultValue = ...)`、`@JsonProperty`
  键名映射在直接调用方法签名时全部被绕过（Spring 的参数解析与序列化不在该调用路径上）。真源形态是
  `MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler())` 发 HTTP 请求，
  断 `status` + `jsonPath`，并配 `verifyNoInteractions(服务桩)` 证明请求**未抵达** app 层（`RequestBodyValidationTest`、
  `AuthResponseWireKeyTest`、`TimelineControllerTest` 的缺省分页例即此范式）。只写"方法被调用"的例对此类改动等于没测。
- **正向与负向须成对**：加约束时，除"非法输入被拒"外必须补一条"该字段的合法缺省形态仍能通过"——
  `FamilyRelationDTO` 的 PUT 部分更新与 `MyNodeBindDTO.nodeId` 的空值解绑都靠 `null` 通过约束，
  单侧用例锁不住（`relationPartialUpdateWithoutEndTypeReachesService` 即该负向锚）。

## 5. 迁移与数据库验证（本仓库真实路径）

- **不存在 `FlywayMigrationSmokeTest`**，也没有 `EXPECTED_MIGRATION_COUNT` 常量：模板里那条"漏更即 `./mvnw test` 失败"是假指令，
  不得在 PR 描述中声称跑过它。
- H2 侧：迁移随应用启动全量回放，`@SpringBootTest` + `@ActiveProfiles("h2")` 的集成测试即覆盖
  （如 `MenuMigrationAndPersistenceTest`、`CrossFamilyLinkProposalPersistenceTest`、`NodeBindingMigrationTest`）。
- MySQL 侧：`MysqlPersistenceIntegrationTest` 用 `@ActiveProfiles("mysql")` +
  `@EnabledIfEnvironmentVariable(named = "MYSQL_IT_ENABLED", matches = "true")` 门控，**默认本地全量测试跳过它**；
  类内断言 `LATEST_MIGRATION_VERSION`、菜单数与授权数等真值。
- **新表六字段与双方言对偶由 `MigrationConventionTest` 静态扫描拦截**（2026-12-05 随 [台账 G16](agents-md-gap-remediation.md) 机制批落地）：该类在 `web.integration` 包内但**不启 Spring 容器、不连数据库**，只解析 `classpath:db/migration/{h2,mysql}/*.sql`，断言「版本号 > 47 的每个 `CREATE TABLE` 六列齐备 + 两侧脚本名互为等集 + 版本号不重复」，并以 V43（实际缺 5 列）自证探测器非恒真；单跑命令 `./mvnw -o -B -pl family-tree-web test -Dtest=MigrationConventionTest -Dsurefire.failIfNoSpecifiedTests=false` → `Tests run: 3, Failures: 0`。**新增迁移不要改它**，把 `SIX_FIELD_BASELINE_VERSION` 抬到自己的版本号属规避门禁（口径见 [data-and-migration-guideline.md](data-and-migration-guideline.md) §四）；⚠ 若为复现拦截而临时注入 `V48` 探针，删除时须同时清 `family-tree-web/target/classes/db/migration/` 下的陈旧副本，否则 resources 插件不删文件会让复跑假绿。
- **新增迁移必须同步的四处**（与 [data-and-migration-guideline.md](data-and-migration-guideline.md) §四一致）：
  h2 + mysql 两份脚本、`MysqlPersistenceIntegrationTest` 的顶版本常量与对象断言、AGENTS.md §0.1 / tech-stack /
  known-version-pitfalls 的"当前顶版"表述、`deploy/ecs/RELEASE-SOP.md` 与 README。

## 6. 运行与验收

```bash
# 全量单测（离线，H2，MySQL 门控用例自动跳过）
./mvnw test
# 单类 / 单方法
./mvnw test -pl family-tree-application -Dtest=XxxApplicationServiceTest -Dsurefire.failIfNoSpecifiedTests=false
# 复现 CI 完整门禁（含 2026-12-05 起的 Checkstyle 红线机判门禁，见台账 G17）
./mvnw verify -B
./mvnw -o -B checkstyle:check   # 只跑红线门禁：期望六处 `You have 0 Checkstyle violations`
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
  同日随 **G06 首批**（版本控制七个端点改具名 VO）复跑为 common `47/737 = 0.0638`（`+0.0026`，**未变动**，原因见本节「只读 POJO 与 `record` 对覆盖率中性」条）、
  domain `950/2011 = 0.4724`（`+0.0318`）、infrastructure `395/2443 = 0.1617`（`+0.0450`）、application `4194/5289 = 0.7930`（`+0.0356`）；同日 **G06 第二批**（创建类七个端点）与 **第三批**（上传 / 计数 / 查询九个端点）各在 `common` 增 5 个、9 个只读 VO，四个门禁模块数值**两度分毫未动**（web 报告值 `1086/1886 → 1084/1872 → 1075/1848`）；**G06 末批**（`AuthController` 登录态六个端点 + 私有 `establishLoginSession`）再在 `common` 增 5 个只读 VO 并在 web 新建 1 个 2 例的序列化回归，四个门禁模块数值**第三次分毫未动**（`0.0638 / 0.4724 / 0.1617 / 0.7930`，web 报告值 `1075/1848 → 1073/1832`，删掉的 `data.put` 组装行多于新增断言行）；同日 **G23 夹紧字面量收尾**（`FamilyController` / `OperationLogController` 各补类内 `MAX_PAGE_SIZE` / `DEFAULT_PAGE_SIZE` 私有常量）后，四个门禁模块数值与 web 报告值 `1073/1832` **第四次分毫未动**——`static final int` 是编译期常量、在调用点内联，不产生可执行行，故纯常量替换对覆盖率天然中性；同日 **G21 折行**打破了这条连续（四模块 `0.0638 / 0.4724 / 0.1624 / 0.7928`、web 报告值 `1073/1833`，原因见「纯折行也会动覆盖率」条）——同日 **红线 #2 分页注解默认值**批把连续再续上：web 侧 24 处注解字面量上收 `FamilyTreeConsts`、11 处签名折行、新增 1 个缺省分页用例，四个门禁模块数值**第五次分毫未动**（web 报告值 `1073/1833 → 1077/1833`，+4 行全来自新用例首次执行 `NotificationController.list`，注解值与编译期常量本身不产生可执行行）；紧随的 **G06 通配符补充批**（三处 `<?>` 收紧 + 新建 `AvatarControllerTest` 2 例）再**第六次未动**（web `1077/1833 → 1091/1834`）——两批都只落 `family-tree-web`（无阈值、只报告），是「改 web 不动门禁」的又一实证；**G18 实现缺陷批**（`websocket.js` 退避重连与心跳 + 服务端 `ping`→`pong` + `FamilyWebSocketHandlerTest` 同文件增 2 例）再**第七次未动**（web `1091/1834 → 1094/1837`，+3 行全是新用例执行的 handler 分支，仍只落报告模块）——**新增 JUnit 用例在 `family-tree-web` 内对门禁中性，这条是刻意选它做落点的理由**：改动若无测试锚住契约就不能只写文档。**但该连续在同日 Wave 4 的 G28 / G19 两批处结束**：G28 把 `AiChatGateway` 端口改为返回领域值对象 `domain.entity.AiEntryDraft`（新建 `AiEntryDraftTest` 3 例 + app 侧 3 个转换器与 2 个映射用例）后，domain `950/2011 → 953/2014`（`0.4724 → 0.4732`）、application `4197/5294 → 4224/5321`（`0.7928 → 0.7938`）；G19 再把 domain pom 的 `spring-boot-starter` 收窄为 `spring-context` + `slf4j-api`，并以 `domain.entity.FamilyTreeNode` / `FamilyNodeDetail` 替换 `common.dto` VO 返回（`FamilyTreeApplicationService` 新增 4 个私有转换器 + 2 个字段对齐用例）后，domain 到 `963/2024 = 0.4758`（余量 `+0.0352`）、application 到 `4291/5383 = 0.7971`（`+0.0397`），而 common `47/737 = 0.0638`（`+0.0026`）、infrastructure `397/2445 = 0.1624`（`+0.0457`）、web 报告值 `1094/1837` 两批均未动；**同日 G14 体量项 web 批**（两个 web 控制器抽私有方法 + 新建 2 类 6 例）复跑，因改动全部落在**只报告**的 `family-tree-web`（继承根 pom `0.00`），G19 后的四模块数值 `0.0638 / 0.4758 / 0.1624 / 0.7971` **再次分毫未动**，web 报告值升到 `1111/1843`（`0.5955 → 0.6028`）；**同日 G14 体量项 domain 批 + application 批**（20 个超长方法抽私有步骤 + 新建 2 个无 Mockito 的 domain 特征化测试类 14 例 + application 7 例 `createRelation_*` 特征化用例，两批合并一次全量 `clean verify`）**必然改写门禁模块数值**：domain `963/2024 → 1084/1994 = 0.5436`（分子 +121、分母 −30——拆掉的私有步骤把原先**未覆盖的行**移出方法体计行范围，同时新单测覆盖到原先未测分支）、application `4291/5383 → 4439/5443 = 0.8155`（分子 +148、分母 +60），common `47/737 = 0.0638` 与 infrastructure `397/2445 = 0.1624` 与 web 报告值 `1111/1843` 未动。**拆分本身不保证比率上抬，上抬来自配套单测覆盖到未测分支**；无新测试的纯搬移在 domain / application 属高危（见下条「实测值可升可降」）。**2026-12-05 随台账 G14 体量项余项（无调用方死代码 `domain.service.RelationPathDomainService`，整类 175 行）经点名授权删除**，domain 由 `1084/1994` 变为 `1083/1920 = 0.5641`——**分母 −74 行、分子 −1 行**：那 1 行是类静态字段初始化，由 `FamilyIntraAlgorithmsNeverReadLinksTest` 的 `Class.forName` 触发执行，故该类真实画像为 `1/74` 而非「整类零覆盖」；另三个模块与 web 报告值 `1111/1843` 未动。**同日随台账 G09 把 `src/main` 的 67 个显式 `LoggerFactory` 声明全量改写为 Lombok `@Slf4j`**（5 个类的 `logger` 字段零调用，按红线 #5 直接删除而未加注解，故 `@Slf4j` 类数 62 少于声明数 67；`logger.` → `log.` 改名 202 处），是**迄今最小的一次覆盖率位移**：application `4439/5443 → 4435/5439 = 0.8154`（分子 −4、分母 −4）、web 报告值 `1111/1843 → 1109/1841`（−2 / −2），common / domain / infrastructure 三项**分毫未动**。删掉的 6 行全是**已覆盖**的 logger 字段初始化行，且只来自"没有 `@Slf4j` 替补"的 5 个死字段类与那个 2 行声明类——其余 61 个类换注解后 `<clinit>` 仍生成同一条初始化行，**故 `@Slf4j` 与原显式声明在 JaCoCo 口径下等价**（domain 的 7 个类全部有活调用，分母保持 `1920` 即该等价性的直接证据）。**同日随台账 G08 的 EX-001 方案 A + D 新增 [ConverterRoundTripTest.java](../family-tree-infrastructure/src/test/java/com/mouhin/family/tree/infrastructure/converter/ConverterRoundTripTest.java)**（33 组成对形态 / 332 个字段映射双向断言，67 例；矩阵自证 33 组 / 31 类），是**迄今最省余量的一次补测**：零改动落在 `src/main`，故**分母一字未动**（`2445` 保持），infrastructure 由 `397/2445 = 0.1624` 直接跳到 **`1154/2445 = 0.4720`**（分子 +757，为四个门禁模块最大单次跃升），`infrastructure.converter` 包由「34 类中 27 类零行覆盖」变为 **32 类有行覆盖**、包内 `892/1099`（余 `FamilyCountConverter` / `UserCountConverter` 两个投影 → `Map` 形态不在矩阵射程，各 `8` 行未覆盖）；另三个模块与 web 报告值 `1109/1841` **五项分毫未动**。**同日随台账 G26 第三批**（`MyNodeBindDTO.nodeId` 加 `@Positive`、`FamilyRelationDTO.endType` 加 `@Size(max = 20)`，`FamilyRelationController` 两处与 `AuthController.updateMyNodeId` 补 `@Valid`；配 `RequestBodyValidationTest` 4 例 + `TimelineControllerTest` 1 例 wire 缺省值锚）再跑全量 `clean verify` rc=0，**四个门禁模块数值第八次分毫未动**（`0.0638 / 0.5641 / 0.4720 / 0.8154`）——本轮改动确实落到了 `src/main`（common 两个 DTO + web 三个方法签名），但 **Bean Validation 约束注解与 `@Valid` 一样不产生可执行行**，与「`static final int` 常量内联中性」「`@JsonProperty` 标注解中性」同族，故 common 仍是 `47/737`；位移只在只报告模块：web 用例 **250 → 255**、报告值 `1109/1841 → 1121/1841`（`0.6024 → 0.6089`，**分母未动、分子 +12**，全部来自新用例首次执行 `FamilyRelationController.create/update` 与 `AuthController.updateMyNodeId` 的方法体）。**同日随台账 G16 机制批新增 [MigrationConventionTest.java](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MigrationConventionTest.java)（3 例，纯 classpath 资源扫描、不启容器、零改动落 `src/main`）**再跑全量 `clean verify`，**四个门禁模块数值第九次分毫未动**（`0.0638 / 0.5641 / 0.4720 / 0.8154`）、web 报告值 `1121/1841` 亦未动（该类不执行任何被测生产代码），增量只在用例与文件计数：web **255 → 258**、全仓 **1115 → 1118**，测试文件 **115 → 116**——这是「只加 `src/test`、且落只报告模块」的最省余量形态（与 G08 的「只加 `src/test`、分母不动」是同一条约束的两种用法）。**同日随台账 G06 枚举键批（(B) 案落地）**打破了这条「分毫未动」连续（前九次均成立）：本批的 `src/main` 改动落在**三个门禁模块**——`common` 的 `PlatformSettingKeyEnum` 新增 `matchingFamilyKey()` / `isFamilyScoped()`、`domain` 两个设置服务与 `application` 四个服务的返回值改枚举键，故数值**必然位移**：common `47/737 = 0.0638` → `47/738 = 0.0637`（**分母 +1、分子 +0**，新方法当时未被任何测试执行——**余量最紧的模块被添了 1 条未覆盖行，而 domain / app 的配套测试无法偿还该分母**），随只落 `src/test` 的 `SettingKeyEnumPairingTest`（4 例）补测后升至 **`119/738 = 0.1612`**（分子 +72，为 common 迄今最大单次跃升，亦是 G08「只加 `src/test`、分母不动」机制在 common 侧的首次应用）；domain `1083/1920 → 1086/1921 = 0.5653`（+2 例特征化用例覆盖 `mergeWithDefaults` 的平台协议下限分支）、application `4435/5439 → 4440/5444 = 0.8156`（**分母 +1、分子 +1**——本批收尾时把 `PlatformAdminApplicationService`:437 一条 122 字符的超长行折成两行，按 A11 的 G21 教训，折行会重排 JaCoCo 的行归属；折的是**已覆盖**语句，故同增）（+2 例未登记行跳过回归），infrastructure `1154/2445 = 0.4720` 与 web 报告值 `1121/1841` 两项未动；用例计数 common **23 → 27**、domain **145 → 147**、application **575 → 577**、web 仍 258（5 跳过）＝全仓 **1118 → 1126**，测试文件 **116 → 117**。⚠ 复跑踩坑（属 [known-version-pitfalls.md](known-version-pitfalls.md) §7 stale-bytecode 同族）：`./mvnw -o -B -pl family-tree-domain test` **不带 `-am`** 时因复用磁盘旧 `family-tree-common` 抛 `NoSuchMethodError: PlatformSettingKeyEnum.matchingFamilyKey()`，加 `-am` 后 147 例全绿——**单模块复跑判据必须带 `-am`**。本批全量指纹：`./mvnw -o -B clean verify` rc=`0`、五个模块各输出 `All coverage checks have been met`、五个阈值全程未动。**⚠ 同批改判踩坑**：为反证拦截生效而注入的 `V48__tmp_six_field_probe.sql` 删除后，首轮单跑仍**假绿**——`family-tree-web/target/classes/db/migration/h2/` 里 resources 插件复制出的旧副本没被删（该插件不做删除），surefire 扫到的是陈旧资源；同时清 `target/classes` 后断言才按预期失败。**结论：凡改动 `src/main/resources` 下的迁移脚本，复跑判据必须带 `clean` 或手工核 `target/classes` 的 mtime**（同 [known-version-pitfalls.md](known-version-pitfalls.md) §7「`package` 不带 `clean` 复用旧字节码」同族）。**同日随台账 G06 载荷具名化批**（websocket 出站 6 处 `Map.of` / `Map<String, Object>` 改用 `web.websocket.WebSocketFrame` 的具名信封与载荷 `record`、`FamilyWebSocketHandshakeInterceptor`:53 的 Spring `HandshakeInterceptor` 强制签名保留并补 Javadoc、新建 [WebSocketFrameTest.java](../family-tree-web/src/test/java/com/mouhin/family/tree/web/websocket/WebSocketFrameTest.java) 6 例断**整帧 JSON 字符串**）复跑全量 `./mvnw -o -B clean verify` → `BUILD SUCCESS`、`Total time: 02:33 min`，**四个门禁模块数值第十次分毫未动**（`0.1612 / 0.5653 / 0.4720 / 0.8156`——改动与用例全落只报告的 `family-tree-web`），web 报告值 `1121/1841 → 1132/1840`（`0.6089 → 0.6152`，分子 +11 来自新用例首次执行两个 `@EventListener` 与私有 `broadcast`，分母 −1 因原 `message` 的三行组装塌缩为一次信封构造），用例 web **258 → 264**、全仓 **1126 → 1132**、测试文件 **117 → 118**、`MockitoExtension` 与 `@Mock` 各 **72 → 73**、静态导入 `org.junit.jupiter.api.Assertions` 的文件 **110 → 112**（**+2 而非 +1**：上一批的 `SettingKeyEnumPairingTest` 当时未同步 §1 该行，本批一并按实测订正）。该类不属「凑数字」：record 组件名直接派生 wire 键，键名漂移后前端只是不弹 toast、无报错，getter 断言会放行该故障，只有整帧字符串比对拦得住。**2026-12-06 随台账 G32 / G33 首批**（`FamilyPhoto.validateForCreate` 空标题归一为 `DEFAULT_TITLE` + `GlobalExceptionHandler` 补六条客户端异常 handler）新建 **2 类 12 例**（`domain.entity.FamilyPhotoTest` 6 例、`web.config.MalformedRequestTest` 6 例）复跑为 domain `1088/1923 → 1098/1923 = 0.5710`（**分母不变、分子 +10**——归一让 `validateForCreate` 其后三个分支首次被执行并被新单测覆盖，属「只加测试也能还债」的又一次实测），common `0.1612` / infrastructure `0.4720` / application `0.8156` **三项分毫未动**（改动只落 domain 与只报告的 web），web 报告值 `1132/1840 → 1145/1853`；用例 **1132 → 1144**、测试文件 **118 → 120**、`src/main` Java **540 未变**（两项零新增主源文件）；五个 pom 阈值全程未动。**同日随台账 G33 的 web 派生补充批**（`PhotoController` 新增私有 `resolveTitle`，标题缺省时取上传文件名主干，并给既有 `PhotoControllerTest` 增 **7 例**）复跑为 common `119/738 = 0.1612` / domain `1098/1923 = 0.5710` / infrastructure `1154/2445 = 0.4720` / application `4440/5444 = 0.8156` **四项分毫未动**——改动与用例全落只报告的 `family-tree-web`；web 报告值 `1145/1853 → 1159/1867`（分母 +14 来自新增的 14 行 `resolveTitle`，分子 +14＝逐行全覆盖），用例 **1144 → 1151**（web 270 → 277）、测试文件仍 **120**、`MockitoExtension` / `@Mock` / `Assertions` 静态导入三项文件数 **74 / 74 / 113** 未动、`src/main` Java 仍 **540**。**该批留下一条必须记录的取证教训**：7 例首轮全绿但 `jacoco.xml` 逐行核对显示 `PhotoController`:129（`originalName == null` 早返）仍未覆盖——`MockMultipartFile` 构造器把 null 原始名**归一成空串**，该例实际与空串例走同一分支。**「用例数增加」不等于「目标分支被覆盖」，分支锚须回查逐行 `ci`**；夹具改为匿名子类覆写 `getOriginalFilename()` 后 129 转为 covered（口径与踩坑见台账 §8 G33 补充批留痕 ③）。
  ⚠ 本轮另添一条构建取证踩坑（属「后台通知会说谎」族）：**三个** `mvnw clean verify` 并发跑在同一工作树——其中一个的后台通知在它仍在运行时就以 exit 0 送达，且第二个的 `clean` 删掉了第一个正在写的 `family-tree-application/target`，结果是 surefire 汇总行完全正常而该模块 JaCoCo CSV 缺失（假绿）；另有一次 `clean` 因 Finder 刚写入的 `.DS_Store`（macOS `hidden` 标志）报 `Failed to delete .../family-tree-common/target`。**判定成败以日志内的 `BUILD SUCCESS` 行 + 五个 `All coverage checks have been met` + `jacoco.csv` mtime 三件齐备为准，不以任务通知的 exit code 为准；重跑前先 `ps aux | grep classworlds.launcher` 确认无残留 JVM。**
  当前四模块余量 `+0.1000 / +0.1304 / +0.3553 / +0.0582`（common `0.1612` / domain `0.5710` / infrastructure `0.4720` / application `0.8156`，阈值不变，2026-12-05 随 G06 枚举键批复跑、同日载荷具名化批数值未动、同日 G23 A2 常量复用批（分页常量上收 `FamilyTreeConsts`）数值仍未动；domain 一项由 `0.5653` 升到 `0.5710` 是 2026-12-06 随台账 G33 实体侧归一批所致，见下条）。余量以最紧的 common 为准，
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
- **纯折行也会动覆盖率（2026-12-04 随台账 G21 实测）**：把超过 120 字符的语句折到行内（零语义改动，12 个文件 / 18 行）会让 JaCoCo **重排行归属**——
  被拆开的语句若整体覆盖，分子分母同增（infrastructure `395/2443 → 397/2445`，`0.1617 → 0.1624`）；若拆出的续行落在**未覆盖分支**，只推分母、比率回落
  （application `4194/5289 → 4197/5294`，`0.7930 → 0.7928`）；web 报告值 `1073/1832 → 1073/1833`；common / domain 本轮无折行点故不变。
  故**格式化改动不得当作零风险改动**夹进功能 PR：改前先看所在模块余量（最紧的 common `+0.0026`），改后必须复跑 `./mvnw -o -B verify` 与 `jacoco.csv` 实算。
- 抬阈值属构建配置变更，须单独提交（原 0.40 → 0.55 → 0.70 阶梯在 application / domain
  两模块已提前越级达成），不得夹在功能 PR 里顺手改。
- 优先保障 **app 层用例编排 + domain 层规则 + 鉴权/迁移红线**的行与分支覆盖；核心模块（鉴权 / 亲族解析 / 迁移）以 100% 为趋势目标。
- 以"关键业务分支与门禁负向路径被覆盖"为准，不为凑数字写空断言用例。

---

> 复核命令（计数取证 2026-12-02 为 96 / 64 / 0 / 0，2026-12-04 随 Wave 3 第一批复跑为 103 / 68 / 0 / 0，随 **G26 第二批**复跑为 **105 / 69 / 0 / 0**、随 **G14 参数项**复跑为 **107 / 70 / 0 / 0**（**G06 首批**在同批既有测试类内增补 9 个用例、**第二批**新建 0 例、**第三批**新建 0 例只改 3 个测试类的断言写法，四项规模计数均不变；**末批**新建 1 个类 2 例 → **108 / 70 / 0 / 0**，`Assertions` 静态导入 100 → **101**；**G23 夹紧字面量收尾**新建 0 例，四项仍 **108 / 70 / 0 / 0**；**G21 折行**同样新建 0 例（纯格式化，靠全量 `verify` 与字面量序列比来自证），四项仍 **108 / 70 / 0 / 0**；同日**红线 #2 分页注解默认值**批新建 1 例（不新建类），四项仍 **108 / 70 / 0 / 0**；**G06 通配符补充批**新建 1 类 2 例 → **109 / 70 / 0 / 0**（`AvatarControllerTest` 是纯 JUnit + `@TempDir` + `ReflectionTestUtils`，不引 `MockitoExtension`，故第二项不变；`Assertions` 静态导入文件数 **101 → 102**）；**G18 实现缺陷批**新建 0 类 2 例（在既有 `FamilyWebSocketHandlerTest` 内增补，并把 `setUp` 的 `getAttributes` 桩改为 `lenient()` 以容忍不查属性的心跳用例），四项仍 **109 / 70 / 0 / 0**，`Assertions` 静态导入 **102 → 103**）；**Wave 4 的 G28 + G19 两批**新建 **1 类 3 例**（`domain.entity.AiEntryDraftTest`，锁定 Jackson 3 无 `-parameters` 的 record 反序列化与按值相等）→ **110 / 70 / 0 / 0**（domain 测试文件 13 → 14；新增的 `FamilyTreeNode` / `FamilyNodeDetail` 两个领域视图对象走 `@Getter`/`@Setter` 形态且由既有 `FamilyTreeApplicationServiceTest` 的 2 个字段对齐用例覆盖，未单独立类），`Assertions` 静态导入 **103 → 104**，`@Mock` 仍 **70**、`@InjectMocks` 仍 **30**；**同日 G14 体量项 web 批**新建 **2 类 6 例** → **112 / 72 / 0 / 0**（web 测试文件 38 → 40；两类均为 `@ExtendWith(MockitoExtension.class)` + `@Mock`，故 `MockitoExtension` 与 `@Mock` 文件数同由 **70 → 72**，`@InjectMocks` 仍 **30**——本批用构造器直接 new 控制器，不用 `@InjectMocks`），`Assertions` 静态导入 **104 → 106**）；**同日 G14 体量项 domain 批 + application 批**新建 **2 类 14 例**（`FamilyNodeDomainServiceSyncTest` 6 例 + `FamilyTreeDomainServiceTreeShapeTest` 8 例，均纯 JUnit 直接喂集合，不引 Mockito）与既有类内 **7 例**（`FamilyRelationApplicationServiceTest` 的 `createRelation_*`）→ **114 / 72 / 0 / 0**，`Assertions` 静态导入 **106 → 108**，`@Mock` 仍 **72**、`@InjectMocks` 仍 **30**）；随后 G08 的 `ConverterRoundTripTest` 与 G16 的 `MigrationConventionTest` 各 +1 类 → **116 / 72 / 0 / 0**；**同日 G06 枚举键批**新建 **1 类 4 例** → **117 / 72 / 0 / 0**（`common.enums.SettingKeyEnumPairingTest` 为纯 JUnit + 枚举遍历，不引 Mockito，故第二项不变；`Assertions` 静态导入文件 **110 → 111**、`@Mock` 与 `@InjectMocks` 仍 **72 / 30**；common 测试文件 **4 → 5**）；**同日 G06 载荷具名化批**新建 **1 类 6 例** → **118 / 73 / 0 / 0**（`web.websocket.WebSocketFrameTest` 以 `@ExtendWith(MockitoExtension.class)` + `@Mock FamilyWebSocketHandler` 捕获出站帧，故第二项 **72 → 73**；`Assertions` 静态导入文件 **111 → 112**、`@InjectMocks` 仍 **30**；web 测试文件 **41 → 42**）；**2026-12-06 随台账 G32 / G33 批**新建 **2 类 12 例**（`domain.entity.FamilyPhotoTest` 6 例锁相册照片的空标题归一与两个长度上限、`web.config.MalformedRequestTest` 6 例锁畸形请求的 4xx 状态码与固定文案）→ **120 / 74 / 0 / 0**（domain 测试文件 16 → **17**、web **42 → 43**；`MockitoExtension` 与 `@Mock` 文件各 **73 → 74** 只来自 web 那个类，`@InjectMocks` 仍 **30**——该批一律用构造器 new 被测对象；`Assertions` 静态导入 **112 → 113**）；**同日 G33 的 web 派生补充批**新建 **0 类 7 例**（全在既有 `web.controller.PhotoControllerTest`，13 → **20**）→ 四项仍 **120 / 74 / 0 / 0**——该类本就已带 `@ExtendWith(MockitoExtension.class)` 与 `Assertions` 静态导入，故三项文件计数不动；web 用例 **270 → 277**、全仓 **1144 → 1151**，覆盖率阈值同日复核）：
>
> ```bash
> find family-tree-*/src/test -name '*Test.java' | wc -l                     # 120（2026-12-06 随台账 G32 / G33 批复跑，新增 `domain.entity.FamilyPhotoTest` 与 `web.config.MalformedRequestTest` 各 +1；同日 G33 的 web 派生补充批未新建类，仍 120；2026-12-05 随 G06 载荷具名化批曾记 118——原记 114 落后 G08 的 `ConverterRoundTripTest`、G16 的 `MigrationConventionTest`、`SettingKeyEnumPairingTest` 与 `WebSocketFrameTest` 各 +1）
> grep -rl --include='*.java' 'MockitoExtension' family-tree-*/src/test | wc -l # 74（2026-12-06 随 `MalformedRequestTest` +1；`FamilyPhotoTest` 不用 Mockito）
> grep -rl --include='*.java' 'import static org.junit.jupiter.api.Assertions' family-tree-*/src/test | wc -l   # 113（2026-12-06 随 `FamilyPhotoTest` +1；`MalformedRequestTest` 只用 MockMvc 匹配器，不计入）
> grep -rl --include='*.java' 'org.assertj' family-tree-*/src/test | wc -l       # 0
> grep -rl --include='*.java' 'FlywayMigrationSmokeTest' . | wc -l                # 0（该测试不存在）
> grep -n 'minimum.line-coverage' pom.xml family-tree-*/pom.xml                   # 根 0.00 + 四模块覆盖值（只查根 pom 会漏判，见 AGENTS.md 附录 A）
> # 用例数取各模块 surefire 汇总行，不要 glob target/surefire-reports/TEST-*.xml 相加：
> # 不带 clean 的复跑会保留**改名前**的旧 XML（G20 把 LoggingSmsGatewayTest / DisabledAiChatGatewayTest 改名为 *ImplTest，
> # 旧报告仍在目录内），按文件汇总会把 infrastructure 的 50 例虚增为 54。
> ```
>
> 判定实跑（用现存 `target/jacoco.exec`，不重跑测试）：
> `./mvnw -o -pl family-tree-application,family-tree-domain,family-tree-infrastructure,family-tree-common org.jacoco:jacoco-maven-plugin:0.8.14:check@coverage-check -B`
