# 回归电池（scripts/regression）

端到端功能回归脚本，纯 Python 标准库（`urllib` + `http.cookiejar`），无需安装依赖。
用来在本地 scratch 环境上把认证、族谱主链路、权限矩阵、配置生效链、家族治理、相册、
私信、版本、导出、账号口令等主流程跑一遍，并把失败项打印成报表。

## ⚠️ 只能打本地 scratch 环境

脚本会**注册新账号、创建/删除家族与节点、改配置、冻结归档家族**。
这些动作不可逆地改变目标库，因此只允许指向独立的 scratch 容器 + 独立数据库。
**严禁把 `FT_REG_BASE` 指向生产地址**，也不要在共享库上跑。

## 环境准备

scratch 环境 = Phase 1 修复后的镜像 + 独立库（示例：端口 8093、库 `family_tree_v51reg`）。

```bash
# 1. 构建含修复的镜像
#    1a. 离线/网络差时：本地打包 jar 后只套一层 distroless 运行时（与 Dockerfile 运行阶段等价）
/Users/mac/Tools/apache-maven-3.6.3/bin/mvn -B package            # 顺带跑全量单测（当前基线 500 用例）
mkdir -p /tmp/ft-v51-ctx && cp family-tree-web/target/family-tree-web-1.0.0-SNAPSHOT.jar /tmp/ft-v51-ctx/app.jar
# /tmp/ft-v51-ctx/Dockerfile：FROM gcr.io/distroless/java21-debian12 + COPY app.jar + java -jar 入口
docker build -t family-tree:v51-local /tmp/ft-v51-ctx
#    1b. 走仓库 Dockerfile（多阶段，构建期要联网拉 Maven 依赖）
docker build -t family-tree:v51-local .

# 2. 首次准备 scratch 库（family-tree 专属容器 family-tree-mysql，宿主映射 127.0.0.1:3308，库名单独一个）
#    可从生产备份导一份副本，之后复用即可（Flyway 会自动补迁移）
#    口令不入库：root 口令与 family_tree_app 口令均取自仓库根 .env（MYSQL_ROOT_PASSWORD / DB_PASSWORD）
#    注意 mysqldump 不要加 --databases：那样会带 USE `family_tree`，导入时会写回生产库
FTROOT=$(grep ^MYSQL_ROOT_PASSWORD= .env | cut -d= -f2)
docker exec family-tree-mysql mysqldump -uroot -p"$FTROOT" --single-transaction --routines --triggers family_tree \
  > /tmp/ft-v51reg-seed.sql
docker exec family-tree-mysql mysql -uroot -p"$FTROOT" \
  -e "CREATE DATABASE IF NOT EXISTS family_tree_v51reg DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
      GRANT ALL PRIVILEGES ON family_tree_v51reg.* TO 'family_tree_app'@'%'; FLUSH PRIVILEGES;"
docker exec -i family-tree-mysql mysql -uroot -p"$FTROOT" family_tree_v51reg < /tmp/ft-v51reg-seed.sql

# 3. 起回归容器：挂到 compose 网络 family_tree_default，直接用服务名 mysql / redis（无需 host.docker.internal）
#    /tmp 下挂数据与日志目录，照片目录落在卷内
docker run -d --name family-tree-reg-v51 -p 8093:8090 --network family_tree_default \
  -e DB_URL='jdbc:mysql://mysql:3306/family_tree_v51reg?useUnicode=true&characterEncoding=utf-8&serverTimezone=Asia/Shanghai' \
  -e DB_USERNAME=family_tree_app -e DB_PASSWORD="$(grep ^DB_PASSWORD= .env | cut -d= -f2)" \
  -e SPRING_PROFILES_ACTIVE=mysql \
  -e SPRING_DATA_REDIS_HOST=redis -e SPRING_DATA_REDIS_PORT=6379 -e SPRING_DATA_REDIS_DATABASE=7 \
  -e PLATFORM_ADMIN_USERNAMES=admin \
  -e FAMILY_TREE_PHOTO_DIR=/app/data/photos \
  -v /tmp/ft-v51reg-data:/app/data -v /tmp/ft-v51reg-logs:/app/logs \
  family-tree:v51-local

# 4. 等到健康
until curl -s -o /dev/null http://127.0.0.1:8093/api/auth/me; do sleep 2; done
```

账号沿用生产备份里的口径（scratch 库是备份的副本）：
平台白名单管理员 `admin`，家族成员账号 `蒙子羽`；新建的测试账号统一口令 `Reg@2026reg`。
按需覆盖：

| 环境变量 | 默认值 | 说明 |
|---|---|---|
| `FT_REG_BASE` | `http://127.0.0.1:8093` | 目标环境根地址 |
| `FT_REG_OWNER_USER` / `FT_REG_OWNER_PWD` | `admin` / `123456` | 平台白名单管理员 |
| `FT_REG_MEMBER_USER` / `FT_REG_MEMBER_PWD` | `蒙子羽` / `123456` | 同家族普通成员 |
| `FT_REG_TEST_PWD` | `Reg@2026reg` | 电池新建账号的统一口令 |
| `FT_REG_REDIS_CLI` | 空 | 直读 Redis 的命令行前缀，如 `docker exec family-tree-redis redis-cli -n 12`；留空则「无残留写锁」断言记 SKIP |

## 三只电池

```bash
cd scripts/regression
python3 r3_readonly.py     # R3 认证/会话/CSRF、R4 只读面、R5 权限矩阵、R8 日志读、D-04 邀请码、D-08 已知项
python3 r4_r9_write.py     # R4 节点/关系/版本写、R8 快照、R9 辈分/留言/私信/纪念日/祭祀/相册/导出/AI/时间线
python3 r6_r10_platform.py # R6 三级配置生效链与平台开关、R7 家族治理、R10 注册建族与每账号家族数上限、R9 账号口令
python3 rg_gate.py         # RG 会话写闸门：自注册账号→建族带始祖→真实登录态无残留锁断言（空库可跑、可反复跑）
```

退出码 0 表示没有 FAIL；命中「已知缺陷」的用例记为 KNOWN，不影响退出码。

前三只电池沿用生产备份里的账号与家族，必须有备份种子库；`rg_gate.py` 自带数据前置，
只要目标环境是干净的（空库 + 可用注册），不需要任何备份，也不导入 PII，因此 scratch 可以随手重跑。
RG 断言本体在 `ft_reg_common.rg_session_gate()`，r4 末段与 rg_gate 共用同一份实现。

## RG：真实登录态的会话写锁断言（r4 末段 + rg_gate.py）

v100 的锁泄漏只在「请求结束后锁没释放」时体现，HTTP 头只能证明本次请求撞过锁，证明不了释放。
所以 r4 末段 `session_gate_checks` 除了看 `X-Session-Lock-Remaining`，还在每个写用例之后用
`FT_REG_REDIS_CLI` 直扫 `session:write:*` 键空间（`Battery.add_lock_clean`）断言此刻无残留：

| 断言位置 | 覆盖点 |
|---|---|
| 写主链路收尾 | R4/R9 整轮节点·关系·版本写跑完后键空间为空 |
| `GET /api/auth/me` x2 | v102 起 `/me` 不再占用写闸门，两次只读都不带锁头、不留锁 |
| `PUT /api/generation/layout`（单次） | 紧跟 `/me` 的写不被自己会话的旧锁挡住 |
| `PUT /api/generation/layout` x5 并发 | 撞锁经排队重试全部落定，落定后无残留；报表行另记 `lock_hits`（含首发在内真实撞锁的次数） |
| `PUT /api/family/switch/{id}` | 切家族后不留锁，且后续只读 `/me` 不会把会话踩回旧家族（P2-2 依据） |
| `PUT /api/auth/my-node` | `/api/auth` 豁免前缀内的写（P0 绕过点）只靠写闸门串行化，落定后不留锁、不改会话家族 |
| `POST /api/auth/login`（匿名） | 匿名写不进闸门，既不 409 也不带锁头 |

未配置 `FT_REG_REDIS_CLI` 时上述「无残留」行记 **SKIP**（报表显式区分「断言过」与「没读到」），
其余断言照常执行。切换家族会给管理员账号临时多建一个「回归锁族RG」家族并留在库里，只作用于 scratch。

并发段用 `threading.Barrier` 把 5 个请求的首发对齐：线程错开启动时这批写根本没重叠，
「全部落定」就退化成空断言，所以 `lock_hits` 必须看见大于 0 才算闸门真的生效。电池在这一步给的
排队预算是 `RG_CONCURRENCY+1` 次，比前端 `core.js retryAfterLock`（只重发一次，且锁剩余超过
`LOCK_RETRY_MAX_WAIT=2000ms` 就放弃排队并提示）更宽——该步要证的是「同会话写串行化后每一个最终都能
落定、落定后不泄漏锁」，而不是复现前端的放弃策略；前端口径由 P1-1 的评审与单测覆盖。

v102 空库实测（`rg_gate.py` + `family-tree:v102-rg` scratch，端口 8095、Redis 库 9）：
共 20 项，PASS 20 / FAIL 0 / SKIP 0，`lock_hits=10` 即 5 路并发写确有撞锁且全部经排队落定；
同一份断言在桩服务上反向注入残留锁键后得到 12 项 FAIL，证明直读断言不是空断言。

当前基线（`family-tree:v57-local` + 由 v56 生产备份导入的全新 scratch 库
`family_tree_v57reg`、端口 8098、Redis 库 12）：三只 test battery 共 306 项，FAIL 0，KNOWN 2
（均为 r3 的 D-08 未知路径与路径参数类型）。
D-05 家族层配置改回默认已修复，r6 的读回行已改为正例断言并全部通过。
D-01 版本回滚已落地：r4 的回滚段改为「回滚生效 + 写入 ROLLBACK 历史行」两条正例断言（103 项无 KNOWN）。
D-07 家族成员上限改由平台配置 `MAX_FAMILY_MEMBERS` 承担，r6 的「收紧上限→加入被拒→提交默认值→放行
→回到代码默认」5 行与既有总量上限、节点上限两行一并全部通过。

多家族支持（平台配置 `MAX_FAMILY_PER_USER`，代码默认 2 = 本家 + 配偶家族）在 r6 分成两段，本轮已在
v57 scratch 环境实测通过：收紧段 4 行（覆盖为 1 后已属家族再建族被拒、切换到不属的家族被拒、列表仍为 1）；
默认与覆盖段 23 行（提交代码默认值 2 即删除收紧的覆盖行、第二个家族放行、`my-list` 返回 2、新建家族即当前家族、
第二个家族不搬走原家族数据（空树）、切回原家族后节点仍在、代码默认 2 时第三个家族被拒、覆盖到 3 后第三个放行
且第四个被拒、回到默认后归属已超上限的账号不能再建新家族但既有家族仍可切换、独立新账号在默认 2 下可建两个
第三个被拒）。

三段分别为 r3 64 项（PASS 62 / KNOWN 2）、r4 103 项（PASS 103 / KNOWN 0）、r6 139 项（PASS 139 / KNOWN 0），
退出码均为 0；全量单测基线 500 例（多家族链路 9 例 + 每账号家族数上限 4 例，其中「默认 2 放行第二个家族」为默认值调整新增）。
上面 r4 的 103 项是 v57 轮基线：RG 段在 v102 轮又加了直读 `session:write:*` 的无残留断言与切家族·标记为我两个步骤，
r4 自身的项数要在有种子库的 scratch 上复跑才准。本轮为避免把生产备份（含 PII）导入临时栈，
RG 段改由 `rg_gate.py` 在 v102 空库 scratch 上复验（同一份 `rg_session_gate()` 实现，20 项全绿、0 SKIP），
r4 末段沿用该实现，因此这两条红字修好后 r4 也会跟着变绿。

scratch 库是从生产备份复制的，备份里的 `admin` 与 `蒙子羽` 存的是 BCrypt 散列而非默认口令，
直接按 `123456` 登录会失败并累计登录失败次数。复跑前先在 scratch 实例注册一个临时账号拿到可用散列，
把它回填给这两个账号（只写 scratch 库，切勿动生产库；V39 起用户表已由 `sys_user` 更名为 `account`，跑 v64 及以后镜像时用 `account`），再用环境变量覆盖口令：

```bash
docker exec family-tree-mysql mysql -uroot -p"$(grep ^MYSQL_ROOT_PASSWORD= .env | cut -d= -f2)" -e " \
  UPDATE family_tree_v57reg.account SET password_hash='<临时账号的散列>', must_change_password=0 \
  WHERE username IN ('admin','蒙子羽');"
export FT_REG_BASE=http://127.0.0.1:8098 FT_REG_OWNER_PWD='Reg@2026reg' FT_REG_MEMBER_PWD='Reg@2026reg'
export FT_REG_REDIS_CLI='docker exec family-tree-redis redis-cli -n 12'
```

电池内新建的测试账号（`regv50a`、`regpwd1` 等）用户名固定，**同一库重复跑会被「用户名已存在」拦住**。
要复跑得先复置 scratch 库：删库后按上面第 2 步重新导入 `/tmp/ft-v51reg-seed.sql`，再重启容器。

## 结果口径

`ft_reg_common.py` 里的 `KNOWN_DEFECTS` 登记尚未修复的缺陷编号：

| 编号 | 现状 |
|---|---|
| D-08 | 未知路径返回 HTTP 200 + `code:500` |

带 `known="D-xx"` 的用例**失败记 KNOWN、意外通过记 FIXED 并计入失败**，
所以修完一个缺陷后要回头把这些行改成正常断言并去掉 `known=`，否则电池会一直红。

**SKIP 不计入失败，但也不等于通过**：只用于「本机没有该断言所需的通道」（如未配置
`FT_REG_REDIS_CLI`，直读键空间的无残留行就没读过）。出报告时要把 SKIP 行单列出来补跑，
不要靠它把红字变成 0。

## 编写约定

- 断言按 `Result.code` 判定，HTTP 状态只在门拦截（401/403/429）时才与 code 一致；
- 写请求要带 CSRF：`check(..., csrf=True)` 会先从 `/api/auth/me` 取新令牌；
- 写接口按用户限流 30 次/60 秒，命中 429 时骨架会自动等窗口重置重试，
  因此尽量给每个用例分配独立会话，别在一个会话里堆写请求；
- 破坏性配置改动（平台开关、家族冻结/归档、上限）只作用于电池自己创建的「回归家族*」，
  跑完不还原也没关系，不要动真实家族的数据。
