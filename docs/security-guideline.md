# 安全注意事项（Security Guideline）

> **本仓库真实攻击面**。上一版分册整体拷自 `knowledge-*` 项目，内文把 Milvus 过滤表达式、MinIO 对象键、Apache Tika
> `tika.detect()`、200MB 上传上限、`X-Admin-Token` / `X-Student-Token` 考生令牌写成"既定防线"——本仓库这五类东西
> **一个都不存在**（2026-12-02 实测五个 pom 与 `src/main` grep 命中 0）。文档声称不存在的防护，比没有防护更危险：
> 评审会据此放行。现版本逐条给出可复核的文件与行号。
> **复核时间**：2026-12-02。真源优先级见 [AGENTS.md §0.1](../AGENTS.md)：代码 > 配置 > 本文件。
> 技术栈见 [tech-stack.md](tech-stack.md)，架构口径见 [architecture-decisions.md](architecture-decisions.md)。

---

## 1. 请求进入业务代码前的防线顺序

`servlet` 过滤器按 `order` 升序构成洋葱圈；拦截器在过滤器之后、Controller 之前执行。**新增防线时必须核对落点**，
放在拦截器之后即等于给豁免前缀留了口子（红线 #16 的历史事故成因）。

| 顺序 | 组件 | 注册处 | 职责 |
|---|---|---|---|
| `Integer.MIN_VALUE` | `SessionWriteReleaseFilter` | [WebMvcConfig.java:97-104](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L97) | `finally` 释放会话写锁；刻意排在 Spring Session 之前，使 `finally` 落在会话回写之后（[SessionWriteReleaseFilter.java:34-43](../family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/SessionWriteReleaseFilter.java#L34)） |
| `MIN_VALUE+10` | Spring Session `SessionRepositoryFilter` | 自动配置 | 会话外置到 Redis |
| 1 | `SecurityHeadersFilter` | [WebMvcConfig.java:71-75](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L71) | 全站安全响应头（§7） |
| 2 | `CsrfFilter` | [WebMvcConfig.java:81-85](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L81) | 状态变更请求 CSRF 校验（§4） |
| 3 | `SessionWriteGateFilter` | [WebMvcConfig.java:107-114](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L107) | 同会话写串行化（§5），URL 模式 `/api/*` |
| 拦-1 | `LoginInterceptor` | [WebMvcConfig.java:52-54](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L52) | 无会话 → 401（[LoginInterceptor.java:22-27](../family-tree-web/src/main/java/com/mouhin/family/tree/web/interceptor/LoginInterceptor.java#L22)） |
| 拦-2 | `FamilyStatusInterceptor` | [WebMvcConfig.java:57-59](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L57) | **实时**成员在册 + 家族冻结/归档判定（§3） |
| 拦-3 | `RateLimitInterceptor` | [WebMvcConfig.java:63-64](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java#L63) | 声明式限流（§6） |
| 切面 | `EndpointAccessAspect` / `SystemAccessAspect` | Controller 方法注解 | 家族角色与平台身份门（§3） |

**公开路径名单只有一份**：`WebMvcConfig.java:32-36` 的 `PUBLIC_API_PATHS` =
`/api/auth/login`、`/register`、`/login-sms`、`/sms/send-code`、`/config`、`/status`，两个鉴权拦截器共用同一数组，
避免逐处维护漂移。**限流拦截器不排除公开路径**（匿名请求也要限）。

> 名单是**精确路径**而非 `/api/auth/*` 前缀。这一改动本身就是红线 #16 的落点：历史事故是 `/api/auth/my-node`
> 落在豁免前缀内，被移除成员仍能以会话残留的 `familyId` 绑定节点并触发自动账号回收。

**最内层防线是声明式入参校验**：上表的过滤器 / 拦截器 / 切面只解决"谁能进来"，字段级合法性由 `@Valid` + Bean Validation 在
Controller 方法体之前完成，位置在切面之后、业务代码之前。全仓 45 个 `@RequestBody` 现已 100% 带 `@Valid`（2026-12-05 随整改清单 G26 收口）。
两点约束选择口径：

- **不补 `@Valid` 等于该 DTO 的约束全部静默失效**——DTO 上写了 `@NotBlank` 而端点漏 `@Valid` 时，Bean Validation 根本不会触发，
  这类"假设有校验"的缺口比无校验更危险（`RequestBodyValidationTest` 即为此存在）。
- **禁止为 PUT 部分更新或"空值即解绑"端点加 `@NotNull`**：`FamilyRelationDTO`（创建需 from/to/type、更新需 id/version）与
  `MyNodeBindDTO.nodeId`（`null` = 取消标记）的必填项互斥，正确做法是选**对 `null` 放行的约束**（`@Positive`、`@Size`），
  把必填判定留在 app 层按用例分支处理，而不是拆 DTO 或按 Spring 校验分组（本仓无该形态）。列宽类约束须对齐迁移里的真实列定义，
  否则超长输入会绕过 400 直接落进 MySQL 严格模式报 1406 → 500（`FamilyRelationDTO.endType` 的 `VARCHAR(20)` 即此例）。
- 注解类校验**只能在 wire 层自证**：直接调用 Controller 方法会绕过 Spring 参数解析，故断言须走 `standaloneSetup` +
  `setControllerAdvice(new GlobalExceptionHandler())`（见 [testing-guideline.md](testing-guideline.md) §4 末两条）。

## 2. 认证、口令与会话

- **口令存储**：`BCrypt.hashpw(raw, BCrypt.gensalt())`（原生 `BCrypt` 静态 API，
  [UserAuthApplicationService.java:23](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/UserAuthApplicationService.java#L23)
  import、:184 使用；统一入口 `hashPassword()` :516-517，由组装点 `buildUser()`（:407-416，哈希在 :410）
  与改密 :272、平台重置一次性口令 :295 调用；`buildUser()` 的调用点是自助注册 :114 与自动账号开通 :144）。
  依赖为 `spring-security-crypto`（[family-tree-application/pom.xml:47-48](../family-tree-application/pom.xml#L47)），**没有**引入 `spring-boot-starter-security`。
- **存量 MD5 兼容（事实，勿删）**：早期账号是 32 位 MD5 摘要；`LEGACY_MD5_HASH_LENGTH = 32`（:50，注释说明 BCrypt 为
  60 位 `$2x$` 前缀据此区分）、`isLegacyMd5Hash()`（:533-534，**按长度判定**）、`verifyPassword()`（:523-531：
  MD5 分支 :527-528，其余走 `BCrypt.checkpw` :530）、`md5Hex()`（:540）。
  旧哈希校验通过后**在同一次登录里透明升级为 BCrypt**（:182-187，并记 INFO）。新口令一律 BCrypt，不得再产出 MD5。
- **首登强制改密**：`mustChangePassword` 随登录响应下发（[AuthController.java:241](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/AuthController.java#L241)，
  `/api/auth/me` 同字段在 :301）。置位口径：`buildUser()` 默认 `false`（:413），**自动账号开通**用随机一次性口令
  → 置 `true`（:147），**平台重置**同（:296），自助注册保持 `false`，用户完成改密后清 `false`（:273）。
  开通账号因此不会携带固定 / 共享口令长期有效。
- **会话固定防护**：登录成功先 `oldSession.invalidate()` 再新建会话
  （[AuthController.java:215-220](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/AuthController.java#L215)），登出 `session.invalidate()`（:258）。
- **会话有效期**：`spring.session.timeout: 30m` 滑动（[application.yml:31-32](../family-tree-web/src/main/resources/application.yml#L31)）。
  自 v71 起会话在 Redis，蓝绿切流不掉线；cookie 无 `maxAge` → 重开浏览器需重登（预期行为，不是 bug）。

## 3. 授权：角色轴 × 家族轴 × 可见性

三轴相互独立，缺任 one 即越权。

| 轴 | 真源 | 裁决点 |
|---|---|---|
| 是否在册成员 | `family_member` 表 | `FamilyStatusInterceptor.java:71-74` 每请求 `familyStatusGuardService.isMember(...)` **实时查库**，不信任会话里的 `familyId` |
| 家族内角色 | `family_member.role` + `menu` / `role_menu` | `@RequireFamilyManager` → `visibilityService.assertManager(...)`、`@RequireNodeAccess` → `assertDetailVisible` / `assertOperableNode(s)`（[EndpointAccessAspect.java:65-93](../family-tree-web/src/main/java/com/mouhin/family/tree/web/security/EndpointAccessAspect.java#L65)） |
| 平台管理员 | `family-tree.platform.admin-usernames` ← `${PLATFORM_ADMIN_USERNAMES:}`（[application.yml:104-106](../family-tree-web/src/main/resources/application.yml#L104)，改后需重启生效） | `@RequireSystemAdmin`（[SystemAccessAspect.java:60-101](../family-tree-web/src/main/java/com/mouhin/family/tree/web/security/SystemAccessAspect.java#L60)），独立于家族角色 |

- **失败关闭（fail-closed）**：切面从 `RequestContextHolder` 取 `getSession(false)`（:133），取不到身份即拒绝，
  绝不降级为"放行后靠前端隐藏"。
- **数据可见范围在服务端裁剪**，不是前端隐藏：详情可见集合由 `/api/tree/detail-scope` 下发，按节点读接口逐个
  `assertDetailVisible`；GEDCOM 导入 / 数据导出统一 `assertManager` + 节点配额。
- **菜单 RBAC 双轴并集**（v98 起，23 菜单 / 5 角色 / 66 绑定）：DB 行 × 代码能力上限取交集，DB 配了代码没有仍不显示。
- 需要当前请求身份时**只从会话取**；任何"从请求体 / 查询串推断 `familyId`"的写法一律打回（历史事故形态）。

## 4. CSRF

[CsrfFilter.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/CsrfFilter.java)：

- `GET` / `HEAD` / `OPTIONS` 放行（:70），其余方法必须带 `X-CSRF-TOKEN`（:37），与
  会话属性 `CSRF_TOKEN`（:33）比对（:89）。
- Token 由 `generateToken()`（:47-52）内的 `UUID.randomUUID()`（:50）生成，同一会话内不变；`/api/auth/me`
  每次响应**轮换** token，前端须以最新值为准。
- **豁免是写在判定里的 4 个精确 `equals` 比较，且没有命名常量**（:78-79 一条 `if` 串起 login / register / login-sms /
  sms/send-code）：与 §1 的 `PUBLIC_API_PATHS` 数组是**两份清单**，后者 6 项含 `/config`、`/status`（都是 GET，本就不需
  token），前者 4 项。新增豁免必须写精确路径并说明为何无法带 token；**禁止改成 `startsWith` 前缀匹配**，也禁止把两份
  清单合并成一份。
- 前端集中注入头（`static/js/ft/api.js`），历史缺陷是页面级覆盖导致头丢失；会话过期时 portal / family-setup 走自愈重取。

## 5. 会话写闸门（同会话写串行化）

[SessionWriteGateFilter.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/SessionWriteGateFilter.java)：

- Redis 键 `session:write:<sessionId>`（:76），`setIfAbsent` + **30 分钟租约**（:40、:78；
  租约时长是用户明确要求保留的口径，不得自行调小）。
- 只读方法直接放行（:65）；v102 起把放行集收紧到 `GET` / `HEAD` / `OPTIONS`，`/api/auth/me` 不再覆写会话家族
  （类注释 :29 记录了该成因）。
- 冲突返回 **409** + `X-Session-Lock-Remaining`（:45），前端只排队重发一次。
- **释放走 Lua 属主校验**（:46-47）：只删自己持有的锁。历史事故是锁泄漏导致全站"另一请求处理中"横幅（v100→v101 热修）。
- 运维纪律：切流后扫残留锁按 `held > 90s` 判可疑，**只删 `session:write:` 前缀，严禁碰 `spring:session:`**。

## 6. 限流、锁定与防重放

| 面 | 阈值 | 位置 |
|---|---|---|
| 账号口令失败 | 5 次锁 10 分钟，键 `login:attempt:<...>` | [LoginSecurityConsts.java:14-18](../family-tree-common/src/main/java/com/mouhin/family/tree/common/constant/LoginSecurityConsts.java#L14)、[LoginAttemptService.java:32](../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/LoginAttemptService.java#L32)、TTL :53 |
| 登录 IP 短窗 | 30 次 / 60s | LoginSecurityConsts.java:23-29 |
| 登录 IP 长窗 | 120 次 / 600s | LoginSecurityConsts.java:33-37 |
| 短信重发 | 60s | [SmsConsts.java:24](../family-tree-common/src/main/java/com/mouhin/family/tree/common/constant/SmsConsts.java#L24) |
| 短信日限 | 手机号 10 / IP 20 | SmsConsts.java:29、:34 |
| 验证码 | 6 位数字、TTL 5 分钟、校验最多 5 次 | SmsConsts.java:14、:19、:39；格式 `^\d{6}$` :44 |
| 手机号 | `^1[3-9]\d{9}$` | SmsConsts.java:49 |

- `@RateLimit` 契约 = `name()` / `dimension()`（默认 `Dimension.IP`）/ `windowSeconds()` / `maxRequests()` /
  `message()`（[RateLimit.java:32-57](../family-tree-web/src/main/java/com/mouhin/family/tree/web/ratelimit/RateLimit.java#L32)）。
  目前只贴在 `AuthController` 的 register（:106-111）、login（:132-137）、login-sms（:159-164），每处**叠两个**注解构成
  双窗口 `auth-ip` + `auth-ip-slow`，阈值全部引用 `LoginSecurityConsts` 而非字面量。
- IP 短窗按**请求数**而非失败数计，理由写在常量注释里：自动账号共用初始口令，正常登录也会快速失败。
  改动该口径属防暴力破解策略变更，须单独提案。
- 短信凭据（AccessKey / 签名 / 模板）**只经环境变量注入**，不得写入 yml 或提交；真实发送消耗计费资源，须点名授权。

## 7. 输出面：响应头、转义与脱敏

[SecurityHeadersFilter.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/SecurityHeadersFilter.java)
对**所有**响应生效：

- `X-Frame-Options: DENY`（:37）、`X-Content-Type-Options: nosniff`（:40）、`X-XSS-Protection: 0`（:43，显式关闭旧启发式）。
- CSP（:47-53）：`default-src 'self'`；`script-src 'self' https://cdnjs.cloudflare.com`（**已移除 `unsafe-inline`**，
  动态按钮统一 `data-*` + `addEventListener`）；`style-src 'self' 'unsafe-inline'`（现存内联样式，收紧属前端改造）；
  `img-src 'self' data:`；`connect-src 'self' ws: wss:`。
- `Referrer-Policy: strict-origin-when-cross-origin`（:56）；`/api/` 响应加 `Cache-Control: no-store`（:59-62）。

**XSS**：`HtmlSanitizeUtils`（common util，Jsoup `Safelist.relaxed()` 派生白名单 + `Jsoup.clean`，
[HtmlSanitizeUtils.java:29](../family-tree-common/src/main/java/com/mouhin/family/tree/common/util/HtmlSanitizeUtils.java#L29)、:45、:64）
是**唯一**富文本清洗点；搜索联想等回显用户输入处已补转义。新增渲染用户内容的路径必须走它，不得手写正则过滤。

**PII 脱敏**：`DesensitizeUtils.maskPhone`（:47）/ `maskEmail`（:64）/ 通用 `mask(prefixKeep, suffixKeep)`，
含同名测试类。**日志与响应都不得回显口令、令牌、密钥、完整手机号**（红线 #5）；
`AliyunSmsGatewayImpl.java:95` 即按 `maskPhone(phone)` 记录。

**对外错误信息面**：[GlobalExceptionHandler.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/config/GlobalExceptionHandler.java)
把 `BusinessException → e.getHttpStatus()`（:33-37）、`IllegalArgumentException → 400`（:45-49）、
`HttpRequestMethodNotSupportedException → 405`（:63-67）、`MethodArgumentTypeMismatchException → 400`（:105-110）、
`HttpMessageNotReadableException → 400`（:120-124）、`ServletRequestBindingException → 400`（:133-137）、
`MissingServletRequestPartException → 400`（:146-150）、`MultipartException → 400`（:158-162）、
`HttpMediaTypeNotSupportedException → 415`（:170-174）、
泛化 `Exception → 500` 且固定文案 `"系统内部错误"`（:176-180），堆栈只落日志不外泄。
中间六条为 2026-12-06 补（原缺条使畸形请求落进兜底 → 500 + ERROR 堆栈，台账 G32）：
六者**只回固定文案、不回显请求原文**，且 `HttpMessageNotReadableException` 一条刻意不落 `e.getMessage()`——Jackson 与
Spring 的转换异常文本会夹带请求原文片段（口令、手机号可能就在其中，红线 #5），故仅记最内层异常类名；
其余各条只记参数名 / 目标类型 / `Content-Type`。全表与锚点见 [coding-guideline.md](coding-guideline.md) §八。

## 8. 上传与存储边界

| 项 | 口径 | 位置 |
|---|---|---|
| multipart 上限 | `max-file-size: 5MB` / `max-request-size: 6MB` | [application.yml:16-18](../family-tree-web/src/main/resources/application.yml#L16) |
| 相册 | 5MB（`MAX_IMAGE_BYTES`），控制器再校一次 | [PhotoStorage.java:56](../family-tree-web/src/main/java/com/mouhin/family/tree/web/storage/PhotoStorage.java#L56)、:169-174；[PhotoController.java:44](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/PhotoController.java#L44)、:89 |
| 类型判定 | **不信任客户端 contentType**：白名单 subtype `jpeg/png/gif/webp`（:51）+ **magic bytes** 实际字节头校验（:242-245） | PhotoStorage.java |
| 目录穿越 | 解析后必须 `startsWith(dir)` 且 `getParent().equals(dir)` | [PhotoStorage.java:124](../family-tree-web/src/main/java/com/mouhin/family/tree/web/storage/PhotoStorage.java#L124) |
| URL 反解 | 仅接受 `/api/photo/` 前缀（:46 定义），非前缀直接 `null` 拒绝，再做穿越校验 | [PhotoStorage.java:286](../family-tree-web/src/main/java/com/mouhin/family/tree/web/storage/PhotoStorage.java#L286) |
| 头像 | 2MB（`MAX_SIZE`）+ contentType 白名单 `jpeg/png/gif/webp`（`ALLOWED_TYPES`）+ 目录穿越守卫；文件名由服务端拼 `userId_UUID.ext`（ext 取自白名单 contentType，:80-82），**无 magic bytes 校验**；下发时按扩展名重新映射 contentType，未知扩展回落 `application/octet-stream`（:116-122）故无法借头像路径投毒成可执行/HTML 响应 | [AvatarController.java:37](../family-tree-web/src/main/java/com/mouhin/family/tree/web/controller/user/AvatarController.java#L37)、:42、:59-60、:64-71、:111 |
| 相册隔离 | 按家族分目录存储（D06）：URL 即 `/api/photo/{familyId}/{fileName}` | [PhotoStorage.java:103](../family-tree-web/src/main/java/com/mouhin/family/tree/web/storage/PhotoStorage.java#L103) |

本仓库**没有**对象存储网关、没有 PDF/Office 解析链，因此不存在"压缩炸弹 / XXE 解析面"。若将来引入文档解析依赖，
本节须重写并补资源限制，而不是沿用别处的措辞。

## 9. SQL 与注入

红线 #6 的可执行口径（详见 [data-and-migration-guideline.md](data-and-migration-guideline.md)）：

- 一律 `#{}` 绑定，禁止把请求入参拼进 SQL；动态列名 / 排序先过白名单再拼。
- **唯一允许的拼接**是 `.last("LIMIT " + size + " OFFSET " + offset)`，且 `size` / `offset` 必须是服务端 `int`
  计算值并夹到上限（现网 `FamilyTreeConsts.MAX_PAGE_SIZE = 100`，2026-12-05 起 8 处类内声明已上收该常量），请求原文不得直接进入。
- 禁止 `SELECT *`；分页先 `selectCount`（不带 `ORDER BY`）再 `selectList`（H2 严格模式约束，见
  [known-version-pitfalls.md §3](known-version-pitfalls.md)）。
- 复核：`grep -rn --include='*.java' '\${' family-tree-*/src/main | grep -v '@Value'`（2026-12-02 命中 0）。

## 10. 实时通道

- 新增通道默认 **SSE**（红线 #15）；存量 WebSocket 属剖面允许（ADR-007），不得据此新增同类通道。
- WebSocket 握手即鉴权：[FamilyWebSocketHandshakeInterceptor.java](../family-tree-web/src/main/java/com/mouhin/family/tree/web/websocket/FamilyWebSocketHandshakeInterceptor.java)
  依次拒绝非同源（:55）、无会话（:60）、`userId` 缺失、`familyId` 缺失或 `isMember` 为假（:72），
  再把 `ATTR_USER_ID` / `ATTR_FAMILY_ID`（:36、:39）注入 attributes——**`familyId` 由服务端决定，客户端自报值不采信**。
- 消息侧（留言回复 / 点赞 / 私聊 / 通知）已逐个补同族与属主校验，禁止以"握手已鉴权"推定消息级授权。

## 11. 运行时与部署边界

- Actuator 仅暴露 `health,info`（[application.yml:69-73](../family-tree-web/src/main/resources/application.yml#L69)），
  `show-details: when-authorized`（:76）。
- Prometheus 抓取凭据走 `credentials_file: /etc/prometheus/scrape-token`
  （[prometheus.ecs.yml:20](../deploy/ecs/monitoring/prometheus.ecs.yml#L20)），
  目标只绑环回（:33）。⚠ 该文件**属主必须为 `65534`**，否则抓取静默 `permission denied`；token ≥32 字符、不进仓库。
- 监控栈（Prometheus 9090 / Grafana 3000）**仅宿主环回监听**，不公网暴露。
- `ecs` profile：`forward-headers-strategy` + `cookie.secure=false` + `same-site=lax`——明文 HTTP 下若沿用 `prod`
  的 `secure`，表现为"登录成功但下一个请求即未登录"。上 HTTPS 后须连同 443 一起改回 `secure`（属安全配置变更，点名授权）。

## 12. 已登记缺口（记录，不改）

以下与本节红线冲突，属代码 / 配置改动，本批次**只如实登记**，不得据本节默认放行：

| # | 缺口 | 实测 | 违反 |
|---|---|---|---|
| 1 | ~~弱类型返回值~~ **已修（2026-12-04，随台账 G06 四批 + 通配符补充批）** | 2026-12-02 基线：`grep -rn "Result<Map" .../web/controller \| wc -l` = **31 处 / 16 个 controller**（其中 **29 个是 public 端点签名**：28 个 `Result<Map<…>>` + 1 个 `Result<PageResult<Map<String, Object>>>`，另 1 处 `AuthController:211` 是私有辅助方法、1 处是局部变量行）；`Map<String, Object>` 字面量 **controller 目录 60 处 / main 全量 67 处**（`AuthController` 12、`VersionControlController` 10、`TimelineController` 5、`RelationPathController` 5…）。**2026-12-04 随 G06 首批（版本控制 7 端点）+ 第二批（创建类 7 端点）复跑**：**17 行 / 10 个 controller**，端点签名余 **15** 个；`Map<String, Object>` **controller 目录 36 处 / main 全量 40 处**（`VersionControlController` 10 → 0、`FamilyNodeController` / `FamilyController` / `EventController` / `AnniversaryController` / `FamilyRelationController` 各 2 → 0，余 `AuthController` 12、`TimelineController` 5、`RelationPathController` 5、其余 7 个文件各 2）。**同日随第三批（上传 / 计数 / 查询 9 端点 + 3 处局部变量）复跑**：**7 行 / 1 个 controller**（全为 `AuthController`，其中 6 个是端点签名、1 行是私有 `establishLoginSession`:211），端点签名余 **6** 个；`Map<String, Object>` **controller 目录 12 处 / main 全量 16 处**（`TimelineController` 5 → 0、`RelationPathController` 5 → 0、其余文件归零，余 `AuthController` 12 + websocket 3 + domain 1）。**同日随末批（`AuthController` 登录态 6 端点 + 私有 `establishLoginSession`:211）复跑**：**`Result<Map` 0 行 / 0 个 controller**，端点签名余 **0** 个（`web/controller` 目录红线 #17 归零）；`Map<String, Object>` **controller 目录 0 处 / main 全量 4 处**（websocket 3 + domain 1，即 G06 处置动作 ④⑤ 的残余）。该批用 `@JsonProperty("isSystemAdmin")` 保住原 wire 键（红线 #7 的「在映射层处理」），并由 `AuthResponseWireKeyTest` 断言序列化结果含 `isSystemAdmin` 且无 `systemAdmin`，属登录态契约的回归护栏。收敛进度以 [整改清单 G06](agents-md-gap-remediation.md) 的命令为准。**同日通配符补充批**把机判正则漏判的 `ResponseEntity<?>` / `Result<?>` 三处（`PhotoController`:155、`AvatarController`:100、`DeathAnniversaryController`:35）收紧为显式类型，此后「Controller 层红线 #17 归零」才是全口径结论 | 红线 #17（已闭环，见 [整改清单 G06](agents-md-gap-remediation.md)） |
| 2 | WS 允许源仍为通配 | `WebSocketConfig.java:34-35` `setAllowedOriginPatterns("*")`（同源判定由 §10 握手拦截器兜住，属双层中薄的那层） | 收紧属安全配置变更 |
| 3 | ~~日志模式外发明文验证码~~ **已修（2026-12-04）** | `LoggingSmsGatewayImpl`（整改前类名 `LoggingSmsGateway`，2026-12-04 随 G20 改名）原在 `aliyun.sms.enabled=false` 时把 `code` 打进 INFO；现改为 `codeLength=` + 掩码手机号，原文不落日志（取码改读 Redis 键 `sms:code:<场景>:<手机号>`），并由 `LoggingSmsGatewayImplTest` 断言 | 红线 #5（已闭环，见 [整改清单 G25](agents-md-gap-remediation.md)） |
| 3a | ↳ 连带风险 | `AliyunSmsGatewayImpl.java:33` 是 `@ConditionalOnProperty(...="true")`：该开关一旦被环境覆盖回落，投递**静默退化为日志模式**（用户收不到短信，且日志只剩 `codeLength` 无从取码）。判定看配置下发值 + 是否真实收到，不得凭"没报错" | 配置生效链 |
| 4 | 无 HTTPS / `Secure` cookie | 现网入口为明文 HTTP + `ecs` profile（§11） | 待 443 与备案（#365） |
| 5 | 内联样式 CSP | `style-src 'unsafe-inline'`（§7） | 收紧属前端改造 |

> 第 1 条于 **2026-12-04 随台账 G06 全四批闭环**（Controller 层 `Result<Map` / `<?>` 命中 **0**，残余 4 处 `Map<String, Object>` 属 websocket 与 domain 的载荷/端口形态，另 17 处层间端口 `Map` 返回按 G1 路径 3 登记为 [EX-20261205-001](exceptions/EX-20261205-001.yml)，`status: approved` 至 2027-06-30）；本表保留该条并划线，是为留存 31 → 0 的收敛轨迹与末批的 wire 键护栏。
> 第 3 条不构成现网泄漏（生产 `aliyun.sms.enabled=true` 已实证），登记的理由是"回落路径缺乏护栏"；**2026-12-04 该条已随整改清单 G25 闭环**——日志模式不再落验证码原文，本表保留划线条目以留痕。

## 13. 高风险改动确认

触碰以下任一项，**执行前必须复述影响面并取得点名授权**：

- 鉴权 / 口令 / 会话 / CSRF 豁免名单 / 权限模型的任何变更（§2~§5）；
- 限流与防重放阈值调整（§6）——放宽即削弱暴力破解成本；
- 上传大小、类型白名单、magic bytes 或目录校验规则（§8）；
- SQL 拼接面扩大、新增动态列名 / 排序（§9）；
- Flyway 历史脚本改动（校验和漂移即生产 `validate` 失败）；
- `GlobalExceptionHandler` 对外信息面（§7 末）；
- 实时通道选型与握手鉴权（§10）；
- `cookie.secure` / SameSite / actuator 暴露 / 防火墙与端口绑定（§11）；
- `deploy/**` 与 `docker-compose*.yml`、镜像与数据卷清理。

处置纪律：不可逆操作（删库、清卷、`reset --hard`、`push --force`）先确认再执行；改前备份并确认可回滚；
收尾须跑**门禁负向用例 + 迁移冒烟**（[testing-guideline.md](testing-guideline.md)），验证结论写进变更说明
（[code-review-checklist.md](code-review-checklist.md)）。**回归测试严禁打生产**。

## 14. 复核命令（可机判）

```bash
# 豁免名单是否仍是精确路径
grep -n "PUBLIC_API_PATHS" -A6 family-tree-web/src/main/java/com/mouhin/family/tree/web/config/WebMvcConfig.java
# CSRF 豁免是否仍是精确 equals（出现 startsWith 即为前缀绕过风险）
sed -n '70,90p' family-tree-web/src/main/java/com/mouhin/family/tree/web/filter/CsrfFilter.java
# 弱类型返回值收敛进度（2026-12-02 基线：Result<Map 31 处 / 涉及 16 个 controller，其中 29 处为 public 端点签名；Map<String, Object> 本目录 60 处、main 全量 67 处）
# 2026-12-04 随台账 G06 首批复跑：24 行 / 15 个 controller（端点签名余 22）；本目录 50 处、main 全量 54 处
# 同日随 G06 第二批复跑：17 行 / 10 个 controller（端点签名余 15）；本目录 36 处、main 全量 40 处
# 同日随 G06 第三批复跑：7 行 / 1 个 controller（端点签名余 6，全在 AuthController）；本目录 12 处、main 全量 16 处
# 同日随 G06 末批（AuthController 登录态 6 端点 + 私有 establishLoginSession:211）复跑：**0 行 / 0 个 controller**；本目录 **0 处**、main 全量 **4 处**（websocket 3 + domain 1）
# 注意 controller 根目录还有 BaseController / MenuController，glob 用目录递归而非 */*.java
grep -rn "Result<Map" family-tree-web/src/main/java/com/mouhin/family/tree/web/controller | wc -l
grep -rn "Map<String, Object>" family-tree-web/src/main/java/com/mouhin/family/tree/web/controller | wc -l
# 口令形态：BCrypt 必须存在，MD5 只允许出现在 legacy 兼容路径
grep -rn "BCrypt\|md5Hex\|LEGACY_MD5" family-tree-application/src/main/java | head
# 明文口令 / 验证码日志泄漏（第 3 条缺口是否扩大；基线 16 行 → 2026-12-04 修掉 G25 后 **15 行**，已无真实凭证泄漏）
grep -rn "log.*code=\|password" family-tree-*/src/main/java | grep -v "ErrorCode\|AreaCode"
# 声明式入参校验覆盖（2026-12-05 随 G26 第三批收口：45 / 45，输出 0 即无缺口；非 0 即新端点漏 `@Valid`）
grep -rn --include='*.java' '@RequestBody' family-tree-*/src/main | grep -vc '@Valid'
# WS 允许源（第 2 条缺口）
grep -rn "setAllowedOrigin" family-tree-web/src/main/java
# 凭据是否被写进仓库（应无真实 AK / token 字面量）
git grep -nE "(AccessKeySecret|LTAI[0-9A-Za-z]{12,})" -- ':!docs' || echo clean
```
