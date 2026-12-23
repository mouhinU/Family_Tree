# 技术选型（Technology Stack）

> 本分册由根目录 [AGENTS.md](../AGENTS.md) §0.1 分册索引挂载，回答"本仓库到底用了什么、版本从哪来、哪些东西没引入"。
> **真源优先级（AGENTS.md §0.1）**：`pom.xml` > 磁盘目录 > 本文件。本文与 pom 或目录冲突时**本文为错**，按 AGENTS.md §2 路由表回报修订，不得让代码迁就文档。
> **修订**：2026-12-02 整体重写。原文件（含 Spring Boot 3.4.x、LangChain4j、Milvus、PDFBox / Tika / POI、MapStruct 1.6.3、Resilience4j、MinIO、Testcontainers、`knowledge-*` 模块名与 `docker-compose.infra.yml` 启动命令）整体拷自另一个 knowledge-* 项目，与本仓库无任何交集，已按实测 pom / 目录全量替换。**2026-12-05 补**：Checkstyle 红线机判门禁上线（台账 G17），本文件的静态检查一节随之改写。
> **版本纪律**：AGENTS.md Part F——不得擅改框架 / JDK 版本；引入新依赖须走 Part F 提案；子模块 POM 不写版本号。

---

## 1. 语言与框架基线

| 组件 | 版本 | 真源 | 说明 |
|---|---|---|---|
| Java | **21** | [pom.xml:30](../pom.xml#L30)（`maven.compiler.source/target` 同为 21，[:30-32](../pom.xml#L30)） | LTS；Qodana 亦按 `projectJDK: "21"` 分析 |
| Spring Boot | **4.0.8** | [pom.xml:10](../pom.xml#L10)（父 POM `spring-boot-starter-parent`） | 非 3.x。Boot 4 带来 Jackson 3（`tools.jackson`）、`jakarta.*`、自动配置元数据切换，已知坑见 [known-version-pitfalls.md](known-version-pitfalls.md) §6 |
| 编码规范基线 | 《Java 开发手册》v1.5.0（华山版） | AGENTS.md 前言 | 红线 17 条 + `docs/` 分册 |
| 架构 | **COLA 五层（单体剖面）** | [pom.xml:21-27](../pom.xml#L21) + AGENTS.md §0.3 | 无独立 `client` / `adapter` 物理模块，理由与升级触发条件见 [architecture-decisions.md](architecture-decisions.md) ADR-001 / ADR-002 |
| 产物 | 单个可执行 fat jar（`family-tree-web`） | [Dockerfile](../Dockerfile) | 无 WAR、无外部容器；镜像基座为 distroless |

## 2. 版本真源：根 `pom.xml` 的 `<properties>`

| 版本变量 | 值 | 用途 | 备注 |
|---|---|---|---|
| `mybatis-plus.version` | 3.5.17 | ORM，**只用 `mybatis-plus-spring-boot4-starter`** | [pom.xml:34](../pom.xml#L34)、[:77](../pom.xml#L77)；boot3 starter 在 Boot 4 下自动配置不生效 |
| `spring-ai.version` | 2.0.0 | `spring-ai-bom` import + `spring-ai-starter-model-openai` | [pom.xml:35](../pom.xml#L35)、[:82-88](../pom.xml#L82) |
| `lunar.version` | 1.7.8 | 农历 ↔ 阳历换算（`cn.6tail:lunar`） | [pom.xml:37](../pom.xml#L37)；前端另有 `static/js/lib/lunar.js`，**前后端必须同版本**以保证换算表一致 |
| `h2.version` | **2.3.232** | 测试 / 本地文件库 | [pom.xml:38-39](../pom.xml#L38)：H2 2.4 移除 `DATETIME` 类型会破坏存量迁移脚本，故钉死，不得随手升级 |
| `jacoco.version` / `jacoco.minimum.line-coverage` | 0.8.14 / 根 `0.00`，四模块覆盖 | 覆盖率报告与 `verify` 阶段阈值 | [pom.xml:40-42](../pom.xml#L40)、[:163-182](../pom.xml#L163)：`coverage-check` 绑 `verify`，阈值由模块 pom 覆盖（application `0.7574` / common `0.15` / domain `0.55` / infrastructure `0.45`，**2026-12-09 上调**，上调前 `0.0612` / `0.4406` / `0.1167` 取证 2026-12-04），四模块为**硬阻断且余量以最紧的 common 为准**；仅 `family-tree-web` 继承根 `0.00` 只报告。AGENTS.md A11 的 70% 仍是趋势目标（口径同 A11 / G2） |
| `aliyun-dypnsapi.version` | 1.2.3 | 短信认证服务 `com.aliyun:dypnsapi20170525`（`SendSmsVerifyCode`） | [pom.xml:44](../pom.xml#L44) |
| `embedded-redis.version` | 1.4.3 | 集成测试内嵌 Redis（`com.github.codemonstur:embedded-redis`），跑真实 Lua 与 RESP 协议 | [pom.xml:46](../pom.xml#L46) |
| `family-tree.version` | 1.0.0-SNAPSHOT | 五个内部模块互相引用 | [pom.xml:47](../pom.xml#L47)，Part F 口径 |

`<dependencyManagement>` 还额外锁定两处版本（[pom.xml:90-114](../pom.xml#L90)）：**Jsoup 1.18.3**（富文本白名单清洗，XSS 防护）、**ZXing 3.5.3**（`core` + `javase`，邀请码 / 分享二维码）。

## 3. 由 Spring Boot BOM 托管、子模块不写版本的依赖

坐标与解析版本以 fat jar 实测为准（复核命令见本节末），非凭记忆：

| 能力 | 构件（子模块 pom 实际写法） | 解析版本 |
|---|---|---|
| Web / MVC | `spring-boot-starter-webmvc`（web :24）——Boot 4 的新坐标，**不是** `spring-boot-starter-web` | 随 parent 4.0.8 |
| 参数校验 | `spring-boot-starter-validation`（web :28）；注解 API 另在 common :35 直接依赖 `jakarta.validation-api` | 随 parent |
| AOP | `spring-boot-starter-aspectj`（web :45）——Boot 4 已改名，仓库内**没有** `spring-boot-starter-aop` 声明 | `aspectjweaver 1.9.25.1` |
| WebSocket | `spring-boot-starter-websocket`（web :41） | 随 parent |
| 会话外置 | `spring-boot-starter-session-data-redis`（web :50）+ `spring-boot-starter-data-redis`（application :54、infrastructure :44） | 随 parent |
| 口令散列 | `spring-security-crypto`（application :48）——**仅 BCrypt，未引入 Security 全家桶** | 随 parent |
| 指标 | `micrometer-core`（application :60）/ `micrometer-registry-prometheus`（web :37，暴露 `/actuator/prometheus`） | 随 parent |
| 本地缓存 | `caffeine`（web :56，树缓存） | `3.2.4` |
| 迁移 | `spring-boot-starter-flyway`（web :74）+ `flyway-mysql`（web :78） | `flyway-core 11.14.1` |
| JDBC | `mysql-connector-j`（web :67）/ `h2`（web :62，test & 本地文件库） | `mysql-connector-j 9.7.0` / `h2 2.3.232`（根 pom 钉版） |
| ORM 运行时 | 由 boot4 starter 带入 | `mybatis 3.5.19`、`mybatis-spring 4.0.0`、`mybatis-plus-* 3.5.17` |
| Actuator | `spring-boot-starter-actuator`（web :32，仅暴露 `health,info`） | 随 parent |
| JSON | **Jackson 2 与 3 同时在类路径**：源码 import 走 `tools.jackson.core:jackson-databind`（domain :44、application :42 → `3.1.5`），而 common :30 依赖 `com.fasterxml.jackson.core:jackson-annotations`（`2.21`），且 Spring AI 2.0.0 仍拉入 `jackson-databind 2.21.5` | 见下行命令 |
| LLM | `spring-ai-starter-model-openai`（infrastructure :38） | `2.0.0` |
| 样板 | `lombok`（五模块 `provided`；`spring-boot-maven-plugin` 已把它 exclude 出 fat jar） | 随 parent |
| 测试 | `spring-boot-starter-test`（五模块 test scope）+ `embedded-redis`（application test :78） | `1.4.3` |

```bash
# 复核解析版本（不要凭记忆增删本节条目）
unzip -l family-tree-web/target/family-tree-web-1.0.0-SNAPSHOT.jar \
  | grep 'BOOT-INF/lib/' | awk '{print $4}' | sed 's#.*/##' | sort
```

## 4. 模块与实际依赖方向

```
family-tree-common          常量 / 枚举 / 异常 / 工具 + 对外契约（dto、result）
family-tree-domain          领域实体、聚合、领域服务、Repository 端口、Gateway 端口、领域事件、GEDCOM
family-tree-infrastructure  Repository 实现 + Mapper + DO + 转换器 + AI / 短信外部适配
family-tree-application     用例编排（XxxApplicationService）、事务边界、监听器
family-tree-web             可执行 jar：controller / interceptor / filter / websocket / 静态前端 / Flyway 脚本
```

| 模块 | 直接依赖（本仓库 pom 行号） | 关键约束 |
|---|---|---|
| common | lombok(:25)、jackson-annotations(:30)、jakarta.validation-api(:35)、jsoup(:40)、lunar(:45)（[pom.xml:25-51](../family-tree-common/pom.xml#L25)） | **不依赖任何业务模块**；`dto` / `result` 承担 client 角色 |
| domain | common(:26)、spring-context(:32)、slf4j-api(:38)、jackson-databind(:44)、lombok(:50) | 允许 `@Service` 装配（ADR-004）；禁止持久化 / Web 注解与 DO。**2026-12-04 随台账 G19 把原 `spring-boot-starter` 收窄为 `spring-context` + `slf4j-api`**，domain 的 compile / runtime 面自此不含 `spring-boot*` 与 logback（Boot 仅经 test-scope 的 `spring-boot-starter-test` :57 进入）；domain 亦不再引用 `common.dto`（台账 G19 闭环，树形 / 详情视图改用 `domain.entity.FamilyTreeNode` / `FamilyNodeDetail`） |
| infrastructure | domain(:26)、mybatis-plus-boot4-starter(:32)、`spring-ai-starter-model-openai`(:38)、data-redis(:44)、dypnsapi(:50) | DO 与 Mapper 只在此层；34 个手写转换器（EX-20261202-001） |
| application | domain(:26)、infrastructure(:32)、jackson-databind(:42)、spring-security-crypto(:48)、data-redis(:54)、micrometer-core(:60)、embedded-redis(test :78) | 事务落在 `XxxApplicationService` 公开方法（ADR-005） |
| web | application(:20)、`starter-webmvc`(:24)/`validation`(:28)/`actuator`(:32)/`websocket`(:41)/`aspectj`(:45)、`starter-session-data-redis`(:50)、caffeine(:56)、h2(:62)、mysql-connector-j(:67)、flyway(:74)+flyway-mysql(:78)、zxing `core`(:90)+`javase`(:94) | 只有 web 依赖数据库驱动与迁移脚本；不含业务逻辑；`spring-boot-maven-plugin`(:109) 在此打 fat jar |

依赖方向：`web → application → domain ← infrastructure`，`application` 另依赖 `infrastructure` 做装配，`common` 被全局依赖。完整证据与例外见 [architecture-decisions.md §8](architecture-decisions.md)。

## 5. 明确**未**引入（写代码时不得凭空使用）

2026-12-02 以 `grep -rli <名称> --include=pom.xml .` 实测，以下组件命中 **0**：

- **MapStruct**：层边界转换沿用 `infrastructure.converter` 的手写 `final` 工具类。凭空写 `@Mapper interface` + `Mappers.getMapper` 会编译失败；引入须走 Part F（EX-20261202-001 已登记现状）。
- **Guava**：线程工厂要命名时自己写 `ThreadFactory` lambda（AGENTS.md A6 示例即此形态）。
- **Testcontainers**：MySQL 集成测试用 GitHub Actions `services:` 真实容器 + `MYSQL_IT_ENABLED` 门控（[MysqlPersistenceIntegrationTest.java](../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MysqlPersistenceIntegrationTest.java)），不是 Testcontainers。
- **Redisson**：Redis 走 Lettuce（Boot 默认）+ `StringRedisTemplate` / 原生 Lua。
- **LangChain4j / Spring AI 之外的 LLM 框架**：AI 只经 `spring-ai-starter-model-openai` 的 OpenAI 兼容协议接 DeepSeek。
- **MinIO / Milvus / PDFBox / Tika / POI / Resilience4j / springdoc-Swagger**：均不存在。文件存储是本地磁盘目录（`family-tree.photo.dir`），无对象存储；无向量检索；无文档解析；无熔断库（外部调用的韧性靠超时与开关）；无在线 API 文档。
- **Checkstyle（2026-12-05 起为构建期硬门禁）**：根 [pom.xml](../pom.xml) 的 `maven-checkstyle-plugin 3.2.2` + `checkstyle 10.12.0`，执行 `red-line-check` 绑 `validate`，规则集 [config/checkstyle/checkstyle.xml](../config/checkstyle/checkstyle.xml)（**18 个检查**，与 AGENTS.md「清单校验方式」表同口径、只扫 `src/main`；G17 当批为 17 个，第 18 项 `UnusedImports` 于 2026-12-06 随该形态清理归零后入表）+ [suppressions.xml](../config/checkstyle/suppressions.xml)（唯一豁免 `domain.event` 的 9 个 `of(...)` 工厂）。故红线 #1 / #3 / #4 / #5 / #6（`SELECT *`）/ #7 / #8 / #11 / #17 与 §0.3 的 `@TableLogic`、分页常量单点、A12 的未使用 import**确由 CI 拦截**，PR 描述可就这些项声称"CI 已拦截"。
- **Spotless / google-java-format：曾完整评估后否决**（台账 G17）——GJF(AOSP) 实测在本仓库改动集上**新增**红线违规（7 行 >120 字符、8 个方法体 >50 行）且无列宽配置项，全仓收敛需 churn 623 文件，故未引入；格式化类要求改由 Checkstyle 的 `LineLength` / `FileTabCharacter` / 行尾空白三项承担。
- **PMD：经评估不排期（2026-12-09，台账 G17 残余 ③）**——6 个 pom 与 `.github/workflows/` 对 `pmd` 均 0 命中，属现状而非待办；再议触发条件与「若落地须绑 `validate` 即成为镜像构建门禁」的代价见 AGENTS.md G2 与该台账节。
- **PMD 不排期后仍无门禁的红线**：#2 魔法值、#3 的 4 空格缩进形态、#10 控制语句与大括号、#13 跨层 import、#14 事务时长、#16 安全底线**无门禁**，靠评审与 CodeRabbit，不得声称 CI 已拦截（见 G2）。

静态分析的实际形态是另外两个（都不是构建期硬门禁）：[qodana.yaml](../qodana.yaml) + `.github/workflows/qodana_code_quality.yml`（JetBrains Qodana，需 `QODANA_TOKEN`），以及 [coderabbit.yaml](../coderabbit.yaml)（CodeRabbit 评审，`path_filters` 已排除 `docs/**`，其 `path_instructions` 显式要求按 AGENTS.md 评审 Java）。

## 6. 运行时配置与 profile

配置根：[application.yml](../family-tree-web/src/main/resources/application.yml) + 五个 profile 文件（同目录）。

| 键 | 现值 | 说明 |
|---|---|---|
| `server.port` | 8090 | 容器内端口；ECS 宿主映射 8091（蓝）/ 8092（绿） |
| `spring.profiles.active` | `mysql` | 可被 `SPRING_PROFILES_ACTIVE` 覆盖 |
| `spring.jackson` | `yyyy-MM-dd HH:mm:ss` / `Asia/Shanghai` | 序列化口径全局统一 |
| `spring.servlet.multipart` | 单文件 5MB / 请求 6MB | 照片上传上限；头像另有 2MB 应用层校验 |
| `spring.session.timeout` | 30m | 会话外置 Redis（v71 起），与切换前 Tomcat 默认一致 |
| `spring.data.redis` | `timeout` / `connect-timeout` **500ms**，lettuce pool 16/8/2/2000ms | 500ms 是为 Redis 黑洞时降级秒级生效而显式收紧（[application.yml:41-50](../family-tree-web/src/main/resources/application.yml#L41)），握手黑洞仍不受该值约束，见 pitfalls §6 |
| `mybatis-plus` | `map-underscore-to-camel-case: true`、`log-impl: Slf4jImpl`、`id-type: auto`、`logic-delete-field: deleted` | **最后一条自 2026-12-09 的 V49 起在 9 张白名单内容表真生效**：该 9 张的 DO 写有 `@TableField("is_deleted") private Integer deleted;`，其 `deleteById` / `delete(wrapper)` 由 DELETE 改写为 UPDATE 且查询自动追加 `is_deleted = 0`（无 `@TableLogic`，命中仍 0）；余 25 张存量表对该配置仍无射程。给任何存量表新增 `deleted` 字段会当场改变该表查询语义，须走 `LegacyLogicDeleteGuardTest` 的白名单路径（改常量 + 双侧迁移 + DO 字段）并另行点名授权，见 pitfalls §2 与 ADR-006 |
| `management.endpoints` | 仅 `health,info` | `/actuator/prometheus` 由 `PrometheusController` + `@RequireSystemAdmin` + `family-tree.monitoring.scrape-token`（≥32 字符）提供 |
| `ai.llm.enabled` | false | 总开关；`spring.ai.openai.base-url` 默认 `https://api.deepseek.com`、模型 `deepseek-chat`，密钥走 `AI_API_KEY` |
| `aliyun.sms.*` | `enabled: false`，AK / 签名 / 模板全走环境变量 | 凭据不入库不落日志 |
| `family-tree.platform.admin-usernames` | 环境变量注入 | 平台管理员白名单，改后需重启 |
| `family-tree.photo.dir` | `${FAMILY_TREE_PHOTO_DIR:./data/photos}` | 生产必须指到挂载卷，否则重启丢图 |

**profile 组合口径**（后激活者覆盖前者）：

| profile | 管什么 | 不管什么 |
|---|---|---|
| `mysql` | MySQL 数据源 + `classpath:db/migration/mysql` | 对外形态、Cookie |
| `h2` | 文件库数据源 + `.../migration/h2`（`H2_DATA_PATH`、可选 `H2_CONSOLE_ENABLED`） | 数据栈不是只换它就能省 Redis——会话外置与登录失败计数硬依赖 |
| `prod` | `forward-headers-strategy`、Hikari 池、`cookie.secure/same-site=strict`、日志降为 `warn` | 明文 HTTP 下会让浏览器不回传 SESSION Cookie |
| `ecs` | 单机反代形态：`forward-headers-strategy`、`cookie.secure=false` + `same-site=lax` | 与 `mysql` 或 `h2` 组合使用（`mysql,ecs` / `h2,ecs`） |
| `dev` | 本地 H2 文件库 + 开 H2 Console | 仅开发 convenience |

## 7. 前端与静态资源

- **无 Node 构建链**：仓库根没有 `package.json` / 打包器。前端是 `family-tree-web/src/main/resources/static` 下的原生 ES 模块 + PWA（`manifest.json`、[sw.js](../family-tree-web/src/main/resources/static/sw.js)），随 jar 一起发布。
- 页面：`index.html`（登录态入口 SPA）、`login.html`、`portal.html`、`home.html`、`family-setup.html`、`admin.html`；样式两份（`css/style.css`、`css/home.css`）。
- 脚本：`static/js/ft/` 下 **35 个**模块（每个都是独立 IIFE，`api.js` 为统一请求封装），第三方仅 `js/lib/lunar.js`。
- 字体：`static/fonts/seal-subset.woff2` 是子集化产物，生成脚本 `fonts/subset-seal.sh`（源 `fonts/*.ttf` 已 gitignore）。
- 缓存：HTML 以 `?v=` 查询串做 cache busting，**改前端必须同步 bump 四个页面的版本号**。
- 前端测试：`family-tree-web/src/test/js/ft/export.test.cjs`（Node 内置 `node --test`）+ 对 `api/export/modal-node/modal-biography` 四个脚本做 `node --check` 语法门。

## 8. 构建、测试与运行

```bash
./mvnw -q -DskipTests compile                    # 快速编译
./mvnw test                                      # 单模块/全量单测（H2）
./mvnw verify -B                                 # CI 硬门禁：全量测试 + jacoco report/check
./mvnw clean package                             # 发版产物（必须带 clean，见 pitfalls §7）
java -jar family-tree-web/target/family-tree-web-1.0.0-SNAPSHOT.jar --spring.profiles.active=mysql,ecs
docker compose up -d                             # 本机数据栈（ft-mysql / ft-redis，口令在 .env）
```

- 改动入口：接口看 `family-tree-web`，用例与事务看 `family-tree-application`，业务规则看 `family-tree-domain`，SQL / DO / 外部适配看 `family-tree-infrastructure`，契约与工具看 `family-tree-common`。
- 迁移脚本双份维护在 `family-tree-web/src/main/resources/db/migration/{h2,mysql}`（各 51 个，**仓库顶版 V51**＝`family_relation.marriage_calendar` 与 `family_relation.divorce_calendar` 两条录入历法列的婚姻双历法批（2026-12-23 双侧同批入库）；V50＝`family_node.death_calendar` 与 `family_anniversary.anniversary_calendar` 两条录入历法列的农历口径批（2026-12-22 双侧同批入库）；V49＝9 张内容表补 `is_deleted` 的逻辑删除启用批；V48＝34 张存量表审计列对齐批——四批均纯 `ALTER`、不含建表。**生产顶版 V51**（2026-12-23 起）——V49 已于 2026-12-09 20:21:46 CST 随 **v106 停机发版**在生产执行并复测（`schema_top=49 / rows=49 / success=49`、`is_deleted` 命中 9 张、表数 35），该批落地时两侧同为 49、分叉闭合。**2026-12-22 仓库侧再推进一支 V50、同日 20:58:31 CST 由 v109 蓝绿零停机发版的起槽（蓝槽 8091）自动执行，分叉当日闭合**：V50 为纯追加列、不改既有写入语义，故不需停机，复测 `schema_top=50 / rows=50 / success=50` 且两列均 `int NULL`；反向仅 `DROP COLUMN`、无需留档逆向件。**2026-12-23 仓库侧再推进一支 V51、同日 21:40:54 CST 由 v110 蓝绿零停机发版的起槽（绿槽 8092）自动执行，分叉当日闭合**：V51 同为纯追加列（`family_relation` 的结婚／离异历法口径），复测 `schema_top=51 / rows=51 / success=51` 且两列均 `int NULL`、表数仍 35，反向仅 `DROP COLUMN`、无需留档逆向件。生产侧执行与回滚锚口径见 [deploy/ecs/RELEASE-LOG.md](../deploy/ecs/RELEASE-LOG.md) v106、v109 与 v110 段）。

## 9. CI 与发布链（真源是 workflow 文件）

| 触发 | 文件 | 实际内容 |
|---|---|---|
| push / PR 到 `main` | [.github/workflows/ci.yml](../.github/workflows/ci.yml) | 三个 job：① `build-and-test`（前端 `node --check` ×4 + `node --test` + `./mvnw verify -B` + 上传 jacoco）；② `mysql-integration`（MySQL 8 service + `MysqlPersistenceIntegrationTest` + 断言 surefire `tests>0` 且无 skip）；③ `image-smoke`（`docker build` 后用 `SPRING_PROFILES_ACTIVE=h2` + 宿主 redis 起容器，轮询 `/api/auth/status` 直到 200，再断言首页含"家族记忆"且 `loggedIn:false`） |
| `v*` tag | [.github/workflows/release.yml](../.github/workflows/release.yml) | 构建并推送 GHCR 镜像（含 `latest`），上线口径见 [deploy/ecs/RELEASE-SOP.md](../deploy/ecs/RELEASE-SOP.md) |
| push / PR / 手动 | `.github/workflows/qodana_code_quality.yml` | Qodana 扫描（`pr-mode: false`，非阻断，缺 token 即失败） |

> AGENTS.md G2 的门禁表与本节必须一致；新增 / 删除 job 时两处同步改，不得只改一处。

## 10. 版本纪律（红线摘要）

1. 新框架 / 新主版本一律先提案再落地；JDK、Spring Boot、MyBatis-Plus 启动器三者版本互相牵连（Boot 4 ↔ boot4-starter ↔ Jackson 3）。
2. 版本只在根 pom 的 `<properties>` / `<dependencyManagement>` 出现，子模块不写死（内部模块用 `${family-tree.version}`）。
3. 同 `GroupId`+`ArtifactId` 禁止两个版本；不得依赖**外部** `SNAPSHOT`（仓库自身 `1.0.0-SNAPSHOT` 属开发期常态，见 Part F）。
4. `H2 2.3.232` 与 `lunar 1.7.8`（前后端）是**被事实钉死**的版本，升级前须核对迁移脚本与换算表。
5. ~~引入 Checkstyle / Spotless / MapStruct 属构建配置变更~~ —— Checkstyle 已于 **2026-12-05** 按该规矩单独提交（台账 G17）；Spotless 经同批实测否决、不再待办；**MapStruct 仍未引入**（`infrastructure.converter` 是手写 `final` 转换器，EX-20261202-001），引入须再走一次 Part F。本条约束本身不变：三者均属构建配置变更，单独提交、不得夹在功能 PR 里。
