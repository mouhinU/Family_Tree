# 编码规范（Coding Guideline）

> 本分册是根目录 [AGENTS.md](../AGENTS.md) Part A（基础编码规约）的展开细则，基于《Java 开发手册》v1.5.0（华山版）
> 结合本项目技术栈（见 [tech-stack.md](tech-stack.md)）定制裁剪。**与 AGENTS.md §1 红线冲突时以红线为准**；
> 与 `pom.xml` / 磁盘目录冲突时按 AGENTS.md §0.1 真源优先级回报修订本分册。
> 分层归属 / 对象转化 / 依赖方向等**架构**规则见 [architecture-decisions.md](architecture-decisions.md)（§8 分层与依赖方向）。
> 维护：`@author mouhinU` · 2026-12-02 复核：原分册的 `Document*` / `knowledge.*` 示例属模板来源项目遗留，
> 已整体替换为本仓库实测类名与计数（标注"实测"处均以当次命令输出为准）。

目录：一 命名 · 二 常量 · 三 格式 · 四 OOP · 五 集合 · 六 并发 · 七 注释 · 八 异常 · 九 日志 · 十 方法规范 · 十一 常见反模式

---

## 一、命名规约

### 1.1 基本命名

- 命名不能以下划线 `_` 或美元符号 `$` 开头或结尾。
- 严禁拼音与英文混合，更不允许直接使用中文命名。国际通用名称（如 `hangzhou`）可视同英文。
- 杜绝不规范的缩写，避免望文不知义（反例：`AbsClass`、`condi`）。

### 1.2 风格要求

| 元素                      | 风格             | 正例                                     | 反例                                      |
|-------------------------|----------------|----------------------------------------|-----------------------------------------|
| 类名                      | UpperCamelCase | `UserAuthApplicationService`、`NodeDetailVO` | `userAuthApplicationService`、`NodeDetailVo` |
| 方法名 / 参数名 / 成员变量 / 局部变量 | lowerCamelCase | `localValue`、`getHttpMessage()`        | `LocalValue`、`gethttpmessage()`         |
| 常量                      | 全大写 + 下划线分隔    | `MAX_IMAGE_BYTES`（`PhotoStorage:56`）、`LEGACY_MD5_HASH_LENGTH`（`UserAuthApplicationService:50`） | `maxImageBytes`                         |
| 包名                      | 全小写，单数形式       | `com.mouhin.family.tree.common.util`   | `com.mouhin.Family.Tree.Common.Utils`   |

- 类名例外（保持全大写后缀）：`DO` / `BO` / `DTO` / `VO` / `AO` / `PO` / `UID`。
- 抽象类以 `Abstract` 或 `Base` 开头；异常类以 `Exception` 结尾；测试类以 `Test`
  结尾（测试细则见 [testing-guideline.md](testing-guideline.md)）。
- 枚举类名带 `Enum` 后缀，枚举成员全大写下划线分隔（如 `FamilyMemberRoleEnum.OWNER`、`CrossFamilyLinkProposalStatusEnum.PENDING_VOTES`）。

### 1.3 POJO 布尔属性

- **POJO 类中布尔类型变量不要加 `is` 前缀**，否则部分框架解析会引起序列化错误。
- 反例：`Boolean isDeleted` → 应改为 `Boolean deleted`。

### 1.4 接口与实现

- 端口与 Service 层：接口名不加修饰，实现类用 `Impl` 后缀。**两类端口后缀口径唯一**（AGENTS.md §0.3 / [ADR-003](architecture-decisions.md)）：
  - 数据库端口 `XxxRepository`（`domain.repository`）→ `XxxRepositoryImpl`（`infrastructure.persistence.repository`），正例：`FamilyNodeRepository` / [FamilyNodeRepositoryImpl.java](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/repository/FamilyNodeRepositoryImpl.java)；
  - 外部服务端口 `XxxGateway`（`domain.gateway`）→ `XxxGatewayImpl`，正例：`AiChatGateway` / `SpringAiChatGatewayImpl`（[SpringAiChatGatewayImpl.java:22](../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/ai/SpringAiChatGatewayImpl.java#L22)）。
  - ~~**存量偏差（不批量改名）**：按配置开关注入的"生产 / 回落"成对实现有不带后缀的历史命名~~ **已整改（2026-12-04，见 [整改清单 G20](agents-md-gap-remediation.md)）**：`AliyunSmsGateway` → `AliyunSmsGatewayImpl`（:34）、`LoggingSmsGateway` → `LoggingSmsGatewayImpl`（:22）、`DisabledAiChatGateway` → `DisabledAiChatGatewayImpl`（:19）。当前 `family-tree-infrastructure/src/main` 的 4 个网关实现全部带 `Impl` 后缀（命中 0），"生产 / 回落"成对形态不再构成例外；新写网关实现一律 `XxxGatewayImpl`。
- app 层**无** `CmdExe` / `QryExe`（实测 0 个）：现状 38 个 `XxxApplicationService`（2026-12-04 起，原 37 个）公开用例方法即事务单元（[architecture-decisions.md](architecture-decisions.md) §0 / ADR-005）；拆执行器属条件性升级，**不得**为凑分层新增，也不得为凑"接口 + impl"造空接口（`service.impl` 目录 0 个）。
- 接口方法不加 `public abstract` 等修饰符，保持简洁。

### 1.5 各层方法命名

| 操作     | 前缀                             |
|--------|--------------------------------|
| 获取单个对象 | `get` / `find`                 |
| 获取多个对象 | `list`（复数结尾，如 `listFamilyNodes`） |
| 获取统计值  | `count`                        |
| 插入     | `save` / `insert`              |
| 删除     | `remove` / `delete`            |
| 修改     | `update`                       |

> **现状口径**：`domain.repository` 实测方法名前缀分布为 `find` 83 / `remove` 31 / `count` 31 / `list` 15 / `save` 7 /
> `update` 5 / `exists` 4 / `get` 2 / `delete` 1——即仓储层以 `findByXxx` 系为主（如 `FamilyNodeRepository.findByFamilyId`）。
> 新代码**沿用同一仓储既有前缀**，不得为同一张表并列 `getXxx` 与 `findByXxx` 两套；跨仓储新增时优先 `find` / `list` / `count`。

### 1.6 数据对象与领域模型命名

**基础数据对象：**

- 数据对象：`xxxDO`（xxx 为数据表名）
- 数据传输对象：`xxxDTO`（xxx 为业务领域名称）
- 展示对象：`xxxVO`（xxx 为网页名称）

**领域模型 / COLA 对象命名（本仓库实测正例）：**

| 概念                         | 后缀                  | 正例                                           |
|----------------------------|---------------------|----------------------------------------------|
| 聚合根（Aggregate Root）        | 直接用业务名词，类注释显式标识     | `Family`、`FamilyEvent`、`User`、`CrossFamilyLinkProposal`（实测 4 个标注"聚合根"） |
| 实体（Entity）                 | 直接用业务名词             | `FamilyNode`、`FamilyMember`、`FamilyRelation`（`domain.entity` 共 36 个文件） |
| 值对象（Value Object）          | **不强制后缀**，识别标准＝无 ID + 按值比较 + 不可变 | `InspectionQuota` / `InspectionFinding` / `InspectionSample`（`final` 类 + `final` 属性 + 无 setter）、`AffinityFamilyValueObject` / `OriginFamilyValueObject`（`record`，见 [AffinityFamilyDomainService.java:297-323](../family-tree-domain/src/main/java/com/mouhin/family/tree/domain/service/AffinityFamilyDomainService.java#L297-L323)） |
| 领域服务（Domain Service）       | `DomainService`     | `FamilyTreeDomainService`、`AffinityFamilyDomainService`（共 16 个） |
| 数据库端口 / 实现（infrastructure） | `Repository` / `RepositoryImpl` | `FamilyNodeRepository` / `FamilyNodeRepositoryImpl`（`domain.repository` 共 30 个端口） |
| 外部服务端口 / 实现                | `Gateway` / `GatewayImpl` | `AiChatGateway` / `SpringAiChatGatewayImpl`、`SmsGateway` |
| 领域事件（Domain Event）         | `Event`（过去式）+ 实现 `DomainEvent` | `NodeCreatedEvent`、`FamilyTreeUpdatedEvent`（`domain.event` 21 个文件，其中 20 个为 `record`） |
| 转换器（Converter）             | `Converter`         | `FamilyConverter`、`CrossFamilyLinkConverter`（`infrastructure.converter` 34 个） |
| 请求 / 响应契约                  | `DTO` / `VO`        | `AnniversaryDTO`（入参）、`NodeDetailVO`（出参），统一落 `common.dto`（ADR-001） |
| 应用服务                       | `ApplicationService` | `UserAuthApplicationService`（直接以类暴露，无接口） |

> **本仓库不存在的形态**：`ServiceI` / `ServiceImpl` / `CmdExe` / `QryExe` / `XxxCmd` / `XxxQry` 实测 **0 实例**，属 COLA
> 目标态术语（AGENTS.md §0.3、[ADR-005](architecture-decisions.md) 与 [architecture-decisions.md](architecture-decisions.md) §9
> "未裁决争议"）。**不得**为对齐术语而新增空接口或执行器层。

> 对象**所在分层**与**跨层传递禁令**见 [architecture-decisions.md](architecture-decisions.md) §8。转换器命名不因形态（手写 `final class` 或 MapStruct
> `@Mapper interface`）改变，仍以 `Converter` 结尾。**MapStruct 尚未引入**（根 `pom.xml` 无该依赖）：凭空写 `@Mapper interface` +
> `Mappers.getMapper` 会编译失败；当前统一沿用 `infrastructure.converter` 的手写 `final` 工具类（包级例外见
> [exceptions/EX-20261202-001.yml](exceptions/EX-20261202-001.yml)），引入 MapStruct 属依赖变更，须走 AGENTS.md Part F。

---

## 二、常量定义

- **禁止魔法值**：所有常量必须预先定义，不允许直接出现在代码中。
- `long` / `Long` 赋值时使用大写 `L`，不用小写 `l`。
- 按功能归类维护常量，不要用一个常量类维护所有常量。

---

## 三、代码格式

- **缩进**：采用 4 个空格缩进，禁止使用 tab 字符。
- **大括号**：左大括号前不换行，左大括号后换行，右大括号前换行，右大括号后有 `else` 不换行。
- **单行字符数**不超过 120 个，超出换行时第二行缩进 4 个空格。
- **单方法行数**不超过 **50 行**（硬性，细化见 §十 方法与函数规范）。
- IDE 编码设置 UTF-8，换行符使用 Unix 格式（LF）。

---

## 四、OOP 规约

- 所有覆写方法必须加 `@Override` 注解。
- `equals` 比较：推荐使用 `Objects.equals()`。
- DO
  类属性类型必须与数据库字段类型匹配（数据对象规范见 [data-and-migration-guideline.md](data-and-migration-guideline.md)）。
- POJO 类属性必须使用包装数据类型。
- DO/DTO/VO 等 POJO 类不要设定任何属性默认值。
- 循环体内字符串连接使用 `StringBuilder.append`。

### 4.1 POJO Lombok 注解使用

- **基础 Java 对象（DO / DTO / VO / Cmd / Query 等）的 getter / setter 优先使用 Lombok 注解生成**，不手写样板存取方法，与
  §九 `@Slf4j`、AGENTS.md 红线 #1 / D10（构造器注入 + `final`）保持统一口径。
- **禁止直接使用 `@Data`**。`@Data` 是 `@Getter` + `@Setter` + `@ToString` + `@EqualsAndHashCode` +
  `@RequiredArgsConstructor` 的组合注解，会隐式生成 `equals` / `hashCode` / `toString`，带来三类风险：
    - **`hashCode` 不稳定**：字段可变时对象放入 `Set` / `Map` key 后行为异常；持久化实体尤甚。
    - **`toString` 越界**：递归打印关联对象造成性能损耗，或连带输出敏感字段（口令 / 令牌 / 身份证）导致泄密（见
      [security-guideline.md](security-guideline.md) §7）。
    - **语义隐式漂移**：后续新增字段会静默改变 `equals` / `hashCode` / `toString` 的参与范围，破坏既有契约。
- **按需选用单一注解，用多少声明多少**：

  | 需求                     | 注解                                                                 |
  |------------------------|--------------------------------------------------------------------|
  | 仅读访问                   | `@Getter`                                                          |
  | 读 + 写                  | `@Getter` + `@Setter`                                              |
  | 不可变值对象                 | `@Value`（全 `final` + 全参构造 + getter，无 setter）                       |
  | 构造器                    | `@NoArgsConstructor` / `@AllArgsConstructor` / `@RequiredArgsConstructor`（配合 `final` 字段做构造器注入） |
  | 确需 equals / hashCode   | 显式 `@EqualsAndHashCode`，用 `of` 或 `onlyExplicitlyIncluded` 明确参与字段，禁止隐式全字段纳入 |
  | 确需 toString            | 显式 `@ToString`，用 `exclude` 排除敏感字段与大字段                              |
  | 链式赋值                   | `@Accessors(chain = true)`                                         |

- **正例**（`common.dto` 的 VO 实测 56 个，全部 `@Getter` + `@Setter`、`@Data` 命中 **0**；下面按真实类节选示意，非完整字段清单）：

```java
import lombok.Getter;
import lombok.Setter;

/**
 * 节点详情视图对象（web 响应契约，实际落 common.dto）
 *
 * @author Family-Tree
 * @date 2026-12-02 10:30:00
 */
@Getter
@Setter
public class NodeDetailVO {
    private Long id;            // NodeDetailVO.java:22
    private String name;        // :24
    private Boolean divorced;   // 布尔不加 is 前缀（§1.3），同口径见 :104
}
```

- **反例**（把真实的 `LoginDTO` 换成 `@Data` 会怎样）：

```java
// 禁止：@Data 隐式生成 equals/hashCode/toString，语义不可控且可能泄露敏感字段
@Data
public class LoginDTO {
    private String username;
    private String password; // toString 会连带打印，泄密（真实类为 @Getter + @Setter，见 LoginDTO.java:13-14）
}
```

---

## 五、集合处理

- 覆写 `equals` 必须覆写 `hashCode`。
- **禁止在 `foreach` 循环里进行 `remove` / `add`**，使用 `Iterator` 方式。
- 集合初始化时指定初始大小。
- 使用 `entrySet` 遍历 Map（JDK8+ 使用 `Map.forEach`）。

---

## 六、并发处理

- **线程资源必须通过线程池提供**，不允许自行显式创建线程。
- **线程池不允许使用 `Executors` 创建**，必须通过 `ThreadPoolExecutor` 明确参数。
- **必须回收自定义的 `ThreadLocal` 变量**，使用 `try-finally` 调用 `remove()`。

---

## 七、注释规约

- 类、类属性、类方法注释使用 `/** Javadoc */` 格式。
- **新建或重点修改的 Java 类应补齐 `@author` + `@date` 的 Javadoc**；已有类不强制一次性大改，但新增/关键改动需保持一致。
- 推荐用中文注释，专有名词保持英文。
- **`@author` 取值**：本仓库统一填 **`Family-Tree`**（实测 `src/main` 508 处全部如此，`git config user.name` 的 `mouhinU` 命中 **0**）；
  这是 AGENTS.md 附录 A"`@author` / `@date` 可选、以 Git 元数据为主"落成本仓库口径后的既定写法，**不得**改用个人账号名，也不反向批量删除。
- **`@date` 取值**：填写**编写该注释时的当前系统日期**，格式 **`yyyy-MM-dd`**（实测 508/508 处为日期粒度，无一处带 `HH:mm:ss`）；
  由 AI 生成代码时须以运行环境的实时日期填充，不得沿用示例值或臆造日期。
- TODO / FIXME 标记格式（AGENTS.md A8）：`// TODO (作者, 日期, [预计处理时间]) 描述`。

### 本项目类注释模板（真实形态节选）

```java
/**
 * 并发冲突业务异常（app / domain 抛出，GlobalExceptionHandler 映射为 409）
 *
 * @author Family-Tree
 * @date 2026-12-02
 */
public class ConflictException extends BusinessException {
```

---

## 八、异常处理

- 可通过预检查规避的 `RuntimeException` 不用 `catch` 处理。
- 捕获异常必须处理，不能空 `catch`。
- 使用 `Optional` 防止 NPE。
- 避免直接 `new RuntimeException()`，使用有业务含义的自定义异常。**本仓库异常体系在 `common.exception`（不是 COLA 模板的
  `BizException` / `SysException`）**：
  - 基类 [BusinessException.java:15-29](../family-tree-common/src/main/java/com/mouhin/family/tree/common/exception/BusinessException.java#L15-L29)
    ——`extends RuntimeException`，携带 `errorCode` + `httpStatus`；
  - 子类按状态码定型：`ConflictException` → 409、`ResourceNotFoundException` → 404、`AccessDeniedException` → 403（各自构造器里 `super(code, message, status)`）；
  - 实测抛出量：`throw new BusinessException` **382 处**、`IllegalArgumentException` 14 处、`IllegalStateException` 1 处。
- **对外状态码由 `GlobalExceptionHandler` 统一映射**（[GlobalExceptionHandler.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/GlobalExceptionHandler.java)，`@RestControllerAdvice`）：

  | 异常 | HTTP | 位置 |
  |---|---|---|
  | `BusinessException` | `e.getHttpStatus()`（由抛出方指定） | :33-37 |
  | `DuplicateKeyException` | 409，固定文案"数据已存在或发生冲突，请刷新后重试" | :39-43 |
  | `IllegalArgumentException` | 400，回显 `e.getMessage()` | :45-49 |
  | `NoResourceFoundException` | 404，空响应体 | :51-55 |
  | `HttpRequestMethodNotSupportedException` | 405，固定文案 | :63-67 |
  | `MethodArgumentNotValidException` | 400，`field: message` 以 `; ` 拼接 | :69-76 |
  | `HandlerMethodValidationException` | 400，聚合 `getParameterValidationResults()` 的字段消息 | :86-95 |
  | `MethodArgumentTypeMismatchException` | 400，固定文案"请求参数格式不正确"（日志只记参数名与目标类型） | :105-110 |
  | `HttpMessageNotReadableException` | 400，固定文案"请求体格式不正确"（日志只记最内层异常类型，不落 Jackson 原文） | :120-124 |
  | `ServletRequestBindingException` | 400，固定文案"缺少必需的请求参数"（承接"缺必需 `@RequestParam`"） | :133-137 |
  | `MissingServletRequestPartException` | 400，固定文案"缺少必需的上传文件"（multipart 但不带文件部件） | :146-150 |
  | `MultipartException` | 400，固定文案"请求不是有效的文件上传"（以 JSON 调用 multipart 端点） | :158-162 |
  | `HttpMediaTypeNotSupportedException` | 415，固定文案"请求内容类型不被支持" | :170-174 |
  | 泛化 `Exception` | 500，固定文案"系统内部错误"（堆栈只落日志不外泄） | :176-180 |

  行号锚点取证 2026-12-06（同日补入 `HandlerMethodValidationException` 行——该条随台账 G26 第二批落地却漏登记本表；
  末六行随同日修复客户端畸形请求返回 500 新增，见台账 G32）。
  **新增任何 Spring MVC 侧的客户端错误异常类型时须同步补处理条**：缺条不是"少一条文案"，而是让该请求落进兜底分支
  → HTTP 500 + ERROR 级堆栈，把用户笔误伪装成系统故障（同一族缺陷已累计三批踩中：405 条、`HandlerMethodValidationException` 批、本批五型，见
  [known-version-pitfalls.md](known-version-pitfalls.md) 的"参数校验"与"参数绑定 / 请求体解析"两行）。回归锚：
  [MalformedRequestTest.java](../family-tree-web/src/test/java/com/mouhin/family/tree/web/config/MalformedRequestTest.java)
  （standalone MockMvc 5 例：非数字路径变量、截断 JSON、以 JSON 打上传端点、multipart 缺 `file` 部件、`text/plain` 请求体，
  逐例断 4xx 与文案且 app 层零调用）。

- 业务态冲突（如成员已绑定其他节点、重复提交提案、家族已冻结 / 归档）抛 `ConflictException` 或 `BusinessException(..., 409)`；
  参数非法抛 `IllegalArgumentException`（自动映射 400）；越权抛 `AccessDeniedException`。分层职责见 AGENTS.md D9。

---

## 九、日志规约

- **口径（AGENTS.md 红线 #5）**：类上加 Lombok `@Slf4j`——编译期自动生成名为 **`log`** 的静态字段，直接
  `log.debug(...)`，无需 import `Logger` / `LoggerFactory`；**不得**再新增手写 `LoggerFactory` 声明。
- **现状实测（2026-12-05 复跑，取代 2026-12-02 的双轨口径）**：`family-tree-*/src/main` 内显式
  `LoggerFactory.getLogger` 命中 **0**、`org.slf4j` 显式 import 命中 **0**、`@Slf4j` 命中 **62** 个类
  （`src/main` 共 538 个 Java 文件，其余类无日志需求）。演进链：2026-12-02 登记 68 个文件并走
  [exceptions/EX-20261202-002.yml](exceptions/EX-20261202-002.yml) 包级豁免 → 2026-12-05 随台账 G14 余项删死类
  降至 67 → **同日经用户点名授权随台账 G09 全量改写归零，该例外记录已 `status: revoked`**。
  因此本仓库**不再有"保持该类既有形态"的分支**：任何类需要日志即加 `@Slf4j`，字段名一律 `log`。
- 改写为纯样板替换：未改任何日志语句、级别或参数；其中 5 个类的 `logger` 字段零调用（死字段），
  按红线 #5 直接删除而未加 `@Slf4j`，故 `@Slf4j` 类数（62）少于原声明数（67）。
- `@Slf4j` 底层仍是 SLF4J API，故仍**不得**直接依赖 Log4j / Logback API。

```java
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class XxxApplicationService {
    public void bindNode(Long familyId, Long nodeId) {
        log.info("Binding node {} for family {}", nodeId, familyId);
    }
}
```

- 日志输出使用占位符 `{}`，**禁止 `+` 字符串拼接**：`log.info("Binding node {} for family {}", nodeId, familyId)`。
- 一般无需手工判级；仅当参数需要昂贵计算时才用 `log.isXxxEnabled()` 守卫。
- 异常日志把异常对象作为**最后一个参数**传入以保留堆栈：`log.error("绑定节点失败, familyId={}, nodeId={}", familyId, nodeId, e)`（勿
  `+ e.getMessage()` 而丢栈）。
- **禁止记录敏感信息**（口令、令牌、验证码、完整手机号），安全日志约束见
  [security-guideline.md](security-guideline.md) §7（`AliyunSmsGatewayImpl.java:95` 即按 `maskPhone(phone)` 记录）。

---

## 十、方法与函数规范（硬性）

> 以下为**不可协商**的硬约束，覆盖并细化第三、四章相关条目（2026-09-21 新增）。

1. **方法名 ≤ 50 字符**。在见名知意的前提下尽量精炼；禁止无意义缩写（§1.1）。名称逼近上限通常意味着职责过重，应拆分为更小的方法。

2. **方法体 ≤ 50 行**（不含空行与注释）。超过即按单一职责拆出私有方法；此条为硬性上限。

3. **参数个数 ≤ 5，且 > 3 即封装**。
    - 参数超过 3 个时，统一封装为请求对象传入（client 层 `XxxCmd` / `XxxQuery`，或 app 内部参数 DTO）；
    - 5 个为绝对上限，达到即必须重构；
    - 避免布尔开关参数（`boolean` flag）——调用点语义模糊，必要时拆成两个方法或用枚举表达意图。

4. **优先编写纯函数**：**相同的输入永远产生相同的输出**，且不产生副作用——不修改入参、不读写可变全局状态、不做 I/O。
    - 确需副作用时（DB / 网络 / 文件 / 系统时间 / 随机数），将其**收敛到系统边界**（infrastructure 的 `Gateway`
      与外部调用），核心计算逻辑保持纯；
    - 该原则与 COLA「domain 层纯净」一致，分层见 [architecture-decisions.md](architecture-decisions.md) §8，事务边界见 [ADR-005](architecture-decisions.md)。

> 例外：框架入口（`main`、Controller 方法）、`equals` / `hashCode` /
> 构造器等样板方法以表达清晰为先，可适度放宽行数与参数限制，但仍受命名与"优先纯函数"意图约束。

---

## 十一、常见反模式（反例 → 正解）

以下均为本项目高频踩坑点，生成 / 审查代码时优先排查：

| 反模式                                                   | 危害                                | 正解                                                                              |
|-------------------------------------------------------|-----------------------------------|---------------------------------------------------------------------------------|
| 字段 `@Autowired` 注入                                    | 隐藏依赖、难以测试、启动期 NPE                 | 构造器注入 + `final`，面向接口（AGENTS.md 红线 #1 / D10）；**测试类同口径**，集成测试用类级 `@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)` 装配（[testing-guideline.md](testing-guideline.md) §3，2026-12-05 随台账 G24 收口） |
| `Executors.newXxxThreadPool` / 循环内 `new Thread`       | 无界队列 / OOM、线程失控                   | `ThreadPoolExecutor` 显式参数（§六）                                                   |
| `foreach` 里 `remove` / `add`                          | `ConcurrentModificationException` | `Iterator.remove()` 或 `removeIf`（§五）                                            |
| SQL 用 `${}` 拼接、`SELECT *`                             | 注入 + 无谓 IO                        | 一律 `#{}`，动态列走白名单，显式列字段（[data-and-migration-guideline.md](data-and-migration-guideline.md) §二、[security-guideline.md](security-guideline.md) §9）                        |
| DO 出现在 app / adapter                                  | 破坏分层、泄漏表结构                        | 层边界转化 `Entity/DTO/VO`（[architecture-decisions.md](architecture-decisions.md) §8 转换链）                                          |
| 一个 Service 方法堆完整用例、事务里裹 LLM / 外部 IO                   | 长事务占连接、超时连锁回滚                     | 一个公开用例方法 = 一个事务单元（app 层 `XxxApplicationService`，[ADR-005](architecture-decisions.md)），事务收窄、外部 IO 移出事务（AGENTS.md 红线 #14）                                     |
| 手写 `LoggerFactory.getLogger` / 日志用 `+` 拼接 / 打印口令 · 令牌 | 样板冗余、性能损耗 + 泄密                    | 类上 `@Slf4j`（字段 `log`）+ 占位符 `{}`，敏感信息脱敏（§九、[security-guideline.md](security-guideline.md) §7）                          |
| 空 `catch` / 裸 `new RuntimeException`                  | 吞异常、无业务语义                         | 记录或转译；用 `BusinessException` / `ConflictException`（AGENTS.md A9 / D9）            |
| 魔法值散落各处                                               | 不可维护、易漂移                          | 归类预定义常量（§二）                                                                     |
| 基础对象直接用 `@Data`                                         | 隐式生成 equals/hashCode/toString，语义漂移 + 敏感字段泄露 | 按需 `@Getter` / `@Setter` / `@Value`，确需时显式 `@EqualsAndHashCode`（§4.1）            |
| POJO 布尔写成 `isDeleted`                                 | 部分框架序列化歧义                         | 去 `is` 前缀：`deleted`（§1.3）                                                       |
| 类缺 `@author` / `@date`                                | 无法溯源                              | 补 Javadoc（§七）                                                                   |
