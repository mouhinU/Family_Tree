# AGENTS.md 规范差异与整改清单

> 依据：根目录 [AGENTS.md](../AGENTS.md)（COLA 基线 + 17 条红线 + Part A~G）。
> 取证方式：只读静态审计（grep / find / awk 计数），未改动任何代码或配置。
> 取证日期：2026-12-01（CST）。基线代码 = 提交 `12006ba`，生产镜像 = `family-tree:v102-local`。
> 相关分册：[architecture-decisions.md](architecture-decisions.md) · [tech-stack.md](tech-stack.md) · [coding-guideline.md](coding-guideline.md) · [security-guideline.md](security-guideline.md) · [data-and-migration-guideline.md](data-and-migration-guideline.md) · [code-review-checklist.md](code-review-checklist.md)
> 维护：`@author Family-Tree` · 建档日期 2026-12-01

---

## 1. 结论摘要

- **代码工程质量与规范高度重合**：零 SQL 字符串注入面（`${}` 0 处、`SELECT *` 0 处）、零 DO 越层、零字段 `@Autowired`（main 源码）、零 `Executors` 工厂、零 `ThreadLocal`、零 `printStackTrace`、零 tab 缩进、零 CRLF、`@author` 覆盖 505/505。
- **差异集中在两处**：
 1. **架构术语与形态**（adapter/client 物理模块、Gateway 命名、CmdExe/QryExe、接口+impl 分包）——项目走「DDD 五模块 + Repository」路线，属规范 A1.7 明许的兼容形态，但 client 契约层与用例执行器确实缺位。
 2. **规范文档自身失真**——`docs/` 分册描述的是**另一个项目**（`knowledge-*` 模块、Spring Boot 3.4、Milvus/LangChain4j/MinIO/MapStruct），而 AGENTS.md 把这些分册指定为架构与依赖的「权威真源」。**这是本清单优先级最高的一批问题**：任何严格遵循规范的 AI 生成代码都会引用本仓库不存在的模块与依赖。
- **红线的实质违反只有两条**：#17 弱类型返回值（28 个 Controller 方法）、#7 布尔属性 `is` 前缀（2 处）；其余为「需走例外登记而未登记」型偏差（#5 日志、#12 转换器、#3 行宽、#4 方法长度/参数）。

### 合规度概览

| 维度 | 合规 | 部分合规 | 不合规 | 主要缺口编号 |
|---|---|---|---|---|
| 架构分层（Part D） | 依赖方向、DO 隔离、domain 无反向依赖 | 模块术语、契约层、用例执行器 | client 层缺失 | G10–G13 |
| 编码红线（Part A） | #1 #2 #6 #8 #9 #10 #11 #14 #16 | #3 #4 #5 #7 #12 #13 #15 | #17 | G06 G07 G08 G09 G14 G18 G19 G21 |
| 数据层（Part C） | 索引命名、类型选择、表名 | 时间字段命名 | 六字段缺 3 个 | G16 G22 |
| 命名与分包（A1） | DO/DTO/VO/Enum/常量类 | Query 对象、Impl 后缀 | *ValueObject 缺失 | G15 G20 |
| 构建与 CI（Part F/G） | 版本统一、无外部 SNAPSHOT | 覆盖率门禁 | 静态检查门禁缺失 | G17 G01 |
| 规范文档自身 | 红线正文与仓库基本自洽 | 任务路由指向 | 分册内容属他项目 | G01–G05 |

---

## 2. 差异索引表

| 编号 | 分级 | 标题 | 规范依据 | 实测规模 | 估工 |
|---|---|---|---|---|---|
| G01 | P0 | AGENTS.md §0.1 项目配置 5 行未填 | AGENTS.md §0.1 | 5 行占位符 | S |
| G02 | P0 | `docs/tech-stack.md` 依赖清单与真实 pom 全面冲突 | Part F | 5 项版本 + 8 项不存在的依赖 | M |
| G03 | P0 | `docs/architecture-decisions.md` 以 `knowledge-*` 模块为分层真源 | D1/D2 | 13 处 knowledge、0 处 family-tree | M |
| G04 | P0 | `docs/security-guideline.md` 主题为 RAG/Milvus/MinIO，与本仓库无关 | Part B / 路由表 | 7 处外部组件引用 / 108 行 | M |
| G05 | P0 | `docs/rag-domain-guideline.md` 指向不存在的能力且未列入路由表 | 路由表 | 57 行 / 0 项对应代码 | S |
| G06 | P0 | 弱类型返回值：`Result<Map<String,Object>>` 等 | 红线 #17 / A4 | 28 个 Controller 方法 + app 12 处 | L |
| G07 | P0 | POJO 布尔属性带 `is` 前缀 | 红线 #7 / A1.3 | 2 处（domain + infra 各 1） | S |
| G08 | P1 | 层边界转换器全为手写 `final` 类且未登记例外 | 红线 #12 / D5 | 34 个 Converter / MapStruct 0 处 | M |
| G09 | P1 | 日志未用 `@Slf4j`（Lombok 已引入却 0 处使用） | 红线 #5 / A10 | 68 文件 / `@Slf4j` 0 | M |
| G10 | P1 | 用例执行器 `CmdExe` / `QryExe` 未落地 | D4 / A1.7 | 0 个 | L（增量执行） |
| G11 | P1 | app 层无接口 + `service.impl` 分包，adapter 注入具体类 | D4/D6 / A1.4 | 38 个具体类 / Controller 注入 54 处 | M（增量执行） |
| G12 | P1 | 缺 client 契约层，VO/DTO 全部落在 common | D1/D7 | 56 个 VO + 41 个 DTO 在 `common/dto` | L（增量执行） |
| G13 | P1 | Repository 与 Gateway 命名并存，需一次性决策 | A1.7 / 红线 #13 | 30 组 Repository vs 2 个 Gateway | S（决策） |
| G14 | P1 | 方法参数 >5、方法体 >50 行 | 红线 #4 | ≥6 参 24 个、>50 行 32 个 | M |
| G15 | P1 | 值对象未带 `ValueObject` 后缀、聚合根未显式标识 | D3 / A1.7 / 清单 32 | 值对象 0 / 聚合根 4 标于 36 实体 | M |
| G16 | P1 | 表必备六字段缺 `creator` / `modifier` / `is_deleted`；新表未用 `gmt_*` | C1 / 附录 A | 34 张表 / 94 支迁移 0 命中 | XL（含破坏性迁移） |
| G17 | P1 | CI 缺 `checkstyle:check` / `spotless:check`，覆盖率门禁形同虚设 | G2 / A11 | 2 个插件缺失、阈值 0.00 | S |
| G18 | P1 | WebSocket 通道缺选型说明（理由/退化/超时重连） | 红线 #15 | 1 个通道目录 | S |
| G19 | P1 | domain 层引入 `spring-boot-starter` 与 `jackson-databind` | 红线 #13 / D3 | domain pom 5 项依赖中 3 项偏重 | M |
| G20 | P1 | Gateway 实现类未带 `Impl` 后缀 | A1.4 | 2 个类 | S |
| G21 | P1 | 单行超 120 字符 | 红线 #3 / A3 | 91 文件 / 263 行 | S |
| G22 | P2 | 存量 `create_time` / `update_time` 列沿用 | 附录 A 同义过渡字段 | 42 支迁移命中 | 无动作 |
| G23 | P2 | 分页 `.last("LIMIT " + size + " OFFSET " + offset)` 数值拼接 | D5 指定写法 | 66 处注解 SQL/`.last` 中若干 | 无动作 |
| G24 | P2 | 集成测试类使用字段 `@Autowired` | 红线 #1（测试侧） | 8 个测试文件 | 无动作 |
| **合计** | — | **24 项**（P0 7 / P1 14 / P2 3） | — | — | — |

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
- **验收标准**：`grep -n "填写" AGENTS.md` 仅命中 §G1 模板示例（[AGENTS.md:604](../AGENTS.md#L604)、`:608`），§0.1 表内 0 命中。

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

### G03 `docs/architecture-decisions.md` 分层真源指向另一项目

- **规范依据**：D2「层职责以 `docs/architecture-decisions.md` 为准」；任务路由「架构争议、跨层调用 → 该分册」。
- **实测证据**：[docs/architecture-decisions.md](architecture-decisions.md)（197 行）第 9 行声明「本项目采用物理多模块分层（含独立 client 层）」，术语映射写作 `adapter ≈ knowledge-web`、`app ≈ knowledge-application`、`client ≈ knowledge-client`；第 1 节表格「现状模块」列全为 `knowledge-*`。本仓库 `knowledge` 模块 0 个、client 模块 0 个。
- **影响**：架构争议仲裁文件与实际包结构脱节；「client 必须独立」等约束无法执行；依赖方向图（`adapter → app → domain ← infrastructure`）中的模块名无法与 Maven 模块对应。
- **处置动作**：按现状重写映射表——`adapter ≈ family-tree-web`、`app ≈ family-tree-application`、`domain ≈ family-tree-domain`、`infrastructure ≈ family-tree-infrastructure`、`common ≈ family-tree-common`，并显式记录 client 层「**当前不存在，对外契约暂落 `family-tree-common/dto`**」作为过渡决策（关联 G12），同时说明 Repository 命名的处置结论（关联 G13）。
- **验收标准**：文档 0 处 `knowledge-*`；§0.1 的分册索引与本文映射表、[pom.xml](../pom.xml) `<modules>` 三处一致。

### G04 `docs/security-guideline.md` 主题与本仓库能力不匹配

- **规范依据**：Part B「涉及鉴权、令牌、口令、上传/解析、对外响应的改动，须查阅 `docs/security-guideline.md`」；任务路由两行指向该文件。
- **实测证据**：[docs/security-guideline.md](security-guideline.md)（108 行）的核心条款围绕**不存在的能力**展开：`PermissionDomainService.buildFilterExpression()` 构建 Milvus 过滤表达式（第 14、70、99 行）、`ObjectStorageGateway` / `MinioObjectStorageGatewayImpl` 对象键防穿越（第 31、40、44、48 行）、`TenantContext.get()` 多租户隔离。本仓库对应类与依赖 **0 个**（实际上传防护在 [PhotoStorage.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/storage/PhotoStorage.java) 与 `AvatarController`，会话/权限在 `web/security` 切面 + `web/interceptor`，账号模型为 `family_member` + `family_user_node`）。
- **影响**：Part B 把「高风险改动须查阅该文件」定为硬流程，但该文件无法指导本仓库真实的鉴权链、CSRF、会话写闸门、短信防重放、上传边界等风险点——审查时无据可依。
- **处置动作**：重写为本项目实际攻击面清单：登录与口令（`UserAuthApplicationService`、首登强制改密）、会话（Spring Session + Redis、`session:write:<id>` 租约）、实时撤销成员（`FamilyStatusInterceptor` + `FamilyStatusGuardApplicationService`）、CSRF（`/api/auth/*` 豁免前缀与轮换）、短信防重放（`SmsCodeApplicationService` + dypns）、上传/导出边界（照片、头像、GEDCOM、PDF）、菜单 RBAC（`menu`/`role`/`role_menu` 后端下发）。
- **验收标准**：文件内每条防护条款可指向本仓库存在的类或迁移脚本；Part B 的路由引用不再落空。

### G05 `docs/rag-domain-guideline.md` 指向不存在的能力

- **规范依据**：G3「项目特有经验沉淀到 `docs/` 分册」+ 任务路由表的可索引性。
- **实测证据**：[docs/rag-domain-guideline.md](rag-domain-guideline.md)（57 行）描述文档分块、向量化、Milvus 检索、`knowledge-web` 依赖链；本仓库 `grep -rliE "milvus|langchain|embedding" --include=*.java --include=pom.xml` 结果为空。该文件也**未被 AGENTS.md 任务路由表索引**（成为孤儿分册）。
- **影响**：与 G04 同源——分册集合来自他项目拷贝，读者会误以为存在 RAG 链路。
- **处置动作**：二选一并记录：(a) 移出仓库（归档到原项目）；(b) 保留但在文件头加「⚠ 本文档描述 Knowledge_Repository 项目能力，Family_Tree 未引入 RAG/向量检索」的醒目失效声明。建议 (a)，删除需点名授权。
- **验收标准**：`docs/` 下不存在未标注适用项目的孤儿分册。

### G06 弱类型返回值（红线 #17 实质违反）

- **规范依据**：红线 #17；A4「接口返回值类型」；D6；代码生成检查清单第 6 项。
- **实测证据**（41 个 Controller、201 个 mapping 方法、其中 156 个已返回 `Result<VO/DTO>`）：
 - Controller 层 **28 个方法**返回 `Result<Map<String, Object>>` 或 `Result<Map<String, Object[]>>`，集中在：
 - [VersionControlController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/VersionControlController.java) 7 处（`:48` `:75` `:104` `:122` `:144` `:172` `:251`）
 - [FamilyNodeController.java:51](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyNodeController.java#L51)、[FamilyController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/FamilyController.java) `:45` `:118`、[ForumController.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/ForumController.java) `:62` `:122`、[BiographyController.java:37](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/BiographyController.java#L37)、[EventController.java:48](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/EventController.java#L48)、[PrivateMessageController.java:76](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/PrivateMessageController.java#L76) 等
 - app/domain 层 12 处 `Map` 返回，含 [VersionControlApplicationService.java](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/VersionControlApplicationService.java) `:213` `:246` `:429`
 - `Map<String, Object>` 在 main 源码共 **67 处**
- **影响**：契约不可读、编译期无法校验字段、前端与后端字段名靠口头约定（历史上已发生过「通知中心 `list` vs `records`」类故障）。
- **处置动作**（按端点分批，不与发版混做）：
 1. 版本对比 `Map<String, Object[]>` → `VersionDiffVO { List<FieldDiffVO> diffs }`；
 2. 创建类端点 `{ id, name }` → `NodeCreateResultVO` / `FamilyCreateResultVO` / `SnapshotCreateResultVO`；
 3. 计数类 `countUnread` → `UnreadCountVO`；上传 → `UploadResultVO`；
 4. 同步改 app 层签名与前端调用点（注意 `FT.api` 包装层实测 137 处/21 文件，改动前需按缓存版本号四页联动）。
- **验收标准**：`grep -rnE "public +Result<Map|public +Result<Object" --include=*Controller.java` 归零；`grep -c "Map<String, Object>" family-tree-*/src/main -r` 显著下降且剩余项均有 G1 登记；回归电池相关断言通过。

### G07 POJO 布尔属性 `is` 前缀（红线 #7 实质违反）

- **规范依据**：红线 #7；A1.3。
- **实测证据**：`private Boolean isNew;` 2 处——[TimelineEvent.java:34](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/entity/TimelineEvent.java#L34)、[TimelineEventDO.java:72](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/entity/TimelineEventDO.java#L72)。
- **影响**：框架按 getter 推导属性名时 `isNew` → `new`，序列化字段名与前端约定易错位（规范原文即为此坑）。
- **处置动作**：改名 `recent`（或 `newFlag`），在 `TimelineEventConverter` 中完成 DO 列 ↔ 属性映射；若数据库列名为 `is_new` 则保留列名（红线 #7 要求「数据库用 `is_`、映射层处理」）。
- **验收标准**：`grep -rnE "private +(Boolean|boolean) +is[A-Z]" --include=*.java family-tree-*/src/main` 归零；前端时间线渲染不回归。

---

## 4. P1 明细（建议改 / 增量演进）

### G08 层边界转换器：MapStruct 缺席且无例外登记

- **依据**：红线 #12；D5；附录 A「层间转换」决策；清单第 22 项。
- **证据**：[family-tree-infrastructure/.../converter](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter) 34 个 `*Converter` 全为 `public final class` + `static toDomain/toDO/toDomainList`（样例 [PrivateMessageConverter.java:16](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter/PrivateMessageConverter.java#L16)）；`mapstruct` 在 6 个 pom 中 **0 命中**；代码内「例外登记」Javadoc **0 处**。
- **处置**：择一并沉淀到 [docs/exceptions/](exceptions/)——(a) 引入 MapStruct 1.6.x + `lombok-mapstruct-binding`，新转换器用 `@Mapper`，存量分批迁；(b) 维持手写，按 G1 格式为每个类补 `例外登记（红线 #12）` Javadoc 理由（推荐：实体含派生/条件字段，手写可控）。
- **验收**：`grep -rc "例外登记" family-tree-infrastructure/src/main` = 34，或 pom 出现 mapstruct 且 CI 生成 `XxxConverterImpl`。

### G09 日志实现全线偏离红线 #5

- **依据**：红线 #5（优先 `@Slf4j`）；附录 A「日志方案」决策（允许 `LoggerFactory` 但须 PR 说明）。
- **证据**：main 源码 `LoggerFactory.getLogger` **68 处 / 68 文件**（含 `domain/service` 8 个类、`web/config/GlobalExceptionHandler`、`web/security/*Aspect`、`infrastructure/sms/AliyunSmsGateway`、`infrastructure/ai/SpringAiChatGatewayImpl`）；`@Slf4j` **0 处**；Lombok 已在 common/web pom 引入且 domain pom 亦含 lombok。
- **处置**：因属全站一致风格，建议按 G1 做**一次整体例外登记**（而非逐文件改造），或选新代码起用 `@Slf4j`、存量随改动自然替换。
- **验收**：`docs/exceptions/` 有对应条目（含复审日期），或 `@Slf4j` 计数开始上升且新增文件不再出现 `LoggerFactory`。

### G10 用例执行器 `CmdExe` / `QryExe` 未落地

- **依据**：D4「Service 只做分发，用例编排落单一 `CmdExe`/`QryExe`」；清单第 30 项。
- **证据**：`*CmdExe.java` / `*QryExe.java` **0 个**；[family-tree-application/.../service](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service) 38 个 `*ApplicationService` 同时承担分发与编排，`@Transactional` 116 处（app 115 + web 1）全部落在 Service 方法上。
- **处置**：不做存量重构；约定「新增写用例自 v1xx 起按 `XxxCmdExe` / `XxxQryExe` 落地，ApplicationService 仅分发」，并把该口径写入 [architecture-decisions.md](architecture-decisions.md)（G03 重写时一并落）。
- **验收**：路由表与分册写明启用边界；此后新增用例目录出现 `*CmdExe` 且有对应单测。

### G11 app 层缺接口 + `service.impl` 分包

- **依据**：D4/D6「接口定义在 `app.service`，实现在 `app.service.impl`，adapter 注入接口类型」；A1.4。
- **证据**：`family-tree-application/src/main/**/service/impl` 目录 **0 个**；Controller 中 `private final …ApplicationService` 注入具体类 **54 处**；另有 2 处 Controller 直接注入 `Repository`/`Gateway`（跨层调用嫌疑，需逐一确认是否为只读辅助）。
- **处置**：为对外被 adapter 依赖的 Service 抽接口（可从高频 `FamilyNode` / `UserAuth` / `AdminGraph` 起步），存量不强制；同时消除 Controller 注入仓储的 2 处。
- **验收**：`find family-tree-application/src/main -type d -name impl` 非空；`grep -rn "private final .*\(Repository\|Gateway\)" --include=*Controller.java` 归零。

### G12 client 契约层缺失，VO/DTO 全落 common

- **依据**：D1 依赖方向「client 被 adapter/app 依赖」；D7 模型分布表（DTO 在 client/app，VO 在 adapter/client）。
- **证据**：56 个 `*VO.java` 与 41 个 `*DTO.java` **全部**位于 [family-tree-common/.../dto](../family-tree-common/src/main/java/com/mouhin/family/tree/common/dto)；`family-tree-web` 下 `*VO.java` **0 个**；`*Query.java` / `*Cmd.java` 各 **0 个**。
- **处置**：短期在分册登记「common 承担 client 职责」为架构例外（common 被所有层依赖，方向上不违反 COLA 的无环约束）；中期新建 `family-tree-client` 承接对外契约，`common` 只留常量/枚举/异常/工具。
- **验收**：分册记录例外或新模块出现在 `<modules>`；domain 对 `common.dto` 的 import 归零（现 1 处，见 G19）。

### G13 Repository 与 Gateway 命名并存

- **依据**：A1.7「仓储接口统一以 Gateway 命名，兼容 `Repository` 历史写法」；红线 #13。
- **证据**：`domain/repository` 30 个 `*Repository` 接口 ↔ infra 30 个 `*RepositoryImpl`；`domain/gateway` 仅 `AiChatGateway`、`SmsGateway`，对应 1 个 `SpringAiChatGatewayImpl`（`AiChatGateway` 另有实现）。app 层引用 Repository 达 906 处。
- **处置**：**明确决策而非放任混用**——建议保留 Repository 为存量口径，规定「外部服务类端口用 `Gateway`，数据库仓储沿用 `Repository`」写入分册，并在 A1.7 对应处加一条项目说明。
- **验收**：命名约定在 [architecture-decisions.md](architecture-decisions.md) 有唯一结论；新增数据库端口不再混用 Gateway 后缀。

### G14 方法参数与方法体长度

- **依据**：红线 #4（名 ≤50 字符、体目标 ≤50 行、参数 ≤5，>3 建议封装）。
- **证据**：awk 统计 app/domain/web main：**≥5 参方法 83 个，其中 ≥6 参 24 个**；估算 >50 行的方法 32 个（Top：[CrossFamilyLinkProposalApplicationService.java](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/CrossFamilyLinkProposalApplicationService.java) 3 个，另有 `AuthController`、`VersionControl`、`PlatformAdmin`、`Family*`、`AdminGraph` 等 2 个）。
- **处置**：≥6 参的 24 个方法优先封装 `Query`/`Cmd`（与 G10 同批推进）；超长方法随功能改动拆分，不专门开重构提交。
- **验收**：≥6 参计数下降至 0；`*Query.java` 出现非零文件。

### G15 值对象与聚合根标注缺失

- **依据**：D3「值对象不可变、后缀 `ValueObject`」「聚合根在类注释中显式标识」；清单第 28/32 项。
- **证据**：`*ValueObject.java` **0 个**；[domain/gedcom](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/gedcom) 的 `GedcomData` / `GedcomFamily` / `GedcomIndividual` 实为值对象但无后缀；36 个实体中仅 4 个类注释标注「聚合根」（`Family`、`User`、`FamilyEvent`、`CrossFamilyLinkProposal`）。
- **处置**：在类注释补齐聚合根标识（低成本、纯文档），值对象在真正需要不可变约束时再引入后缀，避免为凑数改签名。
- **正面证据**：领域建模并不贫血——`@Data` 0 处、`@Getter` 40 处、22 个实体含 `validate*` 业务方法、34 个实体覆写 `equals/hashCode`。

### G16 表必备六字段缺三项 + 新表时间字段无机制

- **依据**：C1「表必备基础字段（6 个）」；附录 A「时间字段命名」「基础字段扩展」；红线 #7 映射层；清单第 20 项。
- **证据**（仅 `family-tree-web/src/main/resources/db/migration`，94 支迁移、34 张唯一表、68 条 `CREATE TABLE`）：`gmt_create` / `gmt_modified` **0 命中**；`creator` / `modifier` **0 命中**；`is_deleted`/`deleted` **0 命中**（删除为物理删除）；`create_time` 出现在 42 支脚本；索引命名 `uk_`/`idx_` 167 命中（合规）。
- **影响**：无操作人审计列（现有审计靠 `operation_log` 表旁路）、无逻辑删除（回收账号等破坏性操作不可逆，历史上靠 mysqldump 兜底）。
- **处置**：属破坏性数据层变更，**不并入常规发版**，需单独立项 + 点名授权。建议路径：先只做「新表模板」约束（迁移脚手架 + code-review 检查项），再评估是否为 `family_node` / `sys_user` 等热点表补 `is_deleted`（配合查询侧过滤与索引重建，走 MySQL 8 与 H2 双方言四段式）。
- **验收**：新迁移脚本首表即含六字段；老表改造有迁移号、备份与回滚记录（参照 `deploy/ecs/RELEASE-SOP.md` 备份环节）。

### G17 CI 质量门禁缺失

- **依据**：G2「提交前门禁：test + `checkstyle:check` + `spotless:check`」；A11 覆盖率 70% 目标。
- **证据**：6 个 pom 中 `checkstyle` / `spotless` **0 命中**；[ci.yml](../.github/workflows/ci.yml) 有「H2 全量测试与覆盖率」「MySQL 8 集成测试」两 job + Jacoco 产物上传；[qodana_code_quality.yml](../.github/workflows/qodana_code_quality.yml) 做静态扫描；根 pom `jacoco.minimum.line-coverage = 0.00`（注释说明「避免形式化 100% 门禁」，但 0.00 等价于无门禁）。
- **处置**：引入 `spotless:check`（先只格式化新增，避免全量 churn）+ 按模块渐进上调 Jacoco 阈值（如先 0.40 → 0.70）。
- **验收**：CI 出现两步且首绿；阈值在 pom 中呈上升趋势。

### G18 WebSocket 选型说明缺失

- **依据**：红线 #15（优先 SSE；用 WS 须写明理由、退化方案、超时/重连策略）。
- **证据**：项目实时通道为 WebSocket（[family-tree-web/.../websocket](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket)，留言/通知推送），无对应选型说明文档；握手鉴权与 origin 收紧已实现（历史改动 #61）。
- **处置**：在 [architecture-decisions.md](architecture-decisions.md) 增补一节：为何需要双向（留言已读/在线态）而非 SSE、心跳与重连退避、鉴权失败降级、与 `session:write` 闸门的关系。
- **验收**：红线 #15 要求的四项（理由/退化/超时/重连）在该节均可指到代码位置。

### G19 domain 层外部依赖偏重

- **依据**：红线 #13 / D3「不依赖基础设施、仅依赖 JDK 与公共组件」。
- **证据**：[family-tree-domain/pom.xml](../family-tree-domain/pom.xml) 5 项依赖含 `spring-boot-starter`（传递 spring-core/context + logback）、`jackson-databind`、`lombok`；15 个 `domain/service` 类带 `@Service`（**D3 明确允许**）；8 个 domain 文件 import `org.slf4j`；1 个 domain 文件 import `common.dto`（违反「Gateway 参数与返回值不得出现 DTO」）。
- **处置**：`spring-boot-starter` 收窄为 `spring-context`；`jackson-databind` 若仅 GEDCOM/JSON 序列化使用则移到 infra 或抽 `Gateway`；消除 domain 对 `common.dto` 的唯一引用。
- **验收**：domain 无 web/logging 后端传递依赖；`grep -r "common.dto" family-tree-domain/src/main` 归零。

### G20 Gateway 实现类后缀

- **依据**：A1.4「实现类用 `Impl` 后缀」；正例 `CacheGatewayImpl` 实现 `CacheGateway`。
- **证据**：`SmsGateway` 的两个实现名为 [AliyunSmsGateway.java](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/sms/AliyunSmsGateway.java) 与 `LoggingSmsGateway.java`，无 `Impl` 后缀。
- **处置**：改为 `AliyunSmsGatewayImpl` / `LoggingSmsGatewayImpl`（Spring 按类型注入，改名影响构造点与少量测试引用，属低风险重命名）。
- **验收**：`grep -rn "class .*Gateway " family-tree-infrastructure/src/main` 命中项均以 `Impl` 结尾。

### G21 单行超 120 字符

- **依据**：红线 #3 / A3。
- **证据**：**91 个文件、263 行**超过 120 字符（无 tab、无 CRLF，缩进与编码合规）。
- **处置**：随改动清理，或由 G17 的 `spotless` 一次性格式化并设 120 列换行。
- **验收**：`grep -rncE ".{121,}" --include=*.java family-tree-*/src/main` 归零或被 `.editorconfig`/格式化器接管。

---

## 5. P2 明细（已属规范允许，登记即可，不改代码）

### G22 存量 `create_time` / `update_time` 列

附录 A「时间字段命名（2026-11-30 修正）」明确把历史 `create_time` / `update_time` 定为**同义过渡字段**，42 支迁移命中属预期；仅要求新表用 `gmt_*`（见 G16 的机制部分）。

### G23 分页 `.last("LIMIT " + size + " OFFSET " + offset)`

D5 明文推荐「分页查询使用 `selectCount` + `selectList` + `LAST "LIMIT x OFFSET y"`」，且 H2 严格模式下 count 不得带 `ORDER BY`（附录 B 版本陷阱）。实例见 [FamilyMemberRepositoryImpl.java:65](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/FamilyMemberRepositoryImpl.java#L65)、[HistoryRepositoryImpl.java:57](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/HistoryRepositoryImpl.java#L57)。参数为 `int` 且来自分页对象，非请求直拼，不构成红线 #6 违规。

### G24 集成测试类字段 `@Autowired`

红线 #1 面向生产 Bean；8 个 `family-tree-web/src/test/.../integration/*Test.java` 的字段注入属测试装配惯例，可在 G1 一次性登记，或直接改为构造器/`@BeforeEach` 取值。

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
| 数据层其它 | 表名无复数/无数字开头/无保留字（历史 `read` 已修）；float/double **0**、text **0**；`uk_`/`idx_` 命名 167 处 |
| 构建 | 版本集中在根 pom `<properties>` + `<dependencyManagement>`，子模块不指定版本，同族依赖统一变量 |

---

## 7. 建议执行顺序

1. **第一批（纯文档，1 个提交）**：G01 → G02 → G03 → G04 → G05。做完再动代码，否则后续整改会被错误的架构真源再次带偏。
2. **第二批（红线硬违反，随功能发版）**：G07（2 处改名）→ G06 按端点分批（建议版本对比 → 创建类 → 上传/计数）→ G20 → G21。
3. **第三批（机制与门禁）**：G17（CI）→ G08/G09（例外登记或引依赖）→ G18。
4. **第四批（增量口径，不重构存量）**：G10/G11/G12/G13/G14/G15 写入分册并约束新代码。
5. **独立立项（需点名授权）**：G16 六字段与逻辑删除改造。

---

## 8. 复跑取证口径

本文所有计数在仓库根目录执行，且**已排除 `target/` 与 `backup/` 副本**；zsh 下 `--include=*.java` 必须加引号，否则 glob 中断会产生假阴性 0。

```bash
# 结构与命名
find family-tree-*/src/main -name '*.java' | wc -l
find family-tree-domain/src/main -name '*Repository.java' | wc -l
find . -name '*CmdExe.java' -o -name '*QryExe.java' | wc -l
# 红线
grep -rn "Map<String, Object>" --include='*.java' family-tree-*/src/main | wc -l
grep -rn "LoggerFactory.getLogger" --include='*.java' family-tree-*/src/main | wc -l
grep -rnE "private +(Boolean|boolean) +is[A-Z][A-Za-z0-9]*;" --include='*.java' family-tree-*/src/main
grep -rniE "select \*|\\\$\{" --include='*.java' family-tree-infrastructure/src/main | wc -l
# 数据层（只看 src，勿含 target/classes）
S=family-tree-web/src/main/resources/db/migration
grep -rniE "gmt_create|creator|\bdeleted\b" $S | wc -l
# 构建与门禁
grep -rniE "mapstruct|checkstyle|spotless" --include='pom.xml' .
```
