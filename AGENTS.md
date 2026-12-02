# AGENTS.md — 通用编码规范

> **架构基线**：统一采用 **COLA**（adapter / app / client / domain / infrastructure），并吸收传统分层的接口/impl 规约与 DDD 的领域建模能力；不再保留多套并行架构模板。
> **合并原则**：取来源规范的共同要求为基线；冲突处择一并记录理由（见附录 A）。原模板的"项目信息一律泛化"仅适用于把本规范移植到其他仓库之前；本仓库已按 §0.1 填入实际值，**§0.1 与 §0.3 是本规范生效的前提**，占位符未填或分册缺失即视为规范未落地。
> **基线**：《Java 开发手册》v1.5.0（华山版）。
> **所有 AI 生成的代码必须严格遵循本规范。**
---

## 0. 项目配置

### 0.1 项目信息

| 项目 | 值 |
|---|---|
| 项目名称 | Family Tree（族谱系统，`artifactId` = `family-tree`，版本 `1.0.0-SNAPSHOT`） |
| 技术栈 | Java 21 / Spring Boot 4.0.8 / MyBatis-Plus 3.5.17（`mybatis-plus-spring-boot4-starter`）/ Spring AI 2.0.0（OpenAI 模型启动器）/ Flyway（当前顶版 V47）/ MySQL 8 + H2 2.3.232 / Redis（Spring Session Data Redis）/ Lombok / 无 MapStruct |
| 架构基线 | COLA 五层（adapter / app / client / domain / infrastructure），物理落点见 §0.3 |
| 包名前缀 | `com.mouhin.family.tree` |
| 模块清单 | `family-tree-common`、`family-tree-domain`、`family-tree-infrastructure`、`family-tree-application`、`family-tree-web` |
| 分册索引 | [docs/tech-stack.md](docs/tech-stack.md)、[docs/architecture-decisions.md](docs/architecture-decisions.md)、[docs/security-guideline.md](docs/security-guideline.md)、[docs/coding-guideline.md](docs/coding-guideline.md)、[docs/data-and-migration-guideline.md](docs/data-and-migration-guideline.md)、[docs/testing-guideline.md](docs/testing-guideline.md)、[docs/code-review-checklist.md](docs/code-review-checklist.md)、[docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)、[docs/exceptions/](docs/exceptions) |

> 真源优先级：依赖版本以根 `pom.xml` 的 `<properties>` 为准；模块与包结构以磁盘目录为准；分册内容与二者冲突时，**分册为错**，按 §2 路由表回报修订而非迁就分册。

### 0.2 COLA 核心原则（按 §0.3 剖面解释）

- 上层依赖下层，禁止反向依赖与跨层调用。
- domain 层纯净：不依赖 app / web / infrastructure，不引用持久化与 Web 框架注解（`@TableName`、`@Select`、`@RestController` 等）；**允许** `@Service` / `@Component` 作为容器装配例外（纯内存领域服务无基础设施耦合，见 ADR-004）。
- 外部服务端口定义在 domain（`XxxGateway`），实现放在 infrastructure（`XxxGatewayImpl`）；数据库端口按 §0.3 用 `Repository` / `RepositoryImpl`。
- app 层只做分发与编排，业务规则落 domain；用例事务单元见 §0.3（现状为 `XxxApplicationService` 方法，拆执行器属条件性升级）。
- DO 不越过基础设施层；转换只在层边界发生。
- 层边界转换由 infrastructure 的转换器完成：新代码优先 MapStruct（引入须走 Part F）；现存手写 `final` 转换器已按 G1 批量登记（[docs/exceptions/](docs/exceptions)）。
- 构造器注入 + 面向接口，生产代码禁止字段 `@Autowired`。
- 一个用例对应一个事务单元；含 LLM / 外部 IO 的长耗时调用在事务外处理。

### 0.3 项目剖面（单体档例外，规范生效方式）

本仓库是**单实例家族应用**，不是多租户中台。以下 COLA 理想结构按剖面降级为"目标态"，当前形态即合规，无需为此逐条登记例外：

| 议题 | 目标态 | 本仓库现状（合规） | 升级触发条件 |
|---|---|---|---|
| `client` 契约层 | 独立 Maven 模块 | 无 `family-tree-client`，对外契约由 `family-tree-common` 的 `com.mouhin.family.tree.common.dto` / `enums` 承担 | 出现第二个消费方（独立服务、SDK、开放 API 网关）时抽模块 |
| `adapter` 物理层 | 独立 Maven 模块 | 无 `family-tree-adapter`，由 `family-tree-web` 承担（controller / interceptor / filter / websocket） | 出现第二套接入协议（gRPC / 消息消费入口）时抽模块 |
| 仓储端口命名 | 统一 `Gateway` / `GatewayImpl` | **数据库端口用 `Repository` / `RepositoryImpl`**（`domain.repository` + `infrastructure.repository`）；`Gateway` 只留给**外部服务**（如 `AiChatGateway`、短信） | 新代码沿用同表既有命名，不得同表两套并存 |
| 事务边界 | `CmdExe` / `QryExe` 执行器 | app 层 `XxxApplicationService` 方法即事务单元，`@Transactional` 落在此处 | 单方法 >8 个协作者或出现分支化用例时拆执行器 |
| 审计字段 | 六字段（含 `gmt_create` / `creator` / `is_deleted`） | 存量表用 `create_time` / `update_time`，无 `creator` / `modifier` / `is_deleted`（见 C1 与附录 A） | 新表一律六字段；改存量表属破坏性迁移，需单独授权 |
| 逻辑删除 | `is_deleted` + `@TableLogic` | 未启用全局逻辑删除 | 一旦启用，必须全局 `@TableLogic` 生效，禁止局部手写 `is_deleted = 0` 条件 |

- §1 红线中凡涉及上表议题的条款，按本剖面解释；本剖面无覆盖处仍按红线执行。
- 剖面条目**只能放宽命名与物理模块归属，不得放宽安全（#16）、SQL 绑定（#6）、返回值类型（#17）、DO 越界（#12）等正确性红线**。
- 剖面变更须同步改本表与 [docs/architecture-decisions.md](docs/architecture-decisions.md) 对应 ADR，两处不一致以本表为准并立即修 ADR。


---

## 1. 核心红线（MUST，Always-on）

> 以下 17 条为 **MUST**：无需翻分册即须遵守，命中即为缺陷。分册（Part A~G 与 `docs/`）中未列入本节的条款默认是 **SHOULD**，可在 PR 说明理由后不遵循；**MUST 不接受 PR 口头例外，偏离只能按 G1 登记**。
> 来源：《Java 开发手册》v1.5.0 共同底线 + 本仓库历史事故教训（会话写锁、成员实时撤销、CSRF 豁免前缀绕过）+ 附录 A 冲突决策。

1. **构造器注入、面向接口**，生产代码禁止字段 `@Autowired`（测试类现状见 EX-20261202-003）。
2. **禁止魔法值**；常量全大写下划线，按功能归类维护。
3. **4 空格缩进**，单行 ≤120 字符，UTF-8 + LF 换行。
4. **方法体量**：方法名 ≤50 字符，方法体 ≤50 行，参数 ≤5；参数 >3 封装为 `Cmd` / `Query` / 参数对象；优先纯函数，副作用收敛到基础设施边界。
5. **日志统一 Lombok `@Slf4j` + 占位符 `{}`**；现存显式 `LoggerFactory` 已按 EX-20261202-002 登记，新写代码不再新增该形态。**严禁**在日志或响应中回显口令、令牌、密钥、完整手机号。
6. **SQL 参数一律 `#{}`**，禁止把请求入参拼进 SQL；动态列名 / 排序须白名单校验后再拼，禁止裸 `${}`；**禁止 `SELECT *`**。分页 `LIMIT` / `OFFSET` 仅允许由服务端 `int` 计算值派生（见 C4），请求原文不得进入该拼接。
7. **POJO 布尔属性不加 `is` 前缀**；数据库字段用 `is_`，在映射层处理。
8. **线程资源必须通过线程池提供**，使用 `ThreadPoolExecutor` 显式构造并命名线程，禁止 `Executors` 工厂；自定义 `ThreadLocal` 必须在 `finally` 中 `remove()`。
9. **禁止在 `foreach` 中 `remove` / `add`**，使用 `Iterator` 或 Stream；并发场景加锁。
10. **`switch` 必须有 `default`**，每个 `case` 必须以 `break` / `continue` / `return` 终止或注释说明 fall-through；`if` / `else` / `for` / `while` / `do` **必须使用大括号**。
11. **异常必须处理**，禁止空 `catch`；禁止在 `finally` 中使用 `return`。
12. **DO 不越过基础设施层**；转换只在层边界发生，转换器统一放 `infrastructure.converter`（现存手写 `final` 转换器见 EX-20261202-001）。
13. **domain 层保持纯净**：不依赖 app / web / infrastructure，不引用持久化与 Web 框架注解（`@Service` / `@Component` 装配例外，见 §0.2 与 ADR-004）；外部服务端口在 domain 声明 `Gateway`、实现在 infrastructure，数据库端口按 §0.3 用 `Repository` / `RepositoryImpl`。
14. **长耗时外部调用不得置于数据库事务内**：含 LLM / 外部 IO 的用例应在事务外处理或异步化，并在设计文档中说明。
15. **前端实时通信**（涉及推送 / 进度 / 长连接时）：新增通道**默认 SSE**；仅在需要双向低延迟或双工流控时用 WebSocket，轮询仅作兜底。存量 WebSocket 属剖面允许（ADR-007，见 [docs/architecture-decisions.md](docs/architecture-decisions.md)），不得据此新增同类通道。任何新增通道须写明选型理由、退化方案、超时 / 重连策略。
16. **安全底线**：用户请求参数必须校验；敏感数据必须脱敏；状态变更请求必须 CSRF 校验；**任何鉴权豁免前缀（如 `/api/auth/*`）内的端点不得自行推断身份或家族归属，必须实时校验成员关系**（历史事故：`/api/auth/my-node` 绕过 `FamilyStatusInterceptor`）。详见 [docs/security-guideline.md](docs/security-guideline.md)。
17. **接口返回值必须是显式定义的类型**：对外接口（Controller / 开放 API）及层间接口（Service / Repository / Gateway）禁止以 `Object`、`Map` 及其实现类作为返回类型，也禁止 `List<Map<String, Object>>` 等弱类型嵌套；必须返回字段语义明确的 DTO / VO / 领域对象（集合元素同样需为显式类型），Controller 统一包裹 `Result`。

---

## 2. 任务路由（按改动类型查分册）

| 任务类型 | 必查章节 / 分册 |
|---|---|
| 新增或修改字段、SQL、索引、迁移 | Part C + [docs/data-and-migration-guideline.md](docs/data-and-migration-guideline.md) |
| 新增接口、DTO / VO、参数校验、返回值类型 | 红线 #17 + Part A4 + Part D6 / D7 |
| 涉及线程、异步、定时任务 | Part A6 |
| 涉及登录、鉴权、会话、上传、用户输入、短信 | Part B + [docs/security-guideline.md](docs/security-guideline.md) |
| 新增模块、调整依赖 | Part D + Part F + [docs/tech-stack.md](docs/tech-stack.md) |
| 引入第三方库、版本升级 | Part F + [docs/tech-stack.md](docs/tech-stack.md) + 第 G1 节 |
| 架构争议、跨层调用、命名归属 | §0.3 剖面 + Part D1 / D2 + [docs/architecture-decisions.md](docs/architecture-decisions.md) |
| 聚合 / 领域事件 / 领域模型设计 | Part D3 + Part D8 |
| 前端实时通信选型 | 红线 #15 + ADR-007（[docs/architecture-decisions.md](docs/architecture-decisions.md)） |
| 命中已知版本问题（MyBatis-Plus 重载、H2 分页、多方言迁移） | [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md) |
| 编写 / 运行测试 | Part A11 + [docs/testing-guideline.md](docs/testing-guideline.md) |
| 发布前自检 | 代码生成检查清单 + [docs/code-review-checklist.md](docs/code-review-checklist.md) |
| 规范与代码 / pom 冲突 | 按 §0.1 真源优先级回报修订分册，不得静默按分册执行 |

> 上表路径必须真实存在：新增或重命名分册时同步改本表与 §0.1 分册索引，两处不一致以本表为准。

---

## Part A 基础编码规约

### A1 命名规约

#### A1.1 基本命名

- 命名不能以下划线 `_` 或美元符号 `$` 开头或结尾。
- 严禁拼音与英文混合，更不允许直接使用中文命名。国际通用名称（如 `hangzhou`）可视同英文。
- 杜绝不规范的缩写，避免望文不知义（反例：`AbsClass`、`condi`）。

#### A1.2 风格要求

| 元素 | 风格 | 正例 | 反例 |
|---|---|---|---|
| 类名 | UpperCamelCase | `UserService`、`ChatMessageDTO` | `userService`、`ChatmessageDto` |
| 方法名 / 参数名 / 成员变量 / 局部变量 | lowerCamelCase | `localValue`、`getHttpMessage()` | `LocalValue`、`gethttpmessage()` |
| 常量 | 全大写 + 下划线分隔 | `MAX_STOCK_COUNT` | `maxStockCount` |
| 包名 | 全小写、单数形式 | `<包名前缀>.util` | `<包名前缀>.Utils` |

- 类名例外（保持全大写后缀）：`DO` / `BO` / `DTO` / `VO` / `AO` / `PO` / `UID`。
- 抽象类以 `Abstract` 或 `Base` 开头；异常类以 `Exception` 结尾；测试类以 `Test` 结尾。
- 枚举类名带 `Enum` 后缀，枚举成员全大写下划线分隔（如 `ProcessStatusEnum.SUCCESS`）。

#### A1.3 POJO 布尔属性

- POJO 类中布尔类型变量不要加 `is` 前缀，否则部分框架解析会引起序列化错误。
- 反例：`Boolean isDeleted` → 应改为 `Boolean deleted`。

#### A1.4 接口与实现

- Service / Repository / Gateway 层：接口名不加修饰，实现类用 `Impl` 后缀（数据库端口在 infrastructure 的实现按 §0.3 同用 `Impl` 后缀）。正例：`SmsGatewayImpl` 实现 `SmsGateway`，`FamilyNodeRepositoryImpl` 实现 `FamilyNodeRepository`。
- 形容能力的接口名取形容词：`Translatable`。
- 接口方法不加 `public abstract` 等修饰符，保持简洁。

#### A1.5 各层方法命名

| 操作 | 前缀 |
|---|---|
| 获取单个对象 | `get` |
| 获取多个对象 | `list`（复数结尾，如 `listObjects`） |
| 获取统计值 | `count` |
| 插入 | `save` / `insert` |
| 删除 | `remove` / `delete` |
| 修改 | `update` |

#### A1.6 领域模型命名

- 数据对象：`xxxDO`（xxx 为数据表名）
- 数据传输对象：`xxxDTO`（xxx 为业务领域名称）
- 展示对象：`xxxVO`（xxx 为网页名称）
- 查询对象：`xxxQuery`（超过 2 个参数必须使用 Query 对象，禁止用 `Map` 传输）
- 禁止命名成 `xxxPOJO`。

#### A1.7 领域层命名（COLA domain 层）

| 概念 | 后缀 | 正例 |
|---|---|---|
| 领域实体（Entity） | 直接用业务名词，或后缀 `Entity` | `Person`、`PersonEntity` |
| 值对象（Value Object） | `ValueObject` | `GenerationalValueObject` |
| 聚合根（Aggregate Root） | 直接用业务名词，类注释中标识 | `FamilyTree` |
| 领域服务（Domain Service） | `DomainService` | `GenerationalCalculatorDomainService` |
| 网关接口（Gateway） | `Gateway` | `PersonGateway` |
| 网关实现 | `GatewayImpl` | `PersonGatewayImpl` |
| 用例执行器（Cmd / Qry） | `CmdExe` / `QryExe` | `PersonCreateCmdExe` |
| 工厂（Factory） | `Factory` | `PersonFactory` |
| 领域事件（Domain Event） | `Event`（过去式） | `PersonAddedEvent` |
| 转换器（Converter） | `Converter` / `Assembler` | `PersonConverter` |

> 端口命名结论（本仓库唯一口径，见 §0.3）：**数据库集合的持久化端口用 `Repository` / `RepositoryImpl`**（`domain.repository` 声明、`infrastructure.repository` 实现）；**外部服务与二方能力端口用 `Gateway` / `GatewayImpl`**（如 `AiChatGateway`、短信网关）。新代码不得为同一张表另起第二种后缀；参数与返回值必须是领域对象。

#### A1.8 设计模式命名

- 使用设计模式时在命名中体现：`OrderFactory`、`LoginProxy`、`ResourceObserver`。

#### A1.9 变量命名细节

- 表示类型的名词放在词尾：`startTime`、`workQueue`、`nameList`。
- 避免子父类成员变量同名，避免不同代码块局部变量同名。

### A2 常量定义

- 禁止魔法值：所有常量必须预先定义，不允许直接出现在代码中。
- `long` / `Long` 赋值时使用大写 `L`，不用小写 `l`（避免与数字 `1` 混淆）。
- 按功能归类维护常量，不要用一个常量类维护所有常量。正例：`CacheConsts`、`ConfigConsts`。
- 变量值仅在固定范围内变化时，使用 `enum` 类型定义。
- 常量复用层次：跨应用共享 → 应用内共享 → 子工程内共享 → 包内共享 → 类内共享。

### A3 代码格式

- **缩进**：4 个空格，禁止 tab 字符。
- **大括号**：左大括号前不换行，左大括号后换行，右大括号前换行，右大括号后有 `else` 不换行，终止的右大括号后必须换行；空大括号直接写 `{}`。
- **空格**：
  - 左小括号和字符之间无空格，右小括号和字符之间无空格。
  - `if` / `for` / `while` / `switch` / `do` 等保留字与括号之间加空格。
  - 任何二目、三目运算符左右两边各一个空格。
  - 注释双斜线与注释内容之间有且仅有一个空格。
  - 方法参数逗号后必须加空格。
- **单行字符数**不超过 120 个，超出换行时第二行缩进 4 个空格，运算符和点号与下文一起换行。
- **单方法行数** ≤50 行（红线 #4，MUST；确需超出按 G1 登记而非 PR 口头说明）。当前无 Checkstyle 拦截（G2），靠评审与人肉自检。
- 不同逻辑、不同语义的代码之间插入一个空行分隔，不要插入多个空行。
- IDE 编码设置 UTF-8，换行符使用 Unix 格式（LF）。

### A4 OOP 规约

- **接口返回值类型**：对外接口与层间接口一律返回显式声明的 DTO / VO / 领域对象，禁止 `Object`、`Map`（含 `HashMap` / `Hashtable`）及 `List<Map<...>>` 等弱类型结构；集合元素也必须是具名类型。Controller 统一包裹 `Result<VO>`（见 D6），Gateway 参数与返回值必须是领域对象（见 D3）。确需动态结构的例外按 G1 登记。
- 使用类名（而非对象引用）访问静态变量和静态方法。
- 所有覆写方法必须加 `@Override` 注解。
- 可变参数必须放在参数列表最后，避免使用 `Object` 类型。
- 不允许修改已有接口方法签名；过时接口加 `@Deprecated` 并说明替代方案。
- 不能使用过时的类或方法。
- `equals` 比较：使用常量或确定有值的对象调用 `equals`，推荐使用 `Objects.equals()`。
- 整型包装类之间的值比较，全部使用 `equals`。
- 浮点数等值判断：基本类型不用 `==`，包装类型不用 `equals`，使用误差范围或 `BigDecimal`。
- `BigDecimal` 禁止使用 `new BigDecimal(double)`，使用 `new BigDecimal("0.1")` 或 `BigDecimal.valueOf(0.1)`。
- DO 类属性类型必须与数据库字段类型匹配（`bigint` → `Long`）。
- POJO 类属性必须使用包装数据类型；RPC 方法返回值和参数必须使用包装数据类型；局部变量推荐使用基本数据类型。
- DO / DTO / VO 等 POJO 类不要设定任何属性默认值。
- 构造方法里禁止加入业务逻辑，初始化逻辑放在 `init` 方法中。
- POJO 类必须写 `toString` 方法，继承时加 `super.toString`。
- 禁止 POJO 类中同时存在 `isXxx()` 和 `getXxx()`。
- 循环体内字符串连接使用 `StringBuilder.append`。
- 类内方法顺序：公有 / 保护方法 > 私有方法 > getter / setter。
- setter 中不加业务逻辑，getter / setter 保持纯粹。

### A5 集合处理

- 覆写 `equals` 必须覆写 `hashCode`；Set 存储对象和 Map 键必须同时覆写两者。
- `ArrayList.subList` 不可强转为 `ArrayList`；对原集合的增加 / 删除会导致 `subList` 遍历异常。
- `keySet()` / `values()` / `entrySet()` 返回的集合不可添加元素。
- `Collections.emptyList()` / `singletonList()` 等返回不可变集合，不可修改。
- 集合转数组使用 `toArray(new String[0])`，不用无参 `toArray()`。
- `addAll()` 的输入集合参数必须进行 NPE 判断。
- `Arrays.asList()` 返回的对象不可 `add` / `remove` / `clear`。
- 泛型通配符：`<? extends T>` 不能 `add`，`<? super T>` 不能 `get`（PECS 原则）。
- 禁止在 `foreach` 循环里进行 `remove` / `add`，使用 `Iterator` 方式，并发时加锁。
- `Comparator` 实现必须满足自反性、传递性、一致性。
- 集合初始化时指定初始大小。`HashMap` 初始容量 = (元素个数 / 0.75) + 1。
- 使用 `entrySet` 遍历 Map（JDK8+ 使用 `Map.forEach`），不用 `keySet`。
- 注意 Map K / V 是否允许 `null`：`ConcurrentHashMap` 不允许 `null`。
- 利用 Set 唯一性去重，避免 `List.contains` 遍历。

### A6 并发处理

- 单例对象及其方法必须保证线程安全。
- 创建线程 / 线程池时指定有意义的线程名称。
- 线程资源必须通过线程池提供，不允许自行显式创建线程。
- 线程池不允许使用 `Executors` 创建，必须通过 `ThreadPoolExecutor` 明确参数。
- `SimpleDateFormat` 线程不安全，定义为 `static` 时必须加锁；JDK8+ 推荐使用 `DateTimeFormatter`。
- 必须回收自定义的 `ThreadLocal` 变量，使用 `try-finally` 调用 `remove()`。
- 锁粒度从严：无锁数据结构 > 锁区块 > 锁方法体 > 对象锁 > 类锁。
- 多资源加锁必须保持一致的加锁顺序，避免死锁。
- `lock.lock()` 必须在 `try` 代码块之外，`lock` 与 `try` 之间不能有可能抛异常的代码。
- `tryLock` 方式必须先判断当前线程是否持有锁。
- 并发修改同一记录必须加锁：乐观锁（冲突率 < 20%）或悲观锁（资金相关），乐观锁重试次数 ≥ 3。
- 定时任务使用 `ScheduledExecutorService`，不用 `Timer`。
- 双重检查锁实现延迟初始化时，目标属性声明为 `volatile`。
- `ThreadLocal` 使用 `static` 修饰。

**线程池配置示例**（JDK 内置实现，本仓库未引入 Guava，不得在示例中使用 `ThreadFactoryBuilder`）：

```java
private static final ThreadPoolExecutor FAMILY_ASYNC_EXECUTOR = new ThreadPoolExecutor(
    4,                                     // corePoolSize
    8,                                     // maximumPoolSize
    60L, TimeUnit.SECONDS,                 // keepAliveTime
    new LinkedBlockingQueue<>(1024),       // 有界队列，禁止无界
    runnable -> {
        Thread thread = new Thread(runnable);
        thread.setName("family-tree-async-" + thread.threadId());
        thread.setDaemon(false);
        return thread;
    },
    new ThreadPoolExecutor.CallerRunsPolicy()
);
```

- 需要虚拟线程时用 `Executors.newVirtualThreadPerTaskExecutor()` 仅适用于**无并发上限的短任务**且仍须包成受控门面；批量业务任务仍按上面显式构造，避免失控并发。

### A7 控制语句

- `switch` 块内每个 `case` 必须以 `break` / `continue` / `return` 终止，或注释说明 fall-through；必须有 `default` 且放在最后。
- `switch` 变量为 `String` 且来自外部参数时，必须先做 `null` 判断。
- `if` / `else` / `for` / `while` / `do` 语句中必须使用大括号。
- 高并发场景避免"等于"判断作为中断条件，使用区间判断。
- 表达异常分支时少用 `if-else`，超过 3 层的 `if-else` 使用卫语句、策略模式或状态模式。
- 条件判断中不执行复杂语句，将结果赋值给有意义的布尔变量。
- 不在表达式中插入赋值语句。
- 循环体内考量性能：定义对象、获取连接等操作移至循环体外。
- 避免取反逻辑运算符。
- 接口入参保护：批量操作接口必须限制入参大小。

### A8 注释与 Javadoc

> **策略决策**：公共 / 库级别类应补齐完整 Javadoc；普通 / 内部类为推荐。`@author` / `@date` 可选，鼓励以 Git 提交元数据为主（见附录 A）。

- 类、类属性、类方法注释使用 `/** Javadoc */` 格式，不用 `//`。
- 所有抽象方法必须用 Javadoc 注释，说明功能、参数、返回值、异常。
- 方法内部单行注释在被注释语句上方另起一行，使用 `//`；多行注释使用 `/* */`。
- 所有枚举类型字段必须有注释。
- 聚合根需在类注释中显式标识（`聚合根`）。
- 推荐用中文注释，专有名词保持英文。
- 代码修改时注释同步修改。
- 谨慎注释掉代码，无用代码直接删除。
- 特殊标记格式：
  - `// TODO (作者, 日期, [预计处理时间]) 描述`
  - `// FIXME (作者, 日期, [预计处理时间]) 描述`

### A9 异常处理

- 可通过预检查规避的 `RuntimeException` 不用 `catch` 处理（如 `NullPointerException`、`IndexOutOfBoundsException`）。
- 异常不用于流程控制。
- `catch` 时区分稳定代码和非稳定代码，尽可能区分异常类型。
- 捕获异常必须处理，不能空 `catch`；不想处理则抛给调用者。最外层必须处理异常并转化为用户可理解的内容。
- `try` 块在事务代码中，`catch` 后如需回滚必须手动回滚。
- `finally` 块必须关闭资源对象和流对象（推荐 `try-with-resources`）。
- 禁止在 `finally` 中使用 `return`。
- 捕获异常与抛出异常必须完全匹配，或捕获异常是抛异常的父类。
- RPC / 二方包调用必须使用 `Throwable` 拦截。
- 方法返回值可为 `null`，但必须注释说明；防止 NPE 是调用者的责任。
- 使用 `Optional` 防止 NPE。
- 避免直接 `new RuntimeException()`，使用有业务含义的自定义异常。
- 遵循 DRY 原则，抽取共性校验方法。

**自定义业务异常示例**：

```java
public class BusinessException extends RuntimeException {
    private final String errorCode;

    public BusinessException(String errorCode, String errorMessage) {
        super(errorMessage);
        this.errorCode = errorCode;
    }

    public BusinessException(String errorMessage) {
        this("BIZ_ERROR", errorMessage);
    }
}
```

### A10 日志规约

- 优先 Lombok `@Slf4j`（自动生成字段 `log`）；特殊场景使用显式声明：

```java
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
private static final Logger logger = LoggerFactory.getLogger(XxxService.class);
```

- 日志文件至少保存 15 天。
- 日志输出使用占位符：`logger.debug("Processing trade with id: {} and symbol: {}", id, symbol)`。
- `trace` / `debug` / `info` 级别输出必须进行日志级别开关判断。
- 避免重复打印日志，设置 `additivity=false`。
- 异常日志包含案发现场信息和堆栈信息：`logger.error(params + "_" + e.getMessage(), e)`。
- 生产环境禁止输出 `debug` 日志；有选择地输出 `info` 日志。
- `error` 级别只记录系统逻辑出错、异常或重要错误信息。
- 尽量用英文描述日志错误信息。
- **严禁**在日志或响应中回显口令、令牌、密钥等敏感信息。

### A11 单元测试

- 遵循 AIR 原则：Automatic（自动化）、Independent（独立性）、Repeatable（可重复）。
- 全自动执行，非交互式，使用 `assert` 验证，不用 `System.out`。
- 测试用例之间不互相调用，不依赖执行顺序。
- 测试粒度至多是类级别，一般是方法级别。
- 测试代码写在 `src/test/java` 目录下。
- 覆盖率目标：语句覆盖 70%、核心模块（鉴权 / 亲族解析 / 迁移）100%。**该目标是趋势值，不等于门禁已生效**：当前 `jacoco.minimum.line-coverage` 仍为 `0.00`（无阻断），按 G2 的阶梯（0.00 → 0.40 → 0.55 → 0.70）逐步抬升；抬阈值属构建配置变更，需单独提交，不得在功能 PR 里顺手改。详见 [docs/testing-guideline.md](docs/testing-guideline.md)。
- 遵循 BCDE 原则：Border（边界值）、Correct（正确输入）、Design（结合设计）、Error（错误输入）。
- 数据库相关测试使用程序插入数据，设定自动回滚机制。
- 高风险变更需配套负向用例与回归对照。

### A12 其它重要规约

- 正则表达式利用预编译功能，不在方法体内定义 `Pattern`。
- 使用 `System.currentTimeMillis()` 获取毫秒数，不用 `new Date().getTime()`。
- 日期格式化年份用小写 `y`（`yyyy-MM-dd HH:mm:ss`），JDK8+ 推荐 `DateTimeFormatter`。
- 任何数据结构的构造或初始化都应指定大小，避免无限增长。
- 及时清理不再使用的代码段或配置信息。
- 不要在视图模板中加入复杂逻辑。
- `Math.random()` 返回 `double`（0 ≤ x < 1），获取整数随机数用 `Random.nextInt()` / `nextLong()`。

---

## Part B 安全规约

- 用户个人页面 / 功能必须进行权限控制校验（水平权限 + 垂直权限）。
- 用户敏感数据必须脱敏展示（如手机号 `137****0969`）。
- SQL 参数严格使用参数绑定（`#{}`），禁止字符串拼接 SQL。
- 用户请求参数必须做有效性验证（防 SQL 注入、ReDoS、内存溢出等）。
- 禁止向 HTML 输出未经安全过滤或转义的用户数据。
- 表单 / AJAX 提交必须执行 CSRF 安全验证。
- 短信 / 邮件 / 支付等平台资源必须实现防重放机制（数量限制、疲劳度控制、验证码）。
- 用户生成内容必须实现防刷和违禁词过滤。
- 涉及鉴权、令牌、口令、上传 / 解析、对外响应的改动，须查阅 `docs/security-guideline.md` 并做高风险确认。

---

## Part C 数据层规约

### C1 建表规约

- 是 / 否字段使用 `is_xxx`（`unsigned tinyint`，1 是 0 否），POJO 中映射时去掉 `is` 前缀；逻辑删除字段统一命名为 `is_deleted`（见下方基础字段）。
- 表名、字段名只用小写字母和数字，禁止数字开头，禁止两个下划线中间只有数字。
- 表名不用复数名词。
- 禁用保留字（`desc`、`range`、`match`、`delayed` 等）。
- 索引命名：主键 `pk_字段名`、唯一索引 `uk_字段名`、普通索引 `idx_字段名`。
- 小数类型用 `decimal`，禁止 `float` / `double`。
- 等长字符串用 `char`；`varchar` 不超过 5000，超过用 `text` 独立表。
- **新表必备基础字段（6 个）**：华山版基线三字段 + 本规范扩展三字段（仅约束**新建表**，存量表见下方过渡口径）。
  - `id`：必为主键，类型 `bigint unsigned`，单表时自增、步长为 1；本仓库为单实例，不使用分布式 ID。
  - `gmt_create`：类型 `datetime`，"现在时"表示主动创建，记录插入时间。
  - `gmt_modified`：类型 `datetime`，"过去分词"表示被动更新，记录最后更新时间；更新记录时必须同步维护（见 C4）。
  - `creator`：创建人标识，类型 `varchar(64)`（存 `sys_user` 账号 ID）；与 `gmt_create` 同时写入，插入后不得修改。
  - `modifier`：最后修改人标识，类型 `varchar(64)`；与 `gmt_modified` 同时刷新，每次记录变更都必须更新（见 C4）。
  - `is_deleted`：逻辑删除标记，类型 `unsigned tinyint`，1 表示删除、0 表示未删除（华山版正例）；POJO 中映射为 `deleted`，不加 `is` 前缀（见红线 #7）。
- **存量表过渡口径（本仓库现状，勿擅自动作）**：
  - 现有表统一使用 `create_time` / `update_time`，视为 `gmt_create` / `gmt_modified` 的同义字段；**禁止在功能 PR 中夹带批量改名**，改名属破坏性迁移，需单独提案与点名授权。
  - 存量表无 `creator` / `modifier`：操作人审计由 `operation_log`（`family_id` + 操作人 + 时间 + 动作）承担，不因缺列而重复加列；新表若同时需要行级审计与操作日志，须在 ADR 中说明理由。
  - 存量表未启用 `is_deleted`，删除为物理删除并由应用层保证引用完整性；一旦引入逻辑删除，必须全局 `@TableLogic` 生效（见 §0.3），禁止在 SQL 里散落 `is_deleted = 0`。
- 表命名遵循"业务名称_表的作用"：`family_node_link`、`platform_setting`。

### C2 索引规约

- 业务唯一字段必须建唯一索引。
- **超过三个表禁止 `JOIN`**；`JOIN` 字段类型必须一致且需有索引。
- `varchar` 索引必须指定长度（一般 20，区分度达 90% 以上）。
- 禁止左模糊 / 全模糊搜索，走搜索引擎。
- `ORDER BY` 利用索引有序性，放在组合索引最后。
- 利用覆盖索引避免回表。
- 组合索引区分度最高的在最左边。
- 防止字段类型隐式转换导致索引失效。

### C3 SQL 语句

- 使用 `count(*)` 统计行数，不用 `count(列名)` 或 `count(常量)`。
- `sum()` 注意 NPE：使用 `IFNULL(SUM(column), 0)`。
- 使用 `ISNULL()` 判断 NULL 值。
- 分页查询先判断 `count` 是否为 0，为 0 直接返回。
- **禁止使用外键和级联**。
- **禁止使用存储过程**。
- 数据订正先 `SELECT` 确认再执行。
- `IN` 操作控制在 1000 个元素以内。

### C4 ORM 映射

- **禁止使用 `SELECT *`**，明确写出需要的字段。
- POJO 布尔属性不加 `is`，数据库字段加 `is_`，在映射层处理。
- 结果映射口径（本仓库无 XML mapper，全量为 MyBatis-Plus `BaseMapper` + `@TableName` / `@TableField` 注解 DO）：DO 必须由 `resultMap` 语义等价的结构化映射承载，**禁止**用 `resultType` 直接接裸 `Map` / `JSONObject`；若日后新增 XML mapper，必须显式定义 `resultMap`，不得用 `resultClass` 直接返回。
- SQL 参数使用 `#{}`，**禁止 `${}`**（防 SQL 注入）。
- 不允许 `HashMap` / `Hashtable` 作为查询结果输出；查询结果必须映射到显式定义的 DO / DTO（见红线 #17）。
- **分页拼接的允许边界**（红线 #6 的唯一 SQL 拼接例外）：`QueryWrapper.last("LIMIT " + size + " OFFSET " + offset)` 仅当 `size` / `offset` 为服务端 `int` 计算值且 `size` 受上限常量约束时允许；请求原文（字符串、未校验数值）必须先转 `int` 并夹到区间内再拼，否则视为注入。先 `selectCount`（不带 `ORDER BY`）再 `selectList`，`count` 为 0 直接返回。
- 创建时写入 `gmt_create` / `creator`，更新记录时必须同时刷新 `gmt_modified` / `modifier`；存量表对应 `create_time` / `update_time`（见 C1 过渡口径），同样必须在更新时刷新。建议由审计填充器或框架自动完成，业务代码不得手动覆盖其语义。
- 不写大而全的更新接口，只更新有改动的字段。
- `@Transactional` 不滥用，考虑回滚方案（缓存、搜索引擎、消息补偿等）。
- 层边界转换器优先 MapStruct；手写 `final` 工具类须在 Javadoc 登记例外。

---

## Part D COLA 架构与工程结构

> 架构基线固定为 COLA。传统分层的接口 / impl 规约与 DDD 的领域建模能力已融入以下各节，不再作为独立模板存在。层职责以 `docs/architecture-decisions.md` 为准。

### D1 模块结构与术语映射

| COLA 术语 | 本仓库物理模块 | 真实包 |
|---|---|---|
| adapter | `family-tree-web`（**无独立 adapter 模块**，见 ADR-002） | `com.mouhin.family.tree.web.{controller,interceptor,filter,websocket,security,ratelimit,storage,config}` |
| app | `family-tree-application` | `com.mouhin.family.tree.application.{service,listener}` |
| client | **无模块**，契约由 `family-tree-common` 承担（见 ADR-001） | `com.mouhin.family.tree.common.{dto,enums,result}` |
| domain | `family-tree-domain` | `com.mouhin.family.tree.domain.{entity,repository,gateway,service,event,gedcom}` |
| infrastructure | `family-tree-infrastructure` | `com.mouhin.family.tree.infrastructure.{persistence,converter,ai,sms,config}` |
| common | `family-tree-common`（被全局依赖，不依赖任何业务模块） | `com.mouhin.family.tree.common.{constant,enums,exception,result,util}` |

**依赖方向**：`web` → `application` → `domain` ← `infrastructure`；`application` 另依赖 `infrastructure`（装配实现）与 `common`；契约由 `common` 的 `dto` / `enums` / `result` 承担，被 `web` 与 `application` 依赖；`common` 被所有层依赖，自身不依赖任何业务模块。

### D2 分层职责与依赖方向

| 层级（COLA 角色） | 本仓库模块 | 职责 | 依赖方向 |
|---|---|---|---|
| adapter（表现层） | `family-tree-web` | 处理 HTTP 请求 / 响应，参数校验与会话管理，调用 app 层接口，返回 `Result<VO>`。不包含业务逻辑。 | → app |
| app（应用层） | `family-tree-application` | 实现用例，编排领域对象，控制事务边界，权限校验，DTO ↔ 领域对象转换。不包含业务规则。 | → domain + infrastructure |
| domain（领域层） | `family-tree-domain` | 核心业务逻辑（实体、聚合根、领域服务、持久化端口 `Repository`、外部服务端口 `Gateway`、领域事件）。 | 仅依赖 common |
| infrastructure（基础设施层） | `family-tree-infrastructure` | 实现 `Repository` / `Gateway` 端口，操作数据库（Mapper + DO），DO ↔ 领域对象转换。不含业务规则。 | → domain（实现其接口） |
| client（契约角色） | `family-tree-common` 的 `dto` / `enums` / `result`（**无独立模块**，见 ADR-001） | 对外与跨层契约：请求 DTO、响应 VO、`Result` 包装、枚举常量。 | 被 web / app 依赖 |
| common（公共模块） | `family-tree-common` | 通用工具、常量、枚举、异常基类，以及上行的契约对象（DTO / VO / `Result`）。 | 被所有层依赖 |

- 上层依赖下层，禁止反向依赖与跨层调用。
- `common` 同时承担"公共库"与"契约层"两个角色，因此 **domain 依赖 `common` 时只允许引用 `constant` / `enums` / `exception` / `util`，禁止引用 `common.dto`**（会把契约耦合反向带进领域层，现状 1 处违规见整改清单 G19）。
- 依赖方向的变更必须评审并沉淀到 [docs/architecture-decisions.md](docs/architecture-decisions.md)。

### D3 domain 层规范（融合 DDD 领域建模）

**纯净性约束**：

- 不依赖 app / web / infrastructure；不引用持久化与 Web 框架注解（`@TableName`、`@TableField`、`@Select`、`@Mapper`、`@RestController`、`@Transactional` 等），不引用 DO。
- **装配注解例外**：领域服务允许 `@Service` / `@Component`（纯内存计算不触碰基础设施，容器装配不构成架构耦合，见 ADR-004）；实体、值对象、端口接口**不得**加任何 Spring 注解。
- 允许依赖 `family-tree-common` 的 `constant` / `enums` / `exception` / `util`，**禁止**依赖 `common.dto`（见 D2 与 G19）。
- 端口接口分两类，定义在对应包，参数和返回值均为领域对象，严禁出现 DO 或 DTO：
  - 持久化端口 `XxxRepository` 在 `domain.repository`（本仓库 30 个），实现 `XxxRepositoryImpl` 在 `infrastructure.persistence.repository`；
  - 外部服务端口 `XxxGateway` 在 `domain.gateway`（本仓库 `AiChatGateway`、`SmsGateway`），实现 `XxxGatewayImpl` 在 `infrastructure.ai` / `infrastructure.sms`。
- 命名口径唯一，禁止同表两套后缀混用（见 §0.3 与 ADR-003）。

**实体与聚合根**：

- 属性为 `private`，使用 `@Getter` + `@Setter`（禁止 `@Data`）；基于 ID 重写 `equals` / `hashCode`。
- 业务校验方法体现在实体中（如 `validateForCreate()`），禁止只有 getter / setter 的贫血实体。
- 状态修改通过业务方法完成，而非直接 setter。
- 聚合根在类注释中显式标识，是唯一对外暴露的入口。

**值对象**：

- 不可变：`final` 类 + `final` 属性 + 无 setter；以业务概念命名（如 `LunarDate`、`RelationPath`）。
- **不强制 `ValueObject` 后缀**（本仓库无独立值对象文件，仅 `domain.service.AffinityFamilyDomainService` 内嵌 2 个 `record` 形态值对象；为凑后缀而造类属反向动机，见整改清单 G15）；识别标准是"无 ID、按值比较、不可变"，而非名字。
- 出现第一个真正需要不可变语义的概念时再落地，并在类注释中标注"值对象"。

**领域服务**：

- 处理跨实体 / 聚合的业务逻辑，无状态。
- 方法命名体现业务意图（如 `FamilyTreeDomainService.buildTree()`）。

**领域事件**：

- 放在 `domain.event` 包，实现 `DomainEvent` 标记接口。
- 命名使用过去式（如 `FamilyTreeUpdatedEvent`）。
- 跨聚合通信通过领域事件，避免直接调用。

**聚合设计原则**：

- 外部只能通过聚合根访问聚合内的实体。
- 聚合内保持强一致性，事务边界控制在单个聚合内。
- 跨聚合的最终一致性通过领域事件或 app 层协调实现。
- 聚合根负责校验自身及内部实体的业务不变量。

### D4 app 层规范（用例编排与事务）

- Service 只做分发与编排，业务规则落 domain；`CmdExe` / `QryExe` 为**条件性升级**而非现状要求（本仓库现存 0 个，触发条件见 §0.3）。
- 每个公开方法对应一个用户用例，`@Transactional` 落在该用例方法上即为事务单元；写事务方法须显式 `rollbackFor`，长耗时外部调用置于事务外（见 D8 / 红线 #14）。
- 主要职责：参数校验、权限检查、调用领域服务与端口、DTO ↔ 领域对象转换、发布领域事件。
- 禁止直接引用 Mapper 或 DO，必须经 `domain.repository` / `domain.gateway` 端口；不包含业务规则。
- 构造器注入，禁止 `@Autowired` 字段注入。
- 接口 + `impl` 为 **SHOULD**：本仓库 app 层现存 `application/service/XxxApplicationService` 直接以类暴露（`service.impl` 目录 0 个），沿用即可；仅当出现第二实现、需 mock 编排边界或对外二方复用时才抽接口，**不得**为凑分层新增空接口。

### D5 infrastructure 层规范（技术实现与转换）

- 端口实现类后缀按端口类型对齐：持久化端口 → `XxxRepositoryImpl`（`infrastructure.persistence.repository`），外部服务端口 → `XxxGatewayImpl`（`infrastructure.ai` / `infrastructure.sms`）；持久化实现类标 `@Repository`，外部服务实现类标 `@Component` / `@Service`。
- DO 放在 `infrastructure.persistence.entity`，Mapper 放在 `infrastructure.persistence.mapper`；DO 属性类型必须与数据库字段类型匹配（`bigint` → `Long`）。
- **MapStruct 尚未引入**（根 pom 无该依赖）：不得在新代码里凭空使用 `@Mapper interface` + `Mappers.getMapper`，引入属依赖变更，须走 Part F。当前统一沿用现有手写转换器形态。
- 手写转换器放在 `infrastructure.converter`（现存 34 个，已按 EX-20261202-001 包级登记），使用 `final` 工具类提供 `toDomain()` / `toDO()` / `toDomainList()` 静态方法，**不得**在类内重复写单条 Javadoc 例外声明。
- 不得包含业务规则，只负责技术实现与外部适配。
- 分页按 C4 的口径执行（先不带 `ORDER BY` 的 `selectCount`，再 `selectList` + 服务端 `int` 派生的 `LIMIT` / `OFFSET`）；H2 严格模式与 MySQL 的方言差异见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)。

### D6 adapter 角色规范（本仓库 `family-tree-web`，接口适配与统一返回）

- Controller 负责 HTTP 请求 / 响应、参数校验、会话管理，调用 app 层，不包含业务逻辑；鉴权与成员状态由 `LoginInterceptor` / `FamilyStatusInterceptor` / `web.security` 切面承担，豁免前缀内端点必须自行实时校验（红线 #16）。
- Controller 注入 app 层类型（现状为具体 `ApplicationService`，接口化按 D4 的 SHOULD 执行）。
- 统一返回 `Result<VO>`；`VO` 必须是字段语义明确的具名对象，禁止 `Object` / `Map` 及其弱类型嵌套（见红线 #17）；错误码与错误信息由全局异常处理器生成，HTTP 状态码语义须与错误类型对齐。
- 批量操作接口必须限制入参大小；查询参数超过 2 个必须使用 Query 对象。
- 涉及 SSE / WebSocket / 轮询的通信通道，按红线 #15 选型并在设计说明中记录理由、退化方案与超时 / 重连策略。

### D7 契约与领域模型分布

**层间转换链**：`web（VO 出 / DTO 入）` → `application（DTO ⇄ Entity）` → `infrastructure（Entity ⇄ DO）`。DO 不越过 infrastructure，Entity 不越过 domain，VO 只出现在 web 响应。

| 模型 | 说明 | 所在层 / 模块（真实包） |
|---|---|---|
| DO | 与数据库表一一对应 | `family-tree-infrastructure` → `infrastructure.persistence.entity` |
| Mapper | MyBatis-Plus 数据访问接口 | `family-tree-infrastructure` → `infrastructure.persistence.mapper` |
| Entity | 领域实体，含业务校验方法 | `family-tree-domain` → `domain.entity` |
| 值对象 | 不可变、按值比较（无强制后缀，见 D3） | `family-tree-domain` → `domain.entity` |
| Repository / Impl | 持久化端口 / 实现 | `domain.repository` / `infrastructure.persistence.repository` |
| Gateway / Impl | 外部服务端口 / 实现 | `domain.gateway` / `infrastructure.ai`、`infrastructure.sms` |
| DTO | 请求入参契约 | `family-tree-common` → `common.dto`（承担 client 角色，见 ADR-001） |
| VO | 展示层响应契约 | `family-tree-common` → `common.dto`（`XxxVO`） |
| `Result` | 统一响应包装 | `family-tree-common` → `common.result` |
| Query | 查询对象（>2 参数禁止用 Map） | 随接收层 |
| Converter | DO ↔ 领域对象转换 | `family-tree-infrastructure` → `infrastructure.converter` |

### D8 事务与并发

- 事务边界在 app 层：一个 `XxxApplicationService` 公开用例方法代表一个事务单元（`CmdExe` 拆分见 §0.3，属条件性升级）。
- 聚合内并发修改由 infrastructure 层通过乐观锁 / 悲观锁实现。
- 跨聚合事务通过领域事件和最终一致性解决；监听器内的写操作须明确自身事务传播，不得隐式依赖外层事务。
- 含 LLM / 短信 / 外部 HTTP 的用例不得置于数据库事务内；建议 >200ms 的外部调用异步化或在事务外处理，并在设计文档中说明处理方式（本仓库 AI 对话与短信发送即为该形态）。
- 所有 Spring Bean 构造器注入、面向接口；domain 层保持纯净（`@Service` 装配例外见 D3）。

### D9 分层异常处理

| 层级 | 异常处理方式 |
|---|---|
| infrastructure 层 | 不吞异常：`catch` 后转为带业务含义的持久化异常向上抛（本仓库基类 `BusinessException`，见 A9）。**堆栈只记录一次**：仓储实现内部不重复打 `error`，除非能补上 SQL / 参数摘要（口令、令牌、完整手机号一律脱敏，见红线 #5 与 A10） |
| domain 层 | 业务校验失败抛出 `BusinessException`（携带错误码），不捕获后静默 |
| app 层 | 编排用例，捕获领域异常后向上抛出或处理；**用例失败日志落在此层**（含入参摘要，禁止回显敏感字段），避免与 infra 重复打印同一堆栈 |
| adapter 层（`family-tree-web`） | 不继续往上抛异常，由全局处理器统一转化为 `Result`（错误码 + 错误信息）；HTTP 状态码语义须与错误类型对齐（D6） |
| client 角色（`common.result`） | 异常处理成错误码 + 错误信息返回，不在契约里携带堆栈 |

> 现状核查：本仓库全局异常处理器位于 `family-tree-web`（`Result` 见 `common.result`），领域异常基类位于 `family-tree-common` 的 `common.exception`；任何一层都不得空 `catch`（红线 #11）。

### D10 依赖注入

- 所有 Spring Bean 使用构造器注入（配合 Lombok `@RequiredArgsConstructor`），面向端口类型编程。
- app 层注入 `domain.repository` 的 `Repository` 端口、`domain.gateway` 的 `Gateway` 端口与领域服务；adapter 层（`family-tree-web`）注入 app 层类型（现状为具体 `ApplicationService`，接口化按 D4 的 SHOULD 执行）。
- 禁止字段 `@Autowired`（红线 #1）；domain 层不引用 infrastructure 注解（红线 #13）。
- Bean 装配与框架配置集中在 `family-tree-infrastructure/config` 与 `family-tree-web/config`；业务代码不通过 `ApplicationContext` 手工取 bean（隐藏依赖，违反面向接口）。

---

## Part E 设计规约

- 存储方案和数据结构设计必须评审通过并沉淀文档。
- 状态超过 3 个使用状态图表达。
- 调用链路涉及对象超过 3 个使用时序图表达。
- 充分评估异常流程与业务边界。
- 类设计遵循单一职责原则。
- 优先使用聚合 / 组合而非继承。
- 依赖倒置：依赖抽象类与接口。
- 开闭原则：对扩展开放，对修改关闭。
- 共性业务抽取公共模块，避免重复代码（DRY）。

---

## Part F 构建与依赖

- 依赖版本统一在根 `pom.xml` 的 `<properties>` + `<dependencyManagement>` 中管理（父 POM 为 `spring-boot-starter-parent:4.0.8`）。
- 子模块 POM 不指定版本号，继承父 POM；本仓库内部模块统一用 `${family-tree.version}`。
- 禁止同一 `GroupId` + `ArtifactId` 出现不同 `Version`。
- **SNAPSHOT 口径（本仓库现状）**：不得依赖**外部** `SNAPSHOT` 制品；仓库自身版本为 `1.0.0-SNAPSHOT` 属开发期常态，发布产物由 `release.yml` 按 `v*`  tag 出镜像，镜像 tag 策略与上线口径见 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md)，不得为消除该行版本声明而把 `pom.xml` 版本改动夹进功能 PR。
- 同族依赖使用统一版本变量（如 `${mybatis-plus.version}`、`${spring-ai.version}`、`${lunar.version}`、`${embedded-redis.version}`）。
- **谨慎变更框架 / JDK 版本**；重大变更需提交变更提案（含影响评估、回退计划、测试覆盖）并获得架构 / 负责人审批。Spring Boot 4 / MyBatis-Plus `spring-boot4-starter` / H2 严格模式已知坑见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)。
- 依赖清单以 [docs/tech-stack.md](docs/tech-stack.md) 为准；该文件与 `pom.xml` 冲突时以 `pom.xml` 为真源并回报修订（§0.1）。

---

## Part G 项目级扩展机制

### G1 例外登记

红线（§1）允许例外，但必须留痕。三种路径：

1. **PR 说明 + reviewer 批准**：适用于方法长度、通信选型、接口返回动态结构等**单点、一次性**例外。新代码优先走这条，避免为局部问题制造永久台账。
2. **Javadoc 登记 + 理由**：适用于**个别类**的架构层例外（如某个转换器确需手写而非 MapStruct），格式：

```java
/**
 * 例外登记（红线 #12）：手写 Converter。
 * 理由：<填写具体原因>
 */
```

3. **`docs/exceptions/` 批量登记（按包 / 按形态）**：适用于**存量规模已超出手工逐类标注**的形态性例外——`_template.yml` 的 `scope` 字段写到包或类粒度（如 `family-tree-infrastructure → infrastructure.converter`）即可覆盖整批，附命中计数与收敛计划，不必为 34 个转换器各写一段 Javadoc。记录按 [`_template.yml`](docs/exceptions/_template.yml) 填写（`affected_rule` 指向本文件红线编号或分册章节，`expiry` 到期未复审即视为失效）。本仓库已登记：
   - `EX-20261202-001`：`infrastructure.converter` 包级手写 `final` 转换器 34 个（替代 MapStruct，因该依赖未引入，见 D5）；
   - `EX-20261202-002`：显式 `LoggerFactory` 声明的存量文件，`src/main` 实测 68 个（红线 #5 要求新代码用 `@Slf4j`）；
   - `EX-20261202-003`：`web.integration` 测试类字段 `@Autowired`，8 个文件 / 30 处（红线 #1 仅约束生产代码，`src/main` 命中 0）。

   三条记录均为 `status: draft`（2026-12-02 由规范修订批次代拟，**尚无负责人签字**）：签字后改为 `approved`，不得默认视为已批准；命中数变化时须同步 `scope` 计数与本文对应行。

- 例外不得成为默认路径；**新增**同类例外应优先修订基线或触发 §0.3 的升级条件，而非持续豁免。
- 台账记录必须写清"现状计数 + 收敛动作 + 复核时间"，计数变化时同步更新，否则记录视为失效。

### G2 CI 检查现状与阶梯

**当前 `.github/workflows/ci.yml` 实际门禁**（真源，勿凭记忆增删）：

| Job | 实际命令 | 说明 |
|---|---|---|
| `build-and-test` | `node --check`（4 个前端脚本 api/export/modal-node/modal-biography）+ `node --test family-tree-web/src/test/js/ft/export.test.cjs` + `./mvnw verify -B` | 全量单测 + JaCoCo 报告上传（`if: always()`）；覆盖率阈值现值 `0.00`（见 A11），即报告只上传不阻断 |
| `mysql-integration` | `./mvnw -pl family-tree-web -am test -Dtest=MysqlPersistenceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false` + Python 断言 surefire 报告 `tests > 0` 且 `failures / errors / skipped == 0` | 真实 MySQL 8 `services:` + Flyway 迁移落库，防止"测试只在 H2 跑过"与被跳过冒充通过；门控变量 `MYSQL_IT_ENABLED=true` |
| `image-smoke` | `docker build -t family-tree:ci .` → 以 `SPRING_PROFILES_ACTIVE=h2` + 宿主 redis 起容器 → 轮询 `/api/auth/status` 直到 200 → `grep` 首页含"家族记忆"且断言 `loggedIn:false` | 验证的是**发布产物**本身（distroless 镜像、静态资源、匿名入口）；`SPRING_TASK_SCHEDULING_ENABLED=false` 关掉定时任务避免 CI 噪声 |
| `release.yml` | `v*` tag 触发镜像构建发布（GHCR，含 `latest`） | 见 [deploy/ecs/RELEASE-SOP.md](deploy/ecs/RELEASE-SOP.md) |
| `qodana_code_quality.yml` | JetBrains Qodana（`qodana.yaml`，`profile: qodana.starter`，`projectJDK: 21`，`pr-mode: false`） | **非硬门禁**：`workflow_dispatch` / PR / push 到 main 触发，且需要 `QODANA_TOKEN`；缺 token 时该工作流失败不等于代码有问题 |
| CodeRabbit | `coderabbit.yaml`（`profile: assertive`、`path_filters` 排除 `docs/**`、启用 yamllint / shellcheck / gitleaks） | 其 `path_instructions` 已声明按本 AGENTS.md 评审 Java（命名、Javadoc、分层、`#{}`、`ThreadPoolExecutor`、`ThreadLocal.remove` 等）；属评审建议，不替代 §1 红线 |

- **本仓库未配置 Checkstyle / Spotless / PMD**（五个 pom 实测命中 0）：因此 §1 的格式类红线（#3 缩进与行长、#4 体量、#10 大括号）**目前靠评审、CodeRabbit 与人肉自检**，不得在 PR 描述中声称"CI 已拦截"。若要引入，属构建配置变更，走 Part F 提案 + 单独提交。
- 建议阶梯（按序抬升，每步单独提交）：① 三个 CI job（`build-and-test` / `mysql-integration` / `image-smoke`）保持全绿为硬门禁 → ② 加 `spotless:check` 只覆盖新增模块（先 `ratchetFrom` 存量不动）→ ③ 覆盖率阈值按 A11 的 0.40 → 0.55 → 0.70 → ④ 高风险改动（鉴权 / 家族隔离 / 配置生效链）加独立测试标签与 CI job 提供快速信号。
- 迁移类改动需配套 Flyway 冒烟测试；迁移计数在多处同步时须保持一致（见 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)）。

### G3 规范维护

- 项目特有经验沉淀到 `docs/` 分册，不修改本基线。
- 基线修订需说明变更原因、影响范围，并同步更新附录 A 决策记录。
- 高风险改动的例外与决策须记录审批人与日期。

---

## 代码生成检查清单

AI 生成代码时，逐条自检。

**命名与结构**

1. 命名是否符合驼峰规范？常量是否全大写下划线分隔？
2. POJO 布尔属性是否避免了 `is` 前缀？
3. 领域模型后缀是否符合 DO / DTO / VO / Query / Entity 与 §0.3 端口口径（数据库 `Repository`、外部服务 `Gateway`）？`CmdExe` / `QryExe` 仅在触发 §0.3 升级条件时才要求。
4. 包名是否全小写单数、无拼音英文混合？
5. 实现类是否按 `Impl` 后缀分层？adapter 是否只注入 app 层公开类型（接口化按 D4 的 SHOULD，不为凑分层造空接口）？
6. 对外接口返回值是否为显式定义的 DTO / VO / 领域对象（含集合元素）？是否避免了 `Object` / `Map` 及弱类型嵌套（见红线 #17）？

**格式与注释**

7. 是否 4 空格缩进、单行 ≤120 字符、UTF-8 + LF？
8. 方法名 ≤50 字符、方法体 ≤50 行、参数 ≤5？
9. 公共类是否补齐 Javadoc？抽象方法是否有注释？枚举字段是否有注释？聚合根是否标识？
10. `switch` 是否有 `default`？`case` 是否终止或注释？`if` / `for` 是否带大括号？
11. TODO / FIXME 是否按 `作者, 日期, [预计处理时间]` 格式？

**编码安全**

12. 是否存在魔法值？
13. `equals` / `hashCode` 是否成对覆写？集合操作是否处理 NPE？`foreach` 中是否有 `remove` / `add`？
14. `BigDecimal` 是否避免 `double` 构造？包装类型比较是否用 `equals`？
15. 线程池是否使用 `ThreadPoolExecutor` 并命名线程？`ThreadLocal` 是否在 `finally` 中 `remove()`？
16. 异常是否被正确处理？是否存在空 `catch`？`finally` 中是否有 `return`？
17. 日志是否使用 `@Slf4j` + 占位符？是否避免敏感信息回显？
18. SQL 是否使用 `#{}` 参数绑定？是否避免 `SELECT *`？动态列名是否白名单校验？
19. 安全校验是否到位（权限、参数校验、脱敏、CSRF、SQL 注入防护）？

**数据与架构**

20. **新建表**是否包含 `id`、`gmt_create`、`gmt_modified`、`creator`、`modifier`、`is_deleted` 六个基础字段（含类型与语义）？索引命名是否规范？（存量表按 C1 过渡口径，不得在功能 PR 中夹带改名 / 加列）
21. ORM 映射是否为结构化映射（本仓库为 MyBatis-Plus `BaseMapper` + `@TableName` / `@TableField`，无 XML mapper）？是否避免用 `Map` 接结果？更新是否同步刷新时间列与操作人审计（存量 `update_time`，新表 `gmt_modified` / `modifier`）？
22. DO 是否未越界？层间转换是否集中在 `infrastructure.converter`（MapStruct 尚未引入，沿用 EX-20261202-001 包级登记，新写转换器不得散落到 domain / app / web）？
23. 依赖方向是否正确？是否存在反向依赖或 domain 依赖 infrastructure？
24. 长耗时外部调用是否置于数据库事务外？
25. 是否使用构造器注入？是否存在字段 `@Autowired`？

**领域层设计（COLA 必查）**

26. 领域模型是否放在 domain 层？DO 与领域对象是否分离？
27. 实体是否通过业务方法修改状态，而非直接 setter？是否为贫血实体？
28. 值对象是否不可变（`final` 类 + `final` 属性 + 无 setter）并在类注释标注？（不强制 `ValueObject` 后缀，识别标准是"无 ID、按值比较、不可变"，见 D3）
29. 两类端口是否定义在 domain、实现在 infrastructure（`domain.repository` → `infrastructure.persistence.repository`，`domain.gateway` → `infrastructure.ai` / `infrastructure.sms`）？参数和返回值是否为领域对象（不含 DO / DTO）？
30. 用例方法是否只做编排（不含业务规则），事务边界是否落在 app 层 `XxxApplicationService` 公开方法且写事务显式 `rollbackFor`？
31. 跨聚合通信是否通过领域事件（避免直接调用）？
32. 聚合根是否唯一对外暴露，事务边界是否控制在单聚合内？
33. 领域对象转换是否通过 `infrastructure.converter` 登记的转换器完成？

**提交前**

34. 单元测试是否遵循 AIR / BCDE？覆盖率是否达标（注意 A11：当前门禁阈值 `0.00`，达标是趋势而非阻断）？高风险改动是否有负向用例？
35. 依赖版本是否由根 `pom.xml` 的 `<properties>` / `<dependencyManagement>` 管理？是否引入了**外部** `SNAPSHOT` 依赖（Part F 口径）？
36. 高风险改动是否已按 G1 登记例外 / 完成审批？框架或 JDK 版本变更是否提交提案？

### 清单校验方式（可机判项）

> 以下命令在仓库根目录执行，路径须排除 `target/`（生成物）；计数基线为 **2026-12-02 实测**，复核时以当次输出为准。命中数为 0 才是"当前合规"，非 0 项要么修掉、要么按 G1 登记，不得静默。

| 检查项（清单编号） | 命令 | 2026-12-02 基线 |
|---|---|---|
| 布尔属性 `is` 前缀（#2 / 红线 #7） | `grep -rn --include='*.java' -E 'private +(Boolean\|boolean) +is[A-Za-z0-9_]+;' family-tree-*/src/main` | **2 处真违规**（`TimelineEvent` 领域实体、`TimelineEventDO`）；注意加字段限定，裸写会误命中私有方法 |
| 生产代码字段 `@Autowired`（#25 / 红线 #1） | `grep -rln --include='*.java' '@Autowired' family-tree-*/src/main` | 0（测试侧 8 个文件，见 EX-20261202-003） |
| `SELECT *`（#18 / 红线 #6） | `grep -rni --include='*.java' 'select \*' family-tree-*/src/main` | 0 |
| SQL 里裸 `${}`（#18 / 红线 #6） | `grep -rn --include='*.java' '\${' family-tree-*/src/main \| grep -v '@Value'` | 0（现存 11 处全为 Spring `@Value` 占位符，非 SQL） |
| `Executors` 工厂建线程池（#15 / 红线 #8） | `grep -rn --include='*.java' 'Executors\.' family-tree-*/src/main` | 0 |
| 显式 `LoggerFactory`（#17 / 红线 #5） | `grep -rln --include='*.java' 'LoggerFactory.getLogger' family-tree-*/src/main` | 68 个文件（EX-20261202-002 登记，新代码用 `@Slf4j`） |
| `printStackTrace`（#16 / 红线 #11） | `grep -rn --include='*.java' 'printStackTrace' family-tree-*/src/main` | 0 |
| 转换器集中度（#22 / 红线 #12） | `ls family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/converter \| wc -l` | 34 个（全部集中在 `infrastructure.converter`，EX-20261202-001） |

- 不可机判项（如"是否贫血实体""聚合根是否唯一暴露"）依赖评审判断，AI 生成代码时须在 PR 描述里逐条说明落点，而不是留空。

---

## 附录 A 决策与基线变更记录

> 记录通用模板三来源规范的分歧取舍，以及本仓库落地时新增 / 修正的基线约束，避免后续反复争论。
> **缩写说明**：BW / FT / KR 是模板来源项目的代号（原模板遗留，本仓库不含这三个项目），只用于说明"当初为何这样取值"；**可执行口径一律以"本仓库落地口径"列与 §0.3 剖面为准**，不得把三来源当作依赖或真源。

| 维度 | 来源分歧 | 本仓库落地口径 | 理由 |
|---|---|---|---|
| 日志方案 | BW / FT：`SLF4J` + `LoggerFactory` 显式声明；KR：优先 `@Slf4j` | 新代码一律 `@Slf4j`；存量显式 `LoggerFactory`（2026-12-02 实测 68 个文件）按 EX-20261202-002 包级登记，不为此做批量改写 | 保留现代写法，同时避免一次 churn 68 文件的非功能提交 |
| `@author` / `@date` | BW / FT：所有类必须添加；KR：可选，鼓励 Git 元数据 | 可选；公共类须完整 Javadoc。**注意**：本仓库既有约定是"新建 Java 类补 `@author Family-Tree` + `@date`"（历史提交一致），沿用之，不反向批量删除 | 避免无意义 churn，同时保持仓库内既有风格一致 |
| 方法体长度 | BW / FT：推荐 ≤80 行；KR：目标 ≤50 行 | 红线 #4 为 **MUST**：≤50 行 / 参数 ≤5 / 方法名 ≤50 字符；**超出只能走 G1 登记**（PR 口头说明不算豁免） | 从严取值；§1 分级制生效后"目标"与"红线"不能并存两种语气 |
| 依赖注入 | BW：Controller 注入接口（未强制构造器）；FT / KR：强制构造器注入 | 强制构造器注入（实测 `src/main` 字段 `@Autowired` 命中 0）；测试侧 `web.integration` 8 个文件 / 30 处字段注解按 EX-20261202-003 登记 | 可测试性与依赖可见性更好 |
| 层间转换 | BW：未规定；FT：`final` 工具类 Converter；KR：优先 MapStruct | **MapStruct 尚未引入**（根 pom 无该依赖）：现状统一手写 `final` 转换器并集中在 `infrastructure.converter`（34 个，EX-20261202-001）；引入 MapStruct 属依赖变更，须走 Part F | 不得在代码里凭空使用未声明依赖的注解（会编译失败） |
| 架构风格 | BW：传统分层；FT：DDD；KR：COLA | 统一采用 COLA 骨架（物理落点见 D1 / D2），按 §0.3 单体剖面解释；吸收传统分层的 Query 对象规约与 DDD 的实体 / 值对象 / 聚合 / 领域事件 | 一套骨架可避免多模板并存导致的规则分裂 |
| 端口命名 | KR 理想结构统一 `Gateway`；本仓库历史用 `Repository` | **数据库端口 `Repository` / `RepositoryImpl`，外部服务端口 `Gateway` / `GatewayImpl`**（§0.3、A1.7、D3 唯一口径） | 新代码不得为同一张表另起第二种后缀 |
| 事务边界 | KR：`CmdExe` / `QryExe` 一个执行器一个事务；本仓库：`XxxApplicationService` 方法 | 现状即合规（`CmdExe` 目录 0 个）；单方法 >8 个协作者或出现分支化用例时才拆执行器（§0.3） | 为不存在第二形态的代码先造一层，属反向动机 |
| 审计字段 / 逻辑删除 | 华山版六字段 + `is_deleted` + `@TableLogic`；本仓库存量三字段、物理删除 | 新表一律六字段；存量表 `create_time` / `update_time` 为同义过渡字段，`creator` / `modifier` 由 `operation_log` 承担，逻辑删除未启用（§0.3、C1） | 改存量表属破坏性迁移，需单独授权，不得夹进功能 PR |
| 自检清单 | BW 14 项；FT 22 项；KR 31 条（在分册） | 合并去重为 36 项（其中 8 项领域层设计为 COLA 必查），并补"清单校验方式"小节给出可机判命令与 2026-12-02 基线计数 | 覆盖全部来源检查点，去除重复表述；2026-11-30 新增接口返回值检查项 |
| 文档形态 | BW / FT：全文内嵌；KR：红线 + `docs/` 分册 | 红线 Always-on（§1，MUST）+ 分册按需（默认 SHOULD）+ 任务路由表；分册与本仓库 pom / 目录冲突时，分册为错（§0.1） | 兼顾"必须遵守"与"按需细查"，并给出真源优先级避免文档漂移 |
| 接口返回值类型（2026-11-30 新增） | 三份来源规范仅约束"查询入参 >2 个禁用 `Map`""ORM 不用 `HashMap` 接结果"，未统一约束对外接口返回值 | 对外接口与层间接口（含 Repository）禁止 `Object` / `Map` 及弱类型嵌套，必须返回显式定义的 DTO / VO / 领域对象；集合元素同样需为具名类型 | 弱类型返回值破坏接口契约可读性，无法在编译期校验字段，且与契约层定位冲突；动态结构走 G1 例外登记 |
| 时间字段命名（2026-11-30 修正） | 华山版：`gmt_create` / `gmt_modified`（现在时主动创建 / 过去分词被动更新）；三份来源规范简化为 `create_time` / `update_time` 且未写语义 | 回归华山版定义：新表统一 `gmt_create` / `gmt_modified`（`datetime`），补充语义说明；历史 `create_time` / `update_time` 视为同义过渡字段 | 与文档声明的基线《Java 开发手册》v1.5.0 保持一致；明确语义可避免把"更新时间"当创建时间等误用 |
| 基础字段扩展（2026-11-30 新增） | 华山版强制三字段并给出 `is_deleted` 正例，未定义创建 / 修改人字段 | 扩展为六个必备字段：`creator` / `modifier`（`varchar(64)`）、`is_deleted`（`unsigned tinyint`，1 删除 0 未删除） | 满足审计与逻辑删除的通用需求；类型统一避免各项目自行发挥，`is_deleted` 沿用华山版正例 |
| SNAPSHOT 条款（2026-12-02 修正） | 模板原文"线上不依赖 `SNAPSHOT` 版本"，与本仓库 `1.0.0-SNAPSHOT` 自相矛盾 | 改为"不得依赖**外部** SNAPSHOT"；仓库自身 SNAPSHOT 与发布 tag / 镜像策略见 Part F | 按原文逐字执行即违规，属"照做就错"的模板遗留 |
| CI 门禁表述（2026-12-02 修正） | 模板原文"提交前门禁：`test` + `checkstyle:check` + `spotless:check`" | 实际门禁是 `./mvnw verify` + 前端 `node --check` / `node --test` + `mysql-integration`（MySQL 8 + Flyway）；本仓库**未配置** Checkstyle / Spotless / PMD（G2） | 不得让规范声称存在并不存在的拦截能力，否则评审会误信"已过门禁" |
| 已知版本陷阱位置（2026-12-02 修正） | 模板把具体版本坑写在正文附录 | 迁出为 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)，§2 路由表指向该文件 | 具体版本问题是本仓库事实而非通用基线，属分册内容（G3"项目特有经验沉淀到 docs"） |

## 附录 B 已知版本陷阱（已迁出）

> 原附录 B 的四条（MyBatis-Plus `BaseMapper` 重载歧义、H2 严格模式分页、Flyway 迁移计数同步、H2 / MySQL 双方言四段式）已整体移至 [docs/known-version-pitfalls.md](docs/known-version-pitfalls.md)，并按本仓库实际版本（MyBatis-Plus 3.5.17 / Spring Boot 4.0.8 / H2 2.3.232 / Flyway 顶版 V47）复核。
> 2026-12-02 取证时该文件又补三条本仓库实测事实：MyBatis-Plus 全局 `logic-delete-field: deleted` 已配置但惰性（新增 `deleted` 字段即静默启用逻辑删除，关联 §0.3 与 ADR-006）、Boot 4 默认 Jackson 3 包名 `tools.jackson`、`mvnw package` 不带 `clean` 会复用旧字节码。**红线涉及版本行为时以该文件为唯一落点，本处只保留指针。**
> 迁出理由见附录 A 最后一行；本处只保留指针，不得在正文重新内嵌版本细节，避免两处漂移。
