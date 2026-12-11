# 子域名接入可行性方案（msjzp.xyz）

- **状态**：提案，未执行。本文只做可行性梳理与方案取舍，**不含任何已落地的配置变更**。
- **成文日期**：2026-12-10（v108 发版同日，蓝槽 8091 在任）。
- **取证口径**：第 2 节全部数值为 2026-12-10 13:5x CST 现算（本机 `dig`/`curl` + 实例侧只读 `workbench exec`），非引用历史记录。复核命令见附录 A。任何后续引用本文的批次须**当次复跑**再取数。
- **文档定位**：运维真源在 [deploy/ecs/README.md](../../deploy/ecs/README.md)、[deploy/ecs/RELEASE-SOP.md](../../deploy/ecs/RELEASE-SOP.md)、[deploy/ecs/RELEASE-LOG.md](../../deploy/ecs/RELEASE-LOG.md)。本文是决策文档，不构成第二份操作真源；两处不一致时以 deploy/ecs 三件为准并回报修订本文。

---

## 1. 诉求

在不改变现有站点的前提下，让一个子域名（以 `ft.msjzp.xyz` 为例）指向当前 Family Tree 站点。

## 2. 现状基线（本轮现算）

| 层 | 现值 | 对子域的含义 |
|---|---|---|
| 入口 | EIP `8.153.176.50`；nginx 1.24.0；80 块 `listen ... default_server` + `server_name _` → 整块 `return 301 https://msjzp.xyz$request_uri`；443 块 `ssl http2` 承载全部反代 → `127.0.0.1:8091`（blue `v108-local`） | 443 仅一个 server 块 ⇒ 任何 Host 都落主站。实测 `curl -H 'Host: ft.msjzp.xyz' https://msjzp.xyz/` = **200**（但证书名不符） |
| DNS | 权威 NS `dns27.hichina.com` / `dns28.hichina.com`；`A msjzp.xyz` 与 `A www.msjzp.xyz` 均 → `8.153.176.50`；**无泛解析**；`ft.msjzp.xyz` 无记录 | 加一条记录即可，属云解析控制台动作 |
| 证书 | DigiCert DV（阿里云数字证书管理服务免费证，经 `_dnsauth` TXT 签发）；SAN = `www.msjzp.xyz` + `msjzp.xyz`（**共 2 名**）；`notAfter=2027-02-19 23:59:59 GMT`；落点 `/etc/nginx/ssl/msjzp.xyz.pem` 与 `.key`，**文件名写死在 conf 里** | **唯一硬卡点**：新子域不在 SAN 内 ⇒ 浏览器必报域名不符 |
| 续签 | `crontab` 存在 `40 3,9,15,21 * * * /root/.acme.sh/acme.sh --cron`，但 `acme.sh --list` **在册域数 = 0** | 现有"自动续签"是空转；到期靠手动换证（同 [deploy/ecs/README.md:133](../../deploy/ecs/README.md#L133) 的待办口径） |
| 会话 | Session cookie 未设 `Domain` ⇒ host-only；`SameSite=Lax`；会话本体存 redis | 新子域 = **独立登录态**，用户需再登一次 |
| 前端 | Service Worker / localStorage 按 **origin** 分键；`?v=` cache-busting 只在实际引用页 bump | 子域首访重新注册 SW；既有前端缓存结论需在子域重走一遍 |
| 备案 | 主体 `msjzp.xyz` 已下号并接入（`鄂ICP备2026074959号-1`，随 v108 对外可见） | **不构成障碍**：子域无需单独备案、不受接入拦截；仅要求子域入口页同样可见备案号 |

## 3. 可行性判定

**无不可行项。** 需要显式决策的只有两点：

1. **证书覆盖方式**——决定长期运维负担（每 90 天手动换几张）。
2. **`ft.` 是否共享主域登录态**——决定是否触碰应用配置与发版。

其余（DNS 记录、`server_name`、80 跳转语义）都是低风险机械改动。

## 4. 先按用途分岔

可行性结论取决于子域要拿来做什么：

| 用途 | 是否需要子域 | 推荐方案 |
|---|---|---|
| 只是要好记/可分享的网址 | 不需要 | 方案 0 或方案 C |
| 同一站点的别名（习惯输 `ft.`） | 需要 | 方案 B |
| 功能隔离（管理后台、对外分享页、测试环境） | 需要且需独立部署 | 方案 D（超出本提案射程，仅界定边界） |

## 5. 方案矩阵

| 方案 | 做法 | 新增工作量 | 长期运维 | 用户感知 | 主要风险 |
|---|---|---|---|---|---|
| **0 零改动** | 直接对外使用 **`www.msjzp.xyz`**——本轮实测已整链路可用（`code=200 http=2 ssl_verify=0 ip=8.153.176.50`） | **0** | 0（同一张证书） | 与主域同一登录态、同一 SW | 无 |
| **C 路径/短链** | 用现成短链端点（`ShortLinkController` 的 302，属 AGENTS.md D6「非 JSON 响应豁免」清单）或 `/ft/` 路径前缀替代子域 | 0 证书、0 会话改动 | 0 | 完全共享登录态与缓存 | 语义上不是子域名；若诉求就是域名外观则不满足 |
| **A 再申一张阿里云免费证含 `ft`** | 申请第二张 DV 证书 + 新建 443 server 块 | 一次性中 | **高**：两个独立到期日、每 90 天两次手动换证；两个 server 块各指各的 pem | 独立登录态 | 漏换任一张即该域整站红；若两图误用同一路径会互相覆盖 |
| **B acme.sh DNS-01 通配符**（推荐） | 签 `-d msjzp.xyz -d '*.msjzp.xyz'` → `--install-cert` 沿用现有 pem/key 文件名 → `server_name` 增加 `*.msjzp.xyz` | 一次性中（配 AK + 迁移换证体系） | **最低**：既有的 `acme.sh --cron` 从 0 域变 1 域、真正生效；**以后新增子域零证书工作量** | 独立登录态 | 需一对有 AliyunDNS 写权限的 AK（凭据面扩大）；通配符不含裸域，漏 `-d msjzp.xyz` 会把主域签挂；切换当晚覆盖现证书须先留 `.bak` |
| **D 子域指向独立部署** | 第二个 deployment / service / 端口，甚至第二套库 | 高 | 高：发版链、蓝绿槽、监控 job、备份都要按槽扩展 | 真隔离 | 已超出"指向当前网站"的诉求 |

## 6. 推荐

- 诉求若只是"有个顺口的网址"：**方案 0 或方案 C**，成本 0、零风险。`www.msjzp.xyz` 现在就能给用户。
- 确实要 `ft.msjzp.xyz` 且后续还会有别的子域：**方案 B**。把它的价值锚在"顺带把 `2027-02-19` 手动换证待办一并收掉"，这样即使只用一两个子域也不亏。
- **方案 A 不建议**：唯一能落地但把长期运维负担翻倍的路径。

## 7. 若选方案 B：实施序列（含每步判据与回滚）

1. **前置（你侧）**：云解析加 `CNAME ft → msjzp.xyz`（优于 A 记录——EIP 将来只改一处）。⚠️ DNS-01 签发**不依赖**这条记录，可先签后建。
2. **签发但不切**：acme.sh 通配符签到新文件名（如 `msjzp.xyz.wild.pem`）。此步现网零改动。判据：`openssl x509 -noout -ext subjectAltName` 同时含 `*.msjzp.xyz` 与 `msjzp.xyz`。
3. **切证书**：`acme.sh --install-cert` 覆盖 `/etc/nginx/ssl/msjzp.xyz.pem` 与 `.key`（沿用文件名 ⇒ 不改 conf 的证书行）。回滚 = 还原 `*.bak` + reload。
4. **加 `server_name`**：改为 `msjzp.xyz www.msjzp.xyz *.msjzp.xyz`。**必须三处同步**——仓库件 [deploy/ecs/nginx-family-tree.conf](../../deploy/ecs/nginx-family-tree.conf)、实例源头件 `/opt/family-tree/nginx-family-tree.conf`、live `/etc/nginx/conf.d/family-tree.conf`；否则 `ecs-setup.sh` 会把配置静默切回旧版。判据：`nginx -t` 绿才 reload，reload 后 live 与源头件同 sha。
5. **补 80 子域跳转块**：现整块 301 会把 `http://ft.msjzp.xyz/` 改写成主域；要子域保留自身域名，需单独一个 `server_name ft.msjzp.xyz` 的 80 块跳 `https://ft.msjzp.xyz$request_uri`。
6. **复验**：见第 8 节断言清单（含负向）。
7. **登记**：SOP §10 的 nginx 行、LOG 新增「运维变更」批、README 待办收敛（含"acme.sh 空转已闭合"这条新事实）。本文第 2 节的数值须按发版当刻复算后再引用。

**凭据纪律**：AK 只在实例侧文件落点，值不进命令行、不进对话、不进仓库；acme.sh 由 `account.conf` 自行读取。

## 8. 验收断言清单

- `curl -sS -o /dev/null -w 'code=%{http_code} http=%{http_version} ssl_verify=%{ssl_verify_result} ip=%{remote_ip}\n' https://ft.msjzp.xyz/` → **200 / 2 / 0**
- 现算下发 leaf 的 SAN 同时含通配符与裸域（裸域漏签是通配符最常见的翻车点）
- `acme.sh --list` 在册域数由 **0 → ≥1**（否则"自动续签"仍是空转）
- 80 端口两条语义分别验：`http://msjzp.xyz/` 与 `http://ft.msjzp.xyz/` 的 `redirect_url` 各符合选定口径
- **独立登录态取证**：主域登录后在 `ft.` 请求 `/api/auth/me` 应判未登录（若选"不共享"）；若选"共享"，须验 `Set-Cookie` 带 `Domain=.msjzp.xyz` 且 `Secure` / `SameSite` 口径同步生效
- 陌生 Host 行为：本轮实测"任意解析到该 IP 的名字都拿到主站 200 且证书不符"。若同批加 443 `default_server` 拒绝块，须补一条负向断言（连接被拒或不再 200）
- SW：子域首访注册成功；`?v=` 口径在子域重新取证
- 三处 conf 逐字节等值（`cmp` 或同 sha）

## 9. 待决口径（决定方案取舍，非执行细节）

1. **AK 是否可用、权限范围**——方案 B 的前提。
2. **通配符 vs 显式名**——写 `*.msjzp.xyz` 省事，但会把"任意子域自动可达"从当前的兜底副作用变成正式行为；写死 `ft.msjzp.xyz` 则收敛命中面。
3. **`ft.` 是否共享主域登录态**——不共享＝零应用改动；共享＝`cookie.domain` 变更 + 发版 + 安全复审（可与待办中的 `cookie.secure` 三件套并案，见 [todo.md](../../todo.md) ICP 段 ③）。
4. **⚠️ 与 HSTS 待办的耦合**——最易忽略。现待办取值是"30 天、**不带** `includeSubDomains`"（[deploy/ecs/README.md:131](../../deploy/ecs/README.md#L131)）。一旦 HSTS 加上 `includeSubDomains`，**所有未配好证书的子域会被浏览器硬性阻断，且 max-age 期内不可回退**。故次序上：要么方案 B 先落地再谈 `includeSubDomains`，要么明确永不加。
5. **回滚阶梯现状**——§11.3 第 3 级（tar 导入 + buildkit 重建起 pod）仍未演练、需点名授权。证书类变更不改产物，其回退路径只有"还原 conf + 还原 `pem.bak` + reload"这一级，须在批前确认可接受。

## 10. 风险登记

| 风险 | 触发条件 | 缓解 |
|---|---|---|
| 主域漏签导致整站证书报错 | 通配符签发时漏 `-d msjzp.xyz` | 第 8 节第 2 条断言前置于第 3 步切换 |
| 陌生子域自动可达、内容外泄面扩大 | 用 `*.msjzp.xyz` 且保留单 server 块兜底 | 显式名，或同批加 443 拒绝型 `default_server` |
| 两域会话互不认导致用户重复登录 | cookie 保持 host-only | 事先决定是否共享；不共享则在对外口径说明 |
| 到期日再次踩空 | 继续走方案 A 的多张证书 | 迁到 ACME 自动续签并验证 `--list` 非空 |
| 配置漂移把改动吞掉 | 只改 live 未改源头件 | 三处同步 + `cmp` 复验（SOP §10 既有纪律） |

## 附录 A 取证命令（可复现）

```bash
# DNS 与入口
dig +short NS msjzp.xyz
dig +short A msjzp.xyz
dig +short A www.msjzp.xyz
dig +short A ft.msjzp.xyz                       # 空 = 未建记录
curl -sS -o /dev/null -w 'code=%{http_code} http=%{http_version} ssl_verify=%{ssl_verify_result} ip=%{remote_ip}\n' https://www.msjzp.xyz/

# 兜底行为（未知 Host 仍命中主站）
curl -sS -o /dev/null -w 'code=%{http_code}\n' -H 'Host: ft.msjzp.xyz' https://msjzp.xyz/

# 实例侧只读（外层单引号，避免本地 shell 展开）
workbench exec -i <实例> -r cn-shanghai --timeout 90 --command \
  'openssl x509 -in /etc/nginx/ssl/msjzp.xyz.pem -noout -subject -issuer -dates -ext subjectAltName; \
   /root/.acme.sh/acme.sh --list; crontab -l | grep -i acme; nginx -v; \
   grep -n "server_name\|ssl_certificate\|proxy_pass" /etc/nginx/conf.d/family-tree.conf'
```

- 实例 ID 与区域见 [deploy/ecs/README.md](../../deploy/ecs/README.md)；`workbench upload` 的远端参数只能给目录。
- 实例上无 `dig`（本轮实测 `command not found`），DNS 侧取证须在本地做。
