# AGENTS.md — 通用编码规范

> **架构基线**：统一采用 **COLA**（adapter / app / client / domain / infrastructure），并吸收传统分层的接口/impl 规约与 DDD 的领域建模能力；不再保留多套并行架构模板。
> **合并原则**：取三份的共同要求为基线；冲突处择一并记录理由（见附录 A）；项目特有的包名、版本号、模块名、人员名一律泛化。
> **基线**：《Java 开发手册》v1.5.0（华山版）。
> **所有 AI 生成的代码必须严格遵循本规范。**
---

## 0. 项目配置（引入项目时必填）

### 0.1 项目信息

| 项目 | 值 |
|---|---|
| 项目名称 | `<填写>` |
| 技术栈 | `<如 Spring Boot x / Java 21 / MyBatis-Plus x / ...>` |
| 架构基线 | COLA（adapter / app / client / domain / infrastructure） |
| 包名前缀 | `<如 com.example.project>` |
| 模块清单 | `<填写>` |
| 分册索引 | `<如 docs/architecture-decisions.md>` |


### 0.2 COLA 核心原则

- 上层依赖下层，禁止反向依赖与跨层调用。
- domain 层纯净，不依赖 app / adapter / infrastructure / 存储实现。
- Gateway 接口定义在 domain，`GatewayImpl` 实现在 infrastructure。
- app 层只做分发与编排，用例落单一 `CmdExe` / `QryExe`，写库事务在 Executor。
- DO 不越过基础设施层；转换只在层边界发生。
- 转换器优先 MapStruct；手写转换器须为 `final` 工具类并在 Javadoc 登记例外。
- 构造器注入 + 面向接口，禁止字段 `@Autowired`。
- 一个用例对应一个事务单元；长耗时外部调用在事务外处理。

---

## 1. 不可协商的核心红线（Always-on）

> 以下 17 条无需翻分册即须遵守。来源：三份规范的共同底线 + Knowledge_Repository 核心红线 + 冲突决策（附录 A）+ 后续新增基线约束。

1. **构造器注入、面向接口**，禁止字段 `@Autowired`。
2. **禁止魔法值**；常量全大写下划线，按功能归类维护。
3. **4 空格缩进**，单行 ≤120 字符，UTF-8 + LF 换行。
4. **方法目标值**：方法名 ≤50 字符，方法体目标 ≤50 行，参数 ≤5（>3 建议封装为 `Cmd` / `Query` / 参数对象）；优先纯函数，副作用收敛到基础设施边界。允许例外，需在 PR 说明并由 reviewer 批准。
5. **日志优先 Lombok `@Slf4j`** + 占位符 `{}`；不使用 Lombok 或需自定义 logger 名称的特殊场景允许 `LoggerFactory`，但须在 PR 描述中说明理由。**严禁**在日志或响应中回显口令、令牌等敏感信息。
6. **SQL 参数一律 `#{}`**，禁止把请求入参直接拼进 SQL；动态列名 / 排序须白名单校验后再拼，禁止裸 `${}`；**禁止 `SELECT *`**。
7. **POJO 布尔属性不加 `is` 前缀**；数据库字段用 `is_`，在映射层处理。
8. **线程资源必须通过线程池提供**，使用 `ThreadPoolExecutor` 显式构造并命名线程，禁止 `Executors` 工厂；自定义 `ThreadLocal` 必须在 `finally` 中 `remove()`。
9. **禁止在 `foreach` 中 `remove` / `add`**，使用 `Iterator` 或 Stream；并发场景加锁。
10. **`switch` 必须有 `default`**，每个 `case` 必须以 `break` / `continue` / `return` 终止或注释说明 fall-through；`if` / `else` / `for` / `while` / `do` **必须使用大括号**。
11. **异常必须处理**，禁止空 `catch`；禁止在 `finally` 中使用 `return`。
12. **DO 不越过基础设施层**；转换只在层边界。转换器优先 MapStruct，保留 `final class` 手写形态的场景须在 Javadoc 登记例外并说明理由。
13. **domain 层保持纯净**：不依赖 app / adapter / infrastructure；Gateway 接口在 domain，`GatewayImpl` 在 infrastructure。
14. **长耗时外部调用不得置于数据库事务内**：含 LLM / 外部 IO 的用例应在事务外处理或异步化，并在设计文档中说明。
15. **前端实时通信优先级**（涉及推送 / 进度 / 长连接时）：优先 SSE；仅明确需要双向低延迟或双工流控时用 WebSocket；轮询仅作兜底，须说明原因并限制频率。新增通道需写明选择理由、退化方案、超时 / 重连策略。
16. **安全底线**：用户请求参数必须校验；敏感数据必须脱敏；表单 / AJAX 提交必须 CSRF 校验。
17. **接口返回值必须是显式定义的类型**：对外接口（Controller / RPC / 开放 API）及层间接口（Service / Gateway）禁止以 `Object`、`Map` 及其实现类作为返回类型，也禁止 `List<Map<String, Object>>` 等弱类型嵌套；必须返回字段语义明确的 DTO / VO / 领域对象（集合元素同样需为显式类型），Controller 统一包裹 `Result`。确需动态结构的场景须走 G1 例外登记。

---

## 2. 任务路由（按改动类型查分册）

| 任务类型 | 必查章节 / 分册 |
|---|---|
| 新增或修改字段、SQL、索引、迁移 | Part C + `docs/data-and-migration-guideline.md` |
| 新增接口、DTO / VO、参数校验、返回值类型 | 红线 #17 + Part A4 + Part D6 / D7 |
| 涉及线程、异步、定时任务 | Part A6 |
| 涉及权限、登录、支付、用户输入 | Part B + `docs/security-guideline.md` |
| 新增模块、调整依赖 | Part D + Part F |
| 引入第三方库、版本升级 | Part F + 第 G1 节 |
| 架构争议、跨层调用 | Part D1 / D2 + `docs/architecture-decisions.md` |
| 聚合 / 领域事件 / 领域模型设计 | Part D3 + Part D8 |
| 前端实时通信选型 | 红线 #15 + 设计说明文档 |
| 发布前自检 | 代码生成检查清单 + `docs/code-review-checklist.md` |

> 项目应把上表分册路径替换为实际路径。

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

- Service / Gateway 层：接口名不加修饰，实现类用 `Impl` 后缀。正例：`CacheGatewayImpl` 实现 `CacheGateway`。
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

> 仓储接口统一以 Gateway 命名（COLA 术语），兼容 `Repository` / `RepositoryImpl` 的历史写法；参数与返回值必须是领域对象。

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
- **单方法行数**目标 ≤50 行（见红线 #4）。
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

**线程池配置示例**（名称按项目替换）：

```java
@Bean("<项目名>Executor")
public ThreadPoolExecutor projectExecutor() {
    return new ThreadPoolExecutor(
        4,                                    // corePoolSize
        8,                                    // maximumPoolSize
        60L, TimeUnit.SECONDS,               // keepAliveTime
        new LinkedBlockingQueue<>(1024),      // workQueue
        new ThreadFactoryBuilder().setNameFormat("<项目名>-pool-%d").build(),
        new ThreadPoolExecutor.CallerRunsPolicy()
    );
}
```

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
- 语句覆盖率目标 70%，核心模块 100%。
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
- **表必备基础字段（6 个）**：华山版基线三字段 + 本项目扩展三字段。
  - `id`：必为主键，类型 `bigint unsigned`，单表时自增、步长为 1；分库分表场景使用分布式 ID（如 `varchar`）。
  - `gmt_create`：类型 `datetime`，"现在时"表示主动创建，记录插入时间。
  - `gmt_modified`：类型 `datetime`，"过去分词"表示被动更新，记录最后更新时间；更新记录时必须同步维护（见 C4）。
  - `creator`：创建人标识，类型 `varchar(64)`（存用户 ID 或账号）；与 `gmt_create` 同时写入，插入后不得修改。
  - `modifier`：最后修改人标识，类型 `varchar(64)`；与 `gmt_modified` 同时刷新，每次记录变更都必须更新（见 C4）。
  - `is_deleted`：逻辑删除标记，类型 `unsigned tinyint`，1 表示删除、0 表示未删除（华山版正例）；POJO 中映射为 `deleted`，不加 `is` 前缀（见红线 #7）。
  - 历史表中已有的 `create_time` / `update_time` 视为同义字段，新表一律使用 `gmt_create` / `gmt_modified`。
- 表命名遵循"业务名称_表的作用"：`alipay_task`、`trade_config`。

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
- POJO 布尔属性不加 `is`，数据库字段加 `is_`，在 `resultMap` 中映射。
- 必须定义 `resultMap`，不用 `resultClass` 直接返回。
- SQL 参数使用 `#{}`，**禁止 `${}`**（防 SQL 注入）。
- 不允许 `HashMap` / `Hashtable` 作为查询结果输出；查询结果必须映射到显式定义的 DO / DTO（见红线 #17）。
- 创建时写入 `gmt_create` / `creator`，更新记录时必须同时刷新 `gmt_modified` / `modifier`；建议由审计拦截器或框架自动填充，业务代码不得手动覆盖其语义。
- 不写大而全的更新接口，只更新有改动的字段。
- `@Transactional` 不滥用，考虑回滚方案（缓存、搜索引擎、消息补偿等）。
- 层边界转换器优先 MapStruct；手写 `final` 工具类须在 Javadoc 登记例外。

---

## Part D COLA 架构与工程结构

> 架构基线固定为 COLA。传统分层的接口 / impl 规约与 DDD 的领域建模能力已融入以下各节，不再作为独立模板存在。层职责以 `docs/architecture-decisions.md` 为准。

### D1 模块结构与术语映射

| COLA 术语 | 常见物理模块 |
|---|---|
| adapter | `<项目>-web` |
| app | `<项目>-application` |
| client | `<项目>-client` |
| domain | `<项目>-domain` |
| infrastructure | `<项目>-infrastructure` |
| common | `<项目>-common`（被全局依赖，不依赖任何业务模块） |

**依赖方向**：`adapter` → `app` → `domain` ← `infrastructure`；`client` 存放对外暴露的 DTO / API 契约，被 adapter 与 app 依赖；`common` 被所有层依赖。

### D2 分层职责与依赖方向

| 层级 | 职责 | 依赖方向 |
|---|---|---|
| adapter（表现层） | 处理 HTTP 请求 / 响应，基本参数校验，会话管理，调用 app 层，返回 `Result<VO>`。不包含业务逻辑。 | → app |
| app（应用层） | 实现用例，编排领域对象，控制事务边界，权限校验，DTO ↔ 领域对象转换。不包含业务规则。 | → domain + infrastructure |
| domain（领域层） | 核心业务逻辑（实体、值对象、聚合根、领域服务、网关接口、领域事件）。不依赖基础设施。 | 仅依赖 common |
| infrastructure（基础设施层） | 实现 Gateway 接口，操作数据库（Mapper + DO），DO ↔ 领域对象转换。不含业务规则。 | → domain（实现其接口） |
| client（契约层） | 对外暴露的 DTO、API 契约。 | 被 adapter / app 依赖 |
| common（公共模块） | 通用工具、常量、枚举、异常基类、DTO / VO。 | 被所有层依赖 |

- 上层依赖下层，禁止反向依赖与跨层调用。
- 依赖方向的变更必须评审并沉淀到 `docs/architecture-decisions.md`。

### D3 domain 层规范（融合 DDD 领域建模）

**纯净性约束**：

- 不依赖 app / adapter / infrastructure；不引用框架注解与存储实现。
- Gateway 接口定义在 `domain.gateway` 包，参数和返回值均为领域对象，严禁出现 DO 或 DTO。
- 领域服务可用 `@Service` 管理，前提是不依赖基础设施。

**实体与聚合根**：

- 属性为 `private`，使用 `@Getter` + `@Setter`（禁止 `@Data`）；基于 ID 重写 `equals` / `hashCode`。
- 业务校验方法体现在实体中（如 `validateForCreate()`），禁止只有 getter / setter 的贫血实体。
- 状态修改通过业务方法完成，而非直接 setter。
- 聚合根在类注释中显式标识，是唯一对外暴露的入口。

**值对象**：

- 不可变：`final` 类 + `final` 属性 + 无 setter。
- 以业务概念命名，后缀 `ValueObject`。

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

- Service 只做分发，用例编排落单一 `CmdExe` / `QryExe`，命名见 A1.7。
- 每个方法对应一个用户用例，写库事务在 Executor。
- 主要职责：参数校验、权限检查、调用领域服务 / Gateway、DTO ↔ 领域对象转换、发布领域事件。
- 禁止直接操作 DAO 或 Mapper，必须通过 Gateway 接口；不包含业务规则。
- 构造器注入，不使用 `@Autowired` 字段注入。
- 采用接口 + impl 分层：接口定义在 `app.service` 包，实现类在 `app.service.impl` 包；adapter 注入接口类型。

### D5 infrastructure 层规范（技术实现与转换）

- Gateway 实现类以 `GatewayImpl` 结尾（兼容历史 `RepositoryImpl`），实现 domain 层定义的接口，`@Repository` 注解。
- 使用 DO 实体与 Mapper 访问数据库；DO 属性类型必须与数据库字段类型匹配。
- DO ↔ 领域对象转换优先 MapStruct（`@Mapper interface` + `Mappers.getMapper` 静态 `INSTANCE` 访问）。
- 需要手写 Converter 时，放在 `infrastructure.converter` 包，使用 `final` 工具类提供 `toDomain()` / `toDO()` / `toDomainList()` 静态方法，并在 Javadoc 登记例外（格式见 G1）。
- 不得包含业务规则，只负责技术实现。
- 分页查询使用 `selectCount` + `selectList` + `LAST "LIMIT x OFFSET y"`；注意 H2 严格模式下 `selectCount` 不能带 `ORDER BY`。

### D6 adapter 层规范（接口适配与统一返回）

- Controller 负责 HTTP 请求 / 响应、基本参数校验、会话管理，调用 app 层接口，不包含业务逻辑。
- 接口 + impl 分层：app 层接口定义在 `service` 包，实现在 `service.impl` 包；Controller 注入接口类型，由容器匹配实现。
- 统一返回 `Result<VO>`；`VO` 必须是字段语义明确的具名对象，禁止 `Object` / `Map` 及其弱类型嵌套（见红线 #17）；错误码 + 错误信息由全局异常处理器生成。
- 批量操作接口必须限制入参大小；参数超过 2 个的查询必须使用 Query 对象。
- 涉及 SSE / WebSocket / 轮询的通信通道，按红线 #15 选型并在设计说明中记录理由、退化方案与超时 / 重连策略。

### D7 client 层与领域模型分布

**层间转换链**：`adapter VO⇄DTO` → `app DTO⇄Entity` → `infra Entity⇄DO`。DO 不越过 infrastructure。

| 模型 | 说明 | 所在层 / 模块 |
|---|---|---|
| DO | 与数据库表一一对应 | infrastructure |
| Entity | 领域实体，含业务校验方法 | domain |
| ValueObject | 值对象，不可变 | domain |
| Gateway / Impl | 网关接口 / 实现 | domain / infrastructure |
| DTO | 数据传输对象（请求入参） | client / app |
| VO | 展示层对象（响应出参） | adapter / client |
| Query | 查询对象（超过 2 个参数禁止用 Map） | 各层接收 |
| Converter | DO ↔ 领域对象转换器 | infrastructure |

### D8 事务与并发

- 事务边界在 app 层，一个 `CmdExe` 方法代表一个事务单元。
- 聚合内并发修改由 infrastructure 层通过乐观锁 / 悲观锁实现。
- 跨聚合事务通过领域事件和最终一致性解决。
- 含 LLM / 外部 IO 的长耗时用例不得置于数据库事务内；建议 >200ms 的外部调用异步化或在事务外处理，并在设计文档中说明处理方式。
- 所有 Spring Bean 构造器注入、面向接口；domain 层保持纯净。

### D9 分层异常处理

| 层级 | 异常处理方式 |
|---|---|
| infrastructure 层 | 不捕获或 `catch(Exception e)` → 转为持久化异常，不打印日志 |
| domain 层 | 业务校验失败抛出 `BusinessException` |
| app 层 | 编排用例，捕获领域异常后向上抛出或处理；必须记录出错日志（含参数信息） |
| adapter 层 | 不继续往上抛异常，由全局处理器统一转化为 `Result`（错误码 + 错误信息） |
| client / API | 异常处理成错误码 + 错误信息返回 |

### D10 依赖注入

- 所有 Spring Bean 使用构造器注入，面向接口。
- app 层注入领域服务接口和 Gateway 接口；adapter 层注入 app 层接口。
- 禁止字段 `@Autowired`；domain 层不引用 infrastructure 注解。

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

- 依赖版本统一在父 POM `<dependencyManagement>` 中管理。
- 子模块 POM 不指定版本号，继承父 POM。
- 禁止同一 `GroupId` + `ArtifactId` 出现不同 `Version`。
- 线上不依赖 `SNAPSHOT` 版本。
- 同族依赖使用统一版本变量（如 `${spring.version}`）。
- **谨慎变更框架 / JDK 版本**；重大变更需提交变更提案（含影响评估、回退计划、测试覆盖）并获得架构 / 负责人审批。
- 依赖清单以 `docs/tech-stack.md` 为准。

---

## Part G 项目级扩展机制

### G1 例外登记

红线允许例外，但必须留痕。两种路径：

1. **PR 说明 + reviewer 批准**：适用于方法长度、日志实现、通信选型、接口返回动态结构等实现层例外。
2. **Javadoc 登记 + 理由**：适用于架构层例外（如手写 Converter 替代 MapStruct），格式：

```java
/**
 * 例外登记（红线 #12）：手写 Converter。
 * 理由：<填写具体原因>
 */
```

- 持久化例外记录到 `docs/exceptions/`，按 `_template.yml` 格式填写。
- 例外不得成为默认路径；同类例外反复出现时应修订基线而非持续豁免。

### G2 CI 检查建议

- 提交前门禁：`test` + `checkstyle:check` + `spotless:check`。
- 高风险改动（权限 / 租户隔离 / 配置隔离）应有独立测试标签与 CI job，提供快速信号。
- 迁移类改动需配套 Flyway 冒烟测试，迁移计数在多处同步时须保持一致。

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
3. 领域模型后缀是否符合 DO / DTO / VO / Query / Entity / Gateway / CmdExe？
4. 包名是否全小写单数、无拼音英文混合？
5. 接口与实现是否按 `Impl` 后缀分层，adapter 是否注入接口类型？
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

20. 表是否包含 `id`、`gmt_create`、`gmt_modified`、`creator`、`modifier`、`is_deleted` 六个基础字段（含类型与语义）？索引命名是否规范？
21. ORM 是否定义 `resultMap`？是否避免 `HashMap` 接收结果？更新是否同步刷新 `gmt_modified` / `modifier`？
22. DO 是否未越界？层间转换是否优先 MapStruct，手写是否登记例外？
23. 依赖方向是否正确？是否存在反向依赖或 domain 依赖 infrastructure？
24. 长耗时外部调用是否置于数据库事务外？
25. 是否使用构造器注入？是否存在字段 `@Autowired`？

**领域层设计（COLA 必查）**

26. 领域模型是否放在 domain 层？DO 与领域对象是否分离？
27. 实体是否通过业务方法修改状态，而非直接 setter？是否为贫血实体？
28. 值对象是否不可变（`final` 类 + `final` 属性 + 无 setter）？
29. Gateway 接口是否定义在 domain、实现在 infrastructure？参数和返回值是否为领域对象（不含 DO / DTO）？
30. CmdExe / QryExe 是否只做编排（不含业务规则），事务边界是否在 app 层？
31. 跨聚合通信是否通过领域事件（避免直接调用）？
32. 聚合根是否唯一对外暴露，事务边界是否控制在单聚合内？
33. 领域对象转换是否通过 MapStruct 或登记的 Converter 完成？

**提交前**

34. 单元测试是否遵循 AIR / BCDE？覆盖率是否达标？高风险改动是否有负向用例？
35. Maven 版本是否由父 POM 管理？是否存在 `SNAPSHOT`？
36. 高风险改动是否已登记例外 / 完成审批？框架或 JDK 版本变更是否提交提案？

---

## 附录 A 决策与基线变更记录

> 记录三份来源规范存在分歧时的取舍，以及后续新增的基线约束，避免后续引入项目时反复争论。

| 维度 | 来源分歧 | 本模板决策 | 理由 |
|---|---|---|---|
| 日志方案 | BW / FT：`SLF4J` + `LoggerFactory` 显式声明；KR：优先 `@Slf4j` | 优先 `@Slf4j`，特殊场景允许 `LoggerFactory` 但须 PR 说明 | 保留 KR 的现代写法，同时不牺牲自定义 logger 的逃生通道 |
| `@author` / `@date` | BW / FT：所有类必须添加；KR：可选，鼓励 Git 元数据 | 可选；公共类须完整 Javadoc | 避免无意义 churn，同时保留公共 API 的文档要求 |
| 方法体长度 | BW / FT：推荐 ≤80 行；KR：目标 ≤50 行 | ≤50 行目标 + 参数 ≤5 + 方法名 ≤50 字符 | 从严取值，且明确为"目标"并允许 PR 说明例外 |
| 依赖注入 | BW：Controller 注入接口（未强制构造器）；FT / KR：强制构造器注入 | 强制构造器注入 + 面向接口，禁止字段 `@Autowired` | 可测试性与依赖可见性更好 |
| 层间转换 | BW：未规定；FT：`final` 工具类 Converter；KR：优先 MapStruct | 优先 MapStruct，手写须登记例外 | 减少样板代码，同时保留复杂场景的手写路径 |
| 架构风格 | BW：传统分层；FT：DDD；KR：COLA | 统一采用 COLA 骨架，吸收传统分层的接口 / impl 与 Query 对象规约、DDD 的实体 / 值对象 / 聚合 / 领域事件 | 三份规范同根，差异主要在领域建模深度；一套骨架可避免多模板并存导致的规则分裂 |
| 自检清单 | BW 14 项；FT 22 项；KR 31 条（在分册） | 合并去重为 36 项，其中 8 项领域层设计为 COLA 必查 | 覆盖全部来源检查点，去除重复表述；2026-11-30 新增接口返回值检查项 |
| 文档形态 | BW / FT：全文内嵌；KR：红线 + `docs/` 分册 | 红线 Always-on + 分册按需 + 任务路由表 | 兼顾"必须遵守"与"按需细查"，避免文档过厚 |
| 接口返回值类型（2026-11-30 新增） | 三份来源规范仅约束"查询入参 >2 个禁用 `Map`""ORM 不用 `HashMap` 接结果"，未统一约束对外接口返回值 | 对外接口与层间接口禁止 `Object` / `Map` 及弱类型嵌套，必须返回显式定义的 DTO / VO / 领域对象；集合元素同样需为具名类型 | 弱类型返回值破坏接口契约可读性，无法在编译期校验字段，且与 COLA 契约层定位冲突；动态结构走 G1 例外登记 |
| 时间字段命名（2026-11-30 修正） | 华山版：`gmt_create` / `gmt_modified`（现在时主动创建 / 过去分词被动更新）；三份来源规范简化为 `create_time` / `update_time` 且未写语义 | 回归华山版定义：新表统一 `gmt_create` / `gmt_modified`（`datetime`），补充语义说明；历史 `create_time` / `update_time` 视为同义过渡字段 | 与文档声明的基线《Java 开发手册》v1.5.0 保持一致；明确语义可避免把"更新时间"当创建时间等误用 |
| 基础字段扩展（2026-11-30 新增） | 华山版强制三字段并给出 `is_deleted` 正例，未定义创建 / 修改人字段 | 扩展为六个必备字段：`creator` / `modifier`（`varchar(64)`）、`is_deleted`（`unsigned tinyint`，1 删除 0 未删除） | 满足审计与逻辑删除的通用需求；类型统一避免各项目自行发挥，`is_deleted` 沿用华山版正例 |

## 附录 B 已知版本陷阱

> 这些是来源项目中出现过的具体版本问题，仅在命中相同版本时适用；升级后需重新核对。

| 场景 | 现象 | 处理 |
|---|---|---|
| MyBatis-Plus 3.5.x `BaseMapper` | `insert(T)` / `insert(Collection<T>)` 重载导致 Mockito 编译歧义 | 使用显式泛型 `ArgumentMatchers.<EntityDO>any()` |
| H2 严格模式分页 | `selectCount` 携带 `ORDER BY` 报错 | 分页使用 `selectCount` + `selectList` + `LAST "LIMIT x OFFSET y"`，count 不带 `ORDER BY` |
| Flyway 迁移计数 | 迁移文件数量在各处硬编码，易不同步 | 冒烟测试的期望计数、版本区间显示名、最终版本断言、幂等注释四处同步 |
| 多数据源方言 | H2 与 MySQL 的 DDL 语法差异 | 建表 / 改表采用双方言四段式：`ADD COLUMN NULL` → 回填 → 重建索引 → `MODIFY NOT NULL DEFAULT` |
