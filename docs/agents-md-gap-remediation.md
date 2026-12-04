# AGENTS.md 规范差异与整改清单

> 依据：根目录 [AGENTS.md](../AGENTS.md)（COLA 基线 + 17 条红线 + Part A~G）。
> 取证方式：只读静态审计（grep / find / awk 计数），未改动任何代码或配置。
> 取证日期：2026-12-01（CST）。基线代码 = 提交 `12006ba`，生产镜像 = `family-tree:v102-local`。
> **复核日期：2026-12-02**（Wave 0–1 已闭环后重跑全部计数）· **2026-12-03 口径复核**（行长改按 Unicode 码点、方法体量转可复跑、`@Transactional` 排除 `@TransactionalEventListener` 假命中、红线 #17 机判命令补 `(PageResult<)?` 分支与台账 G06 对齐）· **2026-12-04 复检**（基线代码 = 提交 `32e68a7`）：修正 G27 覆盖率门禁表述失真，并新登记 G25–G31 七项与 §8 对应取证命令。本轮复跑的既有项仅 G07（布尔 2 处）、G23（`.last("LIMIT` 30 = 16+14）、G17/A11（阈值与 `jacoco:check` 实跑）与 [testing-guideline.md](testing-guideline.md) §1 规模（96/64/0/0，2026-12-04 随 Wave 3 整改复跑为 103/68/0/0），四者均与 12-02/12-03 值一致；余下计数沿用当次复核值，未重跑；**同日 G11 落地后重跑分层口径**：web 侧仓储注入 2 → **0**、web 越层 `domain.*` import 4 文件 / 9 行 → **3 文件 / 5 行**（余量全为 `domain.entity`，归 G06）、`private final …ApplicationService` 注入 `web/controller` 54 → **55**（全 web 59 → **60**）；**同日 G26 第二批落地后重跑校验与规模口径**：缺 `@Valid` 的 `@RequestBody` 15 → **3**（余 2 处属 `FamilyRelationDTO` 创建/更新共用一套约束、1 处属"空值即解绑"语义刻意不加约束）、测试文件 **103 → 105**（application 45 / web 35 / domain 13 / infrastructure 9 / common 3）、`MockitoExtension` 与 `@Mock` 各 **68 → 69**、`@InjectMocks` **29 → 30**、`Assertions` 静态导入 **96 → 98**（[testing-guideline.md](testing-guideline.md) §1 的 103/68/0/0 口径随之改为 **105/69/0/0**）、`src/main` Java **507** 个且 `@author` **507/507**、四模块实测覆盖率 `0.0625 / 0.4545 / 0.1610 / 0.7842`（pom 阈值未动）；红线 #3 与 #4 的机判基线复跑仍为 **14 文件 / 21 行** 与 **23 个方法**，显式 `LoggerFactory` 仍 **68** 文件；**同日 G14 参数项闭环后再跑**：≥6 参业务方法 23 → **0**、单行 >120 字符 14/21 → **13/20**（方法体量仍 23 个，分布 application 14 / domain 7 / web 2）、`src/main` Java **507 → 510**（新增 `common.dto.OperatorContextDTO` / `common.dto.OperationLogQuery` / `domain.entity.OperationLogFilter`）、测试文件 **105 → 107**（application 45 / web 36 / domain 13 / infrastructure 9 / common 4）、`MockitoExtension` 与 `@Mock` 各 **69 → 70**、`@InjectMocks` 仍 **30**、`Assertions` 静态导入 **98 → 100**（[testing-guideline.md](testing-guideline.md) §1 口径随之改为 **107/70/0/0**）、`./mvnw -o -B verify` **BUILD SUCCESS** 且四模块实测覆盖率 `0.0638 / 0.4606 / 0.1617 / 0.7832`（pom 阈值未动）；**同日 G06 首批（版本控制七个端点改具名 VO）落地后再跑**：弱类型端点声明 **29 → 22**（AGENTS.md 机判表 32 → **25 = 22 端点 + 3 局部变量**）、web 越层 import **3 文件 / 5 行 → 2 文件 / 2 行**（`VersionControlController` 三行 entity 直引收口）、`Map<String, Object>` 在 main **67 → 54**（controller 60 → **50**、websocket **3** 不变、domain 3 → **1**、app 1 → **0**）、app+domain 的 `public Map` 返回 **12 → 7**、`Result<Map` 字面在 controller 目录 **31 行 / 16 文件 → 24 行 / 15 文件**、`src/main` Java **510 → 517**（新增 7 个只读 VO，`@author` 覆盖随之 **517/517**）、测试文件数仍 **107**（本批在既有用例内增补，未新建测试类）、方法体 >50 行仍 **23**、单行 >120 字符仍 **13 文件 / 20 行**、`./mvnw -o -B verify` 再次 **BUILD SUCCESS**，四模块实测覆盖率 `0.0638 / 0.4724 / 0.1617 / 0.7930`（pom 阈值未动；common 未变的原因见 [AGENTS.md](../AGENTS.md) A11「只读 POJO 与 `record` 对覆盖率中性」条）；**同日 G06 第二批（七个创建类端点改具名 VO）再跑**：弱类型端点声明 **22 → 15**（机判 **25 → 18**，同那 3 处局部变量）、`Map<String, Object>` main **54 → 40**（controller **36**、websocket 3、domain 1）、`Result<Map` 在 controller 目录 **24 行 / 15 文件 → 17 行 / 10 文件**、app+domain `public Map` 返回仍 **7**、web 越层仍 **2 文件 / 2 行**、方法体 >50 行仍 **23**、单行 >120 字符仍 **13 文件 / 20 行**、`src/main` Java **517 → 522**（新增 5 个只读 VO，`@author` **522/522**）、测试文件仍 **107**（本批未新建测试类，理由见 §5 第二批记录）、`./mvnw -o -B verify` **BUILD SUCCESS** 且四个门禁模块数值**未动**（`0.0638 / 0.4724 / 0.1617 / 0.7930`，web 报告值 `1086/1886 → 1084/1872`）· **2026-12-04 同日随 G06 第三批**（上传 / 计数 / 查询 9 端点改具名 VO）复跑：弱类型端点 **15 → 6**（机判 **18 → 6**，原 3 处方法内局部变量随改造下架）、`Map<String, Object>` main **40 → 16**（controller **12** 全在 `AuthController`、websocket 3、domain 1）、`Result<Map` 在 controller 目录 **17 行 / 10 文件 → 7 行 / 1 文件**（7 行 = 6 端点 + 私有 `establishLoginSession`:211）、app+domain `public Map` 返回仍 **7**、web 越层仍 **2 文件 / 2 行**（`TimelineController` 行号随新增 VO import 由 :8 → :9）、方法体 >50 行仍 **23**、单行 >120 字符仍 **13 文件 / 20 行**、`src/main` Java **522 → 531**（新增 9 个只读 VO，`@author` **531/531**）、测试文件仍 **107**（同样未新建测试类，理由见 §5 第三批记录），唯一对外 wire 变化是时间线 JSON 键 `isNew` → `newlyAdded`（全仓无消费者，故零 JS 改动、无需缓存 bump）、`./mvnw -o -B verify` **BUILD SUCCESS** 且四个门禁模块数值**再未动**（`0.0638 / 0.4724 / 0.1617 / 0.7930`，web 报告值 `1084/1872 → 1075/1848`）；**同日随 G06 末批（登录态端点）再跑**：`AuthController` 的 `config`:80 / `authStatus`:96 / `register`:113 / `login`:139 / `loginBySms`:166 / `me`:266 六个端点连同私有 `establishLoginSession`:211 改具名 VO，红线 #17 的 Controller 命中 **6 → 0**（`Result<Map` 字面 7 行 / 1 文件 → **0 行**；`Map<String, Object>` main 全量 **16 → 4** = websocket 3 + domain 1，`web/controller` 目录归零），新增 5 个只读 VO（`AuthConfigVO` / `AuthStatusVO` / `AuthRegisterVO` / `LoginSessionVO` / `CurrentUserVO`）与 1 个 web 序列化回归类（`AuthResponseWireKeyTest`，2 例），`src/main` Java **531 → 536**（`@author` **536/536**）、测试文件 **107 → 108**、web 用例 **237 → 239**、单行 >120 字符 **13 文件 / 20 行 → 12 文件 / 18 行**（删掉 `me` 里两处 `data.put("data…Enabled", …)`）、方法体 >50 行仍 **23**、web 越层仍 **2 文件 / 2 行**、app+domain `public Map` 返回仍 **7**、G31 非 `Result` 声明筛查仍 **9**（8 类合理例外 + `MenuController:38` 误判），`./mvnw -o -B verify` **BUILD SUCCESS** 且四个门禁模块数值**第三次未动**（`0.0638 / 0.4724 / 0.1617 / 0.7930`，web 报告值 `1075/1848 → 1073/1832`），登录态 wire 键**全部保持**（`isSystemAdmin` 经 `@JsonProperty` 映射、`hasFamily` / `familyId` 等由「缺键」变「值为 null」，前端只做真值判断，零 JS 改动与零缓存 bump）。相关分册：[architecture-decisions.md](architecture-decisions.md) · [tech-stack.md](tech-stack.md) · [coding-guideline.md](coding-guideline.md) · [security-guideline.md](security-guideline.md) · [data-and-migration-guideline.md](data-and-migration-guideline.md) · [testing-guideline.md](testing-guideline.md) · [code-review-checklist.md](code-review-checklist.md) · [known-version-pitfalls.md](known-version-pitfalls.md) · [exceptions/](exceptions/)
> 状态口径：**已闭环** = 处置动作已落地且可复跑取证；**剖面收口** = AGENTS.md §0.3 把该项降级为「目标态 / 条件性升级」，现状即合规、新代码受分册约束；**部分收口 / 部分闭环** = 多项合一项的标题中至少一半已落地，残余单列（G15 收口后缀要求、G17 消除假门禁声明，各自残余见正文；G11 曾属此类，2026-12-04 跨层仓储注入归零后转「已闭环」）；**登记即止 / 无动作** = 规范明许的存量形态，仅登记不改造；**未开工** = 缺口仍在，见 §9 排期。
> 维护：`@author Family-Tree` · 建档日期 2026-12-01 · 复核更新 2026-12-02 · 口径复核 2026-12-03 · 追加复检 2026-12-04（G25–G31 登记与覆盖率门禁更正）

---

## 1. 结论摘要

- **代码工程质量与规范高度重合**：零 SQL 字符串注入面（`${}` 0 处、`SELECT *` 0 处）、零 DO 越层、零字段 `@Autowired`（main 源码）、零 `Executors` 工厂、零 `ThreadLocal`、零 `printStackTrace`、零 tab 缩进、零 CRLF、`@author` 覆盖 **536/536**（2026-12-04 随 G06 四批复跑，原 505/505 → G11 506 → G26 第二批 507 → G14 参数项 510 → G06 首批 +7 个只读 VO 到 517 → 第二批 +5 个到 522 → 第三批 +9 个到 531 → 末批 +5 个到 536）。
- **差异集中在两处**：
 1. **架构术语与形态**（adapter/client 物理模块、Gateway 命名、CmdExe/QryExe、接口+impl 分包）——项目走「DDD 五模块 + Repository」路线，属规范 A1.7 明许的兼容形态，但 client 契约层与用例执行器确实缺位。**2026-12-02 已由 AGENTS.md §0.3 单体剖面收口**（G10–G13）。
 2. **规范文档自身失真**——`docs/` 分册描述的是**另一个项目**（`knowledge-*` 模块、Spring Boot 3.4、Milvus/LangChain4j/MinIO/MapStruct），而 AGENTS.md 把这些分册指定为架构与依赖的「权威真源」。**这是本清单优先级最高的一批问题**：任何严格遵循规范的 AI 生成代码都会引用本仓库不存在的模块与依赖。**已于 2026-12-02 全部重写为实测真源（G01–G05 闭环）**。
- **红线的实质违反原记两条，2026-12-04 复检增至三条、同日整改掉两条并让第三条的 Controller 层归零（现余 1 条半：#17 当日四批收敛全部 29 个端点，残余只在 app/domain 返回值与 websocket 载荷）**：#17 弱类型返回值（原 29 个 Controller 端点方法，2026-12-02 复核对齐：原 28 处口径漏了 1 个 `Result<PageResult<Map<…>>>`；**2026-12-04 四批把 `VersionControlController` 7 个、创建类 7 个、上传 / 计数 / 查询 9 个、登录态 6 个全部改为具名 VO，`web/controller` 命中归零；同形态残余为 app/domain 7 处 `public Map<…>` 返回值与 websocket 3 处 `Map<String, Object>` + 2 处 `Map.of(...)`，属处置动作 ④⑤**）、~~#7 布尔属性 `is` 前缀（2 处字段；同形态正则的 28 命中里 26 处是私有方法名，不属违规）~~ **已于 2026-12-04 改名闭环（G07）**、~~**新增 #5 敏感凭证入日志**（短信验证码原文，G25）~~ **已于 2026-12-04 整改闭环**；其余为「需走例外登记而未登记」型偏差（#5 日志形态、#12 转换器、#3 行宽、#4 方法长度/参数），其中 **#5 / #12 / 测试侧 #1 已于 2026-12-02 登记为 `docs/exceptions/EX-20261202-001~003`**（G08 / G09 / G24），#3 行宽与 #4 **方法体量**仍未处理（G21 / G14 体量项）——红线 #4 的**参数项**已于 2026-12-04 整改闭环（≥6 参业务方法 23 → 0，见 §5 G14）。
- **2026-12-04 复检另立 7 项（G25–G31）**：前六项为本轮新暴露的代码/文档缺口（验证码明文 G25、声明式校验 G26、覆盖率门禁表述失真 G27、domain 泛型逃逸 G28、实体与值对象质量 G29、监听器事务传播 G30、D6 无豁免条款 G31）。**这七项此前既不在本台账也不在任何 Wave**，其中 G25 在 [security-guideline.md](security-guideline.md) §12 早有描述却未接线，G26 与红线 #17 的机判命令均无对应口径——属规范自校验体系的真实漏洞（排期见 §9 的 Wave 0 / **Wave 1′** / Wave 3 / Wave 4 各行，取证命令见 §8 末段）。

### 合规度概览

| 维度 | 合规 | 部分合规 | 不合规 | 主要缺口编号 |
|---|---|---|---|---|
| 架构分层（Part D） | 依赖方向、DO 隔离、domain 无反向依赖 | 模块术语、契约层、用例执行器 | client 层缺失 | G10–G13 |
| 编码红线（Part A） | #1 #2 #6 #7 #8 #9 #10 #11 #14 #16（#7 于 2026-12-04 随 G07 归零） | #3 #4 #5 #12 #13 #15 | #17 | G06 G08 G09 G14 G19 G21（G07 / G18 已闭环） |
| 数据层（Part C） | 索引命名、类型选择、表名 | 时间字段命名 | 六字段缺 3 个 | G16 G22 |
| 命名与分包（A1） | DO/DTO/VO/Enum/常量类、`Impl` 后缀（2026-12-04 随 G20 归一） | Query 对象 | *ValueObject 缺失（2026-12-04 随 G15 按 D3 新口径归零） | G14 |
| 构建与 CI（Part F/G） | 版本统一、无外部 SNAPSHOT | 覆盖率门禁 | 静态检查门禁缺失 | G17 G01 |
| 规范文档自身 | 红线正文与仓库自洽、分册已按实测重写 | 任务路由指向 | 无（G01–G05 已闭环，2026-12-02） | G01–G05 |

---

## 2. 差异索引表

| 编号 | 分级 | 标题 | 规范依据 | 实测规模 | 估工 | 状态（2026-12-02 复核） |
|---|---|---|---|---|---|---|
| G01 | P0 | AGENTS.md §0.1 项目配置 5 行未填 | AGENTS.md §0.1 | 5 行占位符 | S | **已闭环**：§0.1 六行填实，`填写` 仅命中 G1 模板示例 |
| G02 | P0 | `docs/tech-stack.md` 依赖清单与真实 pom 全面冲突 | Part F | 5 项版本 + 8 项不存在的依赖 | M | **已闭环**：按 pom 重写，`knowledge` 仅命中重写说明 1 处 |
| G03 | P0 | `docs/architecture-decisions.md` 以 `knowledge-*` 模块为分层真源 | D1/D2 | 13 处 knowledge、0 处 family-tree | M | **已闭环**：§0 快照 + ADR-001~007，`knowledge` 命中 **0** |
| G04 | P0 | `docs/security-guideline.md` 主题为 RAG/Milvus/MinIO，与本仓库无关 | Part B / 路由表 | 7 处外部组件引用 / 108 行 | M | **已闭环**：按真实攻击面重写（§1~§14），外部组件仅出现在失真说明 |
| G05 | P0 | `docs/rag-domain-guideline.md` 指向不存在的能力且未列入路由表 | 路由表 | 57 行 / 0 项对应代码 | S | **已闭环（保留 + 声明）**：文件头加「本仓库未引入」警示；**移出或删除需点名授权** |
| G06 | P0 | 弱类型返回值：`Result<Map<String,Object>>` 等 | 红线 #17 / A4 | **Controller 端点方法 0 个** + app/domain `public Map` 返回 **7** 处 + websocket `Map<String, Object>` **3** 处（2026-12-04 整改前为 29 / 12） | L | **Controller 层四批闭环（2026-12-04）**：复核修正为 29 处（补 `Result<PageResult<Map<…>>>`）后，首批改 `VersionControlController` 7 个端点与 app/domain 5 处弱类型方法，第二批改 7 个创建类端点，第三批改 9 个上传 / 计数 / 查询端点（含 3 处方法内局部变量下架），末批改 `AuthController` 6 个登录态端点与私有 `establishLoginSession`:211（详见 §5 G06 四批记录）；`Map<String, Object>` main 67 → 54 → 40 → 16 → **4**（controller **0** + websocket 3 + domain 1）；`Result<Map` 字面在 controller 目录 17 行 / 10 文件 → **0**；**残余**为处置动作 ④（app/domain 7 处 `public Map` 返回值）与 ⑤（websocket 3 处 `Map<String, Object>` + 2 处 `Map.of(...)`，ADR-007 弱类型载荷） |
| G07 | P0 | POJO 布尔属性带 `is` 前缀 | 红线 #7 / A1.3 | 2 处 → **0**（domain + infra 各 1 已改名 `newlyAdded`） | S | **已闭环（2026-12-04）**：验收正则已修正为行尾 `;` 限定字段；改名 + DO 侧 `@TableField("is_new")` 保列，JSON 键 `isNew` 字面量不变，`TimelineEventConverterTest` 5 用例锁住映射 |
| G08 | P1 | 层边界转换器全为手写 `final` 类且未登记例外 | 红线 #12 / D5 | 34 个 Converter / MapStruct 0 处 | M | **已闭环（含签字）**：[EX-20261202-001](exceptions/EX-20261202-001.yml) 包级登记 34 个，2026-12-04 由莫道签字转 `status: approved` |
| G09 | P1 | 日志未用 `@Slf4j`（Lombok 已引入却 0 处使用） | 红线 #5 / A10 | 68 文件 / `@Slf4j` 0 | M | **已闭环（含签字）**：[EX-20261202-002](exceptions/EX-20261202-002.yml) 登记 68 文件（2026-12-04 莫道签字 `approved`）；新类起用 `@Slf4j` |
| G10 | P1 | 用例执行器 `CmdExe` / `QryExe` 未落地 | D4 / A1.7 | 0 个 | L（增量执行） | **剖面收口**（§0.3）：现状即合规，出现 >8 协作者才拆；分册已写入口径 |
| G11 | P1 | app 层无接口 + `service.impl` 分包，adapter 注入具体类 | D4/D6 / A1.4 | `service/impl` 目录 0 个（app 层 38 个类直接暴露，见 G10）/ `web/controller` 注入具体类 **55 处**（全 web **60**，2026-12-04 随 G11 整改各 +1）；app 层 **38 个** `*ApplicationService` 直接以类暴露（原 37 个）/ 跨层注入仓储 **2 → 0** | M（增量执行） | **已闭环（2026-12-04）**：「接口 + `service.impl`」半项由 D4 降为 SHOULD（不为凑分层造空接口）；2 处 web→domain 仓储直连已改为经 app 层方法（详见 §5 G11）。余 3 文件 / 5 行 `domain.entity` 直引属 G06 端点改造范围，另计（其中 `VersionControlController` 的 3 行已随 2026-12-04 G06 首批收口，现余 **2 文件 / 2 行**） |
| G12 | P1 | 缺 client 契约层，VO/DTO 全部落在 common | D1/D7 | 56 个 VO + 42 个 DTO 在 `common/dto`（42 含 2026-12-04 随 G26 第二批新增的 `MyNodeBindDTO`） | L（增量执行） | **剖面收口**（§0.3 / ADR-001）：出现第二消费方时抽模块 |
| G13 | P1 | Repository 与 Gateway 命名并存，需一次性决策 | A1.7 / 红线 #13 | 30 组 Repository vs 2 个 Gateway | S（决策） | **已闭环（决策）**：ADR-003 定「数据库 `Repository` / 外部服务 `Gateway`」唯一口径 |
| G14 | P1 | 方法参数 >5、方法体 >50 行 | 红线 #4 | 参数项：≥6 参声明 43 命中（含 record/工厂 20）→ 23 个业务方法 → **0 个**（2026-12-04 整改闭环，余 23 处全为数据载体：record 头 14 + `of()` 工厂 9）；≥5 参 89→67→**45**；体量项 **>50 行 23 个** 不变（application 14 / domain 7 / web 2，2026-12-04 复跑） | M | **部分闭环**：参数项（Wave 3）已全部封装归零，命令与排除口径见 §8；**体量项仍未开工**（Wave 4，引 Checkstyle / Spotless 后转门禁验收，见 G17 / §5 G14） |
| G15 | P1 | 值对象未带 `ValueObject` 后缀、聚合根未显式标识 | D3 / A1.7 / 清单 32 | 独立值对象文件 **0**、内嵌 `record` 2；聚合根 4 标于 36 实体 | M | **已闭环（2026-12-04）**：D3 已取消后缀强制；「聚合根待补齐 36」的分母经端口签名核查判为**错**——真实聚合根只有 4 个，其余是独立顶层实体或子实体可按自身 ID 绕父读写的从属实体（不该标注）；4 处标注补齐证据、gedcom 三类由「实为值对象」纠正为「解析中间结构」，未新增标注 |
| G16 | P1 | 表必备六字段缺 `creator` / `modifier` / `is_deleted`；新表未用 `gmt_*` | C1 / 附录 A | 34 张表 / 94 个迁移文件（47 支 × 双方言）审计列 **0 命中**；索引命名 160 条定义全合规 | XL（含破坏性迁移） | **未开工**（Wave 4，**需点名授权**）：仅「下一张新表」起约束 |
| G17 | P1 | CI 缺 `checkstyle:check` / `spotless:check`（原记「覆盖率门禁形同虚设」，2026-12-04 更正为四模块硬阻断） | G2 / A11 | 3 个 job、2 类插件缺失、四模块阈值 `0.7574`/`0.4406`/`0.1167`/`0.0612`（web 继承根 `0.00`） | S | **部分闭环**（Wave 4 补静态检查）：`mysql-integration` + `image-smoke` 已上线（#514）；覆盖率阈值已由四模块 pom 抬到实测值即硬阻断，仅 `spotless` / `checkstyle` 仍缺；AGENTS.md G2 / A11 已按真值描述（含 2026-12-04 阈值更正） |
| G18 | P1 | WebSocket 通道缺选型说明（理由/退化/超时重连） | 红线 #15 | 1 个通道目录（`/ws/family`） | S | **已闭环**：理由/风险/触发条件在 ADR-007，超时与重连四项指到代码行；固定间隔等实现缺陷转 Wave 4 |
| G19 | P1 | domain 层引入 `spring-boot-starter` 与 `jackson-databind` | 红线 #13 / D3 | domain pom 5 项依赖中 3 项偏重 | M | **未开工**（Wave 4）：`common.dto` 引用复核仍 1 个文件（`FamilyTreeDomainService` 2 个 import） |
| G20 | P1 | Gateway 实现类未带 `Impl` 后缀 | A1.4 | **3 个类**缺后缀（共 4 个实现） | S | **已闭环（2026-12-04）**：`AliyunSmsGateway` → `AliyunSmsGatewayImpl`、`LoggingSmsGateway` → `LoggingSmsGatewayImpl`、`DisabledAiChatGateway` → `DisabledAiChatGatewayImpl`（含同名测试类），验收命令命中 **0**；文档与部署注释的旧类名锚点同步改写 |
| G21 | P1 | 单行超 120 字符 | 红线 #3 / A3 | **12 文件 / 18 行**（按 Unicode 码点，2026-12-04 随 G06 末批复跑；原 14/21 → G14 参数项后 13/20 → 末批删掉 `AuthController` 两处超长 `data.put` 行；旧字节口径 91/263 已判为虚高） | S | **未开工**（Wave 4）：复核改用字符口径，命令见 §8 |
| G22 | P2 | 存量 `create_time` / `update_time` 列沿用 | 附录 A 同义过渡字段 | 42 个迁移文件（21 支 × 双方言）命中 | 无动作 | **登记即止**：§0.3 与 C1 已写明冻结口径，改名属破坏性迁移 |
| G23 | P2 | 分页 `.last("LIMIT " + size + " OFFSET " + offset)` 数值拼接 | D5 指定写法 | `.last("LIMIT` 30 处 = 16 处变量拼接 + 14 处字面量；无上限分页 **3 → 0** 个方法 | 无动作 | **已闭环**：C4 已给出允许边界；12-04 修掉 3 个无上限方法（Forum / OperationLog / FamilyMessage 各补 `MAX_PAGE_SIZE = 100` + `page` 下限，7 用例）。残余仅「夹紧用行内字面量 `100/20`」3 处，属红线 #2 魔法值、不属 C4，随常量归类另行收敛 |
| G24 | P2 | 集成测试类使用字段 `@Autowired` | 红线 #1（测试侧） | 8 个测试文件 / 30 处 | 无动作 | **已闭环**（2026-12-04，含签字）：[EX-20261202-003](exceptions/EX-20261202-003.yml) 登记（`src/main` 命中 0），EX 由莫道签字转 `approved`；§9 Wave 1 的"待签字"收尾项清零 |
| G25 | P0 | 短信验证码明文写入日志（`LoggingSmsGateway`，现名 `LoggingSmsGatewayImpl`） | 红线 #5 / B | 1 个文件 2 行，且 `matchIfMissing = true`（配置缺失即生效） | S | **已闭环（2026-12-04）**：改打 `codeLength=` + 掩码手机号，`code={}` 命中归零；新增 `LoggingSmsGatewayImplTest`（Logback `ListAppender`，原文件名 `LoggingSmsGatewayTest`，2026-12-04 随 G20 改名）断言原文码不进消息与参数；同步 security-guideline §12 缺口 3/3a 与 application.yml 注释 |
| G26 | P0 | 声明式参数校验覆盖不一致：`@RequestBody` 缺 `@Valid` + DTO 零约束 | 红线 #16 / B / D6 | 45 个 `@RequestBody` 中缺 `@Valid` 由 **18 → 15 → 3 处**（第一批补 3 处静默失效型，第二批补 12 处）；原 **10** 个零约束 DTO 已 **9 个**加约束 + `Map<String, Long>` 接参换成具名 `MyNodeBindDTO`；批量 `List` 已加 `MAX_BATCH_SIZE = 100` 上限 | M | **部分闭环**（Wave 3 第一批 + 第二批，2026-12-04）：第一批补 3 处 `@Valid` + `RequestBodyValidationTest`；**第二批**补 9 个 DTO 契约注解、去 `Map` 接参、加批量上限、12 处 `@Valid` 落地，并修掉一处框架缺陷（Spring 7 裸 `List` 校验抛 `HandlerMethodValidationException`，原处理条缺失导致 500）。**关键更正**——`FamilyNodeDTO.name` 的 `@NotBlank` 与节点 PUT 的部分更新语义冲突，已改由 `NodeCreateDTO` 承担必填、DTO 侧删除该注解，否则补 `@Valid` 会打断排次/逝世日期两个前端入口 |
| G27 | P1 | 覆盖率门禁被六处文档集体写成「阈值 `0.00`、不阻断」，实为四模块硬阻断 | G2 / A11 | 4 个模块 pom 覆盖（`0.7574`/`0.4406`/`0.1167`/`0.0612`），零余量棘轮：common 余量 `+0.0000` | S | **已闭环（文档）**（2026-12-04）：AGENTS.md §0.1 / A11 / G2 / 清单 34 / 机判表末行 + [tech-stack.md](tech-stack.md) + [testing-guideline.md](testing-guideline.md) §7 + 本台账 G17 与 §8 取证命令全部改为真值；**残余** = 零余量棘轮属构建风险，见 G17 处置 |
| G28 | P1 | domain 端口经 `Class<T>` 泛型逃逸回传 VO（`AiChatGateway.chatForEntity`） | D3 / D7 | 端口 1 处声明 + 2 处调用传 `AiSmartEntryVO.class` | M | **未开工**（Wave 4，随 G19 同项处理）：2026-12-04 新发现；签名本身无 DTO，故 AGENTS.md 机判表与红线 #17 命令均**判不到**，属规范盲区 |
| G29 | P2 | `domain.entity` 质量：3 个 `final` 值对象混置于实体包、2 个未按值实现 `equals`、11 个贫血实体 | 清单 27 / 28 / A5 | equals 缺失 **2 → 0**；三个 `Inspection*` 类注释均含"值对象"（3/3）；贫血 11 项维持原判不动 | S | **已闭环（2026-12-04）**：`InspectionFinding` / `InspectionQuota` 补按值 `equals` / `hashCode`，`InspectionValueObjectTest` 5 用例覆盖；domain 覆盖率 `0.4407 → 0.4545`（阈值 `0.4406`，余量由 `+0.0001` 升到 `+0.0139`）；贫血 11 项按正文结论**不加** `validateXxx()` |
| G30 | P2 | 监听器事务传播口径不齐（`FamilyStatisticsEventListener` 裸 `@EventListener` 写 Redis） | D8 | 裸 `@EventListener` **3 → 0**；同包 6 个监听器统一 `@TransactionalEventListener` | S | **已闭环（2026-12-04）**：三处改 `AFTER_COMMIT`，`FamilyStatisticsEventListenerTest` 8 用例（含注解相位反射断言 + 缓存/计数行为）；发布方三处均在 `@Transactional` 用例内，事件不会被静默丢弃 |
| G31 | P2 | D6「Controller 统一包裹 `Result`」无豁免条款，且无机判口径 | D6 / 红线 #17 | 9 处非 `Result` 声明中 **8 个**为合理例外（视图 2、图片/文件流 4、抓取文本 1、重定向 1），另 1 处 `MenuController:38` 实为 `ResponseEntity<Result<…>>` 合规 | S | **已闭环（2026-12-04）**：D6 补「非 JSON 响应豁免」条 + 附录 A 新增决策行；**判定不新增机判表行**（需人工分类，命令留 §8），不改代码 |
| **合计** | — | **31 项**（P0 9 / P1 16 / P2 6）：**已闭环 / 剖面收口 / 登记即止 23 项**（G01–G05、G07–G11、G12、G13、G15、G18、G20、G22–G25、G27、G29–G31），**部分闭环 4 项**（G17 门禁、G26 声明式校验、G14 参数项已归零 / 体量项待做、G06 首批 + 第二批 + 第三批 + 末批共 **29** 端点已闭环 / 余 app-domain 7 处 `public Map` 返回值与 websocket 载荷），**未开工 4 项**（G16、G19、G21、G28）——其中 G25–G31 为 2026-12-04 依据 [AGENTS.md](../AGENTS.md) 复检新登记，同日已完成 G25 / G29 / G30 / G20 / G11 代码整改、G26 第一批与第二批、G23 / G07 / G15 残余闭环，**另同日完成 G14 参数项**（23 个业务方法封装归零）与 **G06 四批**（`VersionControlController` 七个端点 + app/domain 五处弱类型方法 + 创建类 7 个 + 上传 / 计数 / 查询 9 个 + 登录态 6 个改具名 VO，Controller 层命中清零） | — | — | — | — |

---

## 3. P0 明细（必须改）

### G01 AGENTS.md §0.1 项目配置未填

- **规范依据**：[AGENTS.md:9-20](../AGENTS.md#L9)「项目配置（引入项目时必填）」。
- **实测证据**：[AGENTS.md:15](../AGENTS.md#L15)（项目名称）、`:16`（技术栈）、`:18`（包名前缀）、`:19`（模块清单）、`:20`（分册索引）共 5 行仍为 `<填写>` / `<如 …>`；仅 `:17` 架构基线一行已填。
- **影响**：AI 生成代码时无法从规范获知真实包前缀与模块名，只能靠猜测或额外探索；跨层调用与命名规则失去落点。
- **处置动作**：按仓库现状填写六行——
  - 项目名称：`Family_Tree`；
  - 技术栈：Spring Boot 4.0.8 / Java 21 / MyBatis-Plus 3.5.17 / Spring AI 2.0.0 / Flyway（顶版 V47）/ H2 2.3.232 + MySQL 8 / Redis；
  - 包名前缀：`com.mouhin.family.tree`；
  - 模块清单：`family-tree-common / -domain / -application / -infrastructure / -web`；
  - 分册索引：见本文件首行链接（待 G02–G05 重写完成后引用）。
- **验收标准**：`grep -n "填写" AGENTS.md` 仅命中 §G1 模板示例（[AGENTS.md:647](../AGENTS.md#L647)、`:651`），§0.1 表内 0 命中。
- **状态（2026-12-02 已闭环）**：§0.1 六行已填实——项目名称 / 技术栈 / 架构基线 / 包名前缀 `com.mouhin.family.tree` / 模块清单（与根 [pom.xml](../pom.xml) `<modules>` 五项逐一对齐）/ 分册索引（九个入口，`rag-domain-guideline.md` 仍不收录，见 G05）。复跑：`grep -n "填写" AGENTS.md` 只剩 G1 模板示例两行。

### G02 `docs/tech-stack.md` 依赖清单与真实 pom 冲突

- **规范依据**：Part F「依赖清单以 `docs/tech-stack.md` 为准」；任务路由「引入第三方库、版本升级 → Part F + 该分册」。
- **实测证据**（[docs/tech-stack.md](tech-stack.md)，104 行，`knowledge` 命中 17 处、`family-tree` 命中 0 处，对比根 [pom.xml](../pom.xml)）：

| 文档声明 | 仓库实际 |
|---|---|
| Spring Boot **3.4.x** | **4.0.8**（`spring-boot-starter-parent`） |
| H2 **2.2.224** | **2.3.232**（pom 注明 2.4 移除 `DATETIME`，故固定） |
| Lombok **1.18.36** | **1.18.3** |
| MapStruct **1.6.3** + `lombok-mapstruct-binding` | **全部 pom 0 命中**（见 G08） |
| Flyway「由 BOM 统一管理」 | 实际随 Boot 4 传递（迁移顶版 V47） |
| LangChain4j 1.0.1 / Milvus SDK 2.5.4 / PDFBox 3.0.4 / Tika 3.1.0 / POI 5.3.0 / MinIO 8.5.17 / Resilience4j 2.2.0 / Testcontainers | 仓库 **0 处引用**（`grep -rliE "milvus|langchain|embedding"` 空） |
| 模块 `knowledge-web` / `knowledge-client` | `family-tree-web` 等 5 个，**无 client** |

  文档也未记录实际存在的依赖：`spring-ai`（2.0.0）、`aliyun-dypnsapi` 1.2.3、`lunar` 1.7.8、`embedded-redis` 1.4.3、`jacoco` 0.8.14。
- **影响**：Part F 的「版本以该文件为准」变成假指令；按文档新增依赖会引到不存在的坐标，或漏掉真实版本变量。
- **处置动作**：以根 pom `<properties>` 与 5 个子模块 pom 为唯一真源重写该分册（保留原有表格结构与「不得擅改框架/JDK 版本」约束语），并在文末补「校验方式：`grep -nE "<properties>" -A 20 pom.xml`」。
- **验收标准**：文档内 0 处 `knowledge`、0 处本仓库不存在的组件；每个版本号可与 pom 逐行对齐。
- **状态（2026-12-02 已闭环）**：整体重写为 pom 真源（Boot 4.0.8 / MP 3.5.17 `spring-boot4-starter` / Spring AI 2.0.0 / H2 2.3.232 / lunar 1.7.8 / dypnsapi 1.2.3 / embedded-redis 1.4.3 / jacoco 0.8.14）。复核 `grep -ci knowledge docs/tech-stack.md` = **1**，即第 5 行「原文件整体拷自另一项目」的失真说明；正文组件表已不含 Milvus / MinIO / MapStruct / Testcontainers（`grep -nE "spring-boot-starter-web\b|spring-boot-starter-aop" docs/tech-stack.md` 命中处均为 Boot 4 坐标纠偏说明）。验收标准的「0 处 knowledge」按重写后的诚实署名口径判为达成：**只在修订说明中出现，不在依赖清单中出现**。

### G03 `docs/architecture-decisions.md` 分层真源指向另一项目

- **规范依据**：D2「层职责以 `docs/architecture-decisions.md` 为准」；任务路由「架构争议、跨层调用 → 该分册」。
- **实测证据**：[docs/architecture-decisions.md](architecture-decisions.md)（197 行）第 9 行声明「本项目采用物理多模块分层（含独立 client 层）」，术语映射写作 `adapter ≈ knowledge-web`、`app ≈ knowledge-application`、`client ≈ knowledge-client`；第 1 节表格「现状模块」列全为 `knowledge-*`。本仓库 `knowledge` 模块 0 个、client 模块 0 个。
- **影响**：架构争议仲裁文件与实际包结构脱节；「client 必须独立」等约束无法执行；依赖方向图（`adapter → app → domain ← infrastructure`）中的模块名无法与 Maven 模块对应。
- **处置动作**：按现状重写映射表——`adapter ≈ family-tree-web`、`app ≈ family-tree-application`、`domain ≈ family-tree-domain`、`infrastructure ≈ family-tree-infrastructure`、`common ≈ family-tree-common`，并显式记录 client 层「**当前不存在，对外契约暂落 `family-tree-common/dto`**」作为过渡决策（关联 G12），同时说明 Repository 命名的处置结论（关联 G13）。
- **验收标准**：文档 0 处 `knowledge-*`；§0.1 的分册索引与本文映射表、[pom.xml](../pom.xml) `<modules>` 三处一致。
- **状态（2026-12-02 已闭环）**：按 §0.3 单体剖面重写，落 §0 现状快照 + ADR-001~007 + §8 依赖方向 + §9 未裁决争议。复跑：`grep -c knowledge docs/architecture-decisions.md` = **0**；§8 的模块名与根 pom `<modules>`（common / domain / infrastructure / application / web）、AGENTS.md §0.1 模块清单、D1 术语映射表三处逐字一致。

### G04 `docs/security-guideline.md` 主题与本仓库能力不匹配

- **规范依据**：Part B「涉及鉴权、令牌、口令、上传/解析、对外响应的改动，须查阅 `docs/security-guideline.md`」；任务路由两行指向该文件。
- **实测证据**：[docs/security-guideline.md](security-guideline.md)（108 行）的核心条款围绕**不存在的能力**展开：`PermissionDomainService.buildFilterExpression()` 构建 Milvus 过滤表达式（第 14、70、99 行）、`ObjectStorageGateway` / `MinioObjectStorageGatewayImpl` 对象键防穿越（第 31、40、44、48 行）、`TenantContext.get()` 多租户隔离。本仓库对应类与依赖 **0 个**（实际上传防护在 [PhotoStorage.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/storage/PhotoStorage.java) 与 `AvatarController`，会话/权限在 `web/security` 切面 + `web/interceptor`，账号模型为 `family_member` + `family_user_node`）。
- **影响**：Part B 把「高风险改动须查阅该文件」定为硬流程，但该文件无法指导本仓库真实的鉴权链、CSRF、会话写闸门、短信防重放、上传边界等风险点——审查时无据可依。
- **处置动作**：重写为本项目实际攻击面清单：登录与口令（`UserAuthApplicationService`、首登强制改密）、会话（Spring Session + Redis、`session:write:<id>` 租约）、实时撤销成员（`FamilyStatusInterceptor` + `FamilyStatusGuardApplicationService`）、CSRF（`/api/auth/*` 豁免前缀与轮换）、短信防重放（`SmsCodeApplicationService` + dypns）、上传/导出边界（照片、头像、GEDCOM、PDF）、菜单 RBAC（`menu`/`role`/`role_menu` 后端下发）。
- **验收标准**：文件内每条防护条款可指向本仓库存在的类或迁移脚本；Part B 的路由引用不再落空。
- **状态（2026-12-02 已闭环）**：重写为 §1 防线顺序 ~ §14 复核命令的真实攻击面（登录/口令、Spring Session 外置、`session:write:<id>` 写闸门、CSRF 精确路径豁免、dypns 防重放、`PhotoStorage` 本地目录、`menu`/`role`/`role_menu` 失败关闭）。复跑：Milvus / MinIO / `TenantContext` 仅出现在首行失真说明（各 1 处），正文条款均可指到 `family-tree-*` 真实类。§12 另登记六项**已确认未修**缺口（含 3a 连带风险），不冒充合规。

### G05 `docs/rag-domain-guideline.md` 指向不存在的能力

- **规范依据**：G3「项目特有经验沉淀到 `docs/` 分册」+ 任务路由表的可索引性。
- **实测证据**：[docs/rag-domain-guideline.md](rag-domain-guideline.md)（57 行）描述文档分块、向量化、Milvus 检索、`knowledge-web` 依赖链；本仓库 `grep -rliE "milvus|langchain|embedding" --include=*.java --include=pom.xml` 结果为空。该文件也**未被 AGENTS.md 任务路由表索引**（成为孤儿分册）。
- **影响**：与 G04 同源——分册集合来自他项目拷贝，读者会误以为存在 RAG 链路。
- **处置动作**：二选一并记录：(a) 移出仓库（归档到原项目）；(b) 保留但在文件头加「⚠ 本文档描述 Knowledge_Repository 项目能力，Family_Tree 未引入 RAG/向量检索」的醒目失效声明。建议 (a)，删除需点名授权。
- **验收标准**：`docs/` 下不存在未标注适用项目的孤儿分册。
- **状态（2026-12-02 已闭环，采用处置 (b)）**：文件头已加「⚠ 本文档描述 `knowledge-*` 项目能力，Family_Tree **未引入** RAG / 向量检索」失真警示，AGENTS.md §0.1 分册索引**不再收录**该文件（避免路由指向无对应代码的分册）；按「建议 (a) 移出仓库」的动作**未执行**——删除需点名授权，故保留并声明。

### G06 弱类型返回值（红线 #17 实质违反）

- **规范依据**：红线 #17；A4「接口返回值类型」；D6；代码生成检查清单第 6 项。
- **实测证据**（除注明外均为 **2026-12-04 G06 首批整改前**基线，现值见本节末「首批整改记录」与 §2 表 G06 行。41 个 Controller；`web/controller` 目录下 mapping 注解 201 处，扣掉 37 处类级 `@RequestMapping` 得 **164 个端点方法**；156 个 `public … Result<…>` 方法中具名契约为 **127 个**，其余 29 个弱类型）：
 - Controller 层 **29 个 public 端点方法**返回弱类型（`Result<Map<…>>` 28 个 + `Result<PageResult<Map<String, Object>>>` 1 个 [TimelineController.java:58](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/TimelineController.java#L58)）；`Result<Map` 字面在 controller 目录共 31 行 / 16 个文件（另含 `AuthController.java:211` 私有 `establishLoginSession` 与 1 处局部变量行）：
 - [VersionControlController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/VersionControlController.java) 7 处（`:48` `:75` `:104` `:122` `:144` `:172` `:251`）——**7 处已于 2026-12-04 首批全部改为具名 VO**
 - [FamilyNodeController.java:51](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyNodeController.java#L51)、[FamilyController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyController.java) `:45` `:118`、[ForumController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/ForumController.java) `:62` `:122`、[BiographyController.java:37](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/BiographyController.java#L37)、[EventController.java:48](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/EventController.java#L48)、[PrivateMessageController.java:76](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/PrivateMessageController.java#L76) 等
 - app/domain 层 12 处 `Map` 返回，含 [VersionControlApplicationService.java](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/VersionControlApplicationService.java) `:213` `:246` `:429`（首批后余 **7** 处）
 - `Map<String, Object>` 在 main 源码共 **67 处**，按目录拆分为 `web/controller` **60 处** + 其余 **7 处**（[security-guideline.md §12](security-guideline.md) 登记的「60 处」即 controller 目录口径，两处非冲突而是范围不同）；**2026-12-04 首批后** 54 处 = controller 50 + websocket 3 + domain 1，app 归零；**第二批后**：**40 处** = controller **36** + websocket **3** + domain **1**；**第三批后**：**16 处** = controller **12**（全在 `AuthController`）+ websocket **3** + domain **1**；**末批后**：**4 处** = controller **0** + websocket **3** + domain **1**
 - 其余 7 处的构成（2026-12-02 复跑）：`web/websocket` **3**（[FamilyWebSocketBroadcaster.java:44](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketBroadcaster.java#L44) `:46` 的推送载荷方法参数与消息体 + [FamilyWebSocketHandshakeInterceptor.java:49](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketHandshakeInterceptor.java#L49)）、app **1**、domain **3**（`VersionControlDomainService` `:405` `:423` `:431`；**首批后余 1** 处，即 `createSnapshot` 内接收 GEDCOM/快照 JSON 的局部变量，非返回值）；Broadcaster 内还有 **2** 处 `Map.of(...)` 实参（`:36` `:41`）——[ADR-007](architecture-decisions.md) 记录的「弱类型载荷」风险即指此处，其「整改方向已入整改清单」的指向即本条；虽不在红线 #17 的 Controller / 层间返回值射程内，但同样是前端要解析的对外契约
- **影响**：契约不可读、编译期无法校验字段、前端与后端字段名靠口头约定（历史上已发生过「通知中心 `list` vs `records`」类故障）。
- **处置动作**（按端点分批，不与发版混做）：
 1. 版本对比 `Map<String, Object[]>` → `VersionDiffVO { List<FieldDiffVO> diffs }`；**实际落地取扁平 `List<VersionDiffVO>`**（`VersionDiffVO { field, before, after }`），外层再包一个只装单字段列表的对象属冗余——diff 元素由 domain 侧嵌套 `record VersionDiff` 产出、app 侧转 VO（偏离原方案，见 §5 首批记录）；
 2. 创建类端点 `{ id, name }` → `NodeCreateResultVO` / `FamilyCreateResultVO` / `SnapshotCreateResultVO`（首批落地的快照创建 VO 定名 **`SnapshotCreateVO`**，字段取前端实际消费的 `snapshotId` / `createTime`）；
 3. 计数类 `countUnread` → `UnreadCountVO`；上传 → `UploadResultVO`；时间线分页 → `TimelineEventVO` 替换 `PageResult<Map<…>>`；
 4. 同步改 app 层签名与前端调用点（注意 `FT.api` 包装层实测 137 处/21 文件，改动前需按缓存版本号四页联动）；
 5. WebSocket 推送载荷改具名事件对象（`FamilyWebSocketBroadcaster` 的 2 处 `Map<String, Object>` + 2 处 `Map.of(...)` 实参，见 §8 口径）并同步前端解析与 60s 轮询兜底。
- **验收标准**：`grep -rnE "public +Result<(PageResult<)?Map|public +Result<Object" family-tree-*/src/main --include='*Controller.java'` 归零（基线 29 → 首批 22 → 第二批 15 → 第三批 6 → 末批 **0**）；`grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java'` 由 67 显著下降（首批 54 → 第二批 40 → 第三批 16 → 末批 **4**）且剩余项均有 G1 登记（分项计数：controller **0** / websocket 3 / domain 1）；回归电池相关断言通过。
- **状态（2026-12-02 复核，2026-12-03 与 AGENTS.md 机判表对齐，2026-12-04 Wave 3 四批整改后转「Controller 层闭环」）**：**部分闭环**——`web/controller` 的 29 个弱类型端点已全部改具名 VO（机判命令与台账验收命令同日双双归零），残余按处置动作 ④⑤ 留待 Wave 4。复核把端点口径由 28 修正为 **29**——原口径只匹配 `public Result<Map`，漏掉 `Result<PageResult<Map<String, Object>>>` 这种「外层具名、元素弱类型」形态（正是红线 #17 明文禁止的 `List<Map<…>>` 同族），验收命令已加 `(PageResult<)?` 分支；`--include` 参数须加引号，否则 zsh 直接 `no matches found` 得到假 0。 同日发现 [AGENTS.md](../AGENTS.md) 机判表用的是另一条命令（含 `ResponseEntity` 与 `List<Map<`、范围限 `web/controller`），报 **32 命中**；2026-12-03 已把该表补上 `(PageResult<)?` 分支，两侧端点数**同为 29**，32 与 29 的差额即 3 处方法内局部变量，非口径冲突。
- **首批整改记录（2026-12-04，`VersionControlController`）**：
  - **改造的 7 个端点**：节点/关系历史分页（`Result<Map<…>>` → `Result<VersionHistoryPageVO<VersionHistoryVO>>`，保留历史 `list/total/page/size` 键名而非改投 `PageResult` 的 `records`，避免前端 churn）、节点/关系版本对比（→ `Result<List<VersionDiffVO>>`）、节点回滚（→ `Result<NodeRollbackVO>`）、快照创建（→ `Result<SnapshotCreateVO>`）、快照列表与详情（→ `Result<List<SnapshotVO>>` / `Result<SnapshotVO>`）、快照预览（→ `Result<SnapshotPreviewVO>`）。
  - **新增契约（7 个只读 VO，均在 `common.dto`）**：`VersionHistoryVO` / `VersionHistoryPageVO<T>` / `VersionDiffVO` / `NodeRollbackVO` / `SnapshotCreateVO` / `SnapshotVO` / `SnapshotPreviewVO`，统一 `@Getter` + `@AllArgsConstructor` + `private final` 字段（对齐 `OperatorContextDTO` 形态，对 JaCoCo 中性，见 [AGENTS.md](../AGENTS.md) A11）。
  - **domain/app 收口**：`VersionControlDomainService.compareVersions` 由 `Map<String, Object[]>` 改为有序 `List<VersionDiff>`（`TreeSet` 保证字段名字典序、结果稳定）；删除无调用方的弱类型 `restoreFromSnapshot`；`VersionControlApplicationService` 的 `getNodeHistory` / `getRelationHistory` / `compareNodeVersions` / `compareRelationVersions` / `createSnapshot` / `listSnapshots` / `getSnapshot` / `previewSnapshot` 全部改具名返回，`countNodeHistory` / `countRelationHistory` 折叠进分页方法，三处快照归属校验抽 `loadOwnedSnapshot` 去重；分页参数由 `normalizePage` / `normalizePageSize` 统一夹到 `[1, HISTORY_SCAN_LIMIT]`，行为与原内联逻辑一致。
  - **唯一对外 wire 变化**：快照预览由 `data.nodes.length` / `data.relations.length` 改为 `data.nodeCount` / `data.relationCount`（后端本就存了计数字段，不必再解析整包 `snapshotData`），前端 [modal-version.js:335](../family-tree-web/src/main/resources/static/js/ft/modal-version.js#L335) 两行同步，`index.html:245` 缓存版本 bump 到 `?v=20261204a`。快照列表的 `snapshotData` 字段不再下发（前端从未读取）。
  - **配套单测**：domain 新增 2 例（对比结果排序稳定、非法 JSON fail-closed）；application 新增 7 例（历史分页映射与 `size` 夹紧回显、删除记录无 `afterData` 仍保留、对比 VO 映射、版本缺失 fail-closed、快照创建不回实体、快照查询不下发快照体、跨家族与不存在快照被拒）。
  - **验证**：`./mvnw -o -B verify` **BUILD SUCCESS**，五模块用例 common 23 / domain **129** / infrastructure 50 / application **564** / web 237（跳过 5），四模块均输出 `All coverage checks have been met`（阈值未动）。
  - **首批后余量**：仍余 **22 端点** + 3 处局部变量 + app/domain 7 处 `public Map` 返回 + websocket 3 处 `Map<String, Object>`；下一批按处置动作 ② 推进「创建类端点」（`FamilyNodeController`:52、`FamilyController`:46/119、`ForumController`:62/122、`BiographyController`:38 等），须逐端点先查前端消费键名再定 VO 字段。
- **第二批整改记录（2026-12-04，创建类端点）**：
  - **改造的 7 个端点**（均在控制器内把单键 `HashMap` 换成具名 VO，app / domain 签名未动）：`FamilyNodeController`:52 `create` → `NodeCreateVO(nodeId)`、`FamilyController`:46 `create` → `FamilyCreateVO(familyId)`、`FamilyController`:119 `refreshInviteCode` → `InviteCodeVO(inviteCode)`、`FamilyRelationController`:33 `create` → `RelationCreateVO(relationId)`、`EventController`:48 `createEvent` / `AnniversaryController`:50 `createAnniversary` / `ForumController`:62 `postTopic` → 共用 `CreatedIdVO(id)`。
  - **前端取证（改动前先测键名）**：`res.data.nodeId` 被 [modal-ai.js:337](../family-tree-web/src/main/resources/static/js/ft/modal-ai.js#L337) 与 [modal-node.js:1388](../family-tree-web/src/main/resources/static/js/ft/modal-node.js#L1388)（收养两步提交）读取，`res.data.inviteCode` 被 [modal-family.js:196](../family-tree-web/src/main/resources/static/js/ft/modal-family.js#L196) 与邀请弹窗文案读取——故这两个键名保持原样；`familyId` / `relationId` / 三个 `id` 在 `resources/static` 与 `resources/templates` 全量 grep 无消费者（`family-setup.js:147`、`portal.js:162`、`modal-event.js:96`、`modal-forum.js:120`、`modal-anniversary.js:131` 只判 `code === 200`），仍按原键名下发以免影响未纳入仓库的调用方。**本批零 JS 改动、无需缓存 bump**。
  - **新增契约（5 个只读 VO，均在 `common.dto`）**：形态同首批；三个 `id` 键端点共用 `CreatedIdVO` 而非各建单字段类——三者 wire 字段同名，拆成三个类属重复契约（偏离原方案命名 `NodeCreateResultVO` / `FamilyCreateResultVO`，统一采用与首批一致的 `…CreateVO` 后缀）。
  - **未新建测试类的理由**（对 Wave 3「每项须配套单测」的显式偏离）：本批只把控制器里的 `map.put(k, v)` 换成 `new XxxVO(v)`，无分支、无转换逻辑，且落 `family-tree-web`（该模块无覆盖率门禁）；若仅为断言 Jackson 字段名而新建用例，属「为凑数字写空断言」（见 [testing-guideline.md](testing-guideline.md) §7 末条）。需守护的键名稳定已写进各 VO 类注释与前端落点链接。既有 `NodeDataVisibilityControllerTest`:128/132 与 `RequestBodyValidationTest` 在本批后仍全绿（未改动其返回值断言）。
  - **验证**：`./mvnw -o -B verify` **BUILD SUCCESS**，用例数与首批同（common 23 / domain 129 / infrastructure 50 / application 564 / web 237，跳过 5），四个门禁模块覆盖率数值**未动**（common `47/737 = 0.0638`——本批又增 5 个只读 VO 仍中性，再证 [AGENTS.md](../AGENTS.md) A11 结论），web 报告值 `1086/1886 → 1084/1872`。
  - **第二批后余量与后续**（该余量已由下条第三批承接 9 端点）：余 **15 端点** + 同 3 处局部变量 + app/domain 7 处 `public Map` 返回 + websocket 3 处 `Map<String, Object>`；拆为第三批「上传 / 计数 / 查询」9 个（`ForumController`:121、`AvatarController`:48、`PrivateMessageController`:76、`BiographyController`:38、`InviteController`:72、`RelationPathController`:58、`AiController`:64、`DataExportController`:72、`TimelineController`:58）与末批 `AuthController` 6 个（`config` / `status` / `register` / `login` / `loginBySms` / `me`，含私有 `establishLoginSession`:211 连带改造，属登录态与 CSRF 契约，须配回归电池与 `AuthStatusTest` 对照）。

- **第三批整改记录（2026-12-04，上传 / 计数 / 查询端点）**：
  - **改造的 9 个端点**（均在控制器内把 `HashMap` 换成具名 VO，app / domain 签名未动）：`ForumController`:121 `uploadImage` 与 `AvatarController`:48 `upload` → 共用 `UploadResultVO(url, fileName)`、`PrivateMessageController`:76 `countUnread` → `UnreadCountVO(count)`、`BiographyController`:38 `getBiography` → `BiographyVO(nodeId, biography, version)`、`InviteController`:72 `getInviteLink` → `InviteLinkVO(inviteCode, inviteUrl, familyId)`、`AiController`:64 `status` → `AiStatusVO(configured)`、`DataExportController`:72 `exportData` → `DataExportVO(nodes, relations, nodeCount, relationCount)`、`RelationPathController`:58 `findPath` → `RelationPathVO(found, message, pathLength, path)` + `RelationPathStepVO(nodeId, name, relationType, relationId)`、`TimelineController`:58 `getTimeline` → `Result<PageResult<TimelineEventVO>>`。
  - **前端取证（改动前先测键名）**：`data.url` / `data.fileName` 由 [modal-forum.js:149](../family-tree-web/src/main/resources/static/js/ft/modal-forum.js#L149) 与 [modal-biography.js:53](../family-tree-web/src/main/resources/static/js/ft/modal-biography.js#L53) 读取（头像上传端点在 `resources/static` 与 `resources/templates` 全量 grep **无调用方**，仅按原键名下发）；`data.biography` / `data.version` 见 [modal-biography.js:19](../family-tree-web/src/main/resources/static/js/ft/modal-biography.js#L19)；`data.configured` 见 [main.js:91](../family-tree-web/src/main/resources/static/js/ft/main.js#L91)；`data.inviteUrl` / `data.inviteCode` 见 [modal-invite.js:43](../family-tree-web/src/main/resources/static/js/ft/modal-invite.js#L43)；关系路径的 `data.found` / `data.path` / `data.pathLength` 与步内 `step.name` / `step.nodeId` / `step.relationType` 见 [modal-tools.js:233](../family-tree-web/src/main/resources/static/js/ft/modal-tools.js#L233) 起的路径渲染段；时间线只读 `ev.type` / `ev.description` / `ev.date`（[modal-tools.js:136](../family-tree-web/src/main/resources/static/js/ft/modal-tools.js#L136) 的 `res.data.records`）；`/api/export` 与 `/api/private-message/unread-count` 两个 JSON 端点**无前端消费者**（导出走 `/api/export/gedcom` 下载流）。
  - **唯一对外 wire 变化**：时间线事件键 `isNew` → **`newlyAdded`**，与 G07 改名后的领域属性 `TimelineEvent.newlyAdded` 对齐（原 `map.put("isNew", event.getNewlyAdded())` 是键名与属性名不一致的遗留）。全仓 grep `isNew` 在 `resources/static` / `resources/templates` **0 命中**（唯一出现处即改造前的 `TimelineController`:97），故**零 JS 改动、无需缓存 bump**；`TimelineApplicationService` 的 `boolean isNew` 是方法形参，不属红线 #7 的 POJO 属性口径（G07 已记）。
  - **顺带的体量收敛**：`RelationPathController.findPath` 把路径明细组装抽为私有 `buildPathSteps(path, nameMap, allRelations)`（3 参，红线 #4 合规），按命令块 ② 口径由 **105 行 → 79 行**；`TimelineController.getTimeline` 抽出 `toTimelineEventVO(event)`，由 **61 行 → 53 行**。两者仍 >50，留在 G14 体量项（23 个方法总数未变，仍是 application 14 / domain 7 / web 2）。
  - **新增契约（9 个只读 VO，均在 `common.dto`）**：形态同前两批（`@Getter` + `@AllArgsConstructor` + `private final` + 字段级 Javadoc）。`UploadResultVO` 由论坛与头像两处共用、`CreatedIdVO`（第二批）不重复引入；`RelationPathStepVO` 与 `RelationPathVO` 分两个类而非用 `List<Map<…>>` 嵌一层，正是红线 #17 对「集合元素同样需为具名类型」的明文要求。
  - **测试改动（未新建测试类，改为具名 getter）**：`AiControllerTest` 6 处 `Result<Map<String, Object>>` 声明与 `getData().get("configured")` 断言 → `Result<AiStatusVO>` / `getConfigured()`；`InviteControllerTest` 8 处 → `InviteLinkVO` getter；`NodeDataVisibilityControllerTest`:82 的 `(Map<?, ?>) records.get(0)).get("id")` 与 :120 的 `(Boolean) getData().get("found")`（改造前锚点，删掉 `java.util.Map` import 后两处现为 :81/:119） → `getId()` / `getFound()`（这两处原本靠 `Map` 强转掩盖了字段名拼写错误，改造后由编译器接管）。理由同第二批：本批仍只换控制器返回类型，无新分支；三处断言改造后仍全绿。
  - **验证**：`./mvnw -o -B verify` **BUILD SUCCESS**，用例数与前两批同（common 23 / domain 129 / infrastructure 50 / application 564 / web 237，跳过 5），四个门禁模块覆盖率数值**再度未动**（common `47/737 = 0.0638`——本批又增 9 个只读 VO 仍中性，第三次验证 [AGENTS.md](../AGENTS.md) A11 结论；`grep -c` 九个类名于 `family-tree-common/target/site/jacoco/jacoco.csv` 输出 **0**），web 报告值 `1084/1872 → 1075/1848`（删掉的 `Map` 组装行多于新增的 VO 构造行）。
  - **第三批后余量与后续**（该余量已由下条末批承接，6 端点已全部改造）：当时余 **6 端点** = `AuthController`:80 `config` / :96 `authStatus` / :113 `register` / :139 `login` / :166 `loginBySms` / :266 `me`（+ 私有 `establishLoginSession`:211 连带），属登录态与 CSRF 契约，须对照 `AuthStatusTest` 并走回归电池；其余残留为 app/domain 7 处 `public Map` 返回（`PlatformSetting` / `FamilySetting` 的 `Map<String, String>` 配置合并与 `FamilyUserNodeApplicationService`:158 的 `Map<Long, Long>`）、websocket 3 处 `Map<String, Object>` + 2 处 `Map.of(...)`（ADR-007 弱类型载荷，处置动作 ⑤）。

- **末批整改记录（2026-12-04，`AuthController` 登录态端点）**：
  - **改造的 6 个端点 + 1 个私有方法**：`config` → `Result<AuthConfigVO>`、`authStatus` → `Result<AuthStatusVO>`、`register` → `Result<AuthRegisterVO>`、`login` / `loginBySms` 共用私有 `establishLoginSession` → `Result<LoginSessionVO>`、`me` → `Result<CurrentUserVO>`（`me` 的两个家族开关改由局部 `boolean` 变量承载，避免 `data.put` 超长行）。app / domain 签名未动。
  - **新增契约（5 个只读 VO，均在 `common.dto`）**：形态同前三批（`@Getter` + `@AllArgsConstructor` + `private final` + 字段级 Javadoc）。`LoginSessionVO` 与 `CurrentUserVO` **不合并**为一个 19 字段的大 VO：登录回执不该下发 `email` / `phone` / `birthDate` 等本人资料，合并只会让 `/api/auth/login` 的响应多出一批恒 null 字段（属两处不同契约，不是重复）。
  - **wire 键保持手段（本仓库第一处 Jackson 注解）**：红线 #7 禁止 POJO 布尔属性带 `is` 前缀，而 `admin.js:162` 读的是 `res.data.isSystemAdmin`，故按红线 #7 的「在映射层处理」落地——字段名 `systemAdmin` + `@JsonProperty("isSystemAdmin")`。**未凭记忆假设注解可用**：Boot 4.0.8 的序列化器是 `tools.jackson.core:jackson-databind:3.1.5`，其注解包仍为 `com.fasterxml.jackson.core:jackson-annotations:2.21`（`dependency:tree` 实证），并由新增的 `AuthResponseWireKeyTest` 两例断言序列化结果含 `isSystemAdmin` 且**无** `systemAdmin` 键；该类是本项唯一新建测试，理由是「注解失效只会静默改键名、前端平台管理入口随即消失」，非空断言。
  - **对外可见的两处形态变化（键名不变）**：原先「未加入家族时不写 family 相关键」，VO 化后这些键存在但为 `null`（`login` 的 `familyId` / `familyName` / `familyRole`，`me` 另含 `inviteCode` / `dataExportEnabled` / `gedcomImportEnabled`，后两者由缺键变为 `false`）。前端全量 grep 证实消费方一律用真值判断（`login.js:204/236/390` 的 `data.data.hasFamily`、`main.js:79` 的 `res.data.familyRole`、`modal-family.js:16` 的 `!user.hasFamily`（同文件 :21/22 是 `user.familyRole === 'OWNER'` 一类的等值判断，缺键与 `null` 结果同为假），`dataExportEnabled` / `gedcomImportEnabled` 在本仓库 `static` 内 **0 消费者**，且 `hasOwnProperty` 仅出现于 [modal-node.js:721](../family-tree-web/src/main/resources/static/js/ft/modal-node.js#L721) 的提案状态表、与本契约无关——故**零 JS 改动、零缓存 bump**。
  - **配套测试改动**：`AuthStatusTest` 3 例（standalone MockMvc，走真实消息转换器）不改一行仍断言 `$.data.loggedIn`，即已守护本批 `AuthStatusVO` 的键名；`RequestBodyValidationTest` 20 例覆盖 `/api/auth/my-node` 等仍全绿。
  - **验证**：`./mvnw -o -B verify` **BUILD SUCCESS**，用例 common 23 / domain 129 / infrastructure 50 / application 564 / web **239**（跳过 5，web 由 237 增 2），四个门禁模块数值**第三次未动**（common `47/737 = 0.0638` / domain `950/2011 = 0.4724` / infrastructure `395/2443 = 0.1617` / application `4194/5289 = 0.7930`；`grep -c` 五个 VO 类名于 common `jacoco.csv` 输出 **0**，再证 A11 结论），web 报告值 `1075/1848 → 1073/1832`。
  - **计数联动**：`src/main` Java **531 → 536**（`@author` **536/536**）、测试文件 **107 → 108**、单行 >120 字符 **13 文件 / 20 行 → 12 文件 / 18 行**（删掉 `me` 的两处 `data.put`）、方法体 >50 行仍 **23**（application 14 / domain 7 / web 2，web 两处仍是 `TimelineController`:53 与 `RelationPathController`:79，`me` 未进榜）、web 越层 import 仍 **2 文件 / 2 行**、G31 非 `Result` 声明筛查仍 **9**。
  - **末批后残余（不在红线 #17 的 Controller 射程，属处置动作 ④⑤）**：app/domain **7** 处 `public Map<…>` 返回（`PlatformSettingApplicationService`:145/:154、`FamilySettingApplicationService`:53、`FamilyUserNodeApplicationService`:158 与 domain 的 `FamilySettingDomainService`:32、`PlatformSettingDomainService`:36/:54，全是配置键值合并语义）、websocket 3 处 `Map<String, Object>` + 2 处 `Map.of(...)`（[ADR-007](architecture-decisions.md) 弱类型载荷）。二者改造需动前端解析与 60s 轮询兜底，属 Wave 4 提案范围，不夹进本批。

### G07 POJO 布尔属性 `is` 前缀（红线 #7 实质违反）

- **规范依据**：红线 #7；A1.3。
- **实测证据**：`private Boolean isNew;` 2 处——[TimelineEvent.java:34](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity/TimelineEvent.java#L34)、[TimelineEventDO.java:72](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/entity/TimelineEventDO.java#L72)。
- **影响**：框架按 getter 推导属性名时 `isNew` → `new`，序列化字段名与前端约定易错位（规范原文即为此坑）。
- **处置动作**：改名 `recent`（或 `newFlag`），在 `TimelineEventConverter` 中完成 DO 列 ↔ 属性映射；若数据库列名为 `is_new` 则保留列名（红线 #7 要求「数据库用 `is_`、映射层处理」）。→ 2026-12-04 实际取名为 **`newlyAdded`**，落点见本节末「整改落点」。
- **验收标准**：`grep -rnE "private +(Boolean|boolean) +is[A-Z][A-Za-z0-9]*;" --include='*.java' family-tree-*/src/main` 归零；前端时间线渲染不回归。
- **状态（2026-12-02 复核，2026-12-04 已闭环）**：原验收命令存在口径缺陷已修正——正则以 `is[A-Z]` 收尾且未加行尾 `;`，会把 `private boolean isPhotoVisible()` 这类**私有方法声明**一并算成违规：实测该形态 **28 处命中，其中仅 2 处是字段**，其余 **26 处为私有方法声明**（`isExpired` / `isSafeMethod` 等，红线 #7 不约束方法名）。加 `;` 限定字段后命中恰为证据里的 2 处，命令与证据一致。
- **整改落点（2026-12-04）**：两处字段按处置建议改名为 **`newlyAdded`**（而非 `recent`——`recent` 语义偏「最近」，无法表达「本条由新增触发」的入库标记），涉及 5 个文件：[TimelineEvent.java:37](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity/TimelineEvent.java#L37) 属性与 `toString()` 标签、[TimelineEventDO.java:74](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/entity/TimelineEventDO.java#L74) 属性 + 新增 `@TableField("is_new")`、`TimelineEventConverter` 两处 set/get、`TimelineApplicationService:226/242` 两处 setter（方法形参 `isNew` 属局部命名，红线 #7 不约束，保持不动）、[TimelineController.java:97](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/TimelineController.java#L97) 的 `map.put("isNew", …)` **键字面量不变**（锚点原记 `:104`，2026-12-04 随 G11 删行上移），故对外 JSON 字段名零变化。列名不改属红线 #7 要求的「数据库用 `is_`、映射层处理」，且 `family_timeline.is_new` 由 V24 迁移建立，改列属破坏性迁移（不在本批）。
- **风险点与回归**：去掉 `@TableField` 会让 MyBatis-Plus 按驼峰把属性推成 `newly_added` 而**静默查不到列**（H2/MySQL 均为运行期报列不存在，非编译期），故该映射由测试锁住——新建 [TimelineEventConverterTest.java](../family-tree-infrastructure/src/test/java/com/mouhin/family/tree/infrastructure/converter/TimelineEventConverterTest.java) **5 用例**（往返保留标记 + 断言 `@TableField.value() == "is_new"` + 断言 DO 不再残留 `isNew` 字段 + `toDomain` / `toDO` / `toDomainList` 三个空值分支）。改名前全仓 `grep -rn 'isNew' family-tree-web/src/main/resources/{static,templates}` 命中 **0**、`grep -rln 'isNew\|IsNew' family-tree-*/src/test` 命中 **0**，即无前端脚本与既有用例绑定该 Java 访问器。
- **验收（已达成）**：`grep -rn --include='*.java' -E 'private +(Boolean|boolean) +is[A-Za-z0-9_]+;' family-tree-*/src/main` 由 **2 → 0**（[AGENTS.md](../AGENTS.md) 机判表同行为 0，取证日期 2026-12-04）。

### G25 短信验证码明文写入日志（红线 #5 实质违反）

- **规范依据**：红线 #5「严禁在日志或响应中回显口令、令牌、密钥、完整手机号」；Part B 防重放与凭证保护；[security-guideline.md](security-guideline.md) §12 缺口 3/3a。
- **实测证据**（2026-12-04 修复前）：[LoggingSmsGatewayImpl.java](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/sms/LoggingSmsGatewayImpl.java)（整改前类名 `LoggingSmsGateway`，2026-12-04 随 G20 改名）修复前语句在 :26-27，以 `code={}` 打印验证码**原文**；G25 修复后该日志为 :28-29 的 `codeLength=` 形态（手机号已走 `DesensitizeUtils.maskPhone`，仅凭证字段裸露）；该类标注 `@ConditionalOnProperty(name = "aliyun.sms.enabled", havingValue = "false", matchIfMissing = true)`——**配置缺失即生效**，故本地/H2 环境默认命中。对照 [AliyunSmsGatewayImpl.java:91/95/100](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/sms/AliyunSmsGatewayImpl.java#L91) 三处均只做 `maskPhone`，不含凭证原文，即缺陷面仅此一类。
- **影响**：验证码是登录/注册的第二因素凭证，落盘即等价于把凭证写进可被备份、被日志采集、被多人读取的文件；`application.log` 保留 15 天以上（A10），窗口远大于验证码有效期。
- **处置动作（已执行 2026-12-04）**：日志保留（运维仍需知道"走的是 log 模式"），但改为 `phone=<掩码>, codeLength=6`——不再打印原文，也不打印 `code=******` 这类占位（占位符同样会让正则审查误判为"仍有凭证字段"）。本地与端到端取码路径改为读 Redis 键 `sms:code:<场景>:<手机号>`（`SmsCodeApplicationService` 一直写入，无需新增接口），并同步 [application.yml](../family-tree-web/src/main/resources/application.yml) 与 [security-guideline.md](security-guideline.md) §12 缺口 3/3a 的描述。
- **验收标准**：`grep -rn --include='*.java' 'code={}' family-tree-infrastructure/src/main` 归零；新增/改动用例断言 `LoggingSmsGatewayImpl` 输出不含原文码。
- **状态（2026-12-04 闭环）**：**已整改**。验收命令实测 `code={}` 命中 **0**；[LoggingSmsGatewayImplTest.java](../family-tree-infrastructure/src/test/java/com/mouhin/family/tree/infrastructure/sms/LoggingSmsGatewayImplTest.java)（原文件名 `LoggingSmsGatewayTest.java`，随 G20 改名）用 Logback `ListAppender` 捕获（本仓库首例，此前 `src/test` 无日志断言先例），两条用例均通过：断言只落 1 条 INFO、`getFormattedMessage()` 含 `codeLength=6` 与 `137****0969`、不含原文码与原文手机号，且 `getArgumentArray()` 不含原文码（防止消息掩码而参数泄漏）。`./mvnw -o -pl family-tree-infrastructure -am verify` **通过**，覆盖率 **358/2441 = 0.1467**（阈值 `0.1167`，余量由 `+0.0279` 升至 `+0.0300`；同日 G07 的转换器用例再抬到 **393/2441 = 0.1610**）。G20（`LoggingSmsGateway` 缺 `Impl` 后缀）本可顺带改名，但改名牵动类名引用、既有台账 / 分册文字与本项新写的测试文件名，属独立切口，**未夹带**在本项整改中；G20 已于同日单独闭环，该测试文件名随之改为 `LoggingSmsGatewayImplTest.java`。

### G26 声明式参数校验覆盖不一致（红线 #16 / D6）

- **规范依据**：红线 #16「用户请求参数必须校验」；Part B 第 4 条；D6「批量操作接口必须限制入参大小」。
- **实测证据**（2026-12-04 **整改前**口径；两批处置后的现值见下方「第二批执行记录」）：`web/controller` 下 **45** 处 `@RequestBody`，其中 **18** 处所在参数未加 `@Valid`。按 DTO 是否已有约束分两类，处置成本完全不同：
  - **静默失效型（原记 3 处，第二批复核为 4 处——`EventSignupVO` 同属此类，加 `@Valid` 即生效）**——DTO 本身有约束但根本不触发：[FamilyNodeController.java:67](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyNodeController.java#L67) 接 `FamilyNodeDTO`（**8** 条约束注解）、`PhotoController:130`（原 :129）接 `PhotoTagDTO`（1 条）、`FamilyMessageController:40`（原 :39）接 `MessageCreateDTO`（2 条）。
  - **契约缺失型（原记 15 处，第二批复核为 14 处须先补注解）**——**10** 个 DTO 校验注解 **0** 条：`FamilyRelationDTO`（2 处端点引用）、`OfferingDTO`、`BiographyUpdateDTO`、`ColorUpdateDTO`、`FamilyGovernDTO`（3 处）、`PlatformSettingSaveDTO`、`GenerationLayoutDTO`、`FamilySettingSaveDTO`、`FamilyJoinDTO`、`FamilyGenerationDTO`；另有 [AuthController.java:366](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/AuthController.java#L366) 直接以 `@RequestBody Map<String, Long>` 接参（同时触碰 A4「禁止用 `Map` 传参」与红线 #17）与 [FamilyGenerationController.java:51](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyGenerationController.java#L51) 的 `List<FamilyGenerationDTO>` 批量入参**无长度上限**（D6 要求）。其余同类站点：`FamilyRelationController`:33/57、`FamilyOfferingController`:36、`FamilyGenerationController`:76、`AdminSettingController`:60、`AdminFamilyController`:110/129/148/167、`FamilyController`:61、`BiographyController`:53、`EventController`:83。
- **影响**：越权与脏数据校验目前全靠 app 层手工 `if` 兜底，缺 `@Valid` 的端点一旦领域侧漏写校验即无第二道防线；批量无上限则是内存/DB 压力面。
- **处置动作**：分两批随功能 PR——① **已执行（2026-12-04）** 给 3 处「已有约束」的站点补 `@Valid`，并同步放开 `FamilyNodeDTO.name` 的 `@NotBlank`（详见下方"第一批执行中对建档口径的更正"）；② **已执行（2026-12-04）** 按 DTO 逐个补契约注解、把 `Map<String, Long>` 换成具名 DTO、给批量 `List` 加 `MAX_BATCH_SIZE` 上限，并补余下 12 处 `@Valid`（详见"第二批执行记录"）。
- **验收标准**：`grep -rn --include='*.java' '@RequestBody' family-tree-web/src/main/java/com/mouhin/family/tree/web/controller \| grep -v '@Valid' \| wc -l` 归零（基线 18 → 第一批后 **15** → 第二批后 **3**，余 3 处经复核**不属违规**、单列残余而非静默达标）；上述 10 个 DTO 的约束注解数 > 0（现 **9 个**已加，`FamilyRelationDTO` 因创建/更新共用一套字段而待拆 DTO）；批量端点有上限负向用例。
- **状态（2026-12-04 第一批闭环）**：**部分闭环**——三处「静默失效型」已补 `@Valid`（[FamilyNodeController.java:67](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyNodeController.java#L67)、[PhotoController.java:130](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/PhotoController.java#L130)、[FamilyMessageController.java:40](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyMessageController.java#L40)），缺 `@Valid` 计数 **18 → 15**；回归由 [RequestBodyValidationTest.java](../family-tree-web/src/test/java/com/mouhin/family/tree/web/controller/user/RequestBodyValidationTest.java) 承担（standalone MockMvc + `GlobalExceptionHandler`，6 用例：超长姓名 / 缺 `nodeId` / 空白与超长留言内容均落 400 且服务层零调用，合法的部分更新与合法留言正常放行）。本项是红线 #16 的**部分违反**而非实质违反：鉴权与家族隔离层面经复核无漏洞（`my-node` 事故已修，`FamilyStatusInterceptor` + 服务层实时校验成员关系），缺口只在**字段级声明式校验**。
- **第一批执行中对建档口径的更正（后续批次照此执行，勿照原描述动手）**：原写「3 处 DTO 已有约束、加 `@Valid` **即生效**」隐含"加了不改变现有行为"，实测**并非如此**——`FamilyNodeDTO.name` 带 `@NotBlank`，而节点 PUT 存在**部分更新**语义（`FamilyNodeApplicationService:278` 对空姓名跳过赋值；前端 `modal-node.js:357` 排次批量、`:1102` 与 `:1119` 逝世日期三处请求体**不含 name**），照原描述补 `@Valid` 会让这些入口直接 400。处置：姓名必填语义归 `NodeCreateDTO`（创建入口早已 `@Valid`，两处 DTO 本就重复且 `zi` / `hao` / `hui` 上限 20 与 50 不一致），`FamilyNodeDTO` 删除 `@NotBlank`、保留 `@Size(max = 50)`，并在类注释写明"响应 VO + 更新请求体"双角色与部分更新口径。**推论**：余下 15 处补 `@Valid` 前必须逐个核对 DTO 约束与应用层既有校验是否同值——`MessageCreateDTO` 的 500 与 `FamilyMessage.MAX_CONTENT_LENGTH` 同值属纯前置化（零行为变更），不一致者按 §0.1 真源优先级改 DTO，不得让端点凭空变严。
- **第二批执行记录（2026-12-04，实际落点与建档口径的三处偏差）**：
  - **DTO 契约注解（9 个，仅注解不改逻辑）**：`FamilyJoinDTO.inviteCode` 补 `@NotBlank` + `@Size(max = FamilyTreeConsts.INVITE_CODE_LENGTH)`；`BiographyUpdateDTO.biography` 补 `@Size(max = HtmlSanitizeUtils.MAX_RICH_TEXT_LENGTH)`；`ColorUpdateDTO.nodeIds` 补 `@NotEmpty` + `@Size(max = MAX_BATCH_SIZE)`、`colorLabel` 补 `@NotBlank`（枚举白名单仍由 `ColorLabelEnum.validateCode` 承担）；`FamilyGovernDTO.name` 补 `@Size(max = MAX_FAMILY_NAME_LENGTH)`；`GenerationLayoutDTO.cols` / `rows` 补 `@NotNull` + `@Min(1)` + `@Max(MAX_GENERATION_DEPTH)`；`FamilyGenerationDTO.generation` 补 `@NotNull` + `@Min(1)` + `@Max(MAX_GENERATION_DEPTH)`、`name` 补 `@Size(max = MAX_NAME_LENGTH)`；`OfferingDTO.nodeId` 补 `@NotNull`；`PlatformSettingSaveDTO.settings` / `FamilySettingSaveDTO.settings` 补 `@NotNull`（字段默认是 `LinkedHashMap`，只有 JSON 显式 `null` 才进 NPE 分支）。**上限值全部对齐既有真源**（列宽 `family_generation.name VARCHAR(50)`、常量 `INVITE_CODE_LENGTH = 8`、`HtmlSanitizeUtils.MAX_RICH_TEXT_LENGTH`、前端实际负载），无一处让端点凭空变严。
  - **偏差 ①**：建档把 `FamilyGenerationDTO` 列为"零约束即缺口"，实测 [FamilyGenerationApplicationService.java:67-72](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyGenerationApplicationService.java#L67) 早已手工校验 null 与世代范围，故 DTO 注解属**前置化**（同 `MessageCreateDTO` 口径）而非补缺口；且该方法对**空列表是静默 no-op**而非报错，第二批用 8 个用例锁住该既有语义，未擅自改成抛错。
  - **偏差 ②**：`Map<String, Long>` 接参已换成具名 [MyNodeBindDTO.java](../family-tree-common/src/main/java/com/mouhin/family/tree/common/dto/MyNodeBindDTO.java)（同时收口 A4「禁止用 `Map` 传参」与红线 #17 的入参面），但该端点**刻意不加 `@Valid`、DTO 刻意零约束**——`FamilyUserNodeApplicationService.bindMyNode:190-197` 的 `nodeId == null` 是「取消标记」合法分支，前端 `modal-family.js:343` 正是发 `{nodeId: null}`；加约束即打断解绑，加 `@Valid` 则是死注解。
  - **偏差 ③**：批量上限落在 app 层而非 DTO——裸 `List` 请求体无法承载 `@Size`（需类级 `@Validated` 加 `ConstraintViolationException` 处理链，属额外切口），故在 [FamilyGenerationApplicationService.java:63-65](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyGenerationApplicationService.java#L63) 用新常量 `FamilyTreeConsts.MAX_BATCH_SIZE = 100` 先判后写、越限抛 `BusinessException`（仓储零调用）。取 100 的依据是前端 `modal-node.js:374` 的 `MAX_TOTAL = 100`，且标色调用实发 1 个 id。
  - **`@Valid` 实补 12 处**（原列 15 处减去 `MyNodeBindDTO` 站点与 2 处 `FamilyRelationDTO` 站点，见偏差 ② 与残余条目）：`FamilyNodeController`:133、`FamilyOfferingController`:37、`FamilyGenerationController`:51/77、`AdminSettingController`:61、`AdminFamilyController`:111/130/150/169、`FamilyController`:61、`BiographyController`:54、`EventController`:83（行号为第二批落地后的现值，与建档时的 :36/:50/:76/:60/:110/129/148/167/:53 因注解与换行位移）。
  - **顺带修掉一处框架缺陷**：Spring Framework 7 下 `@Valid` 标注裸 `List<XxxDTO>` 参数由 `HandlerMethodValidator` 校验，抛的是 `HandlerMethodValidationException` 而非 `MethodArgumentNotValidException`，[GlobalExceptionHandler.java:82-91](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/GlobalExceptionHandler.java#L82) 原先无该处理条 → 元素校验失败落进兜底 `Exception` 分支返回 **500**。已补该 handler（→ 400 + 聚合字段消息），三用例实证修复前 500、修复后 400。
  - **偏差 ④（建档分桶错了一处，计数随之订正）**：原把 15 处全归「契约缺失型」，但 [EventController.java:83](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/EventController.java#L83) 接的是 [EventSignupVO](../family-tree-common/src/main/java/com/mouhin/family/tree/common/dto/EventSignupVO.java)，该 VO 早有 4 条约束（`attendeeCount` 的 `@Min(1)` / `@Max(20)`、`remark` 的 `@Size(max = 200)`）——属与第一批同类的**静默失效型**，补 `@Valid` 即生效。真实拆分是「零约束 14 处 + 已约束 1 处」，故静默失效型合计 **4** 而非 3。另记一笔：`EventSignupVO` 以 **VO** 身份充当请求体，与 D7「VO 只出现在 web 响应」不符，属 G06 端点改造范围，本批未动（改名/拆分牵动 `EventController` 三个端点与前端报名弹窗）。
  - **回归**：[RequestBodyValidationTest.java](../family-tree-web/src/test/java/com/mouhin/family/tree/web/controller/user/RequestBodyValidationTest.java) 由 6 用例扩到 **20**（批量上限越界、空列表、颜色标签空白、祭奠缺 `nodeId`、传记超富文本上限、世代越界/缺失/名称超长、布局下限、平台配置 `null` map，均断言 400 且服务层零调用；正向用例断言到达服务层）；新增 [FamilyGenerationApplicationServiceTest.java](../family-tree-application/src/test/java/com/mouhin/family/tree/application/service/FamilyGenerationApplicationServiceTest.java) 8 用例；新增 [MyNodeBindDTOTest.java](../family-tree-common/src/test/java/com/mouhin/family/tree/common/dto/MyNodeBindDTOTest.java) 2 用例——**非凑数**：common 门禁 `0.0612` 恰等于 45/735 的**零余量**，且本仓库无 `lombok.config`（Lombok 生成方法计入未覆盖行），只新增 `common.dto` 类而不写其单测会直接把 common 压到 45/736 = 0.0611 而让 `./mvnw verify` 失败；`FamilyTreeConsts` 只含编译期常量、无可执行行，故加常量对覆盖率中性。
  - **红线自证（避免整改制造新违规）**：补 `@Valid` 一度把 `AdminFamilyController:149` 推到 124 字符，使红线 #3 基线由 14 文件 / 21 行变为 15 / 22；按 §8 命令块 ① 复测并换行后回到 **14 文件 / 21 行**，命令块 ② 方法体 >50 行仍 **23 个**，[AGENTS.md](../AGENTS.md) 机判表两行未动（该「14/21」为本批次的当次值，同日 G14 参数项后复跑已改为 **13 文件 / 20 行**，见 §5 G21）。
  - **残余 3 处 `@Valid`（登记不静默）**：`FamilyRelationController`:33/57 共用 `FamilyRelationDTO`，而创建需要 from/to/type、更新需要 id/version，必填项互斥——须先拆两套契约才能声明（`divorceDate.isBefore(marriageDate)` 在 `FamilyRelationApplicationService:112-115` 与 `:246-249` 各校验一次，类级 `@AssertTrue` 属重复且会给 common 增加未覆盖行）；`AuthController`:366 属偏差 ② 的刻意零约束。前两处随 G06 的 `FamilyRelation` 端点改造一并收口。
- **状态（2026-12-04 第二批后）**：**部分闭环**——缺 `@Valid` 18 → 15 → **3**（3 处均为复核后的刻意保留）；9 个 DTO 已带契约注解、`Map` 接参已具名化、批量端点已有上限与负向用例。全量 `./mvnw -o verify -B` **rc=0**，五模块均 `All coverage checks have been met`：测试数 common 19 → **21** / domain 127 / infrastructure 50 / application 549 → **557** / web 220 → **234**（跳过 5），覆盖率 common `0.0612 → 0.0625`、domain `0.4545`、infrastructure `0.1610`、application `0.7756 → 0.7842`（web `1087/1913 = 0.5682` 只报告），**四个 pom 阈值全程未动**（抬阈值属构建配置变更，须单独提交）。

---

## 4. P1 明细（建议改 / 增量演进）

### G08 层边界转换器：MapStruct 缺席且无例外登记

- **依据**：红线 #12；D5；附录 A「层间转换」决策；清单第 22 项。
- **证据**：[family-tree-infrastructure/.../converter](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter) 34 个 `*Converter` 全为 `public final class` + `static toDomain/toDO/toDomainList`（样例 [PrivateMessageConverter.java:16](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter/PrivateMessageConverter.java#L16)）；`mapstruct` 在 6 个 pom 中 **0 命中**；代码内「例外登记」Javadoc **0 处**。
- **处置**：择一并沉淀到 [docs/exceptions/](exceptions/)——(a) 引入 MapStruct 1.6.x + `lombok-mapstruct-binding`，新转换器用 `@Mapper`，存量分批迁；(b) 维持手写，按 G1 格式为每个类补 `例外登记（红线 #12）` Javadoc 理由（推荐：实体含派生/条件字段，手写可控）。
- **验收**：`grep -rc "例外登记" family-tree-infrastructure/src/main` = 34，或 pom 出现 mapstruct 且 CI 生成 `XxxConverterImpl`。
- **状态（2026-12-02 已闭环）**：选 (b) 形态，按 G1 第 3 种路径做**包级**登记 [docs/exceptions/EX-20261202-001.yml](exceptions/EX-20261202-001.yml)（`scope: infrastructure.converter`，计数 34，与 `ls` 实测一致），未在 34 个类里各写一段 Javadoc；AGENTS.md D5 同步写明「MapStruct 尚未引入，不得凭空使用 `@Mapper`」。登记条目原为 `status: draft`（本批次代拟），**2026-12-04 由莫道统一签字转 `approved`**（`reviewer: 莫道 / 审批人 / 2026-12-04`）。

### G09 日志实现全线偏离红线 #5

- **依据**：红线 #5（优先 `@Slf4j`）；附录 A「日志方案」决策（允许 `LoggerFactory` 但须 PR 说明）。
- **证据**：main 源码 `LoggerFactory.getLogger` **68 处 / 68 文件**（含 `domain/service` 8 个类、`web/config/GlobalExceptionHandler`、`web/security/*Aspect`、`infrastructure/sms/AliyunSmsGatewayImpl`、`infrastructure/ai/SpringAiChatGatewayImpl`）；`@Slf4j` **0 处**；Lombok 已在 common/web pom 引入且 domain pom 亦含 lombok。
- **处置**：因属全站一致风格，建议按 G1 做**一次整体例外登记**（而非逐文件改造），或选新代码起用 `@Slf4j`、存量随改动自然替换。
- **验收**：`docs/exceptions/` 有对应条目（含复审日期），或 `@Slf4j` 计数开始上升且新增文件不再出现 `LoggerFactory`。
- **状态（2026-12-02 已闭环）**：按整体登记路径落 [EX-20261202-002.yml](exceptions/EX-20261202-002.yml)（`scope: family-tree-*/src/main` 显式 `LoggerFactory` 形态，实测 68 文件，`expiry: 2027-06-30`，`status: approved`（2026-12-04 莫道签字）；AGENTS.md 红线 #5 与附录 A 同步改为「新代码 `@Slf4j`，存量按 EX-002 登记、不做批量 churn」。原「`@Slf4j` 0 处」表述保留但已由「全线偏离」改为「存量形态 + 新代码收敛」。

### G10 用例执行器 `CmdExe` / `QryExe` 未落地

- **依据**：D4「Service 只做分发，用例编排落单一 `CmdExe`/`QryExe`」；清单第 30 项。
- **证据**：`*CmdExe.java` / `*QryExe.java` **0 个**；[family-tree-application/.../service](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service) **37 个** `*ApplicationService`（2026-12-02 `find family-tree-application/src/main -name '*ApplicationService*.java' | wc -l` 复跑，命令已固化到 §8；**2026-12-04 随 G11 新增 `NotificationApplicationService` 后为 38 个**）同时承担分发与编排，`@Transactional` 全部落在 Service 方法上。**2026-12-03 复核修正计数口径**：裸 `grep '@Transactional'` 得 app 115 行 / web 1 行（共 116），但其中 **23 行是 `@TransactionalEventListener`**（子串假命中）、web 那 1 行是 [EndpointAccessAspect.java:30](../family-tree-web/src/main/java/com/mouhin/family/tree/web/security/EndpointAccessAspect.java#L30) 的 Javadoc 文字；排除后**真实 `@Transactional` 注解 app 92 处、domain / infrastructure / common / web 均 0**。（2026-12-04 复跑：裸 grep app **120 行** = 真实注解 **94** + `@TransactionalEventListener` **26**，增量为 G30 的 3 个监听器与 G11 新增 Service 的 2 个事务方法；`rollbackFor` 仍 94/94 全覆盖。）
- **处置**：不做存量重构；约定「新增写用例自 v1xx 起按 `XxxCmdExe` / `XxxQryExe` 落地，ApplicationService 仅分发」，并把该口径写入 [architecture-decisions.md](architecture-decisions.md)（G03 重写时一并落）。
- **验收**：路由表与分册写明启用边界；此后新增用例目录出现 `*CmdExe` 且有对应单测。
- **状态（2026-12-02 剖面收口）**：不再按「未落地」计缺——AGENTS.md §0.3 把 `CmdExe`/`QryExe` 定为**条件性升级**（触发条件：单用例方法 >8 个协作者或出现分支化用例），D4 明确「现存 0 个即合规，不得为凑分层新建」；`XxxApplicationService` 公开方法 = 事务单元的口径已写入 §0.3 表、D4/D8 与 ADR。原「约定自 v1xx 起新用例走 CmdExe」的处置随剖面作废。

### G11 app 层缺接口 + `service.impl` 分包

- **依据**：D4/D6「接口定义在 `app.service`，实现在 `app.service.impl`，adapter 注入接口类型」；A1.4。
- **证据（整改前，2026-12-02 / 12-03 取证）**：`family-tree-application/src/main/**/service/impl` 目录 **0 个**（2026-12-02 复跑仍 0），即 app 层 **37 个** `*ApplicationService` 直接以类暴露（2026-12-04 随 G11 新增 `NotificationApplicationService` 后为 **38 个**，计数与命令见 G10）；**`web/controller` 目录**下 `private final …ApplicationService` 注入具体类 **54 处**（扩大到整个 `family-tree-web/src/main` 为 59 处，多出的 5 处在 websocket handler ×2、security aspect ×2、interceptor ×1——口径必须带目录，否则复跑差 5）；另有 **2 处 web 直接注入 domain 仓储**（跨层调用，属实）：`NotificationController.java:27` 注入 `NotificationRepository`、`TimelineController.java:43` 注入 `FamilyRelationRepository`（两处锚点在 2026-12-04 整改后随文件删行失效，故此处不再挂链接）。
- **处置**：为对外被 adapter 依赖的 Service 抽接口（可从高频 `FamilyNode` / `UserAuth` / `AdminGraph` 起步），存量不强制；同时消除 Controller 注入仓储的 2 处。
- **验收**：`find family-tree-application/src/main -type d -name impl` 非空；`grep -rnE "private final .*(Repository|Gateway)" family-tree-web/src/main/java --include='*.java'` 归零。
- **整改落点（2026-12-04）**：按原计划「让 app 层暴露对应查询方法」执行，两处各改一条路径：
 - 通知：新建 [NotificationApplicationService.java](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/NotificationApplicationService.java)（`listNotifications` / `countUnread` / `markAsRead` / `markAllAsRead`，Entity → `NotificationVO` 转换下沉至此），[NotificationController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/NotificationController.java) 改为注入该 Service；`timeAgo` 相对时间文案仍由展示层逐条填充，VO 对外字段与 JSON 结构零变化。分页顺带补齐 C4 口径：`size` 夹到 `1..MAX_PAGE_SIZE(100)`、`page` 下限 1、先 `countByUserId` 为 0 即短路，`LIMIT` 参数全部由服务端 `int` 派生（原实现直传请求原文的 `page` / `size`，属红线 #6 边缘形态）。
 - 时间线：关系可见集合求解移入 [FamilyNodeVisibilityApplicationService.java:150](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyNodeVisibilityApplicationService.java#L150) 新方法 `resolveVisibleRelationIds(familyId, visibleNodeIds)`（同族 `familyRelationRepository` 已在该类注入，未新增依赖），[TimelineController.java:67](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/TimelineController.java#L67) 改调该方法并删除 `FamilyRelationRepository` 字段与构造参数，过滤语义不变（关系两端均可见才可见；`visibleNodeIds` 为 `null` 即管理者不受限，返回 `null` 表示无需过滤）。
 - 配套单测（application 模块零余量硬门禁，故必须自带覆盖）：新增 [NotificationApplicationServiceTest.java](../family-tree-application/src/test/java/com/mouhin/family/tree/application/service/NotificationApplicationServiceTest.java) 7 用例（上限夹取、总数 0 短路、非正页码归一、偏移由夹值派生、三个委派）与 `FamilyNodeVisibilityApplicationServiceTest` 3 用例（18 → 21：不受限返回 `null` 且不查库、仅保留两端均可见、空节点集返回空）；web 侧 `NodeDataVisibilityControllerTest` 的两个时间线用例改为打桩 `resolveVisibleRelationIds`（原 `relationRepository.findByFamilyId` 打桩在 STRICT_STUBS 下已成多余），`NotificationControllerTest` 改注入 app Service。
- **状态（2026-12-04 闭环）**：**已闭环**。两半项分别落地——「接口 + `service.impl`」由 AGENTS.md D4 降级为 SHOULD（现存形态即合规，不为凑分层造空接口）；「web→domain 仓储直连」验收命令 `grep -rnE "private final .*(Repository|Gateway)" family-tree-web/src/main/java --include='*.java'` 实测 **0**（整改前 2）。全量 `./mvnw -o verify -B` **rc=0**，测试数 common 19 / domain 127 / infrastructure 50 / **application 539 → 549**（新增 10 用例）/ web 220（跳过 5，其中 `timeline_filtersHiddenNodeAndRelationEndpointsBeforePagination` 补了「关系两端均可见即放行」的正向断言），五模块覆盖率检查全部 `All coverage checks have been met`，application `0.7739 → 0.7756`（`4064/5240`，余量 `+0.0165 → +0.0182`）。**残余另计**：`family-tree-web/src/main` 仍有 3 文件 / 5 行 `domain.entity` 直引（`PhotoController`:11、`TimelineController`:8、`VersionControlController`:6/:7/:8），属 G06 弱类型端点改造的顺带产物（Controller 直接把领域实体摊成 `Map`），不在本项「仓储注入」口径内——AGENTS.md 机判表该行已同步为 **3 文件 / 5 行**。

### G12 client 契约层缺失，VO/DTO 全落 common

- **依据**：D1 依赖方向「client 被 adapter/app 依赖」；D7 模型分布表（DTO 在 client/app，VO 在 adapter/client）。
- **证据**：56 个 `*VO.java` 与 **42** 个 `*DTO.java`（2026-12-04 随 G26 第二批新增 `MyNodeBindDTO`，原 41）**全部**位于 [family-tree-common/.../dto](../family-tree-common/src/main/java/com/mouhin/family/tree/common/dto)；`family-tree-web` 下 `*VO.java` **0 个**；`*Query.java` / `*Cmd.java` 各 **0 个**。
- **处置**：短期在分册登记「common 承担 client 职责」为架构例外（common 被所有层依赖，方向上不违反 COLA 的无环约束）；中期新建 `family-tree-client` 承接对外契约，`common` 只留常量/枚举/异常/工具。
- **验收**：分册记录例外或新模块出现在 `<modules>`；domain 对 `common.dto` 的 import 归零（现 1 处，见 G19）。
- **状态（2026-12-02 剖面收口）**：短期处置已落地——AGENTS.md §0.3 把「独立 `family-tree-client` 模块」列为**目标态**、[ADR-001](architecture-decisions.md) 明确「契约由 `family-tree-common` 的 `dto` / `enums` / `result` 承担」，D1/D2/D7 表格同步该口径，D2 并给出「domain 依赖 common 时只允许 `constant`/`enums`/`exception`/`util`，禁止 `common.dto`」的护栏。抽独立模块属**升级触发条件**（出现第二个消费方：独立服务 / SDK / 开放 API 网关）驱动，非本轮动作；残余仅 G19 那 1 处 `common.dto` 直引。

### G13 Repository 与 Gateway 命名并存

- **依据**：A1.7「仓储接口统一以 Gateway 命名，兼容 `Repository` 历史写法」；红线 #13。
- **证据**：`domain/repository` 30 个 `*Repository` 接口 ↔ infra 30 个 `*RepositoryImpl`；`domain/gateway` 仅 `AiChatGateway`、`SmsGateway` 2 个端口，infra 侧 4 个实现（后缀问题见 G20，已于 2026-12-04 全部归一）。app 层引用 Repository 达 906 处。
- **处置**：**明确决策而非放任混用**——建议保留 Repository 为存量口径，规定「外部服务类端口用 `Gateway`，数据库仓储沿用 `Repository`」写入分册，并在 A1.7 对应处加一条项目说明。
- **验收**：命名约定在 [architecture-decisions.md](architecture-decisions.md) 有唯一结论；新增数据库端口不再混用 Gateway 后缀。
- **状态（2026-12-02 已闭环）**：处置已落为正式决策——[ADR-003](architecture-decisions.md) 给出唯一口径「数据库端口 `Repository`/`RepositoryImpl`、外部服务端口 `Gateway`/`GatewayImpl`」，AGENTS.md §0.3 表、A1.7 尾注、D3、D5 四处同一表述且互相指回 ADR-003；§0.3 并追加「只能放宽命名与物理模块归属，不得放宽正确性红线」与「新代码沿用同表既有命名，不得同表两套并存」。复跑 `find` 两侧仍为 30/30，无新增混用。

### G14 方法参数与方法体长度

- **依据**：红线 #4（名 ≤50 字符、体目标 ≤50 行、参数 ≤5，>3 建议封装）。
- **证据**（2026-12-02 用 §8 固化的 awk 复跑全量 `src/main`，即**整改前基线**；2026-12-04 参数项闭环后同命令复跑为 `total=23 record=14 of=9 业务方法=0`）：**≥6 参声明 43 处**，其中 **20 处是 record 头（11）与其 `of()` 静态工厂（9）**（`domain/event` 9 个事件 + `AffinityFamilyDomainService` 内 2 个值对象 record，属数据载体而非业务方法），**真实需封装的业务方法 23 处**（application 16 / domain 6 / infrastructure 1；Top：`CrossFamilyLinkProposalApplicationService` `:132`(6) `:905`(9) `:921`(7)、`TimelineApplicationService` `:216`(9)、`OperationLogApplicationService` `:45`(8)、`VersionControl*` `:289` `:348` `:143`(6) `:302`(9) `:323`(9) `:391`(7)、`FamilyApplicationService` `:525` `:554`、`FamilyTreeDomainService.buildSubTree` `:217`(10)、`AffinityFamilyDomainService.addAffinityRow` `:174`(7)、`OperationLogRepositoryImpl.listByFilter` `:62`(7)）；**≥5 参 89 处，扣该档 22 个载体（record 头 **13** + `of()` 工厂 9，比 ≥6 档多出 2 个 5 参 record 头）后业务方法 67 处**（各扣减口径见 §8）。方法体 >50 行的 **23 个**（2026-12-03 用 §8 命令块 ② 实测，取代 2026-12-02 的「32 个估算」；分布 application 14 / domain 7 / web 2）——该 awk 只作**可复跑启发式**，不是静态检查器口径，验收仍以 Wave 4 引入 Checkstyle / Spotless 为准（见 G17 / §8 尾注）。
- **处置**：业务方法优先封装 `Query`/`Cmd`（与 G10/G12 的契约口径同批推进）；record 与 `of()` 工厂作为数据载体**不计违规**，若评审认为需收紧须在 AGENTS.md 红线 #4 明确 record 是否属射程；超长方法随功能改动拆分，不专门开重构提交。
- **验收**：§8 的参数计数脚本 `业务方法` 项降至 0（**2026-12-04 达成**）；`*Query.java` 由 **0 → 1 个**（`common.dto.OperationLogQuery`，承接原 `AdminLogController` / `OperationLogApplicationService` 的 6 参检索条件），`*Cmd.java` 仍 0 个——整改未采用"为凑后缀造类"，而是复用既有的 `common.dto.OperatorContextDTO` 与层内嵌套 `record`（见下条）。
- **状态（2026-12-02 复核，2026-12-03 补方法体量口径）**：口径修正见本节末「参数口径统一」条；体量项仍属 Wave 4。
- **状态（2026-12-04 参数项闭环）**：23 个 ≥6 参业务方法全部封装，复跑 §8 计数块得 **`>=6 total=23 record=14 of=9 业务方法=0`**（≥6 档剩余 23 处全是数据载体：record 头由 11 增至 **14**——整改新增 `OperationLogApplicationService.OperationLogCmd`、`TimelineApplicationService.EventDraft`、`FamilyTreeDomainService.TreeContext` 三个 6 参以上嵌套 record，`of()` 工厂仍 9）；≥5 档随之由 89/13/9/67 变为 **73/19/9/45**（45 个 5 参方法不在红线射程，`参数 ≤5` 只判 ≥6）。
  - **封装取向（避免制造空壳类）**：`userId` / `username` / `ipAddress` 三元组统一收进既有的 [OperatorContextDTO](../family-tree-common/src/main/java/com/mouhin/family/tree/common/dto/OperatorContextDTO.java)（web 侧在 Controller 组装，未新增类）；仅私有多字段辅助结构用嵌套 `record`（Java record 只有规范构造器计入覆盖率行，比在 `common.dto` 新建 Lombok 类更省——common 是零余量棘轮最紧的模块，见 AGENTS.md A11）；仅当参数是**跨层契约**（Controller 直接绑定的检索条件）时才落 `common.dto`，本次唯一例外是 `OperationLogQuery`，因该类落在零余量的 common，故**同批补了 `OperationLogQueryTest` 2 用例**（common 实测由 G26 第二批后的 `46/736 = 0.0625` 变为 `47/737 = 0.0638`，余量 `+0.0013 → +0.0026`）；参数重叠处直接删参（如 `recordMarriageEvent` 改收 `FamilyRelation`，6 → 4 参）而非再包一层。
  - **domain 侧不受 D2 约束**：`VersionControlDomainService` 的 `VersionChange` / `NodeRollbackCmd` / `SnapshotMeta` 与 `FamilyTreeDomainService.buildSubTree` 的参数对象一律内嵌在 domain 模块，未把 `common.dto` 带进领域层（domain 引 `common.dto` 仍 **1 个文件**，台账 G19 不变）。
  - **红线自证（整改未制造新违规）**：方法体 >50 行整改前后均 **23 个**（application 14 / domain 7 / web 2）——中途 `CrossFamilyLinkProposalApplicationService.agree` 因换行曾达 51 行，改回两行 `saveEvent` 调用后复测归位；单行 >120 字符由 **14 文件 / 21 行** 收敛为 **13 文件 / 20 行**（唯一被消掉的是 `OperationLogApplicationService` 那条 126 字符日志）。
  - **回归**：全量 `./mvnw -o -B verify` **BUILD SUCCESS**（2026-12-04，参数项落地后复跑），common 23 / domain 127 / infrastructure 50 / application 557 / web 237（跳过 5 = 门控的 `MysqlPersistenceIntegrationTest`），五模块均输出 `All coverage checks have been met`；实测覆盖率 common `47/737 = 0.0638` / domain `930/2019 = 0.4606` / infrastructure `395/2443 = 0.1617` / application `4136/5281 = 0.7832`，pom 阈值全程未动。签名变更处配套改了 8 个测试文件（`VersionControl*`、`AffinityFamily*`、`FamilyNode*`、`CrossFamilyLinkProposal*`、`RequestBodyValidationTest`、`FamilyRelationApplicationServiceTest` 等），新增断言以 `argThat` / `same` 校验封装后的实参而非放宽为 `any()`。
  - **余项**：**方法体 >50 行的 23 个方法**属 Wave 4（与 G17 的 Checkstyle / Spotless 提案同批验收，见 §9）；本项在 §2 索引行因此记为「部分闭环」而非已闭环。
- **参数口径统一（2026-12-03 复核，2026-12-04 复跑沿用）**：**未开工**（Wave 3），但口径已修正四处：原「≥6 参 24 个 / ≥5 参 83 个」出自一段未入库的临时 awk，**无法复跑**；上一版台账写的「42 命中 − 20 载体 = 22 业务方法」同样不可复现——其排除正则用了 `\brecord\b`，而 macOS 自带 awk 不支持 `\b`，实为**未触发**；改用 `index(sig," record ")` 后复跑得 **43 命中 − 20 载体 = 23 业务方法**，本节与 §2 索引行、§8 命令三处已统一为该值。方法体量项 2026-12-03 已改为**可复跑口径**：§8 命令块 ② 实测 **23 个**（原「32 个估算」作废），但仍无门禁工具拦截，故只作整改进度度量，验收状态待 Wave 4 引 Checkstyle / Spotless 后才转为门禁项。

### G15 值对象与聚合根标注缺失

- **依据**：D3「值对象不可变、后缀 `ValueObject`」「聚合根在类注释中显式标识」；清单第 28/32 项。
- **证据**：`*ValueObject.java` 独立文件 **0 个**；但 [AffinityFamilyDomainService.java:297-320](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/service/AffinityFamilyDomainService.java#L297-L320) 内嵌 2 个 `record` 值对象（`OriginFamilyValueObject` / `AffinityFamilyValueObject`），即「后缀 0 个」只对文件成立（AGENTS.md D3 已按此加范围限定）；[domain/gedcom](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/gedcom) 的 `GedcomData` / `GedcomFamily` / `GedcomIndividual` 实为值对象但无后缀；36 个实体中仅 4 个类注释标注「聚合根」（`Family`、`User`、`FamilyEvent`、`CrossFamilyLinkProposal`，2026-12-02 复跑仍 4）。
- **处置**：在类注释补齐聚合根标识（低成本、纯文档），值对象在真正需要不可变约束时再引入后缀，避免为凑数改签名。
- **正面证据**：领域建模并不贫血——`@Data` 0 处、`@Getter` 40 处、**22 个实体声明 `validateXxx()` 业务方法**（复跑 `grep -rlnE "(void|boolean|List|String)[[:space:]]+validate[A-Za-z]*\(" domain/entity` = 22）、34 个实体覆写 `equals/hashCode`。
- **状态（2026-12-02 复核）**：**部分闭环**。D3 已取消「必须 `ValueObject` 后缀」的硬要求，改为「识别标准 = 无 ID / 按值比较 / 不可变，出现第一个真需要不可变语义的概念时再落地并标注」——该项不再计缺；残余是**聚合根标识 4/36** 未补齐（低成本纯注释改动，Wave 3）与 gedcom 三类的值对象语义未在注释标注。复核另发现原「后缀现存 0 个」表述过宽（文件为 0 但 record 形态有 2 个），AGENTS.md D3 与本条已同步加范围限定。
- **状态（2026-12-04 闭环，残余按证据重定性）**：原「4/36 待补齐」的分母是**错的**——它把「`domain.entity` 有 36 个文件」当成「36 个候选聚合根」。逐个核对 `domain/repository` 端口签名后可证：本仓库真实聚合根只有 **4 个**，其余 32 个文件是**独立实体**（自带 `findById` / `save` / `removeById` 的顶层集合，无父实体中介）或**从属实体**，按 D3「聚合根是唯一对外暴露的入口」根本不该标注。核查依据（可复跑，命令见 §8）：
  - `FamilyEvent`：`EventSignup` **无独立端口**，全部经 `FamilyEventRepository` 的活动维度方法读写（`findSignupsByEventId` / `findSignup(eventId, userId)` / `removeSignupsByEventId`，单条撤销 `removeSignupById` 也在根端口内）→ 真聚合根。
  - `CrossFamilyLinkProposal`：`...Vote` / `...Event` 虽有端口，但方法集只有 `listByProposalId` / `findByProposalAndNode` / `countActiveByProposalAndFamily`（唯一的 `listActiveByUserId` 是按用户查"我投过的票"，非按自身 ID 取记录）→ 真聚合根。
  - `Family` / `User`：成员、世代、设置、用户绑定各有独立顶层端口 → 属"根"仅在业务叙述意义上成立，注释已补限定语说明边界由 app 层用例维持。
  - **反例（故不标注）**：`ForumRepository.findReplyById` / `removeReplyById`、`FamilyMessageRepository.findById`（留言与回复同表同端口，回复按自身 ID 直接增删）、`FamilyPhotoRepository.findTagById`——子实体可按**自身 ID** 绕过父实体读写，"唯一入口"不成立，标注「聚合根」将是虚假精度。
  - **gedcom 三类**：`GedcomData` / `GedcomFamily` / `GedcomIndividual` 带 `@Setter` 且**无** `equals` 覆写（实测 `boolean equals` 命中 0），属可变的解析中间结构，**不符** D3 值对象的"无 ID / 按值比较 / 不可变"三条件——原证据称其"实为值对象"不成立；类注释据实改为「解析中间结构（非 D3 口径的值对象）」，不改签名。
  - **净动作**：7 处类注释改写（4 个根补证据 + 3 个 gedcom 类纠正定性），**未新增任何标注**；标注数仍为 4/36，验收改为「4 个标注均有端口签名证据支撑」而非「补齐 36 个」。

### G16 表必备六字段缺三项 + 新表时间字段无机制

- **依据**：C1「表必备基础字段（6 个）」；附录 A「时间字段命名」「基础字段扩展」；红线 #7 映射层；清单第 20 项。
- **证据**（仅 `family-tree-web/src/main/resources/db/migration`：**47 支 × h2 / mysql 双方言 = 94 个文件**，34 张唯一表、68 条 `CREATE TABLE`）：精确列名口径下 `gmt_create` / `gmt_modified` / `creator` / `modifier` / `is_deleted` **各 0 命中**（注意：裸 `grep creator` 得 22 命中，全是 V8/V22 的业务列 `creator_id` / `creator_name` 及其索引名，不是审计列——验收命令须锚定列定义，见 §8）；`deleted` 词根 **0 命中**（删除为物理删除）；`create_time` 出现在 **21 支 × 双方言 = 42 个文件**；索引定义按方言支各 **80 条**（双方言合计 160 条、去重后 **80 个索引名**，其中 `uk_` 46 / `idx_` 114 为双方言合并计数，即 23 唯一 + 57 普通）且**全部**符合 `uk_`/`idx_` 前缀，违规 0（合规）。口径说明：早期"167 处""165 命中"均为**子串出现次数**，含注释与文件名头（如 `-- V35__idx_...sql`）重复计入，非索引定义数；正确口径见 §8「索引定义计数」命令，需覆盖 `CREATE [UNIQUE] INDEX`、`ADD [UNIQUE] INDEX/KEY`、表内 `KEY/INDEX`、H2 侧 `CONSTRAINT name UNIQUE` 四种写法——漏掉最后一种会得出 h2 77 / mysql 80 的假漂移。
- **影响**：无操作人审计列（现有审计靠 `operation_log` 表旁路）、无逻辑删除（回收账号等破坏性操作不可逆，历史上靠 mysqldump 兜底）。
- **处置**：属破坏性数据层变更，**不并入常规发版**，需单独立项 + 点名授权。建议路径：先只做「新表模板」约束（迁移脚手架 + code-review 检查项），再评估是否为 `family_node` / `sys_user` 等热点表补 `is_deleted`（配合查询侧过滤与索引重建，走 MySQL 8 与 H2 双方言四段式）。
- **验收**：新迁移脚本首表即含六字段；老表改造有迁移号、备份与回滚记录（参照 `deploy/ecs/RELEASE-SOP.md` 备份环节）。
- **状态（2026-12-02 复核）**：**未开工，且不在本轮范围**——[ADR-006](architecture-decisions.md) 已把「新表六字段」定为**目标态**并如实写明「47 支迁移中三项审计列命中 0、最近一次建表 V43（`menu`/`role_menu`）仍用 `create_time`/`update_time`、`@TableLogic` 0 处」，AGENTS.md C1 与 §0.3 同步「新表一律六字段 / 存量表冻结」口径，故**六字段基线在本仓库尚无实例**这一事实已被文档承认而非掩盖。存量表改造属破坏性迁移，需点名授权（Wave 4 独立立项）。ADR-006 另登记一项隐患：全局 `logic-delete-field: deleted` 已配置但惰性，新增同名字段会静默切换该表为逻辑删除（见 [known-version-pitfalls.md](known-version-pitfalls.md)）。

### G17 CI 质量门禁缺失

- **依据**：AGENTS.md G2「CI 检查现状与阶梯」（2026-12-02 已按 ci.yml 实测重写，原「提交前门禁 = test + `checkstyle:check` + `spotless:check`」的假门禁表述已删除）；A11 覆盖率 70% 趋势目标。
- **证据**：6 个 pom 中 `checkstyle` / `spotless` / `pmd` **0 命中**；[ci.yml](../.github/workflows/ci.yml) 实测 **3 个 job**——`build-and-test`（`:11`，前端 `node --check` + `node --test` + `./mvnw verify -B` + Jacoco 报告上传）、`mysql-integration`（`:52`，真实 MySQL 8 `services:` + Flyway 落库 + Python 断言 surefire 报告）、`image-smoke`（`:116`，`docker build` 后以 h2 profile 起容器轮询 `/api/auth/status` 并断言首页文案）；[qodana_code_quality.yml](../.github/workflows/qodana_code_quality.yml) 做静态扫描但需 `QODANA_TOKEN`，缺 token 时失败不代表代码有问题（非硬门禁）；覆盖率门禁**四模块为硬阻断**（2026-12-04 复核修正）：根 pom 的 `jacoco.minimum.line-coverage = 0.00` 只是**未覆盖模块的兜底值**，其上行注释即写明「各模块按现有测试基线设置行覆盖率下限，子模块覆盖此属性；避免形式化的 100% 门禁」，实际生效值由 [family-tree-application/pom.xml:19](../family-tree-application/pom.xml#L19) 等四个模块 pom 覆盖为 `0.7574` / `0.4406` / `0.1167` / `0.0612`，`family-tree-web` 无覆盖项故继承 `0.00` 只报告。**本台账 2026-12-02 版曾把该项写成「阈值 0.00 = 门禁形同虚设」**，根因是取证命令 `grep -n "minimum.line-coverage" pom.xml` 只查根 pom（见 §8 同处命令已修正），已在 AGENTS.md §0.1 / A11 / G2 / 清单 34 / 机判表末行与本项同步更正。
- **处置**：引入 `spotless:check`（先只格式化新增，`ratchetFrom` 存量不动，避免全量 churn）。覆盖率阈值上调**已部分完成**（2026-12-04 复核）：0.40 → 0.55 → 0.70 阶梯在 application（`0.7574`）与 domain（`0.4406`）两模块提前越级达成，剩余缺口在 common（`0.0612`）与 web（无覆盖项）；后续每步单独提交，且须注意四阈值当前是**零余量棘轮**（等于当次实测值，见 AGENTS.md A11），功能 PR 不得顺手改。
- **验收**：CI 出现 `spotless:check` 且首绿；pom 中各模块阈值呈上升趋势（application / domain 已达成，非待办）。
- **状态（2026-12-02 复核）**：**部分闭环**——`mysql-integration` 与 `image-smoke` 两个 job 由 #514 上线，其余仍缺。原证据把 CI 写成「两 job」且缺覆盖率/静态检查的真实表述，AGENTS.md 的 G2 一节已改为按 ci.yml 实测三 job + `release.yml` + Qodana + CodeRabbit 如实登记（含「本仓库未配置 Checkstyle / Spotless / PMD，格式类红线靠评审而非门禁拦截」），**文档侧的假门禁声明已消除**；`spotless:check` 与阈值上调仍是待办的构建配置变更（Wave 4，需单独提交 + 审批）。**2026-12-04 再修**：本轮 Wave 0 的「假门禁已消除」结论本身含一处失真——六处文档把覆盖率写成「阈值 `0.00`、只报告不阻断」，实为四模块硬阻断；已按上条证据更正，属本项内部的取证口径修订，不新增待办。
- **门禁可信度取证（2026-12-02 补记，属本项 Wave 4 待办）**：`build-and-test`（H2 全量测试）在 12-01 两次推送 `12006ba`（run #94）与 `d1260d0`（run #95）上均为 **failure**，并因 `needs:` 把 `MySQL 8 集成测试` / `镜像 smoke` 连带置为 **skipped**——即「三 job 全绿」的硬门禁当时处于红态，而 skipped 会让只看 job 数量的读法误判为通过。12-02 的 `cb30c5a`（run #96）三个 job 全部 **success**（`H2 全量测试与覆盖率` / `MySQL 8 集成测试` / `镜像 smoke`），且 `git diff --stat d1260d0 cb30c5a -- '*.java' '*.js' '*.html' '*.css' '*.sql' 'pom.xml' '**/pom.xml' 'family-tree-*/src/**'` **输出为空**：两次 CI 结论不同但代码完全一致，故 12-01 的红**不是提交内容造成**，属环境或时间侧的非确定性。曾怀疑日期敏感用例，本机取证推翻——`BirthdayReminderDomainServiceTest`（`LocalDate.now().plusDays(k).minusYears(m)` 相对构造，断言自洽）在默认时钟与 `-DargLine="-Duser.timezone=Pacific/Kiritimati"`（UTC+14，跨日/跨年边界）下均 **Tests run: 7, Failures: 0, Errors: 0** / `BUILD SUCCESS`，并用 `-DargLine="-XX:ThisFlagDoesNotExist=1"` 反证该参数确实进入 fork JVM（`Unrecognized VM option` → rc=1），实验非空转。**根因未定**：GitHub Actions 日志需认证（本机无 `gh` 与 token），匿名 API 只能拿到 `annotations` 的 `Process completed with exit code 1`，无法指认失败用例。因此本项**不得**写成"已确认的日期敏感 flake"，只登记为"main 曾两次红、同码复跑为绿、成因未定"。可执行的收敛动作（并入 G17 处置）：① 失败时把 surefire 报告作为 artifact 上传（`if: failure()`），使无 token 也能事后定位首个失败用例；② 门禁判定改为读 workflow run 的 conclusion 而非 job 数量，避免 skipped 冒充通过。

### G18 WebSocket 选型说明缺失

- **依据**：红线 #15（优先 SSE；用 WS 须写明理由、退化方案、超时/重连策略）。
- **证据**：项目实时通道为 WebSocket（[family-tree-web/.../websocket](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket)，留言/通知推送），无对应选型说明文档；握手鉴权与 origin 收紧已实现（历史改动 #61）。
- **处置**：在 [architecture-decisions.md](architecture-decisions.md) 增补一节：为何需要双向（留言已读/在线态）而非 SSE、心跳与重连退避、鉴权失败降级、与 `session:write` 闸门的关系。
- **验收**：红线 #15 要求的四项（理由/退化/超时/重连）在该节均可指到代码位置。
- **状态（2026-12-02 复核）**：**已闭环**，但结论与「处置」预设不同——[ADR-007](architecture-decisions.md) 并未把存量通道论证为「需要双向」，而是如实记为**剖面允许的历史形态**（理由段反而说明该事件流用 SSE 更划算），并把双向性留给升级触发条件。四项可指到位置：① 选型理由 = ADR-007 理由段；② 退化方案 = ADR-007 风险 1「前端 60s 轮询是当前唯一兜底」（`message-carousel.js`）；③ 超时 = 前端无心跳、服务端 [WebSocketConfig.java:30-35](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebSocketConfig.java#L30-L35) 未配容器级空闲超时，鉴权失败在握手中拒绝（[FamilyWebSocketHandshakeInterceptor.java:55-72](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketHandshakeInterceptor.java#L55-L72)：同源 → 会话 → 未认证 → `familyId`）；④ 重连 = [websocket.js:20-23](../family-tree-web/src/main/resources/static/js/ft/websocket.js#L20-L23) `RECONNECT_INTERVAL = 5000` / `MAX_RECONNECT = 10`，`:128` 达上限后停止、`:132-137` `clearTimeout` + 定时器重连、`:59` 连上即清零。**已如实登记的实现缺陷**（非文档缺口，属 Wave 4 代码项）：固定 5s 间隔无指数退避与抖动，10 次后静默放弃不再尝试，无应用层心跳。原「处置」中「与 `session:write` 闸门的关系」一项经查不成立：写闸门两个过滤器只注册在 `/api/*`（[WebMvcConfig.java:96-112](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L96-L112)），且握手本身是 GET（[SessionWriteGateFilter.java:65-68](../family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/SessionWriteGateFilter.java#L65-L68) 直接放行），`/ws/family` 不经该闸门，故无需说明。

### G19 domain 层外部依赖偏重

- **依据**：红线 #13 / D3「不依赖基础设施、仅依赖 JDK 与公共组件」。
- **证据**：[family-tree-domain/pom.xml](../family-tree-domain/pom.xml) 5 项依赖含 `spring-boot-starter`（传递 spring-core/context + logback）、`jackson-databind`、`lombok`；15 个 `domain/service` 类带 `@Service`（**D3 明确允许**）；8 个 domain 文件 import `org.slf4j`；1 个 domain 文件 import `common.dto`（违反「Gateway 参数与返回值不得出现 DTO」）。
- **处置**：`spring-boot-starter` 收窄为 `spring-context`；`jackson-databind` 若仅 GEDCOM/JSON 序列化使用则移到 infra 或抽 `Gateway`；消除 domain 对 `common.dto` 的唯一引用。
- **验收**：domain 无 web/logging 后端传递依赖；`grep -r "common.dto" family-tree-domain/src/main` 归零。
- **状态（2026-12-02 复核）**：**未开工**（Wave 4）。复跑把证据精确化：domain pom 依赖 5 项（`family-tree-common` / `spring-boot-starter` / `tools.jackson.core:jackson-databind` / `lombok`(provided) / `spring-boot-starter-test`(test)），其中 **Jackson 是 Boot 4 的 Jackson 3 包名** `tools.jackson.core`，`com.fasterxml.jackson` 在 domain 命中 **0**（原证据只写 `jackson-databind` 未区分两套包名，见 [known-version-pitfalls.md](known-version-pitfalls.md)）；该依赖仅 [VersionControlDomainService.java](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/service/VersionControlDomainService.java) 1 个文件 2 处 import 使用（版本对比 JSON 解析，非原证据猜测的 GEDCOM），pom 内已有注释说明用途。`spring-boot-starter` 与 15 个 `@Service`/`@Component`（复跑仍 15）属 [ADR-004](architecture-decisions.md) 明许的装配例外，故收窄为 `spring-context` 是**可选优化而非红线违反**；`org.slf4j` 命中 8 个文件仍属红线 #5 的 `@Slf4j` 形态问题（EX-20261202-002 已包级登记）。真正需修的只有 1 处：[FamilyTreeDomainService.java:3-4](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/service/FamilyTreeDomainService.java#L3-L4) 直引 `common.dto.NodeDetailVO` / `TreeNodeVO`——AGENTS.md D2 已写明「domain 依赖 common 时禁止 `common.dto`」护栏，新代码不再新增同类引用；该文件与调用点的解耦属签名改动（把 VO 构建移到 app 层），随 Wave 4 一并做。

### G20 Gateway 实现类后缀

- **依据**：A1.4「实现类用 `Impl` 后缀」；正例 `CacheGatewayImpl` 实现 `CacheGateway`。
- **证据（2026-12-04 整改前）**：`domain.gateway` 侧端口共 2 个（`SmsGateway`、`AiChatGateway`），`infrastructure` 侧实现 **4 个**，其中 **3 个缺 `Impl` 后缀**：`AliyunSmsGateway.java`、`LoggingSmsGateway.java`、`DisabledAiChatGateway.java`（`ai` 包，AI 未配置时的空实现）；仅 `SpringAiChatGatewayImpl` 合规。
- **处置**：改为 `AliyunSmsGatewayImpl` / `LoggingSmsGatewayImpl` / `DisabledAiChatGatewayImpl`（Spring 按类型注入，改名影响构造点与少量测试引用，属低风险重命名）。
- **验收**：`grep -rnE "class [A-Za-z]*Gateway( |\{|$)" family-tree-infrastructure/src/main --include='*.java'` **命中归零**（该模式只匹配「类名以 Gateway 结尾」的实现，整改前命中 3 处；`SpringAiChatGatewayImpl` 因后缀不在命中集内）。
- **状态（2026-12-04 闭环）**：**已整改**，三个类以 `git mv` 改名后替换类内标识，测试同步改名（`DisabledAiChatGatewayTest` → `DisabledAiChatGatewayImplTest`、`LoggingSmsGatewayTest` → `LoggingSmsGatewayImplTest`）。验收命令实测命中 **0**；`grep -rn --include='*.java' 'implements .*Gateway' family-tree-infrastructure/src/main` 输出 4 行且全部以 `Impl` 结尾（见 §8）。**代码侧无调用点改动**：三处均以端口类型（`SmsGateway` / `AiChatGateway`）构造器注入，`grep -rln` 确认 `src/main` 无任何按实现类名的引用，故本项属纯命名重命名、不改变装配条件与运行时行为。文档侧连带改写 [coding-guideline.md](coding-guideline.md) §1.4「存量偏差」条（转为已整改）与 :282、[security-guideline.md](security-guideline.md) §7/§12、[rag-domain-guideline.md](rag-domain-guideline.md) 顶部、本台账 G08 / G25 / G28 的类名锚点，以及 `deploy/ecs/docker-compose.yml:137` 与 `deploy/ecs/.env.example:57` 的注释类名。
- **历史计数说明**：2026-12-02 复核时计数由 2 纠正为 **3**——原证据只列了 `SmsGateway` 的两个实现，漏掉 `DisabledAiChatGateway`（同样 `implements AiChatGateway` 且无 `Impl` 后缀），命令改为按 `implements *Gateway` 全量枚举后得到 4 个实现 / 3 个不合规。

### G21 单行超 120 字符

- **依据**：红线 #3 / A3（2026-12-03 起明确按 **Unicode 码点**度量，非字节）。
- **证据**：**13 个文件、20 行**超过 120 **字符**（无 tab、无 CRLF，缩进与编码合规；2026-12-04 随 G14 参数项整改复跑，原 14/21）。分模块：infrastructure 4/5、application 5/10、web 4/5，common 与 domain 均 0。
- **⚠ 旧口径作废**：2026-12-02 本节登记的「91 文件 / 263 行」出自 `grep -rcE ".{121,}"`——BSD / macOS 的 `grep` 按**字节**匹配，中文 1 字符 = 3 字节，故同一批代码被虚报约 12 倍。该命令已列入禁用清单（AGENTS.md「清单校验方式」同表），旧数字仅作历史留痕，不得再用于整改排期。
- **处置**：随改动清理，或由 G17 的 `spotless` 一次性格式化并设 120 列换行。
- **验收**：§8「G21 行长」命令块（Python 按码点）归零或被 `.editorconfig` / 格式化器接管。
- **状态（2026-12-03 复核，2026-12-04 随 G14 参数项与 G06 末批复跑）**：**未开工**（Wave 4）。字符口径 12/18 与 AGENTS.md 红线 #3、A3、机判表三处同源同值（G14 整改顺带换行消掉 `OperationLogApplicationService` 的 126 字符日志行，故 21 → 20；G06 末批删掉 `AuthController.me` 的两处 `data.put("data…Enabled", …)` 超长行，故 20 → 18）；剩余 18 行落点（`AuthController`:311/312 两行已随末批删除）：`AccountCrossFamilyLinkEventListener`:59、`AiApplicationService`:119/123/153/158/244/255、`FamilyMessageApplicationService`:110、`AdminGraphApplicationService`:444、`FamilyOfferingApplicationService`:104、`HistoryRepositoryImpl`:71、`PlatformInspectionRepositoryImpl`:78/85、`PlatformInspectionMapper`:353、`RelationHistoryMapper`:24、`FamilyWebSocketBroadcaster`:36、`FamilyStatusInterceptor`:62、`LoginInterceptor`:20。该项的实际处置依赖 G17 引入 `spotless`（`ratchetFrom` 存量不动），否则只能随功能改动逐行清理，不构成独立提交。原「91 / 263」在 Wave 2 复跑当时按那条字节命令确实可复现，**可复现 ≠ 口径正确**，属本清单第 4 处自我修正。

### G27 覆盖率门禁表述失真 + 零余量棘轮（文档真源缺陷）

- **依据**：AGENTS.md §0.1 真源优先级（「依赖版本以根 `pom.xml` 为准」）与 A11 / G2；§0.1 尾注「任一处计数变更须同步四处」。
- **证据**（2026-12-04）：`grep -n "minimum.line-coverage" pom.xml family-tree-*/pom.xml` 输出 5 个文件——根 `0.00`（其上行注释即写明「各模块按现有测试基线设置行覆盖率下限，子模块覆盖此属性；避免形式化的 100% 门禁」）+ application `0.7574`、domain `0.4406`、infrastructure `0.1167`、common `0.0612`；`family-tree-web` 无覆盖项故继承根值。`coverage-check` 执行绑定在 `verify`（[pom.xml:163-182](../pom.xml#L163)），以现存 `target/jacoco.exec` 实跑四模块均返回 `All coverage checks have been met` / `BUILD SUCCESS`，证明门禁生效。按 `jacoco.csv` 实算余量：common `45/735 = 0.0612`（**余量 +0.0000**）、domain `884/2006 = 0.4407`（+0.0001）、application `3950/5195 = 0.7603`（+0.0029）、infrastructure `353/2441 = 0.1446`（+0.0279）。
- **影响**：两层。① **文档层**：AGENTS.md 六处 + [tech-stack.md](tech-stack.md) + [testing-guideline.md](testing-guideline.md) + 本台账 G17/§8 一律写「阈值 `0.00`、只上传不阻断、达标是趋势而非门禁」，AI 生成代码据此可合法地在 common / domain / application 新增未覆盖行，结果本地 `verify` 直接红——属规范主动误导。② **构建层**：零余量棘轮使这三个模块**任何**未配测的新增行（甚至重构后行数变化）都会失败 CI。
- **处置**：文档侧已全部改为真值（AGENTS.md §0.1 计数取证句 + A11 三条 + G2 表 `build-and-test` 行 + 清单 34 + 机判表末行 + 附录 A 新增 2026-12-04 决策行；分册侧 tech-stack 第 28 行、testing-guideline §7 整节重写并把取证命令加上 `family-tree-*/pom.xml`；本台账 G17 证据/处置/验收/状态四段 + §2 索引 + §8 命令同步）。构建侧**不在本轮动**：若要把棘轮松开，须按 Part F 单独提交阈值下调或引入 `coverage-ratchet` 类工具，属构建配置变更。
- **验收**：`grep -n "minimum.line-coverage" pom.xml family-tree-*/pom.xml` 与**带数值的六处正文**——AGENTS.md §0.1 取证句、A11、G2 表 `build-and-test` 行、机判表末行、[tech-stack.md](tech-stack.md) 第 28 行、[testing-guideline.md](testing-guideline.md) §7——**逐值相同**（2026-12-04 实测一致），另 AGENTS.md 清单 34 引用 A11 口径、附录 A「覆盖率门禁表述（2026-12-04 修正）」决策行同值留痕；`grep -rn '不阻断\|形同虚设\|趋势而非' AGENTS.md docs/*.md` 的命中**只允许**出现在两类语境——① 描述 `family-tree-web` 继承根兜底值故只报告，② 本项与 G17 / 附录 A 对"原表述失真"的历史留痕；不得再有任何一处以现在时态声称四模块门禁不生效。
- **状态（2026-12-04 复核）**：**已闭环（文档部分）**，残余为构建配置项（并入 G17 Wave 4）。**假设待证**：本项很可能即台账 G17 悬置的「同码两红、成因未定」的答案——阈值 2026-11-30 随 `c4c1a33` 上线，run #89 绿；仅有的两次红（#94 `12006ba`、#95 `d1260d0`）均在其后，#96 `cb30c5a` / #97 `32e68a7` 复跑为绿，与「零余量棘轮 + 分支覆盖差异」一致。**但这仍是假设而非结论**：无 GitHub token，拿不到 #94/#95 的 surefire 报告，无法指认失败步骤究竟是 `jacoco:check` 还是测试本身。要证伪/坐实，须先做 G17 处置①（`if: failure()` 上传 surefire 与 `jacoco` 报告 artifact）。

### G28 domain 端口经 `Class<T>` 泛型逃逸回传 VO（D3 / D7）

- **依据**：D3「Gateway 参数与返回值均为领域对象，严禁出现 DO 或 DTO」；D7「VO 只出现在 web 响应」；G12（契约落 `common`）与 G13（端口命名）。
- **证据**（2026-12-04）：[AiChatGateway.java:32](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/gateway/AiChatGateway.java#L32) 声明 `<T> T chatForEntity(String systemPrompt, String userPrompt, Class<T> targetType)`；[AiApplicationService.java:56](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/AiApplicationService.java#L56) 与 `:110` 两处传 `AiSmartEntryVO.class`，实现侧 [SpringAiChatGatewayImpl.java:53](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/ai/SpringAiChatGatewayImpl.java#L53) / [DisabledAiChatGatewayImpl.java:27](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/ai/DisabledAiChatGatewayImpl.java#L27) 用 Jackson 把 LLM 输出直接反序列化成该 VO。签名上 domain 没有 `import common.dto`，故 AGENTS.md 机判表的「domain 引 `common.dto`」命令与红线 #17 的返回值正则**都判不到**——这是规范盲区而非既有违规。
- **影响**：web 响应契约成为领域端口的序列化目标，改 VO 字段即改 LLM 解析行为，domain 端口的稳定性契约失效；与 G19（domain 引 `spring-boot-starter`）叠加会让 domain 层更难解耦。
- **处置**：让端口返回领域对象（如新增 `domain.entity.AiEntryDraft` 或用 `record` 值对象），由 app 层做 Entity → VO 转换；`Class<T>` 泛型可保留但约束 `T extends <领域标记接口>`，或改用 `AiChatResult` 显式类型。**不要在 domain 里 import 任何 `common.dto`**。
- **验收**：`grep -rn "AiSmartEntryVO" family-tree-domain/src/main family-tree-infrastructure/src/main` 归零；app 层转换处有单测断言字段映射。
- **状态（2026-12-04 登记）**：**未开工**，建议并入 Wave 4 与 G19 同项处理（两者都是 domain 纯净度）。改动跨 domain / infra / app 三模块，其中 domain（`+0.0001`）与 common 余量近零，**必须配套单测**。

---

## 5. P2 明细（已属规范允许，登记即可，不改代码）

> 本节原三条（G22–G24）为「规范明许、无动作」。2026-12-04 追加的 G29–G31 定为 P2（影响面小）但**各自带一个动作**（G29 / G30 属 Wave 3 小切口，G31 属 Wave 1′ 文档补条款），与本节标题不完全吻合——保留在 P2 是为按影响面而非按动作量分级，动作归属以 §9 排期为准。

### G22 存量 `create_time` / `update_time` 列

附录 A「时间字段命名（2026-11-30 修正）」明确把历史 `create_time` / `update_time` 定为**同义过渡字段**，属预期；仅要求新表用 `gmt_*`（见 G16 的机制部分）。

- **状态（2026-12-02 登记即止）**：**无动作**——AGENTS.md C1「存量表过渡口径」+ §0.3 审计字段行 + [ADR-006](architecture-decisions.md) 三处均已写明「禁止在功能 PR 中夹带批量改名，改名属破坏性迁移需点名授权」，本仓库实测 `create_time` 命中 **42 个迁移文件**（= 21 支脚本 × h2 / mysql 双方言，与 G16 同一口径，非 42 支）。

### G23 分页 `.last("LIMIT " + size + " OFFSET " + offset)`

D5 明文推荐「分页查询使用 `selectCount` + `selectList` + `LAST "LIMIT x OFFSET y"`」，且 H2 严格模式下 count 不得带 `ORDER BY`（[known-version-pitfalls.md](known-version-pitfalls.md)，原附录 B 已迁出）。实例见 [FamilyMemberRepositoryImpl.java:65](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/FamilyMemberRepositoryImpl.java#L65)、[HistoryRepositoryImpl.java:57](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/HistoryRepositoryImpl.java#L57)。

- **状态（2026-12-02 登记即止，但纠正两处原表述）**：
  - 规模已由模糊的「若干」改为精确计数：`.last("LIMIT` 共 **30 处**，其中 **16 处是数值拼接**（分布在 12 个 `*RepositoryImpl`），另 **14 处是字面量 `LIMIT 1`**（无变量，不构成拼接面）。
  - 红线 #6 合规成立：16 处的 `size` / `offset` 均为方法形参 `int`（如 [OperationLogRepositoryImpl.java:38-46](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/OperationLogRepositoryImpl.java#L38-L46)、[ForumRepositoryImpl.java:49-54](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/ForumRepositoryImpl.java#L49-L54)），请求字符串无法进入拼接，故**无注入面**。但原证据写「非请求直拼」不准确——`size` 确实源自 Controller 的 `@RequestParam int size`（web 侧 13 处 `size` 参数），只是经 `int` 转换。
  - **真实残余（2026-12-04 已闭环）**：C4 的允许边界还要求「`size` 受上限常量约束」，建档时只有 2 个应用服务满足（[PlatformAdminApplicationService.java:968](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/PlatformAdminApplicationService.java#L968) `Math.min(size, MAX_PAGE_SIZE)`、[CrossFamilyLinkProposalApplicationService.java:957-958](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/CrossFamilyLinkProposalApplicationService.java#L957-L958) `> MAX_PAGE_SIZE` 直接拒绝）。12-04 按 `(page - 1) * size` 口径复跑（命令见 §8）把原「等未夹紧」的模糊表述精确化：**完全无上限的是 3 个方法**（`ForumApplicationService.listTopics`、`OperationLogApplicationService.listLogs`、`FamilyMessageApplicationService.listMessages`），后果是 `?size=1000000` 可拉全表；另有 **3 处有界但用行内字面量 `100` / `20`**（[FamilyController.java:95-100](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyController.java#L95-L100)、[VersionControlApplicationService.java:97-100](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/VersionControlApplicationService.java#L97-L100) 与 `:187-190`），属红线 #2 魔法值而非 C4 违规，不并入本批。
  - **修复落点与口径选择**：三个无上限方法各补 `private static final int MAX_PAGE_SIZE = 100`，`size` 夹到 `1..100`、`page` 下限夹到 1（修复前 `page=0` 会算出负 `offset` 并原样拼进 `OFFSET`），回显给前端的 `page` / `size` 取归一值而非入参原值。采「夹紧」不采「400 拒绝」，因前端翻页对越界参数的期望是继续出数据，且平台侧 `PlatformAdmin` 已是夹紧口径。配套单测 **7 个**：`OperationLogApplicationServiceTest`（新建，4 用例：上限夹紧 / 越界归一 / 空白过滤词归 null / 空结果不发查询）、`ForumApplicationServiceTest`（补 2 用例）、`FamilyMessageApplicationServiceTest`（补 1 用例）。

### G24 集成测试类字段 `@Autowired`

红线 #1 面向生产 Bean；8 个 `family-tree-web/src/test/.../integration/*Test.java` 的字段注入属测试装配惯例，已在 G1 路径③一次性登记。

- **状态（2026-12-02 已闭环）**：[EX-20261202-003](exceptions/EX-20261202-003.yml) 按 `scope: family-tree-web → web.integration 测试类` 登记 **8 个文件 / 30 处**字段 `@Autowired`，并写明「红线 #1 只约束 `src/main`」；复跑 `grep -rln --include='*.java' '@Autowired' family-tree-*/src/main` 仍 **0 命中**，即生产代码无同类形态。记录 `expiry: 2027-06-30`，`status` 与 `reviewer` 于 **2026-12-04 由莫道统一签字**转为 `approved`（`reviewer: 莫道 / 审批人 / 2026-12-04`），G08 / G09 同批；`expiry` 前不改命中数则无需重审，复审 Issue 待到期前 30 天创建。

### G29 `domain.entity` 包内的值对象与贫血实体

- **依据**：清单 27（实体是否通过业务方法修改状态、是否贫血）、清单 28 / D3（值对象不可变并在类注释标注）、A5（`equals` / `hashCode` 成对覆写）。
- **实测证据**（2026-12-04）：`family-tree-domain/.../domain/entity` 共 **36 个文件**，其中 **3 个是 `public final class` 值对象**（`InspectionFinding` / `InspectionQuota` / `InspectionSample`，字段全 `final`、无 id）→ 真实体 **33 个**。
  - **equals 覆盖**：33 个实体**全部**覆写 `equals` / `hashCode`（合规）。缺 `equals` 的只有 2 个**值对象**（`InspectionFinding` / `InspectionQuota`），而 `InspectionSample` 已按业务字段实现——即同包三个值对象的比较语义不一致。`Inspection*` 由 `DataInspectionApplicationService` 与 `PlatformInspectionRepository` 作为返回值传递，若上层按 `equals` 比对巡检结果会得到恒不等。
  - **贫血面**：**11 个**实体除 getter / setter / `equals` 外无任何业务方法：`CrossFamilyLinkProposalEvent`、`CrossFamilyLinkProposalVote`、`FamilySnapshot`、`Menu`、`NodeHistory`、`Notification`、`OperationLog`、`PhotoTag`、`RelationHistory`、`Role`、`RoleMenu`。其余 22 个均带 `validateXxx()` / 状态判定方法（如 `FamilyNode.validateForCreate`、`CrossFamilyLinkProposal.requireReviewable`）。
- **影响**：贫血 11 项**全部**是纯链接表、审计/历史表或字典表（`role_menu`、`operation_log`、`node_history`、`photo_tag`…），字段即数据、无领域不变量——按红线语义判"贫血"会诱导写出无意义的 `validateXxx()`。值对象侧的真实问题是**语义不一致**而非缺注解。
- **处置动作**：① 给 `InspectionFinding` / `InspectionQuota` 补按值 `equals` / `hashCode`（与 `InspectionSample` 对齐）；② 在类注释标注"值对象"（清单 28 要求）；③ 三个 `Inspection*` 值对象迁到 `domain.entity` 下的明确位置或在 D3 注明"实体包含值对象"这一现状口径；④ **不建议**为 11 个贫血实体补业务方法——若要动，须先在 AGENTS.md D3 写清"哪些表形态豁免"，否则清单第 27 项对任何纯链接实体永远判违规。
- **验收标准**：`for f in family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity/*.java; do grep -q 'public boolean equals' "$f" \|\| echo "$f"; done` 仅剩 0 行；三个 `Inspection*` 类注释含"值对象"。
- **状态（2026-12-04 闭环）**：**已整改**。动作 ①② 落地：`InspectionFinding` 按 `total` + `samples` 比对、`InspectionQuota` 按两个上限比对，均补 `hashCode` 并在类注释标注「值对象」（`InspectionSample` 原本就有按值实现，补齐后同包三个值对象语义一致）。验收命令实测 `domain.entity` 下缺 `equals` 的文件 **0 个**、类注释含「值对象」 **3/3**。动作 ③ 未做——迁移包位置会牵动 30+ import，而 D3 已允许实体包容值对象，只在类注释写口径；动作 ④ 按正文结论**不**为 11 个贫血实体造 `validateXxx()`。回归：[InspectionValueObjectTest.java](../family-tree-domain/src/test/java/com/mouhin/family/tree/domain/entity/InspectionValueObjectTest.java) 5 用例（同值相等、`hashCode` 一致、自反、跨类型不等、`empty()` 与零值等值）。**门禁联动实证**：domain 阈值 `0.4406` 原余量仅 `+0.0001`，新增的 equals / hashCode 行若不被测试覆盖即直接让 `./mvnw verify` 失败；补齐单测后 domain 覆盖率 **0.4407 → 0.4545**（`918/2020`），本项把余量扩到 `+0.0139`——即"值对象补齐须自带单测"是硬前提而非可选项。

### G30 监听器事务传播口径不齐（D8）

- **依据**：D8「监听器内的写操作须明确自身事务传播，不得隐式依赖外层事务」；红线 #14。
- **实测证据**（2026-12-04）：`family-tree-application/.../application/listener` 共 **6 个**监听器，其中 5 个使用 `@TransactionalEventListener`（合计 **23** 处，含 `AFTER_COMMIT` 语义），仅 [FamilyStatisticsEventListener.java:69/87/105](../family-tree-application/src/main/java/com/mouhin/family/tree/application/listener/FamilyStatisticsEventListener.java#L69) 三处为**裸** `@EventListener`（默认在发布者事务内同步执行），其内部先 `countByFamilyId` 查询再写 Redis 统计缓存。
- **影响**：发布者事务尚未提交时，监听器读到的事务内快照可能被回滚，而 Redis 缓存已按该值写入 → 缓存与库不一致（无 DB 写，故不污染落库数据）。属可用性风险而非一致性红线。
- **处置动作**：统一改为 `@TransactionalEventListener(phase = AFTER_COMMIT)` 并把缓存写法收敛为"提交后失效 + 懒加载重建"（避免依赖未提交读）；若刻意保留事务内计数，须在类注释写明理由与回滚兜底。
- **验收标准**：`grep -rn '^\s*@EventListener' family-tree-application/src/main/java/com/mouhin/family/tree/application/listener` 归零；新增用例断言"发布者事务回滚后统计缓存未被改写"。
- **状态（2026-12-04 闭环）**：**已整改**。三处裸 `@EventListener` 改为 `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)`，类注释写明理由与前提：发布方 [FamilyApplicationService.java:152](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyApplicationService.java#L152)（`createFamily`）、**:237**（`joinFamily`）与 [FamilyNodeApplicationService.java:240](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyNodeApplicationService.java#L240)（`createNode`）**全部**位于 `@Transactional(rollbackFor = Exception.class)` 用例内，已逐一核对，故不开 `fallbackExecution`（开了等于把"无事务发布"这一异常形态静默兜回原缺陷）。处置动作的后半段（缓存改「提交后失效 + 懒加载重建」）**未做**——`AFTER_COMMIT` 已消除"读到未提交值再写缓存"的路径，再改写入方式属额外 churn，且缓存值仍由库内 `countByFamilyId` 现算。验收命令实测裸 `@EventListener` 命中 **3 → 0**。回归：[FamilyStatisticsEventListenerTest.java](../family-tree-application/src/test/java/com/mouhin/family/tree/application/listener/FamilyStatisticsEventListenerTest.java) 8 用例，其中 `statisticsHandlersDeclareAfterCommitPhase` 用反射断言三处**既无裸 `@EventListener`、且相位为 `AFTER_COMMIT`**（改回裸注解即失败），另含 Redis 故障时 `catch` 分支不吞计数器语义、缓存命中跳过仓储、miss 回填三条行为用例。**未构造真实回滚场景**：本模块测试全为 Mockito 纯单测，无 `@SpringBootTest` / `@Transactional` 先例，为一个缓存写入引入事务沙箱的成本高于收益；回滚时不写缓存由 `AFTER_COMMIT` 的框架语义保证，本仓库用注解断言守住不回退。与 [AGENTS.md](../AGENTS.md) 台账 G10 的 12-03 修正同源：**监听器形态在规范里没有机判口径**，只能靠评审；本项的机判口径只落在 §8 的 `grep '^\s*@EventListener'`，不进 AGENTS.md 机判表。

### G31 D6「Controller 统一包裹 `Result`」缺豁免条款（规范空洞）

- **依据**：D6 与红线 #17 只写"Controller 统一包裹 `Result`"，未给文件流 / 视图 / 探针等非 JSON 响应留豁免；[AGENTS.md](../AGENTS.md)「清单校验方式」表也无对应命令，导致该项既无法机判、又会误伤合理实现。
- **实测证据**（2026-12-04）：按「`public` 方法返回类型不以 `Result` 开头」统计（命令见 §8）得 **9** 处命中，逐一复核：
  - `MenuController:38` 返回 `ResponseEntity<Result<List<MenuVO>>>`——**本身合规**，被正则误判；
  - 其余 **8** 处为合理例外：视图名 2（[HomeController.java:30/45](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/HomeController.java#L30)）、图片 / 文件流 4（[PhotoController.java:155](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/PhotoController.java#L155)、[AvatarController.java:100](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/AvatarController.java#L100)、[InviteController.java:90](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/InviteController.java#L90) 二维码、[DataExportController.java:95](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/DataExportController.java#L95) 导出下载）、监控抓取文本 1（[PrometheusController.java:39](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/admin/PrometheusController.java#L39)，须为 Prometheus 文本格式）、短链重定向 1（[ShortLinkController.java:32](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/ShortLinkController.java#L32)）。
    - **行号复跑口径**：G31 建档当次记为 `PhotoController`:154 / `AvatarController`:104 / `InviteController`:94 / `DataExportController`:100；同日**台账 G06 第三批**在这四个文件删除无测试的 `Map` 组装行、收短方法体，使四处声明行上移为上表数值（`HomeController` / `PrometheusController` / `ShortLinkController` 未受影响）。命中总数仍为 **9**（8 例外 + 1 误判），同日**台账 G06 末批**改完 `AuthController` 后复跑仍为 **9**（该批只动返回类型 `Map → VO`，未新增或移除任何非 `Result` 声明），复跑命令见本节末 §8 的 G31 行。
  - **0 处**属"应当返回 `Result` 却返回裸对象"的真违规。
- **影响**：规范文本要求与仓库现实相反，且无登记口径——任何严格自检的 AI 都会在此处误改（例如把 `/actuator/prometheus` 文本包成 `Result`，直接破坏监控抓取）。
- **处置动作**：属 **Wave 1′ 文档项**，不改代码——在 AGENTS.md D6 补豁免条款（视图 / 文件流 / 监控文本 / 重定向四类，须在方法 Javadoc 标明豁免类型），并同步附录 A 决策行。**机判表不新增该行**：本轮先试写筛查命令再复跑否掉了它——按注解行 `grep -A2` 只得 2 处（漏掉 4 处 `ResponseEntity<?>` 与 2 处 `void`，因 `-A2` 窗口与多行签名错位），改用「方法签名 token 且返回类型不以 `Result` 开头」得 **9** 处，但其中 `MenuController:38` 的 `ResponseEntity<Result<List<MenuVO>>>` 属误判，剩余分类**不可机判**。机判表每加一行即同步"15 行 / 11 条"计数与 §0.1 取证日（决策当次为 15 行，2026-12-04 随 §5 G14 的参数计数行扩为 **16 行 / 11 条**，红线覆盖数不变）；为一行需要人工分类的结果付这个代价不划算，故筛查命令留在 §8。
- **验收标准**：AGENTS.md D6 出现「非 JSON 响应豁免」条（四类落点 + 现存量点名），附录 A 出现对应决策行，且筛查命令保留在本节 §8；**不要求**机判表新增行。复跑命令命中数应从 **9 降到 ≤8**（8 = 存量四类落点；若新增豁免端点须在 D6 追加点名）。
- **状态（2026-12-04 已闭环）**：D6 豁免条款已落地（AGENTS.md D6「非 JSON 响应豁免」条，实测 8 处按 视图 2 / 图片与文件流 4 / 监控抓取文本 1 / 重定向 1 归为四类，并写明"豁免只免 `Result` 包裹、不免红线 #17 的显式返回类型"）；附录 A 新增「Controller 返回类型豁免（2026-12-04 新增）」决策行；机判表**未新增**该行，理由已记在处置动作（命令换算法从 2 变 9、结果需人工分类，进机判表只制造假精度）。§2 索引与本节、AGENTS.md D6、附录 A 四处已同步。

---

## 6. 正面结论（无需动作，防误改）

| 检查点 | 实测 |
|---|---|
| SQL 注入面 | mapper XML 0 个；注解 SQL/`.last` 66 处；`${}` **0**；`SELECT *` **0** |
| DO 越层 | domain/app/web 引用 `*DO` 的文件 **0 个**；39 个 DO 全在 infrastructure |
| 反向依赖 | domain import infrastructure/application/web **0 处** |
| 并发与资源 | `Executors.new*` **0**、自建 `Thread` **0**、`ThreadLocal` **0**、`printStackTrace` **0** |
| 字段注入 | main 源码 `@Autowired` 字段 **0 处** |
| 事务边界 | app 层 **94 个** `@Transactional` 注解且**全部**显式 `rollbackFor`（2026-12-04 复跑，原 92 个），domain / infrastructure / common / web 均为 0（裸 grep 得 121 行 = app 94 + `@TransactionalEventListener` 26 + web Javadoc 文字 1，须排除后两项；整改前为 116 = 92 + 23 + 1）；LLM 相关 4 个 AI 方法无事务（红线 #14 合规） |
| 命名 | 39 个 `*DO`、56 个 `*VO`、**42** 个 `*DTO`（2026-12-04 随 G26 第二批新增 `MyNodeBindDTO`）、30+ 个 `*Enum`、6 个 `*Consts` 常量类；`xxxPOJO` 0 处 |
| 格式 | tab **0**、CRLF **0**；`@author` 覆盖 **536/536 = 100%**（2026-12-04 随 G06 四批复跑，整改前 505/505 → G11 增 `NotificationApplicationService` 到 506 → G26 第二批增 `MyNodeBindDTO` 到 507 → G14 参数项增 3 个契约类到 510 → G06 首批增 7 个只读 VO 到 517 → 第二批增 5 个只读 VO 到 522 → 第三批增 9 个只读 VO 到 531 → 末批增 5 个只读 VO 到 **536**，缺 `@author` 文件实测 0） |
| 数据层其它 | 表名无复数/无数字开头/无保留字（历史 `read` 已修）；float/double **0**、text **0**；`uk_`/`idx_` 命名：双方言各 80 条索引定义、160 条全合规（G16 取证） |
| 构建 | 版本集中在根 pom `<properties>` + `<dependencyManagement>`，子模块不指定版本，同族依赖统一变量 |

---

## 7. 建议执行顺序

> **已被 §9「Wave 0–4 优先级计划」取代**，此处只保留初稿口径供对照：原「四批」写作时 Wave 1 的例外登记（EX-20261202-001~003）与本轮 §8 口径复核尚未发生，且把「需点名授权的破坏性迁移」与「随功能 PR 的小切口改名」混在同一批。

1. 第一批（纯文档）：G01 → G02 → G03 → G04 → G05 → 现对应 §9 Wave 0。
2. 第二批（红线硬违反，随功能发版）：G07 → G06 按端点分批 → ~~G20~~ → G21 → 现对应 §9 Wave 3（G21 因依赖格式化器改列 Wave 4；G20 已于 2026-12-04 闭环）。
3. 第三批（机制与门禁）：G17 → G08/G09 → G18 → 现拆为 §9 Wave 1（登记）与 Wave 4（门禁）。
4. 第四批（增量口径，不重构存量）：G10/G11/G12/G13/G14/G15 写入分册并约束新代码 → 现对应 §9 Wave 1 收口 + Wave 3 残余。
5. 独立立项（需点名授权）：G16 六字段与逻辑删除改造 → 现对应 §9 Wave 4。

---

## 8. 复跑取证口径

本文所有计数在仓库根目录执行，且**已排除 `target/` 与 `backup/` 副本**；zsh 下 `--include=*.java` 必须加引号，否则 glob 中断会产生假阴性 0。

```bash
# 结构与命名（期望：507 / 30 / 0，507 为 2026-12-04 随 G26 第二批复跑值）
find family-tree-*/src/main -name '*.java' | wc -l
find family-tree-domain/src/main -name '*Repository.java' | wc -l
find . -name '*CmdExe.java' -o -name '*QryExe.java' | wc -l

# 分层口径（G10 / G11，期望：38 / 0 / 55（全 web 60）/ 真实 @Transactional 注解 = app 94 + web 0 / web 侧仓储注入 0）
find family-tree-application/src/main -name '*ApplicationService*.java' | wc -l
find family-tree-application/src/main -type d -name impl | wc -l
grep -rnE 'private final .*ApplicationService' family-tree-web/src/main/java/com/mouhin/family/tree/web/controller --include='*.java' | wc -l   # 去掉目录限定改判 family-tree-web/src/main 得 60
grep -rnE 'private final .*(Repository|Gateway) ' family-tree-web/src/main/java --include='*.java' | wc -l   # G11 验收：0（2026-12-04 整改前 2）
grep -rn --include='*.java' 'com\.mouhin\.family\.tree\.domain\.\(repository\|entity\)' family-tree-web/src/main | wc -l   # G11 残余 = G06 端点改造：整改前 9 行 / 4 文件 → G11 后 5 行 / 3 文件（全为 entity 直引）→ 2026-12-04 G06 首批后 **2 行 / 2 文件**（`PhotoController`:11、`TimelineController`:9，行号随 2026-12-04 G06 第三批新增 VO import 由 :8 下移）
grep -rn --include='*.java' '@Transactional' family-tree-*/src/main | grep -v TransactionalEventListener | grep -c 'family-tree-application'   # 94（2026-12-04 复跑；裸 grep 得 120，其中 26 行是 @TransactionalEventListener；整改前为 92 / 115 / 23）
grep -rn --include='*.java' '@Transactional' family-tree-*/src/main | grep -v TransactionalEventListener | grep -vc 'family-tree-application'   # 1（web 侧 Javadoc 文字，非注解）；注意不能写 '/family-tree-application/'，路径无前置斜杠会全不匹配 → 假得 93
# 显式 rollbackFor 覆盖率（期望 94 / 94，即无缺口；2026-12-04 前为 92 / 92）
grep -rn --include='*.java' '@Transactional' family-tree-application/src/main | grep -v TransactionalEventListener | grep -c 'rollbackFor'

# 红线（期望：弱类型端点 29 → 首批 22 → 第二批 15 → 第三批 6 → **2026-12-04 G06 末批后 0**、显式 LoggerFactory 68 文件、SQL 拼接 0；布尔 is 前缀字段原 2 处，2026-12-04 随 G07 闭环后为 0）
# 与 AGENTS.md「清单校验方式」机判表同源：该表命令改用 (Result|ResponseEntity)<(PageResult<)?(Map|Object) 并叠加 List<Map< 命中，
# 原报 32 = 本命令的 29 个端点声明 + 3 处方法内局部变量（TimelineController:89/:105、RelationPathController:129；`TimelineController` 两行原记 :96/:112，2026-12-04 随 G11 删行上移）；两者端点数一致，差异仅在是否计局部变量。**2026-12-04 各批复跑序列**（本命令 / 机判表）：首批 22 / 25、第二批 15 / 18（`Result<Map` 字面行数含辅助与局部声明，故与端点数不同口径）、第三批 6 / 6（3 处局部变量随改造下架）、末批 **0 / 0**。
grep -rnE "public +Result<(PageResult<)?Map|public +Result<Object" --include='*Controller.java' family-tree-*/src/main | wc -l
grep -rln --include='*.java' "LoggerFactory.getLogger" family-tree-*/src/main | wc -l
grep -rnE "private +(Boolean|boolean) +is[A-Z][A-Za-z0-9]*;" --include='*.java' family-tree-*/src/main
grep -rn --include='*.java' '\${' family-tree-*/src/main | grep -v '@Value' | wc -l
grep -rln --include='*.java' '@Autowired' family-tree-*/src/main | wc -l          # 0（测试侧见 EX-003）

# G14 参数个数（此命令是该指标唯一真源，亦为 AGENTS.md 机判表「≥6 参业务方法」行的命令出处）
# 期望（2026-12-04 参数项闭环后）：>=6 total=23 record=14 of=9 业务方法=0 | >=5 total=73 record=19 of=9 业务方法=45
# 整改前基线（2026-12-03）：>=6 total=43 record=11 of=9 业务方法=23 | >=5 total=89 record=13 of=9 业务方法=67
#   （43 = 23 业务方法 + 11 record 头 + 9 of() 工厂；闭环后 total 剩 23 = 14 record 头 + 9 of() 工厂，业务方法归零，
#    record 头 11 → 14 是整改新增的 OperationLogCmd / EventDraft / TreeContext 三个嵌套值对象）
find family-tree-*/src/main -name '*.java' -print0 | xargs -0 awk '
function nparams(sig,   i, c, depth, n) { sub(/^[^(]*\(/, "", sig); depth = 1; n = 0
  for (i = 1; i <= length(sig); i++) { c = substr(sig, i, 1)
    if (c == "(" || c == "<") depth++
    else if (c == ")" || c == ">") { depth--; if (depth == 0) break }
    else if (c == "," && depth == 1) n++ }
  return n + 1 }
/(public|protected|private)[[:space:]].*[[:space:]]+[A-Za-z_][A-Za-z0-9_]*\(/ {
  line = $0; sig = ""
  while (1) { sig = sig " " line; if (sig ~ /\)/) break; if ((getline line) <= 0) break }
  p = nparams(sig)
  if (p >= 6) { ge6++; if (index(sig, " record ") > 0) rec++
                else if (sig ~ /[[:space:]]of\(/) of++; else biz++ }
  if (p >= 5) { ge5++; if (index(sig, " record ") > 0) rec5++
                else if (sig ~ /[[:space:]]of\(/) of5++; else biz5++ } }
END { printf ">=6 total=%d record=%d of=%d 业务方法=%d | >=5 total=%d record=%d of=%d 业务方法=%d\n", ge6, rec, of, biz, ge5, rec5, of5, biz5 }'
# 两处必须保留的细节：① 用 getline 合并跨行签名（声明换行时分词否则漏计）；
# ② 排除词用 index(sig," record ") / 正则 [[:space:]]of\( ——macOS 自带 awk 不支持 \b，
#    写 \brecord\b 永不命中，会把 11 个 record 头 + 9 个 of() 工厂算成业务方法（虚高到 43）。

# G06 弱类型范围拆分（整改前基线：main 67 = controller 60 + websocket 3 + app 1 + domain 3；`Result<Map` 31 行 / 16 文件；app+domain 的 `public Map` 返回 12。2026-12-04 G06 首批后：main **54** = controller **50** + websocket 3 + domain **1** + app **0**；`Result<Map` **24 行 / 15 文件**；app+domain 的 `public Map` 返回 **7**。第二批后：main **40** = controller **36** + websocket 3 + domain 1 + app 0；`Result<Map` **17 行 / 10 文件**（17 行含 `AuthController:211` 私有辅助与 `TimelineController:116` 局部声明各 1 行）；**第三批后：main 16 = controller 12 + websocket 3 + domain 1 + app 0；`Result<Map` 7 行 / 1 文件（全为 `AuthController`，含 :211 私有辅助）；`public Map` 返回仍 7**；**末批后：main 4 = controller 0 + websocket 3 + domain 1 + app 0；`Result<Map` 0 行 / 0 文件；`public Map` 返回仍 7（即处置动作 ④⑤ 的残余）**）
grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java' | wc -l
grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java' | grep -c '/web/controller/'
grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java' | grep -v '/web/controller/' | grep -c '/web/websocket/'   # 7 处非 controller 中的 3 处（Broadcaster :44 :46 + HandshakeInterceptor :49），其余 4 处为 app 1 + domain 3
grep -rn "Result<Map" family-tree-web/src/main/java/com/mouhin/family/tree/web/controller --include='*.java' | wc -l
grep -rnE 'public +(static +)?Map(<[^>]*>)? +[a-zA-Z]' family-tree-application/src/main family-tree-domain/src/main --include='*.java' | wc -l

# G21 行长（期望：12 文件 / 18 行，2026-12-04 随 G06 末批复跑；原 2026-12-03 为 14/21、G14 参数项后 13/20；分模块 0/0、0/0、4/5、5/10、3/3 = common/domain/infrastructure/application/web）
# ⚠ 禁用 grep -rcE ".{121,}"：macOS 的 grep 按字节匹配，中文 1 字符 = 3 字节 → 同批代码虚报到 91 文件 / 263 行
find family-tree-*/src/main -name '*.java' | xargs python3 -c \
'import sys
R=[open(p,encoding="utf-8").read().splitlines() for p in sys.argv[1:]]
H=[sum(1 for l in r if len(l)>120) for r in R]
print("files=",sum(1 for h in H if h),"lines=",sum(H))'
for m in common domain infrastructure application web; do printf "%s " $m
  find family-tree-$m/src/main -name '*.java' | xargs python3 -c \
'import sys
R=[open(p,encoding="utf-8").read().splitlines() for p in sys.argv[1:]]
H=[sum(1 for l in r if len(l)>120) for r in R]
print("files=",sum(1 for h in H if h),"lines=",sum(H))'; done

# G14 方法体 >50 行（期望：23 个，输出 文件:行数；分布 application 14 / domain 7 / web 2）
# 签名正则须排除 ^    @ 注解行，否则 @GetMapping / @Value 会被当签名导致行号偏移、虚报到 26
find family-tree-*/src/main -name '*.java' | while read -r f; do
  awk -v F="$f" '
    /^    (public|protected|private)[A-Za-z0-9_<>, \[\]\.]* [A-Za-z0-9_]+\(/ { if (!s) s=NR }
    /^    \}$/ { if (s && NR-s+1>50) {print F":"NR-s+1}; s=0 }
  ' "$f"
done | sort

# 数据层（只看 src/main/resources，勿含 target/classes；$S 见上）
S=family-tree-web/src/main/resources/db/migration
# 审计列：必须锚定「列定义」而非裸词根，否则 creator_id / creator_name 会假命中 22 处（期望 0）
grep -rnE "^[[:space:]]*(gmt_create|gmt_modified|creator|modifier|is_deleted)[[:space:]]+(datetime|varchar|unsigned|tinyint)" $S | wc -l
grep -rl --include='*.sql' "create_time" $S | wc -l                                 # 42 个文件（= 21 支 × 双方言）
# ↑ 不能写成 `grep -rnc … | awk -F: '$3>0'`：-c 会压掉行号，输出只有「路径:计数」两段，$3 恒空 → 假阴性 0
# 索引定义（期望 h2 80 / mysql 80，全部 uk_/idx_ 前缀；必须含第四种 H2 写法）
for d in h2 mysql; do for pat in "CREATE (UNIQUE )?INDEX (IF NOT EXISTS )?[a-zA-Z0-9_]+" \
  "ADD (UNIQUE )?(INDEX|KEY) [a-zA-Z0-9_]+" "^[[:space:]]*(UNIQUE )?(KEY|INDEX) [a-zA-Z0-9_]+" \
  "CONSTRAINT [a-zA-Z0-9_]+ UNIQUE"; do
  grep -rhoE --include='*.sql' "$pat" $S/$d | awk '{ if ($1=="CONSTRAINT") print $2; else print $NF; }'; done \
  | grep -cE '^(uk_|idx_)'; done
# 分页拼接（期望 .last("LIMIT 共 30 = 变量拼接 16 + 字面量 LIMIT 1 共 14）
grep -rn --include='*.java' '\.last("LIMIT' family-tree-*/src/main | wc -l
grep -rn --include='*.java' '\.last("LIMIT [0-9]' family-tree-*/src/main | wc -l
# G23 残余（app 层 size 上限）：修复前无命名上限的方法 3 个 → 2026-12-04 夹紧后 0
grep -rn --include='*.java' 'int offset = (page - 1) \* size' family-tree-application/src/main | wc -l    # 6 → 3：余下 VersionControl×2（行内字面量 100/20）、FamilyApplicationService×1（由 FamilyController:95-100 夹紧）
grep -rn --include='*.java' 'int offset = (safePage - 1) \* safeSize' family-tree-application/src/main | wc -l  # 3 = Forum / OperationLog / FamilyMessage

# G20 网关实现后缀（期望：不合规 3 → 2026-12-04 改名后 0；全量实现 4 个均带 Impl）
grep -rnE "class [A-Za-z]*Gateway( |\{|$)" family-tree-infrastructure/src/main --include='*.java' | wc -l   # 3 → 0
grep -rn --include='*.java' 'implements .*Gateway' family-tree-infrastructure/src/main                       # 4 行，全部以 Impl 结尾

# G15 聚合根标注的证据核查（期望：标注数 4，且每个标注的从属实体端口无「按自身 ID」的读路径）
grep -rln '聚合根' family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity | wc -l   # 4（Family / User / FamilyEvent / CrossFamilyLinkProposal）
ls family-tree-domain/src/main/java/com/mouhin/family/tree/domain/repository | grep -ic signup                      # 0 = EventSignup 无独立端口，只在 FamilyEventRepository 内按活动维度读写（含 removeSignupById，仍在根端口内）
grep -nE '^\s+[A-Za-z][A-Za-z<>, ]* (find|list|count)[A-Za-z]*\(' family-tree-domain/src/main/java/com/mouhin/family/tree/domain/repository/CrossFamilyLinkProposal{Vote,Event}Repository.java   # 5+1 条查询全按 proposalId / proposalId+nodeId 定位，唯一的 listActiveByUserId 是「我投过的票」视图，非按自身 ID 取单条
grep -nE 'find(Reply|Tag)ById|removeReplyById' family-tree-domain/src/main/java/com/mouhin/family/tree/domain/repository/{Forum,FamilyPhoto}Repository.java # 反例（故 ForumTopic / FamilyPhoto 不标注）：Reply / Tag 可按自身 ID 绕父读写
grep -c 'boolean equals' family-tree-domain/src/main/java/com/mouhin/family/tree/domain/gedcom/Gedcom{Data,Family,Individual}.java   # 0/0/0：可变且未按值比较，故非 D3 值对象

# 构建与门禁（期望：三插件 0 命中；覆盖率阈值 = 根 0.00 兜底 + 四模块覆盖值）
grep -rniE "mapstruct|checkstyle|spotless" --include='pom.xml' .
grep -n "minimum.line-coverage" pom.xml family-tree-*/pom.xml   # 2026-12-04 修正：必须带 family-tree-*/pom.xml，只查根 pom 会漏掉模块覆盖而误判「门禁形同虚设」

# 2026-12-04 新登记项（G25–G31）取证
grep -rn --include='*.java' 'code={}' family-tree-infrastructure/src/main | wc -l                                        # G25：修复前 1（LoggingSmsGateway:27，类名现作 LoggingSmsGatewayImpl:29）→ 2026-12-04 整改后 **0**；回归断言见 LoggingSmsGatewayImplTest
grep -rn --include='*.java' '@RequestBody' family-tree-web/src/main/java/com/mouhin/family/tree/web/controller | wc -l   # G26：45 处 @RequestBody
grep -rn --include='*.java' '@RequestBody' family-tree-web/src/main/java/com/mouhin/family/tree/web/controller | grep -v '@Valid' | wc -l   # G26：修复前 18 处（静默失效 3 + 契约缺失 15 为建档口径，第二批订正为 **4 + 14**）→ 第一批后 15 → **第二批后 3**（残余见 §5 G26 第二批记录）
ls family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity | wc -l                                          # G29：36 个文件 = 33 实体 + 3 值对象（equals 覆盖率分母用 33）
grep -rn --include='*.java' 'public final class Inspection' family-tree-domain/src/main | wc -l                           # G29：3 个值对象
grep -rn '^\s*@EventListener' family-tree-application/src/main/java/com/mouhin/family/tree/application/listener | wc -l   # G30：修复前 3（FamilyStatisticsEventListener:69/87/105）→ 2026-12-04 改 AFTER_COMMIT 后 **0**
grep -rn --include='*.java' -E '^    public +[A-Za-z][^ (]* +[a-zA-Z0-9_]+\(' family-tree-web/src/main/java/com/mouhin/family/tree/web/controller | grep -vE 'public +Result' | wc -l   # G31：9 = 8 类合理例外 + 1 误判（MenuController:38 的 ResponseEntity<Result<…>>）
```

- G31 的命令有两个不可省的细节：① 正则要求「返回类型 token + 空格 + 方法名」，构造器 `public XxxController(...)` 因无返回类型而不匹配（去掉该约束则命中虚增到 45，即 36 个构造器全算进来）；② `ResponseEntity<Result<List<MenuVO>>>` 仍会被计入"非 `Result`"，故 **9** 中有 1 处属误判，剩余分类（视图 / 文件流 / 监控文本 / 重定向）不可机判，须逐条人工复核（见 §5 G31）。
- G26 的 18 处**不可直接当违规数**用：其中 14 处的 DTO 本身零约束，补 `@Valid` 不产生任何效果，须先补契约注解（另 4 处早带约束、属加即生效的静默失效型——第一批 3 处 + 第二批复核补判的 `EventSignupVO`，见 §3 G26 的两批处置与偏差 ④）。第二批后余 **3** 处同样不可当违规：2 处是 `FamilyRelationDTO` 创建/更新共用一套字段、需拆 DTO 才能声明必填，1 处（`AuthController`:366 的 `MyNodeBindDTO`）「空值即解绑」是合法分支、加约束反而打断前端解绑请求。
- G29 的三个 `Inspection*` 是值对象，缺 `equals` 不按 A5「实体未覆写」处置，按 §5 G29 的按值比较补齐（2026-12-04 已补齐，缺 `equals` 文件数归零）。
- G25 / G30 / G29 / G26 / G23 / G07 / G20 / G11 / G14 九项整改后（2026-12-04 全量 `./mvnw -o verify -B` rc=0，含 G20 改名后复跑、G11 落地后复跑、G26 第二批后复跑与 G14 参数项后复跑）的复跑口径：`grep -rn --include='*.java' 'code={}' family-tree-*/src/main` = 0、裸 `@EventListener` = 0、`for f in family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity/*.java; do grep -q 'public boolean equals' "$f" || echo "$f"; done` 输出为空、缺 `@Valid` 的 `@RequestBody` **= 3**（18 → 15 → 3，三处均为刻意残余，理由见 §5 G26 第二批记录）、`(page - 1) * size` 无上限形态 = 3（余下均为夹紧或行内字面量）、`class *Gateway` 无后缀实现 = 0（G20，4 个网关实现全部 `Impl` 结尾）、web 侧 `private final .*(Repository|Gateway)` = 0（G11）、§8「G14 参数个数」awk 的 `业务方法` = **0** 且 `>=6 total=23 record=14 of=9`（G14 参数项）；行长（§8 命令块 ①）与体量（命令块 ②）分别为 **13 文件 / 20 行**（原 14/21）与 **23 个方法**（原 23，未变）（本条为 **G14 参数项后**那次的快照；同日 G06 四批复跑后为 **12 文件 / 18 行** 与 **23 个方法**，覆盖率见 §5 G06 末批记录）。覆盖率以 **G14 参数项后**那次为准：四模块 `0.0638 / 0.4606 / 0.1617 / 0.7832`（余量 `+0.0026 / +0.0200 / +0.0450 / +0.0258`）均过阈，pom 阈值 `0.0612 / 0.4406 / 0.1167 / 0.7574` 全程未动；上一轮（G26 第二批后）为 `0.0625 / 0.4545 / 0.1610 / 0.7842`，**application 由 `0.7842` 回落到 `0.7832`**——纯封装让分母 +39、分子仅 +25，说明重构同样消耗余量（见 [testing-guideline.md](testing-guideline.md) §7）。测试数（G14 后）common 23 / domain 127 / infrastructure 50 / application 557 / web 237（跳过 5）；上一轮 common 21 / web 234。
- G26 第二批另有一条**框架事实**须随复跑记录：Spring Framework 7 下，`@Valid` 标注在裸 `List<XxxDTO>` 请求体参数上时，元素级约束由 `HandlerMethodValidator` 校验并抛 `HandlerMethodValidationException`，**不是** `MethodArgumentNotValidException`；[GlobalExceptionHandler](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/GlobalExceptionHandler.java) 原先只处理后两者，故元素校验失败会落进兜底分支返回 500。已补 `HandlerMethodValidationException` → 400 的处理条（三用例实证：修复前 500、修复后 400）。后续任何按集合体做声明式校验的端点都依赖这一条，不得删除。

- 参数计数不能用「逗号个数 + 1」的裸写法：`Map<String, Object>` 这类泛型内逗号会把 4 参方法算成 5 参，必须按括号/尖括号深度只数**顶层**逗号，这正是上面 awk 的作用。
- 也不能「grep 出一行再数逗号」：把本节 awk 的判定行改成 `&& $0 !~ /\)/` 即得**跨行声明**数量 = **206 处**（2026-12-02 复跑，与上方 awk 用同一 gate 正则）；单行版实测只得 `>=6参 0 / >=5参 17`，即多数命中直接漏计（该命令本轮已从本节删除）。
- 索引计数不能用 `grep -o "idx_\|uk_"`：该写法把注释与文件名头（`-- V35__idx_operation_log_family_time.sql`）一并计入，得到 167/165 的虚高子串数；也不能只匹配 `KEY|INDEX` 行首，H2 支的 `CONSTRAINT name UNIQUE` 会漏掉 3 条，得出「mysql 独有 3 个唯一索引」的假方言漂移。

---

## 9. Wave 0–4 优先级计划

> 本节取代 §7 初稿的「四批」排序：§7 写作时 Wave 1 的例外登记与本轮口径复核尚未发生，且初稿把「需点名授权的破坏性迁移」和「随功能 PR 的小切口改名」混在同一批。执行以本节为准，各项细节仍以 §3~§5 正文为真源，本节只排优先级与前置条件。

| 批次 | 内容 | 项 | 前置 / 门槛 | 状态（建档 2026-12-02，12-04 增量见各行标注） |
|---|---|---|---|---|
| **Wave 0** | 文档真源修正：把 AGENTS.md §0.1 与四份分册改写到与本仓库 pom / 目录一致 | G01 G02 G03 G04 G05；**2026-12-04 追加 G27**（覆盖率门禁真值，文档部分） | 纯 `docs/` 提交，不动代码 | **已闭环**（G05 保留文件 + 头部警示，移出仓库需点名授权；G27 的文档侧六处已改完，构建侧阈值调整仍留 G17 / Wave 4） |
| **Wave 1** | 例外登记与架构决策落地：把存量形态写进台账与 ADR，而不是留在「待整改」 | G08 G09 G24（EX-20261202-001~003）、G10 G12（§0.3 剖面）、G13（ADR-003）、G18（ADR-007）、G22 G23（登记即止） | 三份 EX 记录需负责人签字 | **已闭环**（2026-12-04）：`EX-001/002/003` 经莫道统一签字转 `status: approved`（`reviewer: 莫道 / 审批人 / 2026-12-04`，`expiry: 2027-06-30` 不变）；批准范围仅覆盖登记时的命中数（34 / 68 / 8 个文件 30 处），**计数上升即超出批准范围须重新签字**，AGENTS.md G1 与本节 §2 索引 / §4 / §5 正文同步 |
| **Wave 1′** | 2026-12-04 追加的纯规范条款补齐（不动代码，与 Wave 1 同为"把现状写进规范"） | **G31**（D6 补非 JSON 响应豁免四类落点；筛查命令留 §8，**不入机判表**——需人工分类，理由见 §5 G31）；G25 的分册↔台账接线（[security-guideline.md](security-guideline.md) §12 缺口 3/3a 早已写明，却未进本台账，本次已补登） | 只改 [AGENTS.md](../AGENTS.md) D6 与本台账，不动代码、不动机判表 | **已闭环（2026-12-04）**：G31 的 D6 条款 + §2 索引 + §5 正文三处同步；G25 接线完成，其**代码整改**已于同日随 Wave 3 闭环 |
| **Wave 2** | 台账口径自校验：每条计数配一条可复跑命令，纠正不可复现的数字 | G07 验收正则加 `;`、G14 awk 固化（43→23）、G16 索引改「定义数」口径（80/80）、G20 计数 2→3；**12-03 追加四项**：G21 行长改字符口径（91/263→14/21）、G10 事务计数排除 `@TransactionalEventListener`（115→92）、G14 体量项转可复跑口径（32 估算→23 实测）、G06 端点口径与 AGENTS.md 机判表对齐（该机判命令补 `(PageResult<)?`，31/28 → 32/29 与台账同为 29）；**2026-12-04 追加三项**：G27 六处逐值零漂移复核 + 取证命令根因修正（`grep "minimum.line-coverage"` 必须带 `family-tree-*/pom.xml`）、G26 命中拆分修正（"13 处缺 `@Valid`" → 静默失效 **3** + 契约缺失 **15**）、G29 统计分母修正（`domain.entity` 36 个**文件** → 33 个**实体** + 3 个值对象） | 只改本文件、§8 与 [AGENTS.md](../AGENTS.md) 机判表，不动代码 | **已闭环 + 2026-12-03 追加四项**（2026-12-02 复跑：505/30/0（2026-12-04 随 G11 增 1 个应用服务 → **506**/30/0，同日随 G26 第二批再增 1 个 DTO → **507**/30/0）、29/68/2/0/0、~~91/263~~、43→23、3、80/80、30=16+14、插件 0、~~阈值 0.00~~（2026-12-04 判为失真，见本行末⑤）当时均与正文一致；12-03 追加复核的四处修正：① 「91/263」可复现而**口径错**（字节 vs 字符），改判为 **14 文件 / 21 行**；② `@Transactional` 115/116 含 23 行 `@TransactionalEventListener` 假命中，真实注解 **92** 且全部显式 `rollbackFor`，原「23 处缺 rollbackFor」是假缺陷（2026-12-04 随 G30 / G11 复跑为裸 120/121 含 26 行、真实 **94**，`rollbackFor` 仍全覆盖，见 §5 G10）（[ADR-005](architecture-decisions.md) 残余项已清零）；③ 方法体 >50 行由「32 个估算」改为 §8 命令块 ② 实测 **23 个**；④ [AGENTS.md](../AGENTS.md) 机判表红线 #17 命令缺 `(PageResult<)?` 分支，报 31 = 28 端点 + 3 局部变量，与本台账 **29 端点** 表面冲突——补分支后两侧端点数同为 29、机判命中 32（差 3 处局部变量）。四处均已改为本文件与 AGENTS.md 同源同值；12-04 追加项中 G27 文档侧已闭环、G26 / G29 的计数已订正，余下复核须待 G25–G31 代码项开工时随做随跑） |
| **Wave 3** | 小切口代码整改，随功能 PR 分批，不单独开重构提交 | G07（2 处字段改名）、~~G06 版本对比批~~（`VersionControlController` 7 端点 + app/domain 5 处弱类型方法，2026-12-04 首批已闭环）、~~G06 创建类批~~（7 端点改具名 VO，2026-12-04 第二批已闭环）、~~G06 上传/计数/查询批~~（9 端点改具名 VO + 3 处局部变量下架，2026-12-04 第三批已闭环）、~~G06 登录态批~~（`AuthController` 6 端点 + 私有 `establishLoginSession`:211 改具名 VO，Controller 层红线 #17 命中归零，2026-12-04 末批已闭环）、~~G20~~（3 个类加 `Impl`，2026-12-04 已闭环）、~~G11 残余~~（2 处 web→domain 仓储直连，2026-12-04 已闭环）、~~G14 参数项~~（23 个业务方法封装 `Query`/`Cmd`，2026-12-04 已闭环；体量项 23 个方法留 Wave 4）、~~G15 残余~~（聚合根标识 4/36 补注释，2026-12-04 已闭环并推翻 36 分母）、**G23 残余**（无上限分页 3 个方法夹 `MAX_PAGE_SIZE`：Forum / OperationLog / FamilyMessage）；**2026-12-04 新登记项并入**：**G25**（验证码明文）、G26（第一批 3 处 + 第二批 12 处 `@Valid` / 9 个零约束 DTO 加约束 / `Map` 接参具名化 / 批量上限，残余 3 处刻意保留）、G29（2 个值对象补按值 `equals`）、G30（3 处裸 `@EventListener` 转 `@TransactionalEventListener`） | 每项须配套单测；G06 涉及响应结构需前端同步与回归电池对照，G23 残余只改越界参数口径（前端默认 `size=20`，夹紧不影响正常翻页）；G25/G29 落 infra / domain 两模块，受零余量硬门禁约束（修复前余量 G25 `+0.0279`、G29 `+0.0001`，故整改须自带覆盖；修复后实测 `+0.0300` / `+0.0139`）；G26 第二批落 **common**（新增 `MyNodeBindDTO` + `MAX_BATCH_SIZE`），而 common 阈值即 45/735 的**零余量**且本仓库无 `lombok.config`（Lombok 生成的 getter/setter 计入未覆盖行），故新增 `common.dto` 类**必须**配套 common 侧单测，否则 `./mvnw verify` 直接失败 | **已闭环（2026-12-04，按影响面升序执行）**：G06 四批后仅余处置动作 ④⑤（app/domain `public Map` 返回值与 websocket 载荷，归 Wave 4 提案）**G25 闭环**（`code={}` 归零 + `LoggingSmsGatewayImplTest` 断言原文码不入日志，测试类名随 G20 定稿）→ **G29 闭环**（2 个值对象补按值 `equals` / `hashCode` + 「值对象」标注，5 用例）→ **G30 闭环**（3 处裸 `@EventListener` 改 `AFTER_COMMIT`，8 用例含注解相位断言）→ **G26 第一批闭环**（3 处 `@Valid` + `FamilyNodeDTO` 去 `@NotBlank`，6 用例）→ **G23 残余闭环**（3 个无上限分页方法夹紧 + `page` 下限，7 用例）→ **G07 闭环**（`isNew` → `newlyAdded` 两处字段 + DO 侧 `@TableField("is_new")`，`TimelineEventConverterTest` 5 用例，JSON 键不变，机判 2 → 0）→ **G20 闭环**（3 个网关实现 `git mv` 加 `Impl` 后缀 + 同名测试类改名，验收命令命中 3 → 0；纯重命名，无调用点改动）。全量 `./mvnw -o verify -B` **通过**（G20 改名后复跑 rc=0，测试数与覆盖率与 G07 后逐项一致，印证纯重命名）：common 19 / domain 127 / infrastructure 50 / application 539 / web 220，跳过 5，四模块覆盖率 `0.0612 / 0.4545 / 0.1610 / 0.7739` 全部过阈。**G15 闭环**（不改签名、不新增标注：4 处聚合根注释补端口签名证据，`ForumTopic` / `FamilyMessage` / `FamilyPhoto` 经核查**不应**标注——其子实体有按自身 ID 的读路径；gedcom 三类由「实为值对象」纠正为「解析中间结构」）。**G11 闭环**（web 侧仓储注入归零：新建 `NotificationApplicationService` 承接通知分页与已读委派、`resolveVisibleRelationIds` 移入 `FamilyNodeVisibilityApplicationService`，Controller 不再直接注入 `NotificationRepository` / `FamilyRelationRepository`；分页顺带补齐 C4 的 `MAX_PAGE_SIZE` 夹紧与 count-first 短路）。G11 落地后全量 `./mvnw -o verify -B` 再次 **rc=0**：common 19 / domain 127 / infrastructure 50 / **application 549** / web 220，跳过 5，四模块覆盖率 `0.0612 / 0.4545 / 0.1610 / 0.7756` 全部过阈（application 余量 `+0.0165 → +0.0182`）。**G26 第二批闭环**（9 个 DTO 补契约注解、`Map<String, Long>` 换成具名 `MyNodeBindDTO`、批量 `List` 加 `MAX_BATCH_SIZE = 100` 上限、12 处 `@Valid` 落地，并修掉一处框架缺陷：Spring 7 对裸 `List<XxxDTO>` 的 `@Valid` 抛 `HandlerMethodValidationException` 而非 `MethodArgumentNotValidException`，`GlobalExceptionHandler` 缺该处理条使校验失败返回 500）：缺 `@Valid` 15 → **3**（余 3 处经复核属刻意保留，理由见 §5 G26 残余条目）；回归 `RequestBodyValidationTest` 6 → **20** 用例 + 新增 `FamilyGenerationApplicationServiceTest` 8 用例 + `MyNodeBindDTOTest` 2 用例。G26 第二批落地后全量 `./mvnw -o verify -B` 第三次 **rc=0**：**common 21** / domain 127 / infrastructure 50 / **application 557** / **web 234**，跳过 5，四模块覆盖率 `0.0625 / 0.4545 / 0.1610 / 0.7842` 全部过阈（common 余量 `+0.0000 → +0.0013`、application `+0.0182 → +0.0268`），pom 阈值全程未动。**G14 参数项闭环**（23 个 ≥6 参业务方法 → **0**，churn 最大故排在 Wave 3 末位）：取向为「能删则删 → 复用既有请求 DTO → 复用 `OperatorContextDTO` → 私有辅助结构用嵌套 `record` → 透传包装直接删」，落点覆盖 `CrossFamilyLinkProposal*`（`createProposal` 6→4、`saveEvent` 9→5、`publishAudit` 7→5）、`VersionControl*`（`rollbackNodeToVersion` 6→4、`recordNodeRollback` 6→3）、`Timeline*`（`upsertEvent` 9→2、`recordMarriageEvent` 6→4）、`OperationLogApplicationService.log` 8→1、`Family*`（`updateFamilyInfo` / `updateGenerationLayout` 各 6→3）、`FamilyNodeApplicationService.updateColor` 6→3、`AffinityFamilyApplicationService.unlinkNode` 6→4、`PlatformAdminApplicationService.publishFamilyOperation` 6→4、`GedcomApplicationService.doImport` 6→5；domain 侧参数对象内嵌（`TreeContext` / `VersionChange` / `NodeRollbackCmd` / `SnapshotMeta`），未把 `common.dto` 带进领域层。全量 `./mvnw -o -B verify` 第四次 **BUILD SUCCESS**：**common 23** / domain 127 / infrastructure 50 / application 557 / **web 237**，跳过 5，四模块实测覆盖率 `0.0638 / 0.4606 / 0.1617 / 0.7832` 全部过阈（application 余量 `+0.0268 → +0.0258`，因新增未配测的封装行吃掉少许余量；common `+0.0013 → +0.0026`、domain `+0.0139 → +0.0200`、infrastructure `+0.0443 → +0.0450`）。红线自证：方法体 >50 行仍 **23 个**，单行 >120 字符 14/21 → **13/20**。**G06 末批同日闭环**（`AuthController` 6 端点 + 私有 `establishLoginSession`:211 改具名 VO；L 级但实测**零前端改动**——wire 键全保留，仅「缺键」变「null」，前端一律真值判断，详见 §5 G06 末批记录）：机判表与台账验收命令同日双双归零（29 → 22 → 15 → 6 → **0**），`Map<String, Object>` main 16 → **4**，单行 >120 字符 13/20 → **12/18**。全量 `./mvnw -o -B verify` 第五次 **BUILD SUCCESS**：common 23 / domain 129 / infrastructure 50 / application 564 / **web 239**（新增 `AuthResponseWireKeyTest` 2 例守护 `isSystemAdmin` 键名），跳过 5，四个门禁模块数值 `0.0638 / 0.4724 / 0.1617 / 0.7930` **第三次未动**（web 报告值 `1075/1848 → 1073/1832`）。**余下待做**：Wave 3 代码项已全部闭环；红线 #17 仅剩处置动作 ④（app/domain 7 处 `public Map` 返回值）与 ⑤（websocket 3 处 `Map<String, Object>` + 2 处 `Map.of(...)`），二者需动前端解析与轮询兜底，归 Wave 4 提案 |
| **Wave 4** | 门禁、依赖与破坏性改造：必须先有提案与授权 | G17（`spotless:check` + 覆盖率阈值 0.40→0.55→0.70，走 Part F 单独提交）、G21（**21 行**超长（字符口径），实际处置依赖 G17）、G14 体量项（**23 个**方法体 >50 行，§8 命令块 ② 可复跑，引 Checkstyle 后才转门禁验收）、G19（domain pom 去 `spring-boot-starter` / `jackson-databind`，含 `common.dto` 1 个文件解耦）、G18 实现缺陷（重连固定 5s 间隔、无退避与抖动、10 次后静默停止、无应用层心跳）、**G16**（新表六字段实例化 + 存量表改造）、G05 文件移除 | G16 属破坏性迁移、G17 属构建配置变更、任何文件删除——**均需点名授权**；G19 前先确认 `@Service` 装配例外（ADR-004）不受影响 | **未开工** |

- **不排期的项**：G10 / G12 / G22 / G23 主体属剖面收口或登记即止，只在触发 §0.3 升级条件（第二消费方、第二接入协议、批量逻辑删除启用）时才动。
- **批次推进的硬约束**：Wave 3 与 Wave 4 的每次代码改动都须先用 §8 命令复跑对应指标，改后复跑得**下降**才算闭环；台账状态列同步改，并更新 §2 索引行的「实测规模」，避免正文与索引再次漂移。
