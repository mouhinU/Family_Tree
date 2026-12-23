# Family Tree 族谱管理系统

一个面向家族族谱数字化管理的 Web 应用，支持以可视化树形结构维护家族成员、亲属关系、世代辈分与排次，采用古典族谱视觉风格（宣纸牌位式节点、朱砂配色、龙纹辈分水印）。

## 技术栈

| 分类       | 技术                                         | 版本                   |
|----------|--------------------------------------------|----------------------|
| 语言 / 运行时 | Java                                       | 21                   |
| 后端框架     | Spring Boot                                | 4.0.8                |
| AI 框架    | Spring AI（OpenAI 兼容，默认对接 DeepSeek）         | 2.0.0                |
| ORM      | MyBatis-Plus（spring-boot4-starter）         | 3.5.17               |
| JSON     | Jackson 3                                  | 3.x                  |
| 数据库      | H2（开发，文件模式）/ MySQL（生产）                     | H2 2.3.x / MySQL 8.x |
| 数据库迁移    | Flyway（H2 + MySQL 双轨）                      | 11.14.1（V1–V51）      |
| 密码加密     | Spring Security Crypto（BCrypt，存量 MD5 透明迁移） | —                    |
| 缓存       | Caffeine（限流本地窗口）+ Redis（Session、限流账本、登录失败锁定、短信额度） | Caffeine 3.2.4       |
| 监控       | Micrometer + Actuator                      | —                    |
| 前端可视化    | D3.js                                      | 7.8.5                |
| PDF 导出   | jsPDF                                      | 2.5.1                |
| 构建       | Maven（多模块，内置 mvnw）                         | 3.9.x                |

## 架构设计

采用 DDD（领域驱动设计）分层架构，Maven 多模块工程：

```
web → application → domain ← infrastructure
              ↓
            common（全局依赖）
```

| 模块                           | 职责                                              | 依赖方向                      |
|------------------------------|-------------------------------------------------|---------------------------|
| `family-tree-common`         | 公共层：DTO/VO、枚举、常量、业务异常基类、统一返回 `Result`           | 被所有层依赖                    |
| `family-tree-domain`         | 领域层：实体、值对象、领域服务、仓储接口、领域事件。核心业务逻辑，不依赖基础设施        | → common                  |
| `family-tree-infrastructure` | 基础设施层：仓储实现、DO 实体、MyBatis-Plus Mapper、DO↔领域对象转换器 | → domain                  |
| `family-tree-application`    | 应用层：用例编排、事务管理、权限校验、DTO↔领域对象转换                   | → domain + infrastructure |
| `family-tree-web`            | 表现层：Controller、会话认证、安全过滤器、全局异常处理、静态资源           | → application             |

**依赖原则：** 领域层保持纯净，不引用基础设施层注解；应用层通过仓储接口操作数据，不直接访问 Mapper；跨聚合通信通过领域事件实现最终一致性。

## 功能特性

### 族谱核心

- **族谱树可视化**：D3.js 渲染古典牌位式节点（竖排姓名、双线框、绶带强调色），支持三种布局方向——上下（tb）、左→右（lr）、右→左（rl，传统阅读方向）。
- **成员管理**：增删改查家族节点，支持姓名、性别、出生/去世日期、颜色标注、备注、头像、同胞排次、字/号/讳、坟茔位置、配偶信息。
- **亲属关系**：配偶关系（含离异/丧偶标记与结婚/离婚日期）、亲子关系、过继/收养关系；支持"血亲配偶"
  （如表兄妹结婚）跨分支连线；改嫁/续弦场景自动处理配偶卡片挂载优先级。
- **世代辈分**：50 世辈分名（字辈）管理，节点显示世代号与辈分名，背景龙纹辈分水印并支持按世代圈点高亮。水印辈分字以自托管篆体子集字体（`/fonts/seal-subset.woff2`，BBYZ Seal Script 按库内辈分字子集化，38KB）渲染，缺字自动回落楷体；水印行列布局可自定义并持久化。未维护辈分表的家族在每次树结构写操作（增删节点、增删关系、GEDCOM 导入）的事务内自动按树深度重算「第几世」：亲子/过继边向下 +1 世、夫妻边同世，无父辈边的根节点保留现存世代作为全树锚点（允许支系从第 N 世起算），入嫁/入赘配偶随配偶对齐；已登记辈分表的家族以辈分为准不被覆盖，手动填写的「世代」在下一次结构写操作时按结构值纠正。水印圈点与香烛长辈判定所用的登录人辈分以「当前家族中已标记为我节点的世代」为准（`FT.getMyGeneration()`）；曾用于兜底的账号级 `generation` 列因不随家族切换、多家族账号切族后圈错辈分字（罗梦桃案例），V39 起已从表结构删除，辈分唯一存储位置为节点层 `family_node.generation`，未绑定节点的登录人不高亮任何辈分字。
- **同胞排次**：为子女设置排次（birthOrder），支持按出生日期批量编号。
- **已故成员**：去世日期记录，已故节点统一置灰。"只看健在"模式支持：已故节点保留布局占位（卡片隐藏）、已故父/母节点子女自动重挂到健在配偶或离异前配偶名下、已故父节点到子节点的连线隐藏。
- **节点交互**：单击选中节点（高亮自身 + 配偶），双击打开详情弹框；点击连线触发走马灯光点动画（光点数量随线段长度动态计算），再次点击相同线取消、点击不同线切换。
- **搜索定位**：搜索族人后点击结果，画布平滑平移居中目标节点，并触发脉冲放大特效（朱红光晕 + 心跳式缩放）。
- **忌日提醒**：提醒用户近期已故长辈的忌日信息，支持自定义提醒天数范围。
- **时间线**：家族事件时间线可视化，展示出生、去世、婚姻等关键事件。
- **关系路径分析**：BFS 最短路径算法分析两个族人之间的亲属关系路径，以步骤列表形式呈现。
- **颜色标注**：默认 / 父系 / 母系 / 姻亲 / 过继 / 高亮，已故统一灰色，支持批量修改。
- **PDF 导出**：全量布局计算生成独立 SVG（含宣纸背景 + 龙纹辈分水印），栅格化后下载自定义尺寸 PDF。
- **数据导出**：导出全量家族节点和关系数据为 JSON 格式。
- **GEDCOM 导入导出**：支持国际标准家谱格式（GEDCOM 5.x）导入（覆盖/增量模式）与导出，自动重建代际关系，实现与其他家谱软件的数据互通。

### 多用户与协作

- **家族管理**：创建家族、邀请码加入、邀请链接分享；三级角色权限（OWNER 族长 > ADMIN 管理员 > MEMBER 成员）。创建家族时可选填初始节点（姓名/性别/出生日期），系统据此生成该家族第一个族谱节点并自动标记为创建者的「我的位置」，辈分可后续在辈分管理中补录。
- **成员角色**：OWNER 可设/取消管理员、移除任何人、修改家族信息（堂号/籍贯）；ADMIN 可移除普通成员；邀请码刷新与链接生成。
- **多家族与登录过渡页**：登录后先落到 `portal.html` 过渡页，列出「我的家族」并可点「进入」把该家族设为当前家族，也可再创建新家族或凭邀请码加入已有家族；尚无家族的账号仍直接落到 `family-setup.html`。每账号可归属的家族数由平台配置 `MAX_FAMILY_PER_USER` 控制，默认 2，对应「本家 + 配偶家族」这一常规情形；离异再婚等需要归属 3 个及以上家族时由平台管理员调大，收紧上限只拦新的创建与加入、不移除既有归属。首个家族会把该账号的散记节点、关系、辈分、祭品数据迁入新家族，第二个及以后的家族不再执行该迁移，避免搬空原家族；当前家族统一记录在 `account.current_family_id`，创建、加入、切换三处都会更新它，读到为空或已失效时回退到第一条归属记录。
- **标记为我**：登录用户可标记自己在族谱中对应的节点，节点卡片显示金色边框与"我"徽章；入口前置在节点右键菜单第一层与详情弹窗按钮，无需展开子菜单；绑定关系按家族隔离（`family_user_node`），同一用户在不同家族可各自标记，互不影响；同一家族内一个节点只能由一个账号标记，已被其他账号（含自动账号）占用时拒绝接管，须先由原账号解除标记。未绑定成员的非管理员可见集合为空，若操作门同时挡住「标记为我」会形成"永远无法首绑"的死锁（胡氏家族案例）：右键/长按入口对未绑定成员放行，但菜单收纳为仅「标记为我」（`context-menu.js` 的 `canOpenMenu` + CSS `mark-self-only`），标记成功后立即重拉 `/api/tree/detail-scope` 恢复完整菜单；后端 `bindMyNode` 校验成员资格、节点归属与节点占用；其余操作接口仍独立拦截。
- **账号与族谱联动**：族谱节点改名时自动同步已绑定用户的昵称；真人标记为本人的节点禁止删除（需先解除标记），仅自动账号绑定的节点删除时回收账号后放行；覆盖式 GEDCOM 导入会一并清空旧绑定。绑定节点（含创建家族时的初始节点）与自动开通账号时，若账号的性别、阳历/农历出生日期为空，自动从节点内容回填（仅补空值，不覆盖用户手填；世代不回填，辈分只存节点层，V39 已删除账号级 generation 列）；个人信息弹窗与 `PUT /api/auth/profile` 支持查看和修改性别（0未知/1男/2女，与节点同口径，V37 加列）。出生日期的录入历法（当时按阳历还是阴历录入）记录在 `birth_calendar` 列（1阳历/2阴历，V38 加列，NULL 未记录）：登录过渡页与注册设置页的建族初始节点、节点新建/编辑弹窗、个人信息弹窗四处出生日期均为阳历/阴历切换录入，所选历法随日期一并落库；节点详情弹窗据此标志把对应历法的出生行排在最上，未记录标志的存量数据回落到「2000 年前出生且已登记农历则农历在前」启发式。清空出生日期同步清除标志；更新请求未携带历法字段时保留原值。
- **节点自动开通账号**：族谱新增在世节点时，`NodeAccountProvisioningEventListener` 监听 `NodeCreatedEvent`（事务提交后）自动创建登录账号并一并建立 `family_user_node` 绑定，用户名优先取节点姓名（重名/脱敏/空名兜底 `fp_{节点ID}`）、昵称为节点姓名、初始密码 `123456`；已故节点不开通。自动账号以 `account.is_auto_account` 标记识别（不再依赖用户名形态），开通逻辑先查绑定再建号，事件重投也不会重复建号。V27 迁移按同一规则为存量在世节点补建账号，V29 再补建绑定关系，V30 新增 `is_auto_account` 标记列并把姓名干净且无重名者的 `username` 对换为真实姓名（脱敏/空名/重名者保留 `fp_{节点ID}` 兜底，`nickname` 与密码不变，`NOT EXISTS` 保护唯一键，均幂等）。节点已被任一账号绑定时，其他账号不能通过「标记为我」接管；自动账号本人可继续使用自己的节点绑定，删除节点时仍区分自动绑定（回收放行）与真人标记（拦截）。这批账号初始密码相同，本人首次登录后应立即改密。首登强制改密表单（`login.html` 的 `password-change-form`）附带选填手机号，`login.js` 先以 `PUT /api/auth/profile` 绑定再提交改密——绑定失败（格式不符、`uk_user_phone` 已被他人占用）时不改任何数据、可改正或留空重试，留空则跳过绑定直接改密；这是存量代开账号补上短信登录前提（账号须先有手机号）的自助入口，与「我的资料」弹窗同走一套校验。
- **跨族亲族（父族/母族/妻族/夫族）**：跨家族亲缘由独立表 `family_node_link` 承载，与 `family_relation` 正交——建树、世代修复、亲属路径分析等族内算法永不读取链接，链接也不生成任何族内边。成链有三个通道：任意账号（自动账号与真人同口径，2026-11-21 口径修订）在多个家族「标记为我」后由领域事件在事务提交后自动在两端节点间成 ACCOUNT 链（`UserNodeBoundEvent`/`UserNodeUnboundEvent` → `AccountCrossFamilyLinkEventListener`，改绑同步成链、取消标记释放）；族长/管理员在节点详情弹窗通过「关联亲族」按同名候选确认后人工指认成 MANUAL 链；系统按姓名精确一致 + 生日吻合（阳历相等或农历相等，中/高置信）预识别的候选为 SUGGESTED 链，被自动绑定或人工确认后升级。节点详情弹窗展示「亲族关系」（父族/母族/妻族/夫族解析结果，统一出身家族口径：2026-11-22 起，亲属在本族有男性父边（亲子/收养）则出身即本族；无父边时沿其 BLOOD 同人链接回指出身家族，多链接优选「另一端在其族内有父边」的一条；均无则出身不可考。父族行仅在有证据时显示——族内父边时对应人为父亲，链接回指时对应人为本人；无父边无链接的族内入赘/外嫁节点（如冉从桃、谭丽萍类妻/夫节点）不再回落误显本族为父族，其出身经由配偶行（妻族/夫族）指向真实娘家/夫家（2026-11-22 全库误显修订）。母族/妻族/夫族按该亲属的出身家族解析，出身即本族时不显示，缺链空着不猜测；例外：入嫁本族方自身（无父边无回指）的页面，若配偶在本族有父边，本族改以其妻族/夫族行显示（对应人=配偶）——即冉从桃/谭丽萍类节点不再显示「父族=蒙氏家族」而是「夫族=蒙氏家族（经 蒙永华/蒙平））」，出身娘家未建族时空着不猜测）与「归属家族」（仅本人或本家族管理者可见，只列本人真实绑定家族、排除自动账号、不含当前家族）；有链的行对两端任一家族管理者提供「解除关联」，查看者归属的家族提供「切换查看」。链接端点按 `src_node_id < dst_node_id` 规范化存储并以唯一索引实现双向去重；删除节点级联清链；建链/解链记入操作日志（NODE_LINK / NODE_UNLINK）。
- **操作日志**：记录登录/注册/节点增删改/颜色修改等操作（各应用服务发布 `OperationPerformedEvent`，监听器在事务提交后解耦落库），OWNER/ADMIN 可分页查询并按类型筛选。
- **族言留言板**：家族成员可发布留言，支持分类、点赞、回复（二级结构 + 回复计数），底部轮播条实时滚动展示最新留言，支持悬停暂停和关闭。
- **通知中心**：系统内通知的列表查询、未读计数与标记已读。

### 协作与版本控制

- **操作历史回溯**：节点与关系的每次变更自动写入历史表，支持查看修改记录并回滚到任意版本。
- **族谱快照**：对整棵族谱打快照，支持快照间对比与恢复。
- **变更审计**：版本记录关联操作人、操作时间与变更前后数据，详见 `docs/version-control-README.md`。

### 社交互动

- **家族相册**：上传共享照片，为照片标记族谱中的人物（照片-节点关联），仅上传者可管理。
- **家族论坛**：话题讨论区，富文本编辑（服务端 Jsoup 白名单清洗防 XSS），列表纯文本摘要、浏览/回复计数，发帖人可删主题（级联删回复）。
- **私信系统**：族人间一对一聊天，会话聚合（未读计数、最近消息）、进入会话自动标记已读，仅限同家族成员互发。
- **活动组织**：发起家族活动（时间/地点/预算），报名与取消报名、发起人截止/重开报名，自动汇总参与人数与人均费用（AA 计算）。
- **AI 能力**：智能录入、自然语言问答、家族故事生成、照片 OCR 解析（默认关闭，见 AI 功能配置）。

### 祭奠与缅怀

- **敬献**：为已故长辈敬献祭品，详情弹框中展示祭奠统计面板与敬献动效（glow + 烟雾 + 火焰）。
- **送鲜花**：为已故长辈送鲜花，效果为白色与黄色菊花（CSS conic-gradient 绘制），素雅庄重。
- **长辈校验**：前后端双重校验，只能为辈分高于自己的已故成员祭奠。
- **在线祭堂**：为已故亲人发布缅怀留言（仅限已故节点），留言列表与删除。
- **生日提醒**：查询未来 N 天内过生日的在世成员（含年龄与剩余天数），与忌日提醒互补。
- **纪念日管理**：自定义家族纪念日（结婚周年/入学毕业/纪念/其他），可关联族人，自动计算周年数与距下次纪念日天数并按临近排序。
- **人物传记**：为族人撰写富文本传记（服务端清洗防 XSS），详情弹框中编辑与展示。

### 安全

- BCrypt 加盐哈希（存量 MD5 登录时透明迁移）
- 多标识登录：用户名 / 手机号 / 邮箱任一均可登录（含 `@` 按邮箱匹配、11 位纯数字按手机号匹配，未命中回落用户名）；手机号与邮箱选填，非空时全局唯一（`uk_user_phone` / `uk_user_email`），邮箱入库统一小写
- 联系方式仅在本人资料接口返回，成员列表、操作日志等他人视图不暴露
- Session 固定防护（登录重建 Session）
- 登录暴力破解锁定（Redis，同一登录标识连续 5 次失败锁定 10 分钟）：Redis 不可用时该层**降级为不锁定**并记 WARN，不把异常抛到接口上（否则「密码错误」会显示成 500 系统内部错误），按 IP 的额度仍由下面的本地限流守住
- 声明式限流：`@RateLimit`（可重复标注多条 = 多个窗口，方法级覆盖类级）由 `RateLimitInterceptor` 执行，维度可选 `IP` / `USER` / `GLOBAL`；未标注的接口保留默认「写操作按用户 60 秒 30 次」
- 限流计数**双写取大**（`RateLimiter`）：本地 Caffeine 固定窗口 + Redis `INCR`，判定取两者较大值。Redis 不可用时降级为纯本地计数（不再放开限制），进程重启或蓝绿双槽并行时由 Redis 账本补回额度；超限返回 429 + 窗口内剩余秒数的 `Retry-After`
- Redis 显式超时 `timeout` / `connect-timeout` = 500ms：不配时命令超时是默认 60s，Redis 失联会把单个登录请求拖到 >45s（实测）并占满工作线程；配置只覆盖**已建立连接上的命令**，「接受 TCP 但永不回包」的黑洞仍会停在 Lettuce 握手 `DefaultConnectionFuture.get()`（jstack 实测），那种故障要靠 `client-type: pool` + `TimeoutOptions` 才收敛
- 登录/注册/短信登录三个匿名入口按来源 IP 加严（60 秒 30 次 + 600 秒 120 次）。按**请求次数**而非失败次数计——节点自动账号共用初始口令且用户名在族谱里可见，一次成功的口令遍历不留任何失败计数，仅靠失败锁定挡不住
- 客户端 IP 统一由 `ClientIpResolver` 解析：只有直连对端是本机 nginx（环回/链路本地）时才采信代理头，优先 `X-Real-IP`、否则取 `X-Forwarded-For` 最右一段。旧口径「XFF 取最左」等于让客户端自选身份，可绕过按 IP 的短信额度与登录限流并把 `operation_log.ip_address` 写成任意值
- CSRF Token 防护（Synchronizer Token Pattern）：每个会话固定一个 Token，登录重建或登出失效会话后自然更换
- 成员权限实时撤销：HTTP 请求与 WebSocket 握手、注册、广播均重新检查 `family_member`；被移除成员的会话立即失去该家族访问能力
- 同会话写请求串行化：已认证写请求通过 Redis 租约锁排队，登出或登录替换会话后旧锁保留至最长 30 分钟，避免失效状态延迟写回期间的在途写；Redis 不可用时写请求失败关闭
- 短信验证码通过 Redis Lua 原子校验、累计失败与消费，16 路并发只有 1 路能够成功
- 通知标记已读同时约束通知 ID 与当前用户 ID；自动账号用户名碰撞时新建账号，不复用或接管已有真实账号
- 安全响应头（X-Frame-Options、CSP、Referrer-Policy、Cache-Control）
- 短信发码防连点：`login.js` 在点击「发送验证码」时立即禁用按钮（响应回来才禁用挡不住同一秒的连点），下发成功或命中「过于频繁 / 次数已达上限」类拒绝进入 60 秒冷却（与服务端 `SmsConsts.RESEND_INTERVAL_SECONDS` 同口径，这类拒绝说明额度已被本次请求消耗），其余失败立即恢复；服务端按手机号 10 条/日、按 IP 20 条/日限量并在发送失败时回滚额度兜底
- 前端 XSS 防护（escapeHtml/escapeAttr 全量转义 + data-* 事件委托）
- 头像上传路径遍历防护
- MySQL 凭据外部化（环境变量占位）

### 平台管理

面向平台运营者（与家族角色 OWNER/ADMIN/MEMBER 相互独立）的独立页面 `/admin.html`，身份由环境变量
`PLATFORM_ADMIN_USERNAMES` 白名单授予，接口侧由 `@RequireSystemAdmin` 切面统一鉴权，前端按 `isSystemAdmin`
显隐入口。

- **家族概况**：全平台总览（家族数、注册用户、节点与关系总量、近 30 天新增）、家族分页检索、单家族概况与配置读写
- **家族治理**：平台侧重命名家族、冻结 / 归档（仅状态流转，不物理删除数据）、转让族长
- **用户账号**：全平台账号分页（可按真人注册 / 系统代开筛选）、账号详情、重置密码为一次性随机口令（强制首登改密）、解锁被锁定账号
- **数据巡检**：只读体检孤儿节点、断裂关系、越界配置、无主家族等异常项并给出样本，不修改任何记录
- **世代批量修复**：`POST /api/admin/generation/repair-all` 一键扫描全平台家族，为未维护辈分的家族按树深度从根逐级重算
  「第几世」并落库；已维护辈分的家族跳过，单家族失败不回滚、不阻断其余家族，结果摘要写入平台操作日志
- **操作日志**：按家族、操作类型、关键字（右模糊）、时间范围检索全平台审计日志并分页
- **平台配置**：`platform_setting` 与 `family_setting`、代码默认值构成「家族覆盖 → 平台覆盖 → 代码默认」三级生效链；
  标注「家族可覆盖」的项仅作为新建家族的默认值，家族单独设置后以家族值优先；`REGISTER_ENABLED`（开放注册）、
  `INVITE_JOIN_ENABLED`（邀请码加入）、`MAX_FAMILY_COUNT`（家族总数上限）、
  `MAX_FAMILY_MEMBERS`（单家族成员上限）、`MAX_FAMILY_PER_USER`（每账号家族数上限，默认 2）为平台专属开关，在对应入口即时生效。
  取值改回代码默认即删除覆盖行（恢复默认）

## 快速开始

### 环境要求

- JDK 21
- Maven（项目内置 `mvnw`，无需全局安装）

### 启动（开发环境，H2）

```bash
# 首次运行需先将各模块安装到本地仓库
./mvnw install -DskipTests

# 启动 Web 模块（默认 dev profile，H2 文件库 ./data/family-tree）
cd family-tree-web
../mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

启动后访问 `http://localhost:8090`，H2 控制台位于 `http://localhost:8090/h2-console`。

> **注意**：`mvnw clean` 只删除 target/ 目录，不会影响 data/ 下的 H2 数据库文件。

### 启动（生产环境，MySQL）

```bash
./mvnw spring-boot:run -pl family-tree-web -Dspring-boot.run.profiles=mysql
```

需先创建 `family_tree` 数据库，并通过环境变量 `DB_USERNAME` / `DB_PASSWORD` 配置凭据。

### 配置说明

| Profile   | 数据源                                             | 迁移脚本目录               |
|-----------|-------------------------------------------------|----------------------|
| `dev`（默认） | H2 文件库 `./data/family-tree`（AUTO_SERVER 模式）     | `db/migration/h2`    |
| `mysql`   | MySQL `jdbc:mysql://localhost:3306/family_tree` | `db/migration/mysql` |

Flyway 在启动时自动执行迁移（V1~V51，H2 与 MySQL 双侧各 51 支、文件名集合完全等集），`baseline-on-migrate: true`。V45~V47 分别增加节点绑定唯一约束、节点/关系乐观锁版本列与关系唯一约束；重复绑定或关系数据会令迁移失败，不会自动删除族谱记录。V48 为 34 张存量表对齐审计列（`gmt_create` / `gmt_modified` 更名 + `creator` / `modifier` 补列，mysql 160 / h2 171 条语句），V49 为 9 张内容表补 `is_deleted` 以启用全局逻辑删除，V50 为 `family_node` 与 `family_anniversary` 各补一条录入历法列（`death_calendar` / `anniversary_calendar`，取 1阳历 2阴历、NULL 表示未记录并按阳历重复），V51 为 `family_relation` 补结婚／离异两条录入历法列（`marriage_calendar` / `divorce_calendar`，同一取值口径）；四批均为纯 `ALTER`，不含建表，故仓库建表口径仍为 34 张。V48 / V49 已于 2026-12-09 随 v105 / v106 在生产执行，V50（2026-12-22 入库）已于同日 20:58:31 CST 随 v109 蓝绿零停机发版由起槽在启动时自动执行（复测 `schema_top=50 / rows=50 / success=50`），V51（2026-12-23 入库）已于同日 21:40:54 CST 随 v110 蓝绿零停机发版由起槽（绿槽 8092）在启动时自动执行（复测 `schema_top=51 / rows=51 / success=51`、两列均 `int NULL`），纯追加列不需停机窗口。

平台管理与相册存储相关环境变量：

| 变量                         | 默认值 | 说明                                                       |
|----------------------------|-----|----------------------------------------------------------|
| `PLATFORM_ADMIN_USERNAMES` | 空   | 平台管理员白名单，逗号分隔的登录用户名；与家族角色无关，修改后需重启生效。为空时 `/api/admin/**` 全部拒绝访问 |
| `PROMETHEUS_SCRAPE_TOKEN` | 空   | `/actuator/prometheus` 独立 Bearer Token，至少 32 字符；仅该端点可使用 Token 通道，其他平台接口仍要求管理员会话。未配置时仍允许平台管理员会话抓取 |
| `FAMILY_TREE_PHOTO_DIR`    | `./data/photos` | 家族相册根目录，实际布局 `{dir}/{familyId}/{userId}_{uuid}.{ext}`。容器部署必须指到挂载卷内（如 `/app/data/photos`），否则照片随容器重建丢失 |

Prometheus 抓取与告警模板位于 `deploy/monitoring/`。告警覆盖抓取失败、目标缺失、5xx 占比超过 5% 与 P95 延迟超过 2 秒；模板不会自行部署，目标地址与 Token 文件需按运行环境配置。

### AI 功能配置

AI 能力（智能录入、自然语言问答、家族故事、OCR 解析）基于 Spring AI 2.0（OpenAI 兼容协议，默认对接 DeepSeek）。默认关闭，启用方式：

| 配置项                    | 环境变量          | 默认值                          | 说明              |
|------------------------|---------------|------------------------------|-----------------|
| `ai.llm.enabled`       | `AI_LLM_ENABLED` | `false`                    | AI 功能总开关        |
| `spring.ai.openai.api-key`  | `AI_API_KEY`  | 空                     | 模型服务 API Key    |
| `spring.ai.openai.base-url` | `AI_BASE_URL` | `https://api.deepseek.com` | 模型服务地址（可切换任意 OpenAI 兼容服务） |
| `spring.ai.openai.chat.model` | `AI_MODEL` | `deepseek-chat`            | 模型名称            |

```bash
# 示例：启用 AI 功能
AI_LLM_ENABLED=true AI_API_KEY=sk-xxx ./mvnw spring-boot:run -pl family-tree-web
```

### 前端动态配置项

前端按服务端下发的配置决定入口显隐与表单必填，不由页面自行判断。当前被前端消费的开关如下：

| 配置项 | 配置方式 | 前端读取途径 | 前端行为 |
|------------------------|----------------------|---------------------------|--------------------------------------------------------------|
| `ai.llm.enabled` + `spring.ai.openai.api-key`（环境变量 `AI_LLM_ENABLED` / `AI_API_KEY`，两者齐备才算已配置） | 环境变量，改后需重启 | `GET /api/ai/status`（需登录；查询失败时按钮维持现状） | 未配置大模型时隐藏 AI 机器人浮动按钮 `#btn-ai`（`main.js`） |
| `SMS_VERIFY_ENABLED`（代码默认 `false`，经 `platform_setting` 覆盖生效） | 平台管理页「平台配置」页签 | `GET /api/auth/config`（公开，`registerSmsVerify` 字段） | 开启后注册表单手机号与验证码转必填（`login.js`）；关闭时沿用普通注册 |
| `SMS_LOGIN_ENABLED`（代码默认 `false`，经 `platform_setting` 覆盖生效） | 平台管理页「平台配置」页签 | `GET /api/auth/config`（公开，`smsLoginEnabled` 字段） | 关闭时隐藏「短信验证码登录」切换入口（`login.js`）；拉取失败维持现状，开启时后端另有校验兜底 |
| `PLATFORM_ADMIN_USERNAMES`（平台管理员白名单） | 环境变量，改后需重启 | `GET /api/auth/me`（`isSystemAdmin` 字段） | 命中白名单才显示平台管理入口 `btn-admin`（隐藏仅为体验优化，服务端另有校验） |

未被前端读取、仅由服务端裁决的相关配置：`AI_FEATURE_ENABLED`（家族级覆盖，逐请求拦截 `/api/ai/*`，与按钮显隐无关）、`MAX_FAMILY_PER_USER` / `MAX_FAMILY_MEMBERS` 等上限项（写入时校验）。

## 数据库模型

共 34 张业务表，通过 51 个 Flyway 迁移版本管理（不含 Flyway 自身历史表）：

| 表名                      | 说明        | 核心字段                                                                       |
|-------------------------|-----------|----------------------------------------------------------------------------|
| `account`               | 用户账号（V39 前表名 `sys_user`） | username, password_hash, nickname, email, phone, current_family_id, is_auto_account |
| `family`                | 家族/宗族     | name, invite_code, creator_id, hall_name, ancestral_home                   |
| `family_member`         | 用户-家族成员关系 | family_id, user_id, role (OWNER/ADMIN/MEMBER)                              |
| `family_node`           | 族谱节点（人物）  | name, gender, birth_date, death_date, generation, color_label, birth_order, biography, version |
| `family_relation`       | 节点间关系     | from_node_id, to_node_id, relation_type (亲子/配偶/过继), version                 |
| `family_node_link`      | 跨族节点链接（与 `family_relation` 正交，不参与任何族内算法） | src_family_id, src_node_id, dst_family_id, dst_node_id, link_type (血亲/婚姻), source (账号自动/人工指认/候选确认), confirmed_by（端点规范化 src<dst，唯一索引 src_node_id + dst_node_id） |
| `family_generation`     | 辈分名（字辈）   | family_id, generation, name                                                |
| `family_offering`       | 祭奠记录      | node_id, offering_type (敬献/鲜花)                                             |
| `operation_log`         | 操作审计日志    | operation_type, operation_desc, target_type, ip_address                    |
| `family_message`        | 家族留言板     | family_id, user_id, content, category, parent_id, reply_count              |
| `family_message_like`   | 留言点赞      | message_id, user_id                                                        |
| `notification`          | 站内通知      | user_id, type, content, is_read                                            |
| `family_node_history`   | 节点变更历史    | node_id, operation_type, before_data, after_data                           |
| `family_relation_history` | 关系变更历史  | relation_id, operation_type, before_data, after_data                       |
| `family_snapshot`       | 族谱快照      | family_id, snapshot_data                                                   |
| `family_photo`          | 家族相册照片    | family_id, user_id, title, photo_url                                       |
| `family_photo_tag`      | 照片人物标记    | photo_id, node_id, node_name                                               |
| `family_forum_topic`    | 论坛主题      | family_id, user_id, title, content, view_count, reply_count                |
| `family_forum_reply`    | 论坛回复      | topic_id, user_id, content                                                 |
| `family_private_message` | 私信消息     | family_id, sender_id, receiver_id, content, is_read                        |
| `family_event`          | 家族活动      | family_id, user_id, title, event_time, total_cost, status                  |
| `family_event_signup`   | 活动报名      | event_id, user_id, attendee_count, remark                                  |
| `family_anniversary`    | 家族纪念日     | family_id, node_id, title, category, anniversary_date                      |
| `family_memorial_message` | 祭堂缅怀留言  | family_id, node_id, user_id, content                                       |
| `family_timeline`       | 家族事件时间线  | family_id, source_type, source_id, event_type, event_date, node_id         |
| `family_user_node`      | 用户-节点绑定（按家族） | family_id, user_id, node_id（唯一索引 family_id + user_id）                   |
| `family_setting`        | 家族级配置覆盖项（仅存覆盖，未覆盖时回落平台默认） | family_id, setting_key, setting_value（唯一索引 family_id + setting_key） |
| `platform_setting`      | 平台级配置覆盖项（仅存覆盖，未覆盖时回落代码默认） | setting_key, setting_value（唯一索引 setting_key）                            |

### 迁移历史

| 版本  | 内容                                                    |
|-----|-------------------------------------------------------|
| V1  | 初始化表结构（sys_user、family_node、family_relation）          |
| V2  | 关系表增加离异标记（is_divorced）与婚姻日期                           |
| V3  | 节点增加同胞排次（birth_order）                                 |
| V4  | 辈分名表（family_generation）                               |
| V5  | 用户表增加所属世代（sys_user.generation）                        |
| V6  | 祭奠记录表（family_offering）                                |
| V7  | 关系表增加丧偶标记（is_widowed）                                 |
| V8  | 多用户家族支持（family、family_member 表，各业务表增加 family_id）      |
| V9  | 用户表增加出生日期（sys_user.birth_date）                        |
| V10 | 用户表增加族谱节点关联（sys_user.node_id，V25 已迁移至 family_user_node 后删除）    |
| V11 | 操作日志表（operation_log）                                  |
| V12 | 传统族谱增强（农历日期、字/号/讳、堂号/籍贯/坟茔、外嫁女婚配、隐私模式）                |
| V13 | 辈分管理行列布局持久化（family.generation_cols / generation_rows） |
| V14 | 辈分表 user_id 改为可空（多用户改造适配）                             |
| V15 | 清理已废弃的香烛(1)和烧纸(2)祭奠记录，统一由敬献(4)替代                      |
| V16 | 搜索优化：组合索引 (family_id, name)；MySQL 增加 FULLTEXT 索引      |
| V17 | 家族留言板（family_message）                                 |
| V18 | 留言点赞（family_message_like）                              |
| V19 | 留言分类字段（family_message.category）                        |
| V20 | 留言回复支持（parent_id、reply_count）                          |
| V21 | 站内通知（notification）                                     |
| V22 | 版本控制（节点/关系变更历史表、族谱快照表）                                |
| V23 | 社交与纪念功能（相册/照片标记、论坛主题与回复、私信、活动与报名、纪念日、祭堂留言，节点传记字段） |
| V24 | 家族事件时间线（family_timeline，按 source_type + source_id + event_type 去重） |
| V25 | 用户与节点绑定改为一族一绑（family_user_node），迁移并删除 sys_user.node_id          |
| V26 | 用户表增加联系方式（sys_user.email / phone，非空时全局唯一，支持手机号与邮箱登录）      |
| V27 | 为存量在世节点补建登录账号（`fp_{节点ID}`，初始密码 `123456`，NOT EXISTS 幂等）      |
| V28 | 收回与「标记为我」绑定重复的 `fp_{节点ID}` 账号（保留绑定账号；自动账号自己完成绑定时不误删） |
| V29 | 为存量在世节点的 `fp_{节点ID}` 账号补建 `family_user_node` 绑定（双重 NOT EXISTS 幂等，不覆盖真人标记） |
| V30 | 自动账号改用真实姓名登录：新增 `is_auto_account` 标记列替代用户名形态识别；姓名干净且无重名者把 `username` 对换为姓名，脱敏/空名/重名者保留 `fp_{节点ID}` 兜底（nickname 与密码不变，NOT EXISTS 保护唯一键） |
| V31 | 首登强制改密：`sys_user.must_change_password` 标记 + 一次性口令链路（平台/节点开通账号下发随机口令）             |
| V32 | 出生日期农历双录：`sys_user.lunar_birth_date`，以阳历为唯一真值、保存时权威派生农历                          |
| V33 | 家族级配置表 `family_setting`（KV 覆盖，唯一索引 family_id + setting_key）                        |
| V34 | 家族状态列 `family.status`（ACTIVE / FROZEN / ARCHIVED），平台侧冻结与归档只作状态流转，不物理删除数据      |
| V35 | 操作日志组合索引 `idx_log_family_time`（family_id, create_time），支撑平台级日志检索与分页            |
| V36 | 平台级配置表 `platform_setting`（KV 覆盖，唯一索引 setting_key），与代码默认构成「家族覆盖 → 平台覆盖 → 代码默认」三级生效链 |
| V37 | 用户性别列 `sys_user.gender`（0未知/1男/2女，与 `family_node.gender` 同口径，NULL 表示未填写；个人信息可编辑，绑定/开通账号时随出生日期、世代一并从节点回填） |
| V38 | 出生日期录入历法列 `family_node.birth_calendar` / `sys_user.birth_calendar`（1阳历 2阴历，NULL 未记录；四处出生日期表单随录入落库，节点详情出生两行据此决定农历/阳历先后） |
| V39 | 删除账号级辈分副本列并更名 `sys_user` → `account`（辈分唯一存储为 `family_node.generation`，账号列因多家族串辈已无消费方；索引名随表保留） |

## API 概览

共 33 个控制器、135 个 API 端点：

| 前缀                       | 端点数 | 说明                                            |
|--------------------------|-----|-----------------------------------------------|
| `/api/admin`             | 18  | 平台管理：总览 / 家族列表与详情 / 家族配置读写 / 改名·冻结·归档·转让族长 / 用户列表与详情 / 重置密码·解锁 / 数据巡检 / 世代一键修复 / 操作日志检索 / 平台配置读写（仅白名单账号） |
| `/api/auth`              | 7   | 注册 / 登录 / 登出 / 当前用户信息 / 修改个人资料 / 修改密码 / 标记为我    |
| `/api/family`            | 10  | 创建 / 加入 / 查询 / 修改家族、成员管理、角色设置、邀请码、切换家族、我的家族列表 |
| `/api/invite`            | 2   | 邀请链接校验与邀请加入                                  |
| `/api/node`              | 8   | 节点增删改查、列表、搜索、批量修改颜色、节点详情                        |
| `/api/relation`          | 5   | 关系增删改查（配偶 / 亲子 / 过继）、单节点关系列表、全量关系列表           |
| `/api`（跨族亲族）        | 6   | 节点的亲族家族解析 / 归属家族列表 / 亲族链接建立与解除 / 同名候选确认 / 家族简要信息 |
| `/api/tree`              | 3   | 完整族谱树（Caffeine 缓存）/ 子树 / 详情可见范围                    |
| `/api/generation`        | 4   | 辈分名列表 / 批量保存 / 布局查询 / 布局保存                    |
| `/api/offering`          | 2   | 祭奠记录 / 节点祭奠统计                                 |
| `/api/message`           | 6   | 留言发布（含回复）/ 分页列表 / 回复列表 / 点赞与取消 / 删除         |
| `/api/timeline`          | 2   | 家族事件时间线（分页）/ 历史事件回填                            |
| `/api/death-anniversary` | 1   | 忌日提醒（可指定天数范围）                                 |
| `/api/birthday`          | 1   | 生日提醒（未来 N 天内在世成员）                              |
| `/api/anniversary`       | 4   | 纪念日增删改查（含周数与距下次纪念日天数）                          |
| `/api/memorial`          | 3   | 祭堂缅怀留言：列表 / 发布 / 删除                            |
| `/api/biography`         | 2   | 人物传记查询 / 更新（富文本清洗）                             |
| `/api/photo`             | 6   | 相册：照片上传/列表/删除、人物标记增删                          |
| `/api/forum`             | 7   | 论坛：主题发布/分页/详情/删除、回复/删回复                       |
| `/api/private-message`   | 5   | 私信：发送 / 会话列表 / 会话详情 / 未读计数 / 联系人               |
| `/api/event`             | 8   | 活动：发起/列表/详情/删除、报名/取消、状态切换                     |
| `/api/notification`      | 4   | 通知：列表 / 未读计数 / 标记已读 / 全部已读                     |
| `/api/version`           | 10  | 版本控制：节点/关系变更历史、回滚、快照创建/列表/详情/恢复               |
| `/api/relation-path`     | 1   | 两节点间关系路径分析（BFS）                               |
| `/api/operation-log`     | 1   | 操作日志分页查询（OWNER/ADMIN）                         |
| `/api/avatar`            | 2   | 头像上传 / 头像文件服务                                 |
| `/api/data`              | 4   | 全量数据导出（JSON）/ GEDCOM 导入与导出                    |
| `/api/ai`                | 4   | AI 智能录入 / 问答 / 家族故事 / OCR 解析                  |

## 前端

静态资源位于 `family-tree-web/src/main/resources/static/`：

**页面**

- `index.html` — 族谱主页面（卷轴动画、工具栏、SVG 画布、右键菜单、留言轮播）
- `login.html` — 登录/注册（支持 `?invite=XXX` 邀请链接自动跳转注册）
- `family-setup.html` — 家族初始化（创建新家族，可选初始化初始节点 / 加入已有家族）
- `portal.html` — 登录后过渡页（我的家族列表与进入 / 创建新家族 / 邀请码加入已有家族，达到上限时透出后端提示）。两页均内置 CSRF/会话自愈：写操作因服务端重启或会话过期被 403 拒绝时自动重新拉取 Token 重试一次，不再要求用户手动刷新
- `admin.html` — 平台管理页（家族概况 / 用户账号 / 数据巡检 / 平台配置 / 操作日志五个页签，仅白名单账号可见）

**JS 模块**（`js/ft/` 目录，IIFE 组件化，共享 `window.FT` 命名空间）

| 模块                    | 职责                                                                  |
|-----------------------|---------------------------------------------------------------------|
| `core.js`             | 全局常量、状态管理（FT.state）、XSS 转义、Toast 提示、世代统计                            |
| `api.js`              | 统一 fetch 封装（CSRF Token 注入、401 自动跳登录、429 限流提示）、全树加载                  |
| `layout.js`           | 方向无关布局算法、"只看健在"子女重挂树（已故/离异子女挂到健在另一方）、"隐藏外嫁"过滤树                      |
| `render.js`           | D3 SVG 渲染（牌位式节点、连线走马灯动画、辈分水印、卷轴动画、缩放平移、搜索定位脉冲特效、单击/双击区分、"只看健在"连线过滤） |
| `export.js`           | 独立 SVG 构建 + jsPDF 导出（进度指示、最大画布 6000px）                              |
| `modals.js`           | 弹窗基础框架：showModal/closeModal + data-close-modal 事件委托                 |
| `modal-node.js`       | 节点弹窗：新增/编辑/删除/排次/辈分/详情/颜色/关联配偶/过继                                   |
| `modal-family.js`     | 家族弹窗：成员管理、个人资料（含性别）、标记为我、切换家族                                            |
| `modal-offering.js`   | 祭奠弹窗：敬献/送花动效（glow + 烟雾 + 火焰）、统计面板                                   |
| `modal-tools.js`      | 工具弹窗：操作日志、时间线、关系路径分析、忌日提醒、版本控制                                    |
| `modal-message.js`    | 留言板弹窗：发布留言、留言列表、删除留言、点赞与回复                                       |
| `modal-album.js`      | 家族相册弹窗：照片上传/列表/删除、人物标记                                          |
| `modal-forum.js`      | 论坛弹窗：主题列表/详情/发布、回复                                               |
| `modal-chat.js`       | 私信弹窗：会话列表、聊天详情、联系人选择                                             |
| `modal-event.js`      | 活动弹窗：活动列表/发起/详情、报名与取消、人均费用展示                                     |
| `modal-anniversary.js` | 纪念日弹窗：纪念日列表/新增/编辑/删除                                            |
| `modal-birthday.js`   | 生日提醒弹窗：未来 N 天寿星列表                                                |
| `modal-biography.js`  | 人物传记弹窗：富文本编辑与展示                                                  |
| `message-carousel.js` | 底部留言轮播：自动加载、无缝滚动、悬停暂停、关闭记忆（sessionStorage）                      |
| `context-menu.js`     | 右键菜单（10 个操作：添加子女/配偶/关联配偶/添加父母/过继/排次/标记为我/编辑/颜色/删除）                  |
| `main.js`             | 应用入口：工具栏事件绑定、搜索（防抖 + 下拉）、布局方向切换、健在/外嫁过滤                             |
| `admin.js`            | 平台管理页：五个页签的列表/分页/检索、家族治理操作、账号口令重置与解锁、数据巡检与一键世代修复、平台配置与家族配置的差异提交与二次确认               |
| `portal.js`           | 过渡页：我的家族列表与当前标记、进入（切换当前家族）、创建新家族（含初始节点）、邀请码加入，失败时透出后端业务提示                  |

> 注意：应用从 `target/classes/static` 提供静态资源。修改前端后需执行
> `./mvnw compile -pl family-tree-web` 复制到 target 并重启方可生效。

## 项目结构

```
Family_Tree/
├── pom.xml                             # 父 POM（版本与模块管理）
├── family-tree-common/                 # 公共层（DTO/VO、枚举、常量、异常、Result）
├── family-tree-domain/                 # 领域层（实体、仓储接口、领域服务、领域事件）
── family-tree-infrastructure/         # 基础设施层（DO、Mapper、Converter、仓储实现）
├── family-tree-application/            # 应用层（用例编排、事务、权限、DTO转换）
├── family-tree-web/                    # 表现层 + 前端静态资源
│   ├── src/main/java/.../web/
│   │   ├── FamilyTreeApplication.java  # 启动类
│   │   ├── config/                     # 全局异常处理、Web MVC 配置
│   │   ├── controller/                 # 32 个 REST 控制器
│   │   ├── filter/                     # CSRF 过滤器、安全响应头过滤器
│   │   ├── interceptor/                # 登录拦截器、限流拦截器（@RateLimit 驱动）、家族状态拦截器（冻结/归档只读）
│   │   ├── ratelimit/                  # @RateLimit 注解与 RateLimiter（Caffeine 本地窗口 + Redis 账本双写）
│   │   ├── util/                       # ClientIpResolver（代理头可信度判定，统一客户端 IP 口径）
│   │   └── security/                   # 访问控制注解与切面（家族管理员 / 节点访问 / 平台管理员）
│   └── src/main/resources/
│       ├── application*.yml            # 多环境配置
│       ├── db/migration/               # Flyway 迁移（h2 / mysql 双轨）
│       └── static/                     # 前端页面与资源
│           ├── index.html / login.html / family-setup.html / portal.html / admin.html
│           ├── css/style.css           # 古典族谱主题样式（CSS 变量，含 --font-zhuan 篆体栈）
│           ├── fonts/seal-subset.woff2 # 辈分水印篆体子集（自托管 @font-face "FTSeal"）
│           ├── img/longwen.png         # 龙纹水印背景图
│           └── js/ft/                  # 32 个前端模块
├── fonts/                              # 篆体字体素材（完整 TTF 原件、子集脚本 subset-seal.sh 与授权说明）
├── deploy/                             # 部署配置
│   ├── DEPLOY.md                       # 部署指南
│   ├── nginx/family-tree.conf          # Nginx 反向代理模板
│   ├── monitoring/                     # Prometheus + Grafana 配置
│   └── scripts/                        # 运维脚本（备份/恢复/健康检查/清理/重启/回滚）
├── .github/workflows/                  # CI/CD
│   ├── ci.yml                          # 前端边界测试 + H2/MySQL 集成 + 镜像 smoke + 覆盖率门禁（push/PR）
│   └── release.yml                     # 发布流程
├── docs/                               # 功能文档（版本控制使用/集成指南等）
├── AGENTS.md                           # 编码规范（基于《Java 开发手册》华山版）
├── OPTIMIZATION.md                     # 系统优化跟踪
└── README.md
```

## 开发提示

- **默认账号**：`admin`（内置真实族谱数据，勿污染）；测试请使用隔离账号 `botest / test123`。
- **端口**：应用监听 `8090`。
- **后端改动生效**：`domain` / `infrastructure` / `application` / `common` 从本地仓库 SNAPSHOT JAR 加载，改动后需
  `./mvnw install -pl <模块> -DskipTests` 并重启应用。
- **逻辑删除**：MyBatis-Plus 全局配置 `deleted` 字段逻辑删除。
- **编码规范**：遵循根目录 `AGENTS.md`（基于《Java 开发手册》华山版裁剪，含 DDD 分层规范）。
- **测试**：`./mvnw clean verify -B` 运行 H2 全量测试与覆盖率门禁；`node --test family-tree-web/src/test/js/ft/export.test.cjs` 运行前端导出边界测试。真实 MySQL 集成测试需设置 `MYSQL_IT_ENABLED=true`、`DB_URL`、`DB_USERNAME`、`DB_PASSWORD` 后执行 `./mvnw -pl family-tree-web -am test -Dtest=MysqlPersistenceIntegrationTest -Dsurefire.failIfNoSpecifiedTests=false -B`，严禁指向生产库。
