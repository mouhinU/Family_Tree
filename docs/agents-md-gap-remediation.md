# AGENTS.md 规范差异与整改清单

> 依据：根目录 [AGENTS.md](../AGENTS.md)（COLA 基线 + 17 条红线 + Part A~G）。
> 取证方式：只读静态审计（grep / find / awk 计数），未改动任何代码或配置。
> 取证日期：2026-12-01（CST）。基线代码 = 提交 `12006ba`，生产镜像 = `family-tree:v102-local`。
> **复核日期：2026-12-02**（Wave 0–1 已闭环后重跑全部计数）。相关分册：[architecture-decisions.md](architecture-decisions.md) · [tech-stack.md](tech-stack.md) · [coding-guideline.md](coding-guideline.md) · [security-guideline.md](security-guideline.md) · [data-and-migration-guideline.md](data-and-migration-guideline.md) · [testing-guideline.md](testing-guideline.md) · [code-review-checklist.md](code-review-checklist.md) · [known-version-pitfalls.md](known-version-pitfalls.md) · [exceptions/](exceptions/)
> 状态口径：**已闭环** = 处置动作已落地且可复跑取证；**剖面收口** = AGENTS.md §0.3 把该项降级为「目标态 / 条件性升级」，现状即合规、新代码受分册约束；**部分收口 / 部分闭环** = 多项合一项的标题中至少一半已落地，残余单列（G11 收口「接口+impl」半项、G15 收口后缀要求、G17 消除假门禁声明，各自残余见正文）；**登记即止 / 无动作** = 规范明许的存量形态，仅登记不改造；**未开工** = 缺口仍在，见 §9 排期。
> 维护：`@author Family-Tree` · 建档日期 2026-12-01 · 复核更新 2026-12-02

---

## 1. 结论摘要

- **代码工程质量与规范高度重合**：零 SQL 字符串注入面（`${}` 0 处、`SELECT *` 0 处）、零 DO 越层、零字段 `@Autowired`（main 源码）、零 `Executors` 工厂、零 `ThreadLocal`、零 `printStackTrace`、零 tab 缩进、零 CRLF、`@author` 覆盖 505/505。
- **差异集中在两处**：
 1. **架构术语与形态**（adapter/client 物理模块、Gateway 命名、CmdExe/QryExe、接口+impl 分包）——项目走「DDD 五模块 + Repository」路线，属规范 A1.7 明许的兼容形态，但 client 契约层与用例执行器确实缺位。**2026-12-02 已由 AGENTS.md §0.3 单体剖面收口**（G10–G13）。
 2. **规范文档自身失真**——`docs/` 分册描述的是**另一个项目**（`knowledge-*` 模块、Spring Boot 3.4、Milvus/LangChain4j/MinIO/MapStruct），而 AGENTS.md 把这些分册指定为架构与依赖的「权威真源」。**这是本清单优先级最高的一批问题**：任何严格遵循规范的 AI 生成代码都会引用本仓库不存在的模块与依赖。**已于 2026-12-02 全部重写为实测真源（G01–G05 闭环）**。
- **红线的实质违反只有两条**：#17 弱类型返回值（29 个 Controller 端点方法，2026-12-02 复核对齐：原 28 处口径漏了 1 个 `Result<PageResult<Map<…>>>`）、#7 布尔属性 `is` 前缀（2 处字段，复核仍 2 处；同形态正则的 28 命中里 26 处是私有方法名，不属违规）；其余为「需走例外登记而未登记」型偏差（#5 日志、#12 转换器、#3 行宽、#4 方法长度/参数），其中 **#5 / #12 / 测试侧 #1 已于 2026-12-02 登记为 `docs/exceptions/EX-20261202-001~003`**（G08 / G09 / G24），#3 行宽与 #4 方法体量仍未处理（G14 / G21）。

### 合规度概览

| 维度 | 合规 | 部分合规 | 不合规 | 主要缺口编号 |
|---|---|---|---|---|
| 架构分层（Part D） | 依赖方向、DO 隔离、domain 无反向依赖 | 模块术语、契约层、用例执行器 | client 层缺失 | G10–G13 |
| 编码红线（Part A） | #1 #2 #6 #8 #9 #10 #11 #14 #16 | #3 #4 #5 #7 #12 #13 #15 | #17 | G06 G07 G08 G09 G14 G18 G19 G21 |
| 数据层（Part C） | 索引命名、类型选择、表名 | 时间字段命名 | 六字段缺 3 个 | G16 G22 |
| 命名与分包（A1） | DO/DTO/VO/Enum/常量类 | Query 对象、Impl 后缀 | *ValueObject 缺失 | G15 G20 |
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
| G06 | P0 | 弱类型返回值：`Result<Map<String,Object>>` 等 | 红线 #17 / A4 | 29 个 Controller 端点方法 + app 12 处 | L | **未开工**（Wave 3）：复核修正为 29 处（补 `Result<PageResult<Map<…>>>`），`Map<String, Object>` main 共 67 处 / controller 目录 60 处 |
| G07 | P0 | POJO 布尔属性带 `is` 前缀 | 红线 #7 / A1.3 | 2 处（domain + infra 各 1） | S | **未开工**（Wave 3）：验收正则已修正为行尾 `;` 限定字段，命中仍 2 处 |
| G08 | P1 | 层边界转换器全为手写 `final` 类且未登记例外 | 红线 #12 / D5 | 34 个 Converter / MapStruct 0 处 | M | **已闭环**：[EX-20261202-001](exceptions/EX-20261202-001.yml) 包级登记 34 个（`status: draft` 待签字） |
| G09 | P1 | 日志未用 `@Slf4j`（Lombok 已引入却 0 处使用） | 红线 #5 / A10 | 68 文件 / `@Slf4j` 0 | M | **已闭环**：[EX-20261202-002](exceptions/EX-20261202-002.yml) 登记 68 文件；新类起用 `@Slf4j` |
| G10 | P1 | 用例执行器 `CmdExe` / `QryExe` 未落地 | D4 / A1.7 | 0 个 | L（增量执行） | **剖面收口**（§0.3）：现状即合规，出现 >8 协作者才拆；分册已写入口径 |
| G11 | P1 | app 层无接口 + `service.impl` 分包，adapter 注入具体类 | D4/D6 / A1.4 | `service/impl` 目录 0 个（app 层 37 个类直接暴露，见 G10）/ `web/controller` 注入具体类 54 处（全 web 59）/ 2 处跨层注入仓储 | M（增量执行） | **部分收口**（D4 降为 SHOULD，不为凑分层造空接口）；残余 = `NotificationController:27`、`TimelineController:43` 直连 `Repository`，违反 D2 方向（Wave 3） |
| G12 | P1 | 缺 client 契约层，VO/DTO 全部落在 common | D1/D7 | 56 个 VO + 41 个 DTO 在 `common/dto` | L（增量执行） | **剖面收口**（§0.3 / ADR-001）：出现第二消费方时抽模块 |
| G13 | P1 | Repository 与 Gateway 命名并存，需一次性决策 | A1.7 / 红线 #13 | 30 组 Repository vs 2 个 Gateway | S（决策） | **已闭环（决策）**：ADR-003 定「数据库 `Repository` / 外部服务 `Gateway`」唯一口径 |
| G14 | P1 | 方法参数 >5、方法体 >50 行 | 红线 #4 | ≥6 参 43 命中（含 record/工厂 20）→ **23 个业务方法**；≥5 参 89→67；>50 行 32 个（估算） | M | **未开工**（Wave 3 参数项 / Wave 4 体量项）：计数脚本已固化到 §8，无静态检查器拦截 |
| G15 | P1 | 值对象未带 `ValueObject` 后缀、聚合根未显式标识 | D3 / A1.7 / 清单 32 | 独立值对象文件 **0**、内嵌 `record` 2；聚合根 4 标于 36 实体 | M | **部分闭环**（Wave 3 补注释）：D3 已取消后缀强制（识别标准改「无 ID / 按值比较 / 不可变」）；残余=聚合根标识待补（现 4 个已标） |
| G16 | P1 | 表必备六字段缺 `creator` / `modifier` / `is_deleted`；新表未用 `gmt_*` | C1 / 附录 A | 34 张表 / 94 个迁移文件（47 支 × 双方言）审计列 **0 命中**；索引命名 160 条定义全合规 | XL（含破坏性迁移） | **未开工**（Wave 4，**需点名授权**）：仅「下一张新表」起约束 |
| G17 | P1 | CI 缺 `checkstyle:check` / `spotless:check`，覆盖率门禁形同虚设 | G2 / A11 | 3 个 job、2 类插件缺失、阈值 0.00 | S | **部分闭环**（Wave 4 补门禁）：`mysql-integration` + `image-smoke` 已上线（#514）；静态检查与阈值仍缺；AGENTS.md G2 已改为如实描述现状 |
| G18 | P1 | WebSocket 通道缺选型说明（理由/退化/超时重连） | 红线 #15 | 1 个通道目录（`/ws/family`） | S | **已闭环**：理由/风险/触发条件在 ADR-007，超时与重连四项指到代码行；固定间隔等实现缺陷转 Wave 4 |
| G19 | P1 | domain 层引入 `spring-boot-starter` 与 `jackson-databind` | 红线 #13 / D3 | domain pom 5 项依赖中 3 项偏重 | M | **未开工**（Wave 4）：`common.dto` 引用复核仍 1 个文件（`FamilyTreeDomainService` 2 个 import） |
| G20 | P1 | Gateway 实现类未带 `Impl` 后缀 | A1.4 | **3 个类**缺后缀（共 4 个实现） | S | **未开工**（Wave 3）：`AliyunSmsGateway` / `LoggingSmsGateway` / `DisabledAiChatGateway` |
| G21 | P1 | 单行超 120 字符 | 红线 #3 / A3 | 91 文件 / 263 行 | S | **未开工**（Wave 4）：复核仍 91 文件 / 263 行 |
| G22 | P2 | 存量 `create_time` / `update_time` 列沿用 | 附录 A 同义过渡字段 | 42 个迁移文件（21 支 × 双方言）命中 | 无动作 | **登记即止**：§0.3 与 C1 已写明冻结口径，改名属破坏性迁移 |
| G23 | P2 | 分页 `.last("LIMIT " + size + " OFFSET " + offset)` 数值拼接 | D5 指定写法 | `.last("LIMIT` 30 处 = 16 处变量拼接 + 14 处字面量 | 无动作 | **登记即止**：C4 已给出允许边界；**残余**——2 个 AppService 未夹 `MAX_PAGE_SIZE` 上限，列 §9 Wave 3 |
| G24 | P2 | 集成测试类使用字段 `@Autowired` | 红线 #1（测试侧） | 8 个测试文件 / 30 处 | 无动作 | **已闭环**：[EX-20261202-003](exceptions/EX-20261202-003.yml) 登记（`src/main` 命中 0）；收尾项 = 该 EX 签字属 §9 Wave 1 |
| **合计** | — | **24 项**（P0 7 / P1 14 / P2 3）：**已闭环 / 剖面收口 / 登记即止 14 项**（G01–G05、G08–G10、G12、G13、G18、G22–G24），**部分闭环 3 项**（G11 跨层注入、G15 聚合根标识、G17 门禁），**未开工 7 项**（G06、G07、G14、G16、G19–G21） | — | — | — | — |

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
- **实测证据**（41 个 Controller；`web/controller` 目录下 mapping 注解 201 处，扣掉 37 处类级 `@RequestMapping` 得 **164 个端点方法**；156 个 `public … Result<…>` 方法中具名契约为 **127 个**，其余 29 个弱类型）：
 - Controller 层 **29 个 public 端点方法**返回弱类型（`Result<Map<…>>` 28 个 + `Result<PageResult<Map<String, Object>>>` 1 个 [TimelineController.java:64](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/TimelineController.java#L64)）；`Result<Map` 字面在 controller 目录共 31 行 / 16 个文件（另含 `AuthController.java:211` 私有 `establishLoginSession` 与 1 处局部变量行）：
 - [VersionControlController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/VersionControlController.java) 7 处（`:48` `:75` `:104` `:122` `:144` `:172` `:251`）
 - [FamilyNodeController.java:51](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyNodeController.java#L51)、[FamilyController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyController.java) `:45` `:118`、[ForumController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/ForumController.java) `:62` `:122`、[BiographyController.java:37](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/BiographyController.java#L37)、[EventController.java:48](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/EventController.java#L48)、[PrivateMessageController.java:76](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/PrivateMessageController.java#L76) 等
 - app/domain 层 12 处 `Map` 返回，含 [VersionControlApplicationService.java](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/VersionControlApplicationService.java) `:213` `:246` `:429`
 - `Map<String, Object>` 在 main 源码共 **67 处**，按目录拆分为 `web/controller` **60 处** + 其余 **7 处**（[security-guideline.md §12](security-guideline.md) 登记的「60 处」即 controller 目录口径，两处非冲突而是范围不同）
 - 其余 7 处的构成（2026-12-02 复跑）：`web/websocket` **3**（[FamilyWebSocketBroadcaster.java:44](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketBroadcaster.java#L44) `:46` 的推送载荷方法参数与消息体 + [FamilyWebSocketHandshakeInterceptor.java:49](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketHandshakeInterceptor.java#L49)）、app **1**、domain **3**（`VersionControlDomainService` `:405` `:423` `:431`）；Broadcaster 内还有 **2** 处 `Map.of(...)` 实参（`:36` `:41`）——[ADR-007](architecture-decisions.md) 记录的「弱类型载荷」风险即指此处，其「整改方向已入整改清单」的指向即本条；虽不在红线 #17 的 Controller / 层间返回值射程内，但同样是前端要解析的对外契约
- **影响**：契约不可读、编译期无法校验字段、前端与后端字段名靠口头约定（历史上已发生过「通知中心 `list` vs `records`」类故障）。
- **处置动作**（按端点分批，不与发版混做）：
 1. 版本对比 `Map<String, Object[]>` → `VersionDiffVO { List<FieldDiffVO> diffs }`；
 2. 创建类端点 `{ id, name }` → `NodeCreateResultVO` / `FamilyCreateResultVO` / `SnapshotCreateResultVO`；
 3. 计数类 `countUnread` → `UnreadCountVO`；上传 → `UploadResultVO`；时间线分页 → `TimelineEventVO` 替换 `PageResult<Map<…>>`；
 4. 同步改 app 层签名与前端调用点（注意 `FT.api` 包装层实测 137 处/21 文件，改动前需按缓存版本号四页联动）；
 5. WebSocket 推送载荷改具名事件对象（`FamilyWebSocketBroadcaster` 的 2 处 `Map<String, Object>` + 2 处 `Map.of(...)` 实参，见 §8 口径）并同步前端解析与 60s 轮询兜底。
- **验收标准**：`grep -rnE "public +Result<(PageResult<)?Map|public +Result<Object" family-tree-*/src/main --include='*Controller.java'` 归零（当前 29）；`grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java'` 由 67 显著下降且剩余项均有 G1 登记（含 `web/controller` 60 与其余 7 的分项计数）；回归电池相关断言通过。
- **状态（2026-12-02 复核）**：**未开工**（Wave 3）。复核把端点口径由 28 修正为 **29**——原口径只匹配 `public Result<Map`，漏掉 `Result<PageResult<Map<String, Object>>>` 这种「外层具名、元素弱类型」形态（正是红线 #17 明文禁止的 `List<Map<…>>` 同族），验收命令已加 `(PageResult<)?` 分支；`--include` 参数须加引号，否则 zsh 直接 `no matches found` 得到假 0。

### G07 POJO 布尔属性 `is` 前缀（红线 #7 实质违反）

- **规范依据**：红线 #7；A1.3。
- **实测证据**：`private Boolean isNew;` 2 处——[TimelineEvent.java:34](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity/TimelineEvent.java#L34)、[TimelineEventDO.java:72](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/entity/TimelineEventDO.java#L72)。
- **影响**：框架按 getter 推导属性名时 `isNew` → `new`，序列化字段名与前端约定易错位（规范原文即为此坑）。
- **处置动作**：改名 `recent`（或 `newFlag`），在 `TimelineEventConverter` 中完成 DO 列 ↔ 属性映射；若数据库列名为 `is_new` 则保留列名（红线 #7 要求「数据库用 `is_`、映射层处理」）。
- **验收标准**：`grep -rnE "private +(Boolean|boolean) +is[A-Z][A-Za-z0-9]*;" --include='*.java' family-tree-*/src/main` 归零；前端时间线渲染不回归。
- **状态（2026-12-02 复核）**：**未开工**（Wave 3），原验收命令存在口径缺陷已修正。原文正则以 `is[A-Z]` 收尾且未加行尾 `;`，会把 `private boolean isPhotoVisible()` 这类**私有方法声明**一并算成违规：实测该形态 **28 处命中，其中仅 2 处是字段**（`TimelineEvent.java:34`、`TimelineEventDO.java:72`），其余 **26 处为私有方法声明**（`isExpired` / `isSafeMethod` 等，红线 #7 不约束方法名）。加 `;` 限定字段后命中恰为证据里的 2 处，命令与证据现已一致。

---

## 4. P1 明细（建议改 / 增量演进）

### G08 层边界转换器：MapStruct 缺席且无例外登记

- **依据**：红线 #12；D5；附录 A「层间转换」决策；清单第 22 项。
- **证据**：[family-tree-infrastructure/.../converter](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter) 34 个 `*Converter` 全为 `public final class` + `static toDomain/toDO/toDomainList`（样例 [PrivateMessageConverter.java:16](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter/PrivateMessageConverter.java#L16)）；`mapstruct` 在 6 个 pom 中 **0 命中**；代码内「例外登记」Javadoc **0 处**。
- **处置**：择一并沉淀到 [docs/exceptions/](exceptions/)——(a) 引入 MapStruct 1.6.x + `lombok-mapstruct-binding`，新转换器用 `@Mapper`，存量分批迁；(b) 维持手写，按 G1 格式为每个类补 `例外登记（红线 #12）` Javadoc 理由（推荐：实体含派生/条件字段，手写可控）。
- **验收**：`grep -rc "例外登记" family-tree-infrastructure/src/main` = 34，或 pom 出现 mapstruct 且 CI 生成 `XxxConverterImpl`。
- **状态（2026-12-02 已闭环）**：选 (b) 形态，按 G1 第 3 种路径做**包级**登记 [docs/exceptions/EX-20261202-001.yml](exceptions/EX-20261202-001.yml)（`scope: infrastructure.converter`，计数 34，与 `ls` 实测一致），未在 34 个类里各写一段 Javadoc；AGENTS.md D5 同步写明「MapStruct 尚未引入，不得凭空使用 `@Mapper`」。登记条目仍为 `status: draft`，待负责人签字。

### G09 日志实现全线偏离红线 #5

- **依据**：红线 #5（优先 `@Slf4j`）；附录 A「日志方案」决策（允许 `LoggerFactory` 但须 PR 说明）。
- **证据**：main 源码 `LoggerFactory.getLogger` **68 处 / 68 文件**（含 `domain/service` 8 个类、`web/config/GlobalExceptionHandler`、`web/security/*Aspect`、`infrastructure/sms/AliyunSmsGateway`、`infrastructure/ai/SpringAiChatGatewayImpl`）；`@Slf4j` **0 处**；Lombok 已在 common/web pom 引入且 domain pom 亦含 lombok。
- **处置**：因属全站一致风格，建议按 G1 做**一次整体例外登记**（而非逐文件改造），或选新代码起用 `@Slf4j`、存量随改动自然替换。
- **验收**：`docs/exceptions/` 有对应条目（含复审日期），或 `@Slf4j` 计数开始上升且新增文件不再出现 `LoggerFactory`。
- **状态（2026-12-02 已闭环）**：按整体登记路径落 [EX-20261202-002.yml](exceptions/EX-20261202-002.yml)（`scope: family-tree-*/src/main` 显式 `LoggerFactory` 形态，实测 68 文件，`expiry: 2027-06-30`，`status: draft` 待签字）；AGENTS.md 红线 #5 与附录 A 同步改为「新代码 `@Slf4j`，存量按 EX-002 登记、不做批量 churn」。原「`@Slf4j` 0 处」表述保留但已由「全线偏离」改为「存量形态 + 新代码收敛」。

### G10 用例执行器 `CmdExe` / `QryExe` 未落地

- **依据**：D4「Service 只做分发，用例编排落单一 `CmdExe`/`QryExe`」；清单第 30 项。
- **证据**：`*CmdExe.java` / `*QryExe.java` **0 个**；[family-tree-application/.../service](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service) **37 个** `*ApplicationService`（2026-12-02 `find family-tree-application/src/main -name '*ApplicationService*.java' | wc -l` 复跑，命令已固化到 §8）同时承担分发与编排，`@Transactional` 116 处（app 115 + web 1，domain / infrastructure 均 0）全部落在 Service 方法上。
- **处置**：不做存量重构；约定「新增写用例自 v1xx 起按 `XxxCmdExe` / `XxxQryExe` 落地，ApplicationService 仅分发」，并把该口径写入 [architecture-decisions.md](architecture-decisions.md)（G03 重写时一并落）。
- **验收**：路由表与分册写明启用边界；此后新增用例目录出现 `*CmdExe` 且有对应单测。
- **状态（2026-12-02 剖面收口）**：不再按「未落地」计缺——AGENTS.md §0.3 把 `CmdExe`/`QryExe` 定为**条件性升级**（触发条件：单用例方法 >8 个协作者或出现分支化用例），D4 明确「现存 0 个即合规，不得为凑分层新建」；`XxxApplicationService` 公开方法 = 事务单元的口径已写入 §0.3 表、D4/D8 与 ADR。原「约定自 v1xx 起新用例走 CmdExe」的处置随剖面作废。

### G11 app 层缺接口 + `service.impl` 分包

- **依据**：D4/D6「接口定义在 `app.service`，实现在 `app.service.impl`，adapter 注入接口类型」；A1.4。
- **证据**：`family-tree-application/src/main/**/service/impl` 目录 **0 个**（2026-12-02 复跑仍 0），即 app 层 **37 个** `*ApplicationService` 直接以类暴露（计数与命令见 G10）；**`web/controller` 目录**下 `private final …ApplicationService` 注入具体类 **54 处**（扩大到整个 `family-tree-web/src/main` 为 59 处，多出的 5 处在 websocket handler ×2、security aspect ×2、interceptor ×1——口径必须带目录，否则复跑差 5）；另有 **2 处 web 直接注入 domain 仓储**（跨层调用，属实）：[NotificationController.java:27](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/NotificationController.java#L27) 注入 `NotificationRepository`、[TimelineController.java:43](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/TimelineController.java#L43) 注入 `FamilyRelationRepository`。
- **处置**：为对外被 adapter 依赖的 Service 抽接口（可从高频 `FamilyNode` / `UserAuth` / `AdminGraph` 起步），存量不强制；同时消除 Controller 注入仓储的 2 处。
- **验收**：`find family-tree-application/src/main -type d -name impl` 非空；`grep -rnE "private final .*(Repository|Gateway)" family-tree-web/src/main/java --include='*.java'` 归零。
- **状态（2026-12-02 复核）**：**部分收口**。「接口 + `service.impl`」一项已由 AGENTS.md D4 降级为 SHOULD（现存形态即合规，不为凑分层造空接口）→ 该半项关闭；但 2 处 web→domain 仓储直连违反 D2 依赖方向（`web → application → domain`），AGENTS.md 未为其开例外，属**未开工**（Wave 3，改法是让 app 层暴露对应查询方法）。

### G12 client 契约层缺失，VO/DTO 全落 common

- **依据**：D1 依赖方向「client 被 adapter/app 依赖」；D7 模型分布表（DTO 在 client/app，VO 在 adapter/client）。
- **证据**：56 个 `*VO.java` 与 41 个 `*DTO.java` **全部**位于 [family-tree-common/.../dto](../family-tree-common/src/main/java/com/mouhin/family/tree/common/dto)；`family-tree-web` 下 `*VO.java` **0 个**；`*Query.java` / `*Cmd.java` 各 **0 个**。
- **处置**：短期在分册登记「common 承担 client 职责」为架构例外（common 被所有层依赖，方向上不违反 COLA 的无环约束）；中期新建 `family-tree-client` 承接对外契约，`common` 只留常量/枚举/异常/工具。
- **验收**：分册记录例外或新模块出现在 `<modules>`；domain 对 `common.dto` 的 import 归零（现 1 处，见 G19）。
- **状态（2026-12-02 剖面收口）**：短期处置已落地——AGENTS.md §0.3 把「独立 `family-tree-client` 模块」列为**目标态**、[ADR-001](architecture-decisions.md) 明确「契约由 `family-tree-common` 的 `dto` / `enums` / `result` 承担」，D1/D2/D7 表格同步该口径，D2 并给出「domain 依赖 common 时只允许 `constant`/`enums`/`exception`/`util`，禁止 `common.dto`」的护栏。抽独立模块属**升级触发条件**（出现第二个消费方：独立服务 / SDK / 开放 API 网关）驱动，非本轮动作；残余仅 G19 那 1 处 `common.dto` 直引。

### G13 Repository 与 Gateway 命名并存

- **依据**：A1.7「仓储接口统一以 Gateway 命名，兼容 `Repository` 历史写法」；红线 #13。
- **证据**：`domain/repository` 30 个 `*Repository` 接口 ↔ infra 30 个 `*RepositoryImpl`；`domain/gateway` 仅 `AiChatGateway`、`SmsGateway` 2 个端口，infra 侧 4 个实现（后缀问题见 G20）。app 层引用 Repository 达 906 处。
- **处置**：**明确决策而非放任混用**——建议保留 Repository 为存量口径，规定「外部服务类端口用 `Gateway`，数据库仓储沿用 `Repository`」写入分册，并在 A1.7 对应处加一条项目说明。
- **验收**：命名约定在 [architecture-decisions.md](architecture-decisions.md) 有唯一结论；新增数据库端口不再混用 Gateway 后缀。
- **状态（2026-12-02 已闭环）**：处置已落为正式决策——[ADR-003](architecture-decisions.md) 给出唯一口径「数据库端口 `Repository`/`RepositoryImpl`、外部服务端口 `Gateway`/`GatewayImpl`」，AGENTS.md §0.3 表、A1.7 尾注、D3、D5 四处同一表述且互相指回 ADR-003；§0.3 并追加「只能放宽命名与物理模块归属，不得放宽正确性红线」与「新代码沿用同表既有命名，不得同表两套并存」。复跑 `find` 两侧仍为 30/30，无新增混用。

### G14 方法参数与方法体长度

- **依据**：红线 #4（名 ≤50 字符、体目标 ≤50 行、参数 ≤5，>3 建议封装）。
- **证据**（2026-12-02 用 §8 固化的 awk 复跑全量 `src/main`）：**≥6 参声明 43 处**，其中 **20 处是 record 头（11）与其 `of()` 静态工厂（9）**（`domain/event` 9 个事件 + `AffinityFamilyDomainService` 内 2 个值对象 record，属数据载体而非业务方法），**真实需封装的业务方法 23 处**（application 16 / domain 6 / infrastructure 1；Top：`CrossFamilyLinkProposalApplicationService` `:132`(6) `:905`(9) `:921`(7)、`TimelineApplicationService` `:216`(9)、`OperationLogApplicationService` `:45`(8)、`VersionControl*` `:289` `:348` `:143`(6) `:302`(9) `:323`(9) `:391`(7)、`FamilyApplicationService` `:525` `:554`、`FamilyTreeDomainService.buildSubTree` `:217`(10)、`AffinityFamilyDomainService.addAffinityRow` `:174`(7)、`OperationLogRepositoryImpl.listByFilter` `:62`(7)）；**≥5 参 89 处，扣该档 22 个载体（record 头 **13** + `of()` 工厂 9，比 ≥6 档多出 2 个 5 参 record 头）后业务方法 67 处**（各扣减口径见 §8）。方法体 >50 行的 **32 个为启发式估算**，无 Checkstyle 时不可复跑核验（见 G17 / §8 尾注）。
- **处置**：23 个业务方法优先封装 `Query`/`Cmd`（与 G10/G12 的契约口径同批推进）；record 与 `of()` 工厂作为数据载体**不计违规**，若评审认为需收紧须在 AGENTS.md 红线 #4 明确 record 是否属射程；超长方法随功能改动拆分，不专门开重构提交。
- **验收**：§8 的参数计数脚本 `业务方法` 项降至 0；`*Query.java` / `*Cmd.java` 出现非零文件（现各 0 个）。
- **状态（2026-12-02 复核）**：**未开工**（Wave 3），但口径已修正三处：原「≥6 参 24 个 / ≥5 参 83 个」出自一段未入库的临时 awk，**无法复跑**；上一版台账写的「42 命中 − 20 载体 = 22 业务方法」同样不可复现——其排除正则用了 `\brecord\b`，而 macOS 自带 awk 不支持 `\b`，实为**未触发**；改用 `index(sig," record ")` 后复跑得 **43 命中 − 20 载体 = 23 业务方法**，本节与 §2 索引行、§8 命令三处已统一为该值。方法体量项因无门禁工具，保持「估算」标注，待 Wave 4 引 Checkstyle 后才转为可验收项。

### G15 值对象与聚合根标注缺失

- **依据**：D3「值对象不可变、后缀 `ValueObject`」「聚合根在类注释中显式标识」；清单第 28/32 项。
- **证据**：`*ValueObject.java` 独立文件 **0 个**；但 [AffinityFamilyDomainService.java:297-320](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/service/AffinityFamilyDomainService.java#L297-L320) 内嵌 2 个 `record` 值对象（`OriginFamilyValueObject` / `AffinityFamilyValueObject`），即「后缀 0 个」只对文件成立（AGENTS.md D3 已按此加范围限定）；[domain/gedcom](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/gedcom) 的 `GedcomData` / `GedcomFamily` / `GedcomIndividual` 实为值对象但无后缀；36 个实体中仅 4 个类注释标注「聚合根」（`Family`、`User`、`FamilyEvent`、`CrossFamilyLinkProposal`，2026-12-02 复跑仍 4）。
- **处置**：在类注释补齐聚合根标识（低成本、纯文档），值对象在真正需要不可变约束时再引入后缀，避免为凑数改签名。
- **正面证据**：领域建模并不贫血——`@Data` 0 处、`@Getter` 40 处、**22 个实体声明 `validateXxx()` 业务方法**（复跑 `grep -rlnE "(void|boolean|List|String)[[:space:]]+validate[A-Za-z]*\(" domain/entity` = 22）、34 个实体覆写 `equals/hashCode`。
- **状态（2026-12-02 复核）**：**部分闭环**。D3 已取消「必须 `ValueObject` 后缀」的硬要求，改为「识别标准 = 无 ID / 按值比较 / 不可变，出现第一个真需要不可变语义的概念时再落地并标注」——该项不再计缺；残余是**聚合根标识 4/36** 未补齐（低成本纯注释改动，Wave 3）与 gedcom 三类的值对象语义未在注释标注。复核另发现原「后缀现存 0 个」表述过宽（文件为 0 但 record 形态有 2 个），AGENTS.md D3 与本条已同步加范围限定。

### G16 表必备六字段缺三项 + 新表时间字段无机制

- **依据**：C1「表必备基础字段（6 个）」；附录 A「时间字段命名」「基础字段扩展」；红线 #7 映射层；清单第 20 项。
- **证据**（仅 `family-tree-web/src/main/resources/db/migration`：**47 支 × h2 / mysql 双方言 = 94 个文件**，34 张唯一表、68 条 `CREATE TABLE`）：精确列名口径下 `gmt_create` / `gmt_modified` / `creator` / `modifier` / `is_deleted` **各 0 命中**（注意：裸 `grep creator` 得 22 命中，全是 V8/V22 的业务列 `creator_id` / `creator_name` 及其索引名，不是审计列——验收命令须锚定列定义，见 §8）；`deleted` 词根 **0 命中**（删除为物理删除）；`create_time` 出现在 **21 支 × 双方言 = 42 个文件**；索引定义按方言支各 **80 条**（双方言合计 160 条、去重后 **80 个索引名**，其中 `uk_` 46 / `idx_` 114 为双方言合并计数，即 23 唯一 + 57 普通）且**全部**符合 `uk_`/`idx_` 前缀，违规 0（合规）。口径说明：早期"167 处""165 命中"均为**子串出现次数**，含注释与文件名头（如 `-- V35__idx_...sql`）重复计入，非索引定义数；正确口径见 §8「索引定义计数」命令，需覆盖 `CREATE [UNIQUE] INDEX`、`ADD [UNIQUE] INDEX/KEY`、表内 `KEY/INDEX`、H2 侧 `CONSTRAINT name UNIQUE` 四种写法——漏掉最后一种会得出 h2 77 / mysql 80 的假漂移。
- **影响**：无操作人审计列（现有审计靠 `operation_log` 表旁路）、无逻辑删除（回收账号等破坏性操作不可逆，历史上靠 mysqldump 兜底）。
- **处置**：属破坏性数据层变更，**不并入常规发版**，需单独立项 + 点名授权。建议路径：先只做「新表模板」约束（迁移脚手架 + code-review 检查项），再评估是否为 `family_node` / `sys_user` 等热点表补 `is_deleted`（配合查询侧过滤与索引重建，走 MySQL 8 与 H2 双方言四段式）。
- **验收**：新迁移脚本首表即含六字段；老表改造有迁移号、备份与回滚记录（参照 `deploy/ecs/RELEASE-SOP.md` 备份环节）。
- **状态（2026-12-02 复核）**：**未开工，且不在本轮范围**——[ADR-006](architecture-decisions.md) 已把「新表六字段」定为**目标态**并如实写明「47 支迁移中三项审计列命中 0、最近一次建表 V43（`menu`/`role_menu`）仍用 `create_time`/`update_time`、`@TableLogic` 0 处」，AGENTS.md C1 与 §0.3 同步「新表一律六字段 / 存量表冻结」口径，故**六字段基线在本仓库尚无实例**这一事实已被文档承认而非掩盖。存量表改造属破坏性迁移，需点名授权（Wave 4 独立立项）。ADR-006 另登记一项隐患：全局 `logic-delete-field: deleted` 已配置但惰性，新增同名字段会静默切换该表为逻辑删除（见 [known-version-pitfalls.md](known-version-pitfalls.md)）。

### G17 CI 质量门禁缺失

- **依据**：AGENTS.md G2「CI 检查现状与阶梯」（2026-12-02 已按 ci.yml 实测重写，原「提交前门禁 = test + `checkstyle:check` + `spotless:check`」的假门禁表述已删除）；A11 覆盖率 70% 趋势目标。
- **证据**：6 个 pom 中 `checkstyle` / `spotless` / `pmd` **0 命中**；[ci.yml](../.github/workflows/ci.yml) 实测 **3 个 job**——`build-and-test`（`:11`，前端 `node --check` + `node --test` + `./mvnw verify -B` + Jacoco 报告上传）、`mysql-integration`（`:52`，真实 MySQL 8 `services:` + Flyway 落库 + Python 断言 surefire 报告）、`image-smoke`（`:116`，`docker build` 后以 h2 profile 起容器轮询 `/api/auth/status` 并断言首页文案）；[qodana_code_quality.yml](../.github/workflows/qodana_code_quality.yml) 做静态扫描但需 `QODANA_TOKEN`，缺 token 时失败不代表代码有问题（非硬门禁）；根 pom `jacoco.minimum.line-coverage = 0.00`（注释说明「避免形式化 100% 门禁」，但 0.00 等价于只报告不阻断）。
- **处置**：引入 `spotless:check`（先只格式化新增，`ratchetFrom` 存量不动，避免全量 churn）+ 按模块渐进上调 Jacoco 阈值（如先 0.40 → 0.55 → 0.70，每步单独提交）。
- **验收**：CI 出现上述两步且首绿；阈值在 pom 中呈上升趋势。
- **状态（2026-12-02 复核）**：**部分闭环**——`mysql-integration` 与 `image-smoke` 两个 job 由 #514 上线，其余仍缺。原证据把 CI 写成「两 job」且缺覆盖率/静态检查的真实表述，AGENTS.md 的 G2 一节已改为按 ci.yml 实测三 job + `release.yml` + Qodana + CodeRabbit 如实登记（含「本仓库未配置 Checkstyle / Spotless / PMD，格式类红线靠评审而非门禁拦截」），**文档侧的假门禁声明已消除**；`spotless:check` 与阈值上调仍是待办的构建配置变更（Wave 4，需单独提交 + 审批）。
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
- **证据**：`domain.gateway` 侧端口共 2 个（`SmsGateway`、`AiChatGateway`），`infrastructure` 侧实现 **4 个**，其中 **3 个缺 `Impl` 后缀**：[AliyunSmsGateway.java](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/sms/AliyunSmsGateway.java)、`LoggingSmsGateway.java`、`DisabledAiChatGateway.java`（`ai` 包，AI 未配置时的空实现）；仅 `SpringAiChatGatewayImpl` 合规。
- **处置**：改为 `AliyunSmsGatewayImpl` / `LoggingSmsGatewayImpl` / `DisabledAiChatGatewayImpl`（Spring 按类型注入，改名影响构造点与少量测试引用，属低风险重命名）。
- **验收**：`grep -rnE "class [A-Za-z]*Gateway( |\{)" family-tree-infrastructure/src/main --include='*.java'` **命中归零**（该模式只匹配「类名以 Gateway 结尾」的实现，当前命中 3 处 = 3 个不合规；`SpringAiChatGatewayImpl` 因后缀不在命中集内）。
- **状态（2026-12-02 复核）**：**未开工**（Wave 3），计数已由 2 纠正为 **3**——原证据只列了 `SmsGateway` 的两个实现，漏掉 `DisabledAiChatGateway`（同样 `implements AiChatGateway` 且无 `Impl` 后缀），命令改为按 `implements *Gateway` 全量枚举后得到 4 个实现 / 3 个不合规。

### G21 单行超 120 字符

- **依据**：红线 #3 / A3。
- **证据**：**91 个文件、263 行**超过 120 字符（无 tab、无 CRLF，缩进与编码合规）。
- **处置**：随改动清理，或由 G17 的 `spotless` 一次性格式化并设 120 列换行。
- **验收**：`grep -rcE ".{121,}" --include='*.java' family-tree-*/src/main`（§8 已固化，含分模块拆分）归零或被 `.editorconfig` / 格式化器接管。
- **状态（2026-12-02 复核）**：**未开工**（Wave 4）。原「91 文件 / 263 行」这次用带引号 `--include` 的同一条命令复跑仍得 **91 / 263**，可复跑性已确认；按模块拆分为 common 20 文件 51 行、domain 14/39、infrastructure 6/11、application 26/104、web 25/58（合计与总量一致）。验收命令原先写作 `grep -rncE` 且 `--include=*.java` 未加引号——该写法在 zsh 下会因 glob 中断产生假阴性，已改为上面的形式。该项的实际处置依赖 G17 引入 `spotless`（`ratchetFrom` 存量不动），否则只能随功能改动逐行清理，不构成独立提交。

---

## 5. P2 明细（已属规范允许，登记即可，不改代码）

### G22 存量 `create_time` / `update_time` 列

附录 A「时间字段命名（2026-11-30 修正）」明确把历史 `create_time` / `update_time` 定为**同义过渡字段**，属预期；仅要求新表用 `gmt_*`（见 G16 的机制部分）。

- **状态（2026-12-02 登记即止）**：**无动作**——AGENTS.md C1「存量表过渡口径」+ §0.3 审计字段行 + [ADR-006](architecture-decisions.md) 三处均已写明「禁止在功能 PR 中夹带批量改名，改名属破坏性迁移需点名授权」，本仓库实测 `create_time` 命中 **42 个迁移文件**（= 21 支脚本 × h2 / mysql 双方言，与 G16 同一口径，非 42 支）。

### G23 分页 `.last("LIMIT " + size + " OFFSET " + offset)`

D5 明文推荐「分页查询使用 `selectCount` + `selectList` + `LAST "LIMIT x OFFSET y"`」，且 H2 严格模式下 count 不得带 `ORDER BY`（[known-version-pitfalls.md](known-version-pitfalls.md)，原附录 B 已迁出）。实例见 [FamilyMemberRepositoryImpl.java:65](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/FamilyMemberRepositoryImpl.java#L65)、[HistoryRepositoryImpl.java:57](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/HistoryRepositoryImpl.java#L57)。

- **状态（2026-12-02 登记即止，但纠正两处原表述）**：
  - 规模已由模糊的「若干」改为精确计数：`.last("LIMIT` 共 **30 处**，其中 **16 处是数值拼接**（分布在 12 个 `*RepositoryImpl`），另 **14 处是字面量 `LIMIT 1`**（无变量，不构成拼接面）。
  - 红线 #6 合规成立：16 处的 `size` / `offset` 均为方法形参 `int`（如 [OperationLogRepositoryImpl.java:38-46](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/OperationLogRepositoryImpl.java#L38-L46)、[ForumRepositoryImpl.java:49-54](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/ForumRepositoryImpl.java#L49-L54)），请求字符串无法进入拼接，故**无注入面**。但原证据写「非请求直拼」不准确——`size` 确实源自 Controller 的 `@RequestParam int size`（web 侧 13 处 `size` 参数），只是经 `int` 转换。
  - **真实残余**：C4 的允许边界还要求「`size` 受上限常量约束」，实测只有 2 个应用服务满足（[PlatformAdminApplicationService.java:968](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/PlatformAdminApplicationService.java#L968) `Math.min(size, MAX_PAGE_SIZE)`、[CrossFamilyLinkProposalApplicationService.java:957-958](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/CrossFamilyLinkProposalApplicationService.java#L957-L958) `> MAX_PAGE_SIZE` 直接拒绝）；`ForumApplicationService:95-101`、`OperationLogApplicationService:80-88` 等未夹紧。后果不是注入而是**无上限分页**（`?size=1000000` 可拉全表）。该项因涉及端点行为变更（是夹紧还是 400）属代码改动，不并入本批次，列入 §9 Wave 3 的 G23-残余。

### G24 集成测试类字段 `@Autowired`

红线 #1 面向生产 Bean；8 个 `family-tree-web/src/test/.../integration/*Test.java` 的字段注入属测试装配惯例，已在 G1 路径③一次性登记。

- **状态（2026-12-02 已闭环）**：[EX-20261202-003](exceptions/EX-20261202-003.yml) 按 `scope: family-tree-web → web.integration 测试类` 登记 **8 个文件 / 30 处**字段 `@Autowired`，并写明「红线 #1 只约束 `src/main`」；复跑 `grep -rln --include='*.java' '@Autowired' family-tree-*/src/main` 仍 **0 命中**，即生产代码无同类形态。记录 `status: draft`，`reviewer` 空、`expiry: 2027-06-30`——**尚未签字**，与 G08 / G09 同批待负责人确认（见 §9 Wave 1 收尾项）。

---

## 6. 正面结论（无需动作，防误改）

| 检查点 | 实测 |
|---|---|
| SQL 注入面 | mapper XML 0 个；注解 SQL/`.last` 66 处；`${}` **0**；`SELECT *` **0** |
| DO 越层 | domain/app/web 引用 `*DO` 的文件 **0 个**；39 个 DO 全在 infrastructure |
| 反向依赖 | domain import infrastructure/application/web **0 处** |
| 并发与资源 | `Executors.new*` **0**、自建 `Thread` **0**、`ThreadLocal` **0**、`printStackTrace` **0** |
| 字段注入 | main 源码 `@Autowired` 字段 **0 处** |
| 事务边界 | 116 个 `@Transactional` 全在 app（1 在 web）；LLM 相关 4 个 AI 方法无事务（红线 #14 合规） |
| 命名 | 39 个 `*DO`、56 个 `*VO`、41 个 `*DTO`、30+ 个 `*Enum`、6 个 `*Consts` 常量类；`xxxPOJO` 0 处 |
| 格式 | tab **0**、CRLF **0**；`@author` 覆盖 **505/505 = 100%** |
| 数据层其它 | 表名无复数/无数字开头/无保留字（历史 `read` 已修）；float/double **0**、text **0**；`uk_`/`idx_` 命名：双方言各 80 条索引定义、160 条全合规（G16 取证） |
| 构建 | 版本集中在根 pom `<properties>` + `<dependencyManagement>`，子模块不指定版本，同族依赖统一变量 |

---

## 7. 建议执行顺序

> **已被 §9「Wave 0–4 优先级计划」取代**，此处只保留初稿口径供对照：原「四批」写作时 Wave 1 的例外登记（EX-20261202-001~003）与本轮 §8 口径复核尚未发生，且把「需点名授权的破坏性迁移」与「随功能 PR 的小切口改名」混在同一批。

1. 第一批（纯文档）：G01 → G02 → G03 → G04 → G05 → 现对应 §9 Wave 0。
2. 第二批（红线硬违反，随功能发版）：G07 → G06 按端点分批 → G20 → G21 → 现对应 §9 Wave 3（G21 因依赖格式化器改列 Wave 4）。
3. 第三批（机制与门禁）：G17 → G08/G09 → G18 → 现拆为 §9 Wave 1（登记）与 Wave 4（门禁）。
4. 第四批（增量口径，不重构存量）：G10/G11/G12/G13/G14/G15 写入分册并约束新代码 → 现对应 §9 Wave 1 收口 + Wave 3 残余。
5. 独立立项（需点名授权）：G16 六字段与逻辑删除改造 → 现对应 §9 Wave 4。

---

## 8. 复跑取证口径

本文所有计数在仓库根目录执行，且**已排除 `target/` 与 `backup/` 副本**；zsh 下 `--include=*.java` 必须加引号，否则 glob 中断会产生假阴性 0。

```bash
# 结构与命名（期望：505 / 30 / 0）
find family-tree-*/src/main -name '*.java' | wc -l
find family-tree-domain/src/main -name '*Repository.java' | wc -l
find . -name '*CmdExe.java' -o -name '*QryExe.java' | wc -l

# 分层口径（G10 / G11，期望：37 / 0 / 54（全 web 59）/ 116 = app 115 + web 1）
find family-tree-application/src/main -name '*ApplicationService*.java' | wc -l
find family-tree-application/src/main -type d -name impl | wc -l
grep -rnE 'private final .*ApplicationService' family-tree-web/src/main/java/com/mouhin/family/tree/web/controller --include='*.java' | wc -l   # 去掉目录限定改判 family-tree-web/src/main 得 59
grep -rn --include='*.java' '@Transactional' family-tree-*/src/main | grep -c 'family-tree-application'   # 115；web 侧 1，domain / infrastructure 均 0

# 红线（期望：弱类型端点 29、显式 LoggerFactory 68 文件、布尔 is 前缀字段 2、SQL 拼接 0）
grep -rnE "public +Result<(PageResult<)?Map|public +Result<Object" --include='*Controller.java' family-tree-*/src/main | wc -l
grep -rln --include='*.java' "LoggerFactory.getLogger" family-tree-*/src/main | wc -l
grep -rnE "private +(Boolean|boolean) +is[A-Z][A-Za-z0-9]*;" --include='*.java' family-tree-*/src/main
grep -rn --include='*.java' '\${' family-tree-*/src/main | grep -v '@Value' | wc -l
grep -rln --include='*.java' '@Autowired' family-tree-*/src/main | wc -l          # 0（测试侧见 EX-003）

# G14 参数个数（此命令是该指标唯一真源，期望 >=6 total=43 record=11 of=9 业务方法=23 | >=5 total=89 record=13 of=9 业务方法=67）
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

# G06 弱类型范围拆分（期望：main 67 = controller 60 + websocket 3 + app 1 + domain 3；`Result<Map` 31 行 / 16 文件；app+domain 的 `public Map` 返回 12）
grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java' | wc -l
grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java' | grep -c '/web/controller/'
grep -rn "Map<String, Object>" family-tree-*/src/main --include='*.java' | grep -v '/web/controller/' | grep -c '/web/websocket/'   # 7 处非 controller 中的 3 处（Broadcaster :44 :46 + HandshakeInterceptor :49），其余 4 处为 app 1 + domain 3
grep -rn "Result<Map" family-tree-web/src/main/java/com/mouhin/family/tree/web/controller --include='*.java' | wc -l
grep -rnE 'public +(static +)?Map(<[^>]*>)? +[a-zA-Z]' family-tree-application/src/main family-tree-domain/src/main --include='*.java' | wc -l

# G21 行长（期望：91 文件 / 263 行；分模块 20/51、14/39、6/11、26/104、25/58）
grep -rcE ".{121,}" --include='*.java' family-tree-*/src/main | grep -v ':0$'
for m in common domain infrastructure application web; do
  printf "%s " $m; grep -rlE ".{121,}" --include='*.java' family-tree-$m/src/main | wc -l
  grep -rnE ".{121,}" --include='*.java' family-tree-$m/src/main | wc -l; done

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

# 构建与门禁（期望：三插件 0 命中；jacoco 阈值 0.00）
grep -rniE "mapstruct|checkstyle|spotless" --include='pom.xml' .
grep -n "minimum.line-coverage" pom.xml
```

- 参数计数不能用「逗号个数 + 1」的裸写法：`Map<String, Object>` 这类泛型内逗号会把 4 参方法算成 5 参，必须按括号/尖括号深度只数**顶层**逗号，这正是上面 awk 的作用。
- 也不能「grep 出一行再数逗号」：把本节 awk 的判定行改成 `&& $0 !~ /\)/` 即得**跨行声明**数量 = **206 处**（2026-12-02 复跑，与上方 awk 用同一 gate 正则）；单行版实测只得 `>=6参 0 / >=5参 17`，即多数命中直接漏计（该命令本轮已从本节删除）。
- 索引计数不能用 `grep -o "idx_\|uk_"`：该写法把注释与文件名头（`-- V35__idx_operation_log_family_time.sql`）一并计入，得到 167/165 的虚高子串数；也不能只匹配 `KEY|INDEX` 行首，H2 支的 `CONSTRAINT name UNIQUE` 会漏掉 3 条，得出「mysql 独有 3 个唯一索引」的假方言漂移。

---

## 9. Wave 0–4 优先级计划

> 本节取代 §7 初稿的「四批」排序：§7 写作时 Wave 1 的例外登记与本轮口径复核尚未发生，且初稿把「需点名授权的破坏性迁移」和「随功能 PR 的小切口改名」混在同一批。执行以本节为准，各项细节仍以 §3~§5 正文为真源，本节只排优先级与前置条件。

| 批次 | 内容 | 项 | 前置 / 门槛 | 状态（2026-12-02） |
|---|---|---|---|---|
| **Wave 0** | 文档真源修正：把 AGENTS.md §0.1 与四份分册改写到与本仓库 pom / 目录一致 | G01 G02 G03 G04 G05 | 纯 `docs/` 提交，不动代码 | **已闭环**（G05 保留文件 + 头部警示，移出仓库需点名授权） |
| **Wave 1** | 例外登记与架构决策落地：把存量形态写进台账与 ADR，而不是留在「待整改」 | G08 G09 G24（EX-20261202-001~003）、G10 G12（§0.3 剖面）、G13（ADR-003）、G18（ADR-007）、G22 G23（登记即止） | 三份 EX 记录需负责人签字 | **收尾项**：`EX-001/002/003` 仍 `status: draft`、`reviewer` 空、`expiry: 2027-06-30`；签字后改 `approved`，命中数变化时同步 §2 与本文件计数 |
| **Wave 2** | 台账口径自校验：每条计数配一条可复跑命令，纠正不可复现的数字 | G07 验收正则加 `;`、G14 awk 固化（43→23）、G16 索引改「定义数」口径（80/80）、G20 计数 2→3 | 只改本文件与 §8，不动代码 | **已闭环**（2026-12-02 复跑：505/30/0、29/68/2/0/0、91/263、43→23、3、80/80、30=16+14、插件 0、阈值 0.00 全部与正文一致） |
| **Wave 3** | 小切口代码整改，随功能 PR 分批，不单独开重构提交 | G07（2 处字段改名）、G06（29 个端点按「版本对比 → 创建类 → 上传/计数」分批）、G20（3 个类加 `Impl`）、G11 残余（2 处 web→domain 仓储直连）、G14 参数项（23 个业务方法封装 `Query`/`Cmd`）、G15 残余（聚合根标识 4/36 补注释）、**G23 残余**（`ForumApplicationService:95-101`、`OperationLogApplicationService:80-88` 夹 `MAX_PAGE_SIZE`） | 每项须配套单测；G06/G23 残余涉及响应结构或端点行为，需前端同步与回归电池对照 | **未开工**：G06 为 L 级，其余 S/M |
| **Wave 4** | 门禁、依赖与破坏性改造：必须先有提案与授权 | G17（`spotless:check` + 覆盖率阈值 0.40→0.55→0.70，走 Part F 单独提交）、G21（263 行超长，实际处置依赖 G17）、G14 体量项（32 个估算命中，引 Checkstyle 后才转可验收）、G19（domain pom 去 `spring-boot-starter` / `jackson-databind`，含 `common.dto` 1 个文件解耦）、G18 实现缺陷（重连固定 5s 间隔、无退避与抖动、10 次后静默停止、无应用层心跳）、**G16**（新表六字段实例化 + 存量表改造）、G05 文件移除 | G16 属破坏性迁移、G17 属构建配置变更、任何文件删除——**均需点名授权**；G19 前先确认 `@Service` 装配例外（ADR-004）不受影响 | **未开工** |

- **不排期的项**：G10 / G12 / G22 / G23 主体属剖面收口或登记即止，只在触发 §0.3 升级条件（第二消费方、第二接入协议、批量逻辑删除启用）时才动。
- **批次推进的硬约束**：Wave 3 与 Wave 4 的每次代码改动都须先用 §8 命令复跑对应指标，改后复跑得**下降**才算闭环；台账状态列同步改，并更新 §2 索引行的「实测规模」，避免正文与索引再次漂移。
