# 跨族亲族方案册 —— 一个人可以在父族、母族、妻(夫)族

> 状态：需求分析已确认，方案待实施（Phase 1 的 generation 收口项已完成并上线，见文内 **〔v64 复核〕**）
> 日期：2026-11-19；2026-11-20 按 v63（696b56a）实现复核修订，修订点见文内 **〔v63 复核〕** 标记；同日 V39 改造实施完毕随 v64（79ab928）上线生产，再修订点见 **〔v64 复核〕**
> 适用版本：v64 之后的主干
> 本文档为讨论沉淀，非实施承诺；各 Phase 开工前以最新版为准

---

## 一、需求定义

用户诉求：**一个人在族谱体系中可以同时关联三个家族**——

| 关系 | 定义 | 举例 |
|---|---|---|
| 父族 | 血缘本族（生父所在家族），正常情形即"自己所在的本族" | 张三在张家族谱上的节点 |
| 母族 | 母亲所属（出身）家族 | 张三的母亲出身李家，李家即张三名义母族；母亲本人也是李家族谱上的女儿节点 |
| 妻族 / 夫族 | 配偶的出身家族；**离异再娶/再嫁则可有多条** | 张三两任妻子分别出身王族、赵族，则妻族两条 |

拆成两个视角，支持度和实现路径完全不同：

1. **本人视角**：我（真人账号）同时归属三个家族，能分别进入三棵族树、在每族标记"为我"。
2. **族谱视角**：在 A 族树上点某人的节点，能看到"他的父族/母族/妻(夫)族是哪些家族"。

---

## 二、现状支持度评估（v63 复核：基于 696b56a 代码核实）

### 2.1 本人视角：约 90% 可用

| 环节 | 现状 | 关键实现 |
|---|---|---|
| 账号归属多族 | ✅ 支持 | `family_member` 唯一键 `(family_id, user_id)`，天然多族 |
| 每账号家族数上限 | ⚠️ 默认 2 | 平台配置 `MAX_FAMILY_PER_USER`（1~100，见 `PlatformSettingKeyEnum`），三族需调到 ≥3，**纯配置动作，不改代码** |
| 建族/邀请码加入第 N 族 | ✅ 支持 | `FamilyApplicationService.createFamily/joinFamily` 已改为上限判定（v56 批次） |
| 家族切换 | ✅ 支持 | `/api/family/my-list`、`/api/family/switch` + portal 过渡页（v56 上线） |
| 同账号多族分别绑定节点 | ✅ 支持 | `family_user_node` 唯一键 `(family_id, user_id)`，一个账号可同时是父族血缘节点、母族女儿节点、妻族配偶节点 |
| 绑定/开通时资料回填 | ✅ 支持 | `backfillProfileFromNode`（v59 批次） |
| 入族线索提示 | ❌ 缺口 | 系统不会提示"你其实是你母亲家族的在册成员"，入族靠人工邀请 |
| 账号级世代字段串族 | ✅ 已根除并随 v64 上线（**〔v63 复核后升级处理〕**） | 原 `backfillProfileFromNode` 绑定时把"当前绑定节点的 generation"写入**账号级** `sys_user.generation`，多族共用后被后绑家族覆写（罗梦桃水印 bug 根因）。v63 前端 `FT.getMyGeneration()` 先改为按"当前家族我的节点"取值；随后 V39 迁移直接**删除该列**并把表 `sys_user` 更名为 `account`（辈分唯一存储为节点层 `family_node.generation`），个人信息弹窗不再提供「辈分」编辑，未绑定节点者不高亮辈分字。污染源不复存在（**〔v64 复核〕** 生产 `family_tree` 已无 `sys_user` 表，V39 生效核验见 Phase 1 收口项） |

**结论**：在世、有真人账号的用户，今天把配置调到 3 即可三族并用。

### 2.2 族谱视角：约 0%

- `/api/node/{id}/detail` 与任何端点均不返回"该人还属于/出身于哪些家族"。
- 已绑账号的节点理论上可三跳查出（node → family_user_node → user → family_member → family），但：
  - 语义是"加入过的家族清单"，**分不出父/母/妻(夫)族类型**；
  - 无权限门，把他人多族归属公示给全族成员有隐私问题；
  - 仅覆盖有账号节点。
- **未绑账号节点完全无解**：故去者、历史人物、未注册在世者——外嫁女在母族与夫族是两条无公共键的独立记录。

---

## 三、数据模型定位：`family_relation` 与 `family_node_link` 正交

新表 `family_node_link`（跨族节点链接）与现有 `family_relation`（族内亲缘边）**互不取代、互不改写**。

| | `family_relation`（现有） | `family_node_link`（新增） |
|---|---|---|
| 语义 | 族内亲缘边：亲子/夫妻/过继（`RelationTypeEnum` 1/2/3） | 族间身份引用：本族节点 X ↔ 他族节点 Y 是同一人（或姻亲对应人） |
| 两端约束 | 必须同族（全部树算法建立在此前提上） | 必须异族，同族建链直接拒绝 |
| 参与计算 | 建树 `buildTree`、世代修复与级联、亲属路径、详情家庭成员区、GEDCOM 导出 | **不参与任何现有算法**，仅被跨族解析服务读取 |

### 3.1 协作链（一条边 + 一条链）

```
本族节点 N
  ├─ relation PARENT_CHILD → 母亲节点 M   （族内，现有逻辑）
  └─ link M ↔ 族F中的节点 M'              （族间，新增）
       → 母族 = F
```

- 妻族/夫族：`SPOUSE` 边找每个配偶节点 → 各自沿 link 找出身家族。**"多妻族"的多来自 relation（多条 SPOUSE 边），link 只是一一延伸**，不存在两套数据表达同一事实。
- 父族：默认＝本族，无需 link；仅"过继且生父在他族"补一条血缘 link（父族解析时血缘 link 优先，无 link 回落本族）。

### 3.2 为什么不把跨族塞进 `family_relation`

1. 全族算法假定两端同族：`buildTree`、世代修复遍历、`syncGenerationCascade`、亲属路径遇到跨族边轻则死循环、重则两族搅成一棵树。
2. relation 有完整历史表（`family_relation_history` 按 family_id 归口）、操作日志和 `RelationValidationDomainService` 校验链，加 CROSS_FAMILY 类型污染全部口径。
3. 可见性模型不同：relation 族内全可见；link 是按需暴露的只读线索，只有跨族查询时才解析。

### 3.3 表结构草案（Phase 1 定稿）

```sql
CREATE TABLE family_node_link (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    src_family_id BIGINT NOT NULL,
    src_node_id   BIGINT NOT NULL,
    dst_family_id BIGINT NOT NULL,
    dst_node_id   BIGINT NOT NULL,
    link_type     INT    NOT NULL COMMENT '1-BLOOD 血缘同人(外嫁女/入赘男回指出身族) 2-MARRIAGE 姻亲指认',
    source        INT    NOT NULL COMMENT '1-ACCOUNT 账号自动 2-MANUAL 人工指认 3-SUGGESTED 候选确认',
    confirmed_by  BIGINT COMMENT '确认人用户ID(ACCOUNT 源为空)',
    create_time   DATETIME NOT NULL,
    update_time   DATETIME NOT NULL
);
CREATE UNIQUE INDEX uk_node_link ON family_node_link(src_node_id, dst_node_id);
CREATE INDEX idx_node_link_dst ON family_node_link(dst_family_id, dst_node_id);
```

（mysql 版按现规范加 UNSIGNED、COMMENT、ENGINE 子句；**〔复核修订〕** V38=birthCalendar 已上线、V39=删 generation 列 + `sys_user`→`account` 更名已被占用，建表编号顺延 **V40**。）

---

## 四、链接证据与成链通道

### 4.1 系统可用的"同人证据"

| 证据 | 强度 | 说明 |
|---|---|---|
| ① 同一**真人账号**多族绑定节点（`family_user_node`） | 唯一铁证 | 账号=本人，可自动成链 |
| ② 姓名+生日相同（`family_node`，**〔v63 复核〕** V38 后细化） | 候选级 | 真实族谱存在撞名撞生日，只出候选、人工确认。匹配口径定稿：双方 `birth_calendar` 均为 1 → 比 `birth_date`；任一为 2 → 比 `lunar_birth_date`（农历字符串含闰月口径一致才算）；NULL 存量 → 阳历比对为主、农历不符再回落，命中降一档置信度 |
| ③ 手机号/邮箱相同的不同账号（`sys_user`，V26） | 弱候选 | 一人多账号情形，仅提示 |
| ④ GEDCOM 导入 XREF/出处 | 弱候选 | 仅同源族谱有意义，作为候选加分项 |

**自动账号（fp_/autoAccount）不算证据**：在世节点每族各开一个账号，两个自动账号是不同用户；V30 换名登录后同名撞车退回 `fp_{nodeId}`，跨族对不上人。

**硬口径**：除证据①外，禁止任何未经人工确认的自动成链——错链（把别人曾祖母挂错家族）在公示性族谱里是事故，缺链伤害远小于错链。

### 4.2 三条成链通道（= `source` 枚举）

1. **ACCOUNT 自动成链（零人工）**：监听 `family_user_node` 绑定/解绑，同一真人账号在 A、B 两族绑定时自动建链、解绑时自动释放。用户"各族标记为我"即完成链接，无需额外 UI。**〔v63 复核〕** 现实现中绑定与取消绑定收口在同一方法 `FamilyUserNodeApplicationService.bindMyNode`（标记/取消标记合一），成链/释放钩子须覆盖该方法的两个分支；仅真人账号触发，fp_ 自动账号绑定不建链（§4.1 口径）。**〔2026-11-21 口径修订〕** 「标记为我」绑定动作本身即本人操作证明，自动账号与真人账号同口径成链，"fp_ 不建链"作废（胡兰案例：账号109 在两族均绑定却被旧口径跳过）；同批次改造为领域事件驱动——`bindMyNode` 发布 `UserNodeBoundEvent`/`UserNodeUnboundEvent`，`AccountCrossFamilyLinkEventListener` 在事务提交后调用公开的 `syncAccountLinksForUser` 收敛期望态。
2. **MANUAL 主动建链（人工指认）**：族长在详情弹窗"关联亲族"中按家族名/人名搜索他族节点，选中后成链；**需目标家族管理员确认**（或双方其一确认、另一方可否决），防单方面挂人。
3. **SUGGESTED 候选确认（半自动）**：按证据②③④分档生成候选清单（本族外嫁/入赘节点 × 他族同名节点），族长逐条确认转链、忽略不留痕；该人日后注册并标记为我时，候选自动核销、升级为 ACCOUNT 链。

---

## 五、历史数据呈现口径（三条硬性原则）

1. **缺链时空着，不猜测式呈现**
   - 上线时所有存量家族跨族区块为空；普通成员只见"尚未关联"或隐藏；
   - 管理员可见"发现可能的亲族"候选入口（分档显示置信度），确认后才呈现；
   - 呈现为**查询时惰性解析**，不物化、不回填改写任何存量行；补链即正确，未补维持现状，升级零风险。
2. **存量补链三条自然渠道**：账号绑定自动成链、族长批量确认候选、GEDCOM 导入。可选增强：一次性"本族可关联点盘点"清单页（非首批范围）。
3. **关系的历史按当前生效边呈现，不穿越时间**
   - 多条 SPOUSE 边（离异未标注并存）→ 妻族全部照常列出，系统不猜"离异"与"在世多妻"；
   - 已删除配偶旧边随节点清除，无幽灵妻族；
   - **不提供**"按时间点回溯某人亲族构成"：`family_node_history` 内容快照体系不接入跨族解析。
4. **链接自身操作史**：link 不写节点/关系历史表；建链/解链写 `OperationLog`（新 `operation_type=NODE_LINK/NODE_UNLINK`，沿用 `/api/admin/log-types` 动态派生，**〔v63 复核〕** `operation_log.operation_type` 列长 30，两值均容纳）；VO 带 `linkSource` 与确认人，可解释链接来历。

---

## 六、实施计划

### Phase 0 —— 本人视角即刻可用（不依赖 link，约 1 天）

1. 平台配置 `MAX_FAMILY_PER_USER` 生产调到 3（纯配置，代码默认仍 2，文档写明三族口径）；
2. 受限展示端点：`GET /api/node/{id}/member-families` —— 对**已绑真人账号**的节点，返回该账号归属的其他家族清单（家族名+成员角色），仅本人与族长可见；VO 不区分父/母/妻族类型（语义是"归属家族"，非出身族）。**〔v63 复核〕** 权限门不新造："本人"判定用 `/api/auth/me` 返回的 `nodeId`（已按当前家族的 `family_user_node` 绑定返回）比对路径节点 id；"族长"复用 `FamilyNodeVisibilityApplicationService` 的 isManager 口径。

### Phase 1 —— 数据与领域层

- V40 迁移（h2+mysql）：`family_node_link`（**〔复核修订〕** 建表编号 V39→V40，V39 已被 generation 删列 + account 更名占用）；
- 领域实体 `CrossFamilyLink` + `CrossFamilyLinkRepository`（domain 接口 / infrastructure 实现 + Converter）；
- 领域服务 `AffinityFamilyDomainService`：给定节点解析父族（link 优先、回落本族）/母族/妻族/夫族；
- **ACCOUNT 自动成链监听**（`FamilyUserNodeApplicationService.bindMyNode` 绑定/解绑收口点，两分支都挂）——通道 1 本 Phase 即可上线；
- **〔复核修订：收口项已完成，且比原决定更进一步〕** 原收口项为"停止自动回填、字段保留"，实际实施为 **V39 直接删除 `account.generation` 列 + 表 `sys_user` 更名 `account`**（h2+mysql 双迁移，索引名 uk_username/uk_user_email/uk_user_phone 随表保留，历史迁移 V1~V38 不改写）。三处活链路同步收掉：① PUT `/api/auth/profile` 不再接受 generation（ProfileUpdateDTO/UserProfileDTO 删字段，个人信息弹窗删「辈分」下拉）；② `/api/auth/me` 不再下发 generation；③ 前端 `FT.getMyGeneration()` 只认当前家族「标记为我」节点，未绑定即不高亮（原兜底读账号字段的行为随列删除一并取消）。`backfillProfileFromNode` 只回填性别/出生日期/农历/录入历法，世代不再回填；单测断言同步删除，全量 533 例通过，H2 全新库与 MySQL scratch 克隆（v37→v39 连跑）均验证迁移生效。
  - **〔v64 复核：已上线生产〕** 上述 V39 改造已提交（79ab928）并随 **v64** 部署：生产 MySQL `flyway_schema_history` V39 `success=1`，`sys_user` 已不存在、`account` 164 行、无 `generation` 列、`uk_username/uk_user_email/uk_user_phone` 三索引完好；上线前完成 533 例全量单测 + H2 全新库连跑 + scratch 克隆库（今晨生产备份 V38 种子→首启重演 V38→V39）三只 test battery 306 项 FAIL 0/KNOWN 2（仅 D-08）。回滚容器 `family-tree-app-pre-v64-*` 与备份 `backup/family_tree-pre-v64-*.sql.gz` 已留存。

**对跨族方案的意义**：不存在"删字段会让未绑定用户水印无处来"的残留问题，Phase 1 该项无需再做任何事；本 Phase 实际剩活为 `family_node_link` 仓储与 AffinityFamilyDomainService、ACCOUNT 自动成链监听。

### Phase 2 —— 应用层 + Web 层

- `AffinityFamilyApplicationService`：
  - `listAffinityFamilies(nodeId)`：先过 `assertDetailVisible`，返回 `NodeAffinityFamilyVO{type, familyId, familyName, relatedPersonName, linkSource, confirmedBy}`；
  - `suggestLinks(nodeId)`：证据②③④候选生成（仅管理员可调，跨族读姓名+生日需独立轻量口径）；
  - `linkNode/unlinkNode`：MANUAL/候选确认通道，双族管理员门——**〔v63 复核〕注意**：`@RequireFamilyManager` 切面只校验**会话当前家族**的角色，确认/解除他族发起的 link 需在应用层显式校验操作者在 `dst_family_id` 的 `family_member` 角色（与 `assertDetailVisible` 同类写法），不能只挂注解；A5 降级口径同样受此约束；
- 端点：`GET /api/node/{id}/affinity-families`、`POST/DELETE /api/node/{id}/affinity-links`、`GET /api/node/{id}/affinity-candidates`；
- 只读家族摘要：`GET /api/family/{id}/brief`（家族名、始祖、代数、成员数，不含敏感明细）；
- 生命周期一致性：节点删除/迁族级联清 link（与现有 relation 清理同收口点）。

### Phase 3 —— 前端

- modal-node.js 详情弹窗「亲族关系」区块：按父/母/妻/夫族分行；查看者已是该家族成员（比对 `/api/family/my-list`）→ 给「查看」跳过渡页切换；否则仅显示名称；
- 族长「关联跨族亲属」按钮 + 候选确认列表（含 linkSource 与置信度标签）；
- Phase 0 的"归属家族"区块同样并入弹窗（有账号节点）；
- style.css 区块样式、缓存版本号、README 数据模型节（relation/link 正交定位写入）；
- **〔v63 复核〕区块位置**：「亲族关系」固定在配偶关系区之后、操作按钮行之前（`showDetailModal` 近期改动密集：birthCalendar 排序、markSelfHtml，写死插入点减少冲突面）；
- **〔v63 复核〕缓存纪律**：共享模块（core.js 等）被 index/portal/family-setup/admin **四页**引用，`?v=` 必须四页同步 bump；`sw.js` 对带 `?v=` 的资源走 cacheFirstAsset，**同一版本串下重建不刷新缓存**，每次发版版本串必须递增（v63 验证曾被中间构建旧 JS 坑实）。

### Phase 4 —— 测试与验证

- 单测：领域解析（母/妻/夫族、多配偶多妻族、无 link 回落父族=本族、过继血缘 link 优先）、ACCOUNT 自动成链/解绑释放、候选需确认、双族管理员权限门、级联清理；
- **〔v63 复核〕硬性断言**：`buildTree`、世代修复（`repairAll`/`GenerationRepairDomainService`，#238 落地）、`syncGenerationCascade` 的边集合永不含 `family_node_link`——防止后人把跨族边"顺手"接进族内算法（§3.2 的论证落成测试）；
- H2/scratch E2E：A/B 两族外嫁女建链 → 女儿详情出母族=B；两配偶 → 两条妻族；同账号双族绑定 → 自动链与自动释放；
- **〔v63 复核〕E2E 前置**：本地重打 jar 后必须先 unregister SW + 清 `ft-*` 缓存再测（cacheFirstAsset 同版本串不刷新，v63 验证被坑实）；
- 全量 `./mvnw package` + scratch test battery 回归（严禁 `FT_REG_BASE` 指向生产）；
- 部署走标准流程（备份→镜像预检→停旧改名→启新→HTTP 探活），**需点名授权**。

### 明确不做（本系列边界）

- 树上虚节点/他族谱系片段展开（改树布局与可见性模型，单独立项）；
- 批量自动匹配回填导入；
- 按时间点回溯亲族构成；
- GEDCOM 跨族链接语义。

### 工作量估计

Phase 0 ≈ 1 天；Phase 1-4 合计约为世代修复批次（#238）的 1.5 倍；Phase 1 的 ACCOUNT 通道是最小可上线闭环。

---

## 七、设计假设（默认口径，可否决）

| # | 假设 | 采纳状态 |
|---|---|---|
| A1 | 对称支持**夫族**（入赘女方的出身族同样呈现） | 计划按此执行 |
| A2 | 呈现形态：**仅详情弹窗入口**，不在本族树插虚节点 | 计划按此执行 |
| A3 | 跨族数据一律只读，跳族查看要求查看者已是对方的在册成员 | 计划按此执行 |
| A4 | 禁止非账号证据的自动成链 | 硬性口径 |
| A5 | MANUAL 通道需目标族管理员确认 | Phase 2 定稿前可降级为"一方可建、另一方可见可删" |

---

## 附：本次核实过的代码事实

- `family_member` 唯一键 `uk_family_user(family_id, user_id)`（V8）
- `family_user_node` 唯一键 `uk_user_node_family_user(family_id, user_id)`（V25）
- `family_relation` 结构：from/to/relation_type，`RelationTypeEnum`＝亲子/夫妻/过继（V1）
- `MAX_FAMILY_PER_USER`：INTEGER，默认 "2"，范围 1~100，平台独有（`PlatformSettingKeyEnum`）
- createFamily/joinFamily 走 `assertUserFamilyQuotaAvailable(memberships.size())`（`FamilyApplicationService`）
- 自动账号每族独立开通、绑定即收口（`provisionAndBindNodeAccount`/`bindMyNode`，v59 含 `backfillProfileFromNode`）
- V28/V29 已清理并回填绑定关系；V30 自动账号姓名登录

**〔v63 复核〕2026-11-20 增补核实：**

- 迁移目录最新为 V39（删 `account.generation` 列 + `sys_user`→`account` 更名），**〔v64 复核〕** 已随 v64 上线生产并核验生效；跨族建表用 **V40**；
- 标记/取消标记为我收口于 `FamilyUserNodeApplicationService.bindMyNode` 单方法（两分支），`provisionAndBindNodeAccount` 为自动开通路径；
- ~~`backfillProfileFromNode` 绑定时将节点 generation 写入账号级 `sys_user.generation`（串族污染源）~~ **已根除**：前端 `FT.getMyGeneration()` 按当前家族节点取值（696b56a），且 V39 已删除该列、`backfillProfileFromNode` 不再回填世代（本批改造）；
- `/api/auth/me` 的 `nodeId` 已按当前家族绑定返回，"本人"判定可直接复用；
- `@RequireFamilyManager` 切面仅校验会话当前家族角色，不覆盖他族确认场景；
- `operation_log.operation_type` 列长 30，`NODE_LINK`/`NODE_UNLINK` 容纳；`/api/admin/log-types` 动态派生，无需字典迁移；
- 核心代码尚无任何 affinity / node_link 实现，本方案未与在途特性冲突。
