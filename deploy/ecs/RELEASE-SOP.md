# ECS 发版 SOP（阿里云单机形态）

> 适用范围：阿里云 ECS `i-uf62f6628at8ehgwonbg`（cn-shanghai，`8.153.176.50`）。**2026-11-24 起有两个部署面**：应用层在单机 k3s 蓝绿双槽（蓝 :8091 / 绿 :8092，见 §11），数据面自 **2026-12-06 22:03 CST 起是宿主原生 mysqld（`127.0.0.1:3306`）与 redis（`127.0.0.1:6379`）**（现网真源，见 §16）；compose 栈（MySQL :3308 / Redis :6381）自 2026-11-24 起不再承接应用写入、2026-12-06 22:03 起降级为冻结回滚锚，**并已于 2026-12-07 15:14 CST 随 §17 批次 E 连同 dockerd 一并删除**（锚点 datadir 17:51 复验后回收），现网**无容器数据面可回退**，回滚阶梯见 §11.3。发版第 1~5 步（预检/备份/迁移判断）两个面共用，第 6 步起分岔。
> **不适用于**本机 Docker Desktop k8s 那套（术语叫 `prod`；ECS 这套叫 `ecs` 环境）。两边数据从同一份 dump 分叉，切流量前必须先冻结写入再重新 dump/restore，见「数据与备份」。
>
> 首次部署（建 `.env`、装 nginx、导数据）看 [`README.md`](README.md)；本文件只讲**已有一台在跑、要换新镜像**的重复性动作。

## 0. 边界：哪些动作不能在这条流程里顺手做

| 动作 | 状态 | 原因 |
|---|---|---|
| `docker compose up/down`、改 `.env` 的 `FT_IMAGE`、`repair` | 本 SOP 内，照做 | 就是发版本身 |
| `./ecs-setup.sh tobind`（命名卷 → 宿主 bind 目录） | **已完成，别再照原样跑**（2026-11-28 §13/§14） | 实例 compose 已是 bind（`./data/mysql` / `./data/redis`），两个 named volume 已回收。**这条警告本身仍然有效**：仓库版 compose 的 bind 路径若在数据盘侧不存在，mysql 会对空目录初始化出一套空 schema 并正常启动（V7 修好后连报错都没有），所以任何重建数据面的动作前都要先过 `guard_mysql_datadir`（`ibdata1` 存在性）与备份 |
| 把 `SPRING_PROFILES_ACTIVE` 从 `mysql` 切到 `mysql,ecs` / `mysql,prod` | **暂缓** | `prod` 在明文 HTTP 下下发 `Secure` Cookie → 登录 200 但下一个请求就 401；`ecs`/`prod` 都打开 `forward-headers-strategy: framework`，改的是 **Tomcat 侧**的 remoteAddr 口径——应用自己的 IP 口径已在 `8395f3b` 之后由 [`ClientIpResolver`](../../family-tree-web/src/main/java/com/mouhin/family/tree/web/util/ClientIpResolver.java) 复核落定（仅本机直连对端采信代理头、取 XFF 最右段），但 framework 策略会按 XFF **最左**段重写 `getRemoteAddr()`（客户端自带 XFF 即可再次自选来源，按 IP 的限流/短信额度又回到可绕过），与 resolver 的「非环回对端不信头部」相反，且 logback 日志里的 IP 也会随之改写 → 切 profile 时仍需单独复核，别顺手带 |
| 安全组、DNS、备案、宝塔面板 | **不碰** | 由用户在控制台操作 |
| `git commit` / `push` | **ECS 常规发版按 2026-11-27 用户授权自动执行**；其他场景需点名 | 用户已明确“以后发布还是基于之前的规则处理，不要我再确定”；仍须先过 clean package、备份、旁路验收与切流后复验 |

## 1. 预检（只读，5 分钟）

```bash
# 实例现状一屏打印：容器/profile/存储形态/Flyway 与业务读数/备份时间/磁盘内存/健康/镜像清单/cron
workbench upload deploy/ecs/ops/ft-preflight.sh /tmp/ --instance-id <i-xxx> --region cn-shanghai -f
workbench exec -i <i-xxx> -r cn-shanghai --timeout 120 -c 'bash /tmp/ft-preflight.sh'
```

必须逐条落纸，否则后面的「验收」没有对照物：

> **预检脚本本身在 2026-11-24 之前是骗人的**（k3s 接管后暴露，仓库版已修）：`set -e` 让它在 curl 连不上时中途静默退出，后半截（镜像/cron）根本不打印，会被读成「没有历史镜像」；Flyway 顶部版本用 `max(version)`，而 version 是 VARCHAR，字符串序 `'9' > '40'`，永远报 `schema_version=9`；取中文的查询缺 `--default-character-set=utf8mb4`，中文全变 `????`，会被 §7 误判成生产数据坏了；应用端口写死 8090，compose app 退役后恒为 `000`。现在脚本按「compose app 是否 Running」自适应形态，k3s 侧的应用端口从 nginx 反代实际指向的 `127.0.0.1:809x` 现取（**注意取法**：`uniq -c` 的行是「计数 端口」，`tr -dc '0-9'` 会把计数粘成 `68091` 这种假端口，必须 `awk '{print $2}'`）。

1. **在跑的是哪个镜像、compose 是哪种存储形态**：`docker ps` 的 tag + `docker volume ls`；k3s 侧另看 `-n prod get deploy/pods`（在任槽位 + 镜像 tag）。形态决定第 5 步能不能传 compose（见第 0 节）。
2. **Flyway 基线**：`SELECT version, checksum FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 3;`、表数、关键表行数（2026-11-24 实测 `29 表 / family 9 / account 167 / has_phone 1`）。行数是第 7 步的对照，**不是**「不该变」——真实用户写入会让它涨；`has_phone` 是短信登录可用性的真实前置（开关已双开，但没有手机号的用户走不了短信路）。
3. **最近一次备份**：`ls -lt /opt/family-tree/backups | head`（cron 自动备份）与 `ls -lt /opt/family-tree/backup | head`（发版前手工快照 `family_tree-pre-vNN-*.sql`、归档 jar 目录），自动备份必须是今天的，否则先补第 2 步。
4. **镜像 tar 的落点与磁盘余量**：`/root/ft-migrate/`，`df -h /`（177MB 的 tar + load 后的 500MB 镜像层）。**k3s 侧还要看 containerd**：`k3s ctr -n k8s.io images list | grep family-tree`，清单是 `imagePullPolicy: Never`，只导 docker 不导 containerd 会让 pod 卡 `ImageNeverPull`。

## 2. 备份快照

```bash
workbench exec -i <i-xxx> -r cn-shanghai --timeout 300 -c 'cd /opt/family-tree && ./backup.sh; ls -lt backups | head -3'
```

**备份的目标库必须看清**（2026-12-06 起，见 §16）：仓库版 [`backup.sh`](backup.sh) 的默认目标已改为宿主原生实例（`FT_BACKUP_TARGET=native`，走 unix socket + `/root/.my.cnf`，产出 `family_tree_native_<TS>.sql.gz`），要复核冻结锚点才显式 `FT_BACKUP_TARGET=container`。**实例上装的那份已于 2026-12-07 11:57:37 CST 换装为上述仓库版**（换装前的容器版留存在实例 `/root/backup.sh.pre-native-20261207`，hash `2205a02bf3ef00cf`）。在此之前的 8 天里，cron 每天 03:00 产出的其实是**锚点的旧副本**，`backups/` 目录看着「备份正常」但内容停在 2026-12-06 22:03（取证与换装过程见 §16.7，批次归属见 §17.0 批次 A）。~~⚠️ **换装的是当时尚未 commit 的工作树版**：实例 hash `48f20308ff9ce59b` 等于工作树而不等于 `HEAD`（`d03c77bd8ca9e5f3`），故在该文件提交之前，任何"照 `HEAD` 重装 `ecs-setup.sh`"的动作会把 cron 打回容器版而无人报错。~~ **该隐患已随 2026-12-07 本批提交消除**：当时 `HEAD` 的 `backup.sh` 为 `48f20308ff9ce59b`，与实例等值（提交前的 `HEAD` 是容器版 `d03c77bd8ca9e5f3`，两侧对照见 §16.7）。**同脚本自 2026-12-08 起在同一次运行里再产出一份配置快照 `config-<ts>.tar.gz`**（`FT_BACKUP_CONFIG` 默认 on、`off` 只 dump 库）：库 dump 只覆盖 MySQL，而 `grafana.db`、告警与抓取规则、`green.env` 这三类不在库里，且 `green.env` 的上游真源（`docker inspect`）已随 §17 批次 E 消失——本机那份即唯一副本，详见 §16.7 落位表与脚本内注释。两级判据（弱→强）：

```bash
ls -l /opt/family-tree/backups/                      # 弱：文件名前缀 family_tree_native_ / family_tree_container_ / 裸 family_tree_
for f in /opt/family-tree/backups/family_tree_*.sql.gz; do printf '%s ' "$(basename "$f")"; zcat "$f" | grep -m1 '^-- Server version'; done
for f in /opt/family-tree/backups/config-*.tar.gz; do printf '%s members=' "$(basename "$f")"; tar tzf "$f" | wc -l; done   # 2026-12-08 起：配置快照成员数，缺该件即 FT_BACKUP_CONFIG=off
```

**文件名前缀可被手工改名伪造，`-- Server version` 是 mysqldump 自己写进头注释的**：锚点容器镜像 `mysql:8.0` 实际跑 **8.0.27**，宿主原生是 **8.0.46**，两者必然不同，故该值是判断"这份备份来自主库还是锚点"的唯一硬判据（现窗内 `20261204_030001`/`20261205_030002`/`20261206_030002`/手工 `20261206_204650` 四份全为 `8.0.27`，见 16.7）。

备份文件必须在实例上**验证可读**再往下走（gzip 截断是哑巴失败）：

```bash
gz=$(ls -t /opt/family-tree/backups/family_tree_native_*.sql.gz | head -1); gzip -t "$gz" && echo GZ_OK
zcat "$gz" | grep -c "CREATE TABLE"        # 期望 = 表数（现网 35：34 业务表 + flyway_schema_history，见 §16）
zcat "$gz" | grep -m1 "INSERT INTO \`family\`" | cut -c1-120   # 中文没乱码
```

## 3. 容器网络自检（2026-11-22 事故的固定前置步骤）

> ⚠️ **本节整条依赖 dockerd：2026-12-07 15:14 批次 E 起本机无 docker，`docker inspect` + `nsenter` 那套量法不可执行**，本节转为历史档案。该故障族（docker 网桥落进 default zone）随 docker 退役不再存在；现役等价物是 §15.1 的宿主原生数据面与 §12.3 的 `ft-boot-recover`（原生判据在前）。网桥 → `trusted` 的自愈单位 `ft-firewall-guard`（script + service + timer）亦于 **15:14:36 同批改名退役**（实测 `is-enabled` = `inactive`、`list-timers` 无该条；脚本本体在 docker 缺席时本就第 18 行 `exit 0`，已无职责），仓库侧文件保留作历史，见 §10 落位表与 §16.7 批次 E 闭环记录第 6 项。

**症状**：网页打得开、接口卡 30 秒然后转圈；`/actuator/health` 由 200 变 503（聚合 `db` 贡献者 DOWN）；登录接口 HTTP 状态仍是 200，body 是 `{"code":500,"message":"系统内部错误"}`。

**根因**：`firewall-cmd` 所属的 firewalld 一旦被重启/重载（这台机器上宝塔面板每天会干），docker 网桥就不再属于 `trusted` zone，转发流量落进 default zone（`public`），命中 nft 的 `filter_FORWARD_IN_ZONES → filter_FWDI_public → filter_FWDI_public_deny`（reject）。ICMP 不受这条链影响，所以 **ping 得通、TCP 连不上**。

**判定必须从 app 容器的网络命名空间里量**——distroless 镜像没有 shell，用 `nsenter` 借宿主的 curl；在宿主上另起一个临时容器属于**另一个网络**，ARP 都不通，量出来是假阳性：

```bash
pid=$(docker inspect -f '{{.State.Pid}}' family-tree-app)
mip=$(docker inspect -f '{{range .NetworkSettings.Networks}}{{.IPAddress}} {{end}}' family-tree-mysql | cut -d' ' -f1)
nsenter -t "$pid" -n curl -v --max-time 5 "http://$mip:3306/" 2>&1 | grep -E "Connected to|No route to host"
# 注意：mysqld 先发握手，所以 HTTP 码永远是 000，别用 %{http_code} 判定，要看有没有 Connected to
```

**修法（方案 A，2026-11-22 定稿）**：只把 family-tree 用到的网桥绑回 `trusted`，不动主机侧任何 INPUT/端口/服务策略。

```bash
firewall-cmd --get-zone-of-interface=br-<网络ID前12位>   # 期望 trusted；"no zone" 就是掉出 trusted 了
firewall-cmd --zone=trusted --change-interface=br-<...>   # 运行时；立即生效，无需 reload
```

三条别踩：

- **不要用 `--add-source=172.16.0.0/12`**：这台机器 `rp_filter` 全为 0（`eth0` 也是 0），按源地址放行等于给伪造源地址的包开门。绑接口比绑地址严。
- **不要 `firewall-cmd --reload`**：运行时状态已经对了，reload 会重刷 docker 自己插的 iptables 规则，代价是把在跑的容器连接全断一遍。
- **`--query-interface` 在这台 firewalld 上对已绑 trusted 的接口也回 `no`**，判归属只能用 `--get-zone-of-interface`。

**持久化 + 自愈**（已装好，勿重复安装）：

```bash
firewall-cmd --permanent --zone=trusted --change-interface=br-<...>   # 写 /etc/firewalld/zones/trusted.xml
# 网桥名随 docker 网络重建变化，permanent 里写死的名字下次不一定是它 —— 所以真正的兜底是运行时重绑：
/usr/local/sbin/ft-firewall-guard.sh          # 幂等：只把「名字以 family-tree 开头」或「挂着 family-tree* 容器」的网桥绑进 trusted，宝塔的 baota_net 一律不动
systemctl list-timers ft-firewall-guard.timer # 开机 60s 后首跑，之后每 5min 一次；journalctl -u ft-firewall-guard.service 看历史
```

`/opt/family-tree/ft-sentinel.sh` = 第 3、6、7 步的机器可读版本：mysql/redis 的 TCP 可达、`/actuator/health` = 200、登录接口 25s 内返回。任一项失败退出码 1。

**2026-11-24 重写，两件事必须记住**：

1. **它按形态自适应**。compose app 在任时 `nsenter` 进 app 容器 netns 量（在宿主上另起临时容器属于另一个网络，ARP 都不通，量出来是假阳性），地址按容器名现查；compose app 退役后走 k3s 分支——pod 是 `hostNetwork`，它的 netns 就是宿主，所以直接量宿主发布端口。**2026-12-06 数据面切宿主原生后默认量 mysql `127.0.0.1:3306` / redis `127.0.0.1:6379`**（现网真源，见 §16），~~compose 的 3308/6381 是冻结回滚锚——量它必定「通」却证明不了应用连得上，要复核锚点本身时显式 `MYSQL_HOST_PORT=3308 REDIS_HOST_PORT=6381`~~ **该口径自 §17 批次 E（2026-12-07 15:14）起失效**：那两个监听随容器一并消失，`MYSQL_HOST_PORT=3308` 现在只会得到 FAIL-连不上，不再具备"复核锚点"意义（回滚阶梯见 §11.3）。应用端口从 nginx 反代现取，**不写死槽位**（蓝绿在任会随发版交替）。第一版输出会打印 `mode=compose|k3s base=...`，判读前先确认这行是不是当前拓扑。
2. **旧版有两个「假通过」**，已修：容器已停时 `docker inspect -f {{.State.Pid}}` 返回 **0**，`nsenter -t 0 -n` 等于在宿主跑探针，compose 网络被拦也照样报 OK（现在按 `State.Running` 判形态，compose 模式要求 PID 非 0）；连接被拒时 curl 立刻返回且 `http_code` 为空/000，旧脚本只量耗时，于是把「根本没连上」判成「0s 返回，OK」（现在必须同时拿到非 000 的 HTTP 码）。

> 反面教材：k3s 接管当天，这份旧哨兵在**健康的生产上**报 3 行 FAIL、`rc=1`——不是应用坏了，是闸门本身过时了。**闸门红先判闸门，别直接回滚**（用 `/opt/family-tree/ft-sentinel.sh.bak-20261124` 这类备份件对照，或手工 curl 复核）。旧版在 `/opt` 一直用到 2026-11-24，之后仓库 = 实例 = 同一份自适应脚本。

## 4. 本机构建 → 上传 → 导入

> ⚠️ **本节是 compose 时代的旧发版链（docker build → save → upload → load）。2026-12-07 15:14 批次 E 卸载 dockerd 后整节在本机不可执行**，仅作历史留档与"重装实例时的参考形态"保留。现行发版链见 **§4c**（buildkit containerd worker 直写 `k8s.io`）。

```bash
cd /Users/mac/CodeDir/Family_Tree
git rev-parse --short HEAD && git status --porcelain | wc -l   # 记录：镜像是哪份代码，工作区脏不脏
# Dockerfile 是 package -DskipTests，测试必须在构建前本机跑过，否则等于把没测过的树推到生产
./mvnw -B test 2>&1 | tail -20

docker build -t family-tree:vNNN-local .
mkdir -p /tmp/ft-ecs && cd /tmp/ft-ecs
docker save family-tree:vNNN-local | gzip > ft-vNNN.tar.gz
shasum -a 256 ft-vNNN.tar.gz | tee ft-vNNN.tar.gz.sha256

workbench upload /tmp/ft-ecs/ft-vNNN.tar.gz /root/ft-migrate/ --instance-id <i-xxx> --region cn-shanghai
# upload/download 子命令不认 --timeout（会 unknown flag 直接失败），只有 exec 认；大文件不用加超时参数 --timeout 600
# 远端已存在同名文件时上传会交互式问 Overwrite 并被取消，加 -f 才是不问就覆盖
```

导入并在实例上比摘要（**字节数 + sha256 都对上才 load**；`.sha256` 里记的是本机绝对路径，`sha256sum -c` 在目标目录会失败，自己 `cut -d' ' -f1` 取摘要再比）：

```bash
workbench exec -i <i-xxx> -r cn-shanghai --timeout 600 -c 'cd /root/ft-migrate && sha256sum ft-vNNN.tar.gz | cut -d" " -f1 > /tmp/new.sha && cat /tmp/new.sha && gunzip -c ft-vNNN.tar.gz | docker load'
```

> `workbench exec` 的远端 shell 是 **dash**：`<(...)`、`[[ ]]` 会 `syntax error`；命令必须**单行**（多行静默不执行）；长命令显式 `--timeout 600`（默认只有 30s）。
> 偶发丢 stdout 或报 timeout 但远端其实成功（`docker load`/`sha256sum` 尤其明显）——**别据返回文本判定失败，用一条独立短 exec 复查**（`docker images family-tree:vNNN-local`）。
> upload/exec/pull 并发会抢同一实例会话导致超时，**串行，一次一条**。

### 4b. 基座镜像拉不动时的离线兜底（2026-11-22 实际用到）

> ⚠️ 本节三条路线全部在 docker 上跑，**批次 E 之后本机不可执行**。其"路线三（`docker create + export + tar --delete + import`）"的 containerd 等价做法、以及基座现存的两份离线副本，见 §4c「基座必须在 `k8s.io` 命名空间」条。留档价值在验证手法（`mount` + 层数/jar sha 逐字对照），不在命令可复用。

`docker build` 的两个基座此刻都取不到：`registry-1.docker.io` 被 DNS 污染解析到一个 Dropbox IP（`162.125.32.13`，`curl` 0.05s 直接失败），`gcr.io` 连接超时；能通的只有 `ghcr.io` / `quay.io` / `docker.m.daocloud.io`（Docker Hub 镜像），而 distroless 不在 Docker Hub 也不在 ghcr。这种情况下有两条路：

```bash
# 路线一（首选，仍是官方 Dockerfile）：把基座从可达镜像源拉下来再打回原名
docker pull docker.m.daocloud.io/library/eclipse-temurin:21-jdk \
  && docker tag docker.m.daocloud.io/library/eclipse-temurin:21-jdk eclipse-temurin:21-jdk
# distroless 没有可用的 Hub 镜像源，仍要另想办法（下面路线二，或从能连 gcr 的机器 docker save 过来）

# 路线二（本次用的）：本机 mvnw 打 jar + 换掉上一版镜像里的 jar 层，基座层直接复用
./mvnw -B -DskipTests package                    # 本机 JDK 21.0.11（Homebrew），镜像里的 JRE 是 21.0.10，class 版本同为 65
mkdir -p /tmp/ft-build && cp family-tree-web/target/family-tree-web-*.jar /tmp/ft-build/app.jar
printf 'FROM family-tree:vNNN-1-local\nCOPY app.jar /app/app.jar\n' > /tmp/ft-build/Dockerfile
docker build -f /tmp/ft-build/Dockerfile -t family-tree:vNNN-local /tmp/ft-build
```

路线二的两处偏差必须记账：**编译发生在宿主 JDK 而不是 `eclipse-temurin:21-jdk` 容器里**（构建不可复现，发版前先 `./mvnw -B test` 兜质量），以及 **jar 层之外的基座层继承自上一版镜像**。所以打完要验证「只换了 jar、运行形态没变」：

```bash
docker image inspect family-tree:vNNN-local --format 'Entrypoint={{.Config.Entrypoint}} User={{.Config.User}} WorkDir={{.Config.WorkingDir}} Env={{.Config.Env}}'   # 与上一版逐字一致
docker history family-tree:vNNN-local --format '{{.Size}}' | wc -l     # 层数 = 上一版 + 1
cid=$(docker create family-tree:vNNN-local); docker cp "$cid":/app/app.jar /tmp/check.jar; docker rm "$cid" >/dev/null
shasum -a 256 /tmp/check.jar family-tree-web/target/family-tree-web-*.jar   # 两个摘要必须相同
# 顺手验镜像里打包的迁移文件是不是新版（决定要不要 repair）：
unzip -p /tmp/check.jar BOOT-INF/classes/db/migration/mysql/V7__add_widowed_flag.sql | grep -c "IF NOT EXISTS"   # 0 = 新 V7
```

`.dockerignore` 里 `target/` 是被排除的，所以路线二**不能**拿仓库根当构建上下文（`COPY target/*.jar` 会拷不到东西）；上面单独开了 `/tmp/ft-build` 当上下文就是这个原因。

**路线三（基座断链，2026-11-24 已验证可行）**：路线二的链式继承让 v76→v80 每个镜像都依赖前序镜像不被 prune。为验证可断链，把链底镜像的文件系统整体导出、重打为单层基座，再叠 jar：

```bash
# ① 导出 v74-local（链底，本身即官方 Dockerfile 完整构建物）扁平文件系统为单层基座；
#    docker import 不继承原 Config，须用 --change 逐字补齐 ENTRYPOINT/ENV(PATH/SSL_CERT_FILE/LANG/JAVA_OPTS/SPRING_PROFILES_ACTIVE)/WORKDIR/EXPOSE
C=$(docker create family-tree:v74-local); docker export $C > /tmp/base-v74.tar; docker rm $C >/dev/null
docker import --change 'ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "app.jar"]' \
  --change 'EXPOSE 8090' --change 'ENV PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin' \
  --change 'ENV SSL_CERT_FILE=/etc/ssl/certs/ca-certificates.crt' --change 'ENV LANG=C.UTF-8' \
  --change 'ENV SPRING_PROFILES_ACTIVE=prod' --change 'ENV JAVA_OPTS=-XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0' \
  --change 'WORKDIR /app' /tmp/base-v74.tar family-tree:v74-baseexport
# ② FROM v74-baseexport COPY app.jar（v80 jar）→ family-tree:v80-rebased
# ③ 对照：docker export 两镜像 tar -tvf|sort 逐条 diff = 2329 条目全等，仅 app.jar/COPY 层时间戳差异
# ④ 实跑：临时容器接生产同网同 env（含 .sms.env）与同卷，55s 起、health 200、/api/auth/config 与 login.js?v 同生产、" ERROR " 0 条，验毕即删
# ⑤ 其中 --change 'ENV JAVA_OPTS=…' 保留只为与基座 Config 逐字一致：该变量在运行时**永不生效**（ENTRYPOINT 是 exec 形式、不经 shell），
#    实测现网 java cmdline 的两个 flag 来自 ENTRYPOINT 字面量。别指望改 secret 里的 JAVA_OPTS 能调 JVM 参数，口径见 §17.5
```

结论：**后续发版可 `FROM family-tree:v74-baseexport` 建 jar 层，不再依赖 v75~v79 链镜像**；`v74-baseexport` 与 `v80-rebased` 已留存实例。**（2026-11-25 更正：这两个 tag 后来都不在实例上了，`docker images` 只剩在任的 `v81-local`；本段配方仍然可用，但要先照本节从任一完整镜像重做基座，否则按 §4c 链式继承在任镜像。）**偏差记账：baseexport 是扁平单层（5 个历史 jar 层叠加被 export 拍平，无 whiteout 残留，tar 序 diff 已证内容等价）；将来若 gcr 通路恢复，优先回到官方 `gcr.io/distroless/java21-debian12` 全量重建。v75~v79 链镜像的 prune 自此**技术上可安全**，但仍属破坏性操作，必须点名后才执行（执行前用路线三对当前在任版本再各验一次）。

**2026-11-24 断链清理执行记录（用户点名"执行，清理历史镜像"）**：验证（当日路线三全绿）后，先把链上历史 jar 抽出归档 `/opt/family-tree/backup/jars-pre-prune-20261124/`（v75 `5328a640…` / v76 `40198b82…` / v77 `04613e14…` / v78 `c5cbe5eb…` / v79 `650a602a…`，sha 与历次发版登记逐一吻合），再 `docker rmi` 删除 v74~v78-local 五个标签。**保留**：v79-local（回滚锚）、v80-local（在任）、v74-baseexport+v80-rebased（断链基座与等价实证）。此后回滚 v79 仍走 FT_IMAGE 回切；回滚更早版本 = 取归档 jar 重建镜像层。清理后 v74~v78 独有 jar 层释放，链底层仍被 v79/v80 共享占用；磁盘 44%（22G 余，因新增 baseexport/rebased 与 jar 归档，净增约 0.7G）。下次发版基座改用 `FROM family-tree:v74-baseexport`。**（2026-11-25 更正：baseexport 后已不在实例上，此句作废；现基座为 `family-tree:app-base`，见 §4c。）**


### 4c. 实例侧换 jar 层：buildkit 直建 containerd 镜像（2026-12-07 批次 C 起为发版默认）

本节起初是"本机 Docker 起不来"时的兜底（这台 Mac 上 Docker Desktop 未启动，`docker info` 直接失败，第 4 节「build → save 177MB → upload → load」整条链断掉）——实例上本来就有基座镜像，只传 jar 反而更省。**自 2026-12-07 §17 批次 C 起，它是发版的唯一在用路径**，且构建器已由 `docker build` 换成 buildkit 的 containerd worker，产物直接命名并解包进 k3s 读的 `k8s.io` 命名空间，`docker save | k3s ctr -n k8s.io images import -` 这一步随之退役（**2026-12-07 15:14 批次 E 已卸掉 dockerd，docker 形态整条在本机不可用，不再是"退役但可回退"**）。

```bash
# 本机：测试必须先跑过（构建器不跑测试），再打 fat jar；clean 不可省，否则复用旧 class（教训见 §9 发版留痕）
./mvnw -B test && ./mvnw -B -o -DskipTests clean package
mkdir -p /tmp/ft-build && cp family-tree-web/target/family-tree-web-*.jar /tmp/ft-build/app.jar
shasum -a 256 /tmp/ft-build/app.jar   # 140MB 级 fat jar，比 tar.gz 少约 45MB，workbench upload 约 1 分钟

# 实例：context 目录同时放 jar 与配方（配方即本目录入库件 Dockerfile.app，落位时改名 Dockerfile）
# /opt/staging-c 已随批次 E 删除；构建上下文改落数据盘、每次现建
workbench upload /tmp/ft-build/app.jar /data/family-tree/buildctx/ --instance-id <i-xxx> --region cn-shanghai -f
workbench upload deploy/ecs/Dockerfile.app /data/family-tree/buildctx/ --instance-id <i-xxx> --region cn-shanghai -f
# 远端一律按"目录"处理：目标写成具体文件名（…/buildctx/Dockerfile）会报 FileTransfer.PathNoWritePermission
# （CLI 在其后补 `/`），故落到目录后再改名，2026-12-08 v104 实测（见下方条目）
workbench exec -i <i-xxx> -r cn-shanghai --command 'cd /data/family-tree/buildctx && mv -f Dockerfile.app Dockerfile && sha256sum app.jar Dockerfile'
```

```bash
# 实例：sha 与本机逐字相同后再构建；--output type=image + unpack=true 是关键（见下条实测）
buildctl --addr unix:///run/buildkit/buildkitd.sock build \
  --frontend dockerfile.v0 --local context=/data/family-tree/buildctx --local dockerfile=/data/family-tree/buildctx \
  --opt filename=Dockerfile --output type=image,name=docker.io/library/family-tree:vNNN-local,unpack=true
```

- **`type=image` + `unpack=true` 是唯一可用形态**：buildkit **v0.13.2 没有 `containerd` exporter**，`--output type=containerd,namespace=k8s.io,…` 当场 `error: failed to solve: exporter "containerd" could not be found`（13:41:50 CST 首次命中，journal 可查；死因链见下方演练留痕）。`type=image` 由 containerd worker 按配置里的 `[worker.containerd] namespace = "k8s.io"` 完成命名与解包，无需任何导入动作。
- **2026-12-08 v104 首跑该链的三条实测补充**：① `workbench upload` 的远端目标**只能给目录**（给文件名即 `FileTransfer.PathNoWritePermission`），配方落目录后 `mv` 成 `Dockerfile`；② `k3s ctr images mount` 的挂载点目录**必须先存在**，否则 ① 号自检假失败（真实 sha 比对在 `mkdir -p` 后复跑即通过）；③ ③④ 号 Config 探针经 content 两跳拿到的 blob 把 `Env` / `Entrypoint` / `WorkingDir` / `ExposedPorts` 嵌在 **`config` 子对象**下（blob 顶层只有 `architecture`/`config`/`created`/`history`/`os`/`rootfs`），直接在顶层取字段会得到全 `None` 的假"逐字相同"——**两跳不是终点，还要再进一层**。
- **配方入库件 = [`Dockerfile.app`](Dockerfile.app)**（`FROM docker.io/library/family-tree:app-base` + `COPY app.jar /app/app.jar`），取代此前散在文档与 shell 里的 `printf "FROM …\nCOPY …" > Dockerfile` 内联写法；它是发版产物的一部分，改动即改产物，须评审而非顺手改。
- **构建器落点（C-1 批装，2026-12-07 13:35:23 CST 起 `active` + `enabled`）**：`/usr/local/bin/buildkitd`（57,545,823B）与 `/usr/local/bin/buildctl`（30,025,107B）**不是下载件**，取自 `docker.m.daocloud.io/moby/buildkit:v0.13.2` 镜像、经 `k3s ctr -n k8s.io images mount` 掏出（取件口径同批次 B，见 17.8）；版本串 `github.com/moby/buildkit v0.13.2 2e18d709fefdcc2db20853ee241c75b058189d39`。单元 `/etc/systemd/system/buildkitd.service`：`After=/Wants=k3s.service`、`ExecStart=/usr/local/bin/buildkitd --addr unix:///run/buildkit/buildkitd.sock --root /data/family-tree/buildkit --config /etc/buildkit/buildkitd.toml --containerd-worker-addr /run/k3s/containerd/containerd.sock --containerd-worker-net=host`、`MemoryMax=1G`、`CPUQuota=200%`、`Restart=on-failure`；`/etc/buildkit/buildkitd.toml` 关掉 oci worker、把 containerd worker 的命名空间写死 `k8s.io`。**两份配置已入库**：[`buildkit/buildkitd.service`](buildkit/buildkitd.service)（sha256 `58d976686bcb8b1b`）与 [`buildkit/buildkitd.toml`](buildkit/buildkitd.toml)（`a3d961b0417a0373`），与实例副本逐字节等值（base64 回取后本地校验，非抄写）；改这两份属发版链变更，须与实例同步并复算 hash。二进制 sha256 前缀：`buildkitd` `6127ae1566ccd0c5`、`buildctl` `d2bfe2fde20c24e6`。实测 `MainPID=3132294`、`NRestarts=0`、`du -sh /data/family-tree/buildkit` = **176K**（层与快照都在 k3s 的 containerd content store 里，不在 buildkit root，故不必为它规划缓存盘容量）。构建器是否在线，用 `buildctl --addr unix:///run/buildkit/buildkitd.sock debug workers` 判（2026-12-07 实测返回 1 个 worker，platforms 含 `linux/amd64`）。**未装 `nerdctl`**：原 17.0/17.7 设想的「nerdctl + buildkitd，且 nerdctl-full 版本必须配 k3s 的 containerd 1.7.27」经实测无必要——`buildctl` 只跟 buildkitd 的 grpc 说话，容器层复用 k3s 自带 socket，不存在客户端版本耦合。
- **基座必须在 `k8s.io` 命名空间**：`app-base` 原先只在 docker 镜像库（k3s 有 20 条 `docker.io/library/family-tree:*` 却无 app-base），C-1 批用 `docker save | k3s ctr -n k8s.io images import -` 导入**一次**，实测现 `k8s.io` 有 1 条 `family-tree:app-base`。**这是该导入命令最后一次使用**，此后新镜像全程不经 docker。若基座丢失：**dockerd 已于 2026-12-07 15:14 卸载，`/opt/family-tree/backup/family-tree-app-base-20261125.tar.gz`（63MB，sha256 `7419cdca…`）那份 docker 形态归档只作历史留档、无法再 `docker load`**；可用的离线副本是 E-1 从 containerd 侧导出的 `/opt/family-tree/backup/family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，`gzip -t` 过，sha256 前缀 `d608fd4f…`），回灌用 `k3s ctr -n k8s.io images import`；两条都不行才按 §4b 路线三在 containerd 侧重做基座。现存读数实测 `k3s ctr -n k8s.io images ls -q | grep -c app-base` = 1。
- **四项自检（替代 §4b 的 docker 版自检，全程不碰 docker）**：

  ```bash
  NS=k8s.io; NEW=docker.io/library/family-tree:vNNN-local
  # ① 镜像内 jar 与 context 逐字节一致（挂载直接读，不用 docker create/cp）
  mkdir -p /mntA && k3s ctr -n $NS images mount --rw $NEW /mntA && sha256sum /mntA/app/app.jar /data/family-tree/buildctx/app.jar; k3s ctr -n $NS images unmount /mntA  # 目录不存在时该命令先打印 snapshot key 再报 ctr: no such file or directory
  # ② 反证链路确实脱离 docker：CRI 侧 1 条。**docker 侧半句自批次 E（2026-12-07 15:14）起无对象可查**
  #    （dockerd 已卸，`docker` 命令不存在），只留 CRI 计数；v104 实测该计数 = 1
  k3s ctr -n $NS images ls -q | grep -c "^$NEW$"
  # ③④ Config 逐字对照 + 层数 = 基座 + 1：k3s 的 ctr 没有 images info，crictl inspecti 的 Env/Entrypoint 返回 null，
  #    唯一可用路线是 content 两跳——images ls 取 manifest digest → content get 取 .config.digest → content get 取 config JSON
  MD=$(k3s ctr -n $NS images ls | awk -v I=$NEW '$1==I{print $3}'); k3s ctr -n $NS content get $MD | python3 -c 'import json,sys;print(json.load(sys.stdin)["config"]["digest"])'
  ```

  实测对照（演练件 `family-tree:v103-bcitest-local` vs 在任 `v103-local` vs 基座）：`entrypoint=['java', '-XX:+UseContainerSupport', '-XX:MaxRAMPercentage=75.0', '-jar', 'app.jar']`、`workingdir=/app`、`exposed={'8090/tcp': {}}`、`env` 五项（PATH / SSL_CERT_FILE / LANG / SPRING_PROFILES_ACTIVE=prod / JAVA_OPTS）**逐字相同**，`layers: base=1 v103=2 bcitest=2` 即「基座 + 1」。**2026-12-23 随 v110 复跑该链再补两条探针口径**：① manifest 里**没有 `rootfs` 键**（`app-base` 的 mediaType 是 `application/vnd.oci.image.manifest.v1+json`、`vNNN-local` 是 `application/vnd.docker.distribution.manifest.v2+json`，两份都只有 `layers`），照 `manifest["rootfs"]["diff_ids"]` 取值即 `KeyError: 'rootfs'`，层数判据一律用 `len(manifest["layers"])`；② `config.User` 在基座是空串 `""`、在新镜像**缺该键**，属上面那层 mediaType 序列化差异而非配方新增 `USER` 指令，故 ③ 的「逐字相同」判据要按 `config` 子对象的 `Entrypoint / WorkingDir / Env / ExposedPorts / Cmd / Labels` 逐字段比，不能整 blob 比摘要。⚠️ 该探针脚本须用 `subprocess.check_output(...).decode()`——**实例 `python3` 是 3.6.8**，`subprocess.run(capture_output=True, text=True)` 直接 `TypeError: __init__() got an unexpected keyword argument 'capture_output'`，而 `JSONDecodeError` 只是它下游的表象。
- **演练留痕（2026-12-07 13:48:31–13:52:33 CST，transient unit `ft-c2c`，脚本 `/opt/staging-c/ft-c2-rehearsal.sh`）**：只测不改流量——蓝槽临时拉起、nginx 全程未动、结束复原。链路十步全绿：从 containerd 挂载 `v103-local` 掏出 jar（sha256 `f65928bcbf37f4a66bc8c9a672e691912f8d548a9d9046f159c2ee5fa1880810`，140,597,091B）→ buildctl 构建 **120s**（其中 `#5 resolve …app-base@sha256:44cfc6b8…` 占 60.1s，`COPY` 层 CACHED）→ 产物 `manifest sha256:bc93e2d5…`、`config sha256:3ee1508c…`、**305.9 MiB** 落 `k8s.io` → 反证 ① ② → 蓝槽 `set image` + `scale 1`（`pod ready=true restarts=0`，`started=2026-12-07T05:50:42Z` = 13:50:42 CST）→ 8091 就地验收（`/actuator/health` 200 `{"status":"UP"}`、`/api/auth/status` 200 `loggedIn:false`、首页 200 且含"家族记忆" 3 处、`redis-cli -p 6379 ping` PONG）→ 在任槽未扰动（nginx 仍 6×`127.0.0.1:8092`、`via-nginx-80 /api/auth/status=200`、green `1/1 v103-local`）→ 13:52:32 复原 `replicas=0` + image 指回 `v102-local`、13:52:33 演练镜像 `images rm` 回收（复现查 `bcitest` 命中 0）。前置快照：`/data` 31G 可用、`mem total=3563 avail=1863`（蓝槽 limits 768Mi，实测可容纳）。
  - 该形态是**试出来的**：演练脚本前两跑（`ft-c2` 13:41:44–13:44:14、`ft-c2b` 13:42:43–13:44:14）都在 step 6 的 Config 探针上死于 python 3.6 的 `capture_output`（`JSONDecodeError` 只是下游表象）。`exporter "containerd" could not be found` 出现在 13:41:50 的 `ft-c2` 里，但**它不是那一轮的死因**——该轮脚本自带 fallback，随即改用 `type=image,unpack=true` 并在 13:44:07 构建成功（140s），只是接着死在 step 6。两跑**时间上重叠**（我在 `ft-c2` 未结束时又起了 `ft-c2b`），同一蓝槽与同一镜像名被并发操作，两次都在 13:44:12 发出回退、13:44:14 以 `status=1` 结束；这属操作纪律问题（**同一实例上的演练必须串行**），幸而回退路径把现网恢复到 `replicas=0` + `v102-local`，未影响在任槽。修掉 python 与去掉 fallback 后，`ft-c2c`（13:48:31–13:52:33）单跑全绿。**两次的 `rollback()` 都真实执行**，印证"每批带自动回退件"这条纪律有效。另有一轮 `k3s ctr images mount` 失败被 `>/dev/null 2>&1` 掩掉、交互式复跑却 rc=0，故脚本里的 `mnt()` 改为**恒打印 containerd 原话**——探针失败必须显形，否则"没跑"会被读成"跑通"。
  - 顺带白捡一条性质：**该配方构建可复现**。`ft-c2`（13:44:07）与 `ft-c2c`（13:50:34）两次独立构建，同一 jar + 同一基座，产出的 manifest 与 config 摘要完全相同（`bc93e2d5…` / `3ee1508c…`、305.9 MiB），故重跑构建不会让镜像内容漂移——切流回滚时"同 tag 换内容需重建 pod"那一类坑（§9 教训）在此链路上不会因构建而触发。
  - 两条探针口径修正（发版脚本复用同一坑）：**unit 内 `mysql` 拿不到 `/root/.my.cnf`**（`systemd-run` 不导 `HOME`），演练前后两次 flyway 探测均报 `ERROR 1045 (28000): Access denied for user 'root'@'localhost' (using password: NO)`；脚本内一律显式 `--defaults-extra-file=/root/.my.cnf`。交互式复测真值为顶版 **47/47**、表数 **35**。另 `MAX(version)` 在 Flyway 的 varchar 列上按字典序返回 `9`，须写 `MAX(CAST(version AS UNSIGNED))`。演练脚本里那条 `profiles / TZ from log` 的 grep **无输出**（属日志格式口径不匹配，非应用异常），该项**未取证**，发版验收请照 §9 读宿主日志文件切片，别依赖该 grep。
  - 蓝槽启动期 events 里有 readiness `connection refused`：`initialDelaySeconds=40` 小于实测冷启 ~110s，属预期，不计 FAIL；判活以 `rollout status` 收敛 + `ready=true` 为准。

§4b 的三条 docker 侧自检在批次 E 之前仍可用，containerd 侧由上条四项自检等价取代（Config 逐字对照、层数 = 基座 + 1、镜像内 jar 掏出来比 sha）。以下三条是实例侧专属背景与旧形态：

- **基座 = `family-tree:app-base`（2026-11-25 建成，发版不再链式继承）**。此前 §4c 只能 `FROM 上一版` 链式（v81→v82→v83，每版 +138MB 且互相依赖 prune）。现按 §4b 路线三从链底 `v81-local` 重做了无 jar 单层基座：`docker create + export + tar --delete app/app.jar + import --change`（ENTRYPOINT/ENV×5/WORKDIR/EXPOSE 逐字照抄 v81 Config），**192MB 单层**（`1b81a990d958`）。验证：基座导出清单 0 条 `app/app.jar`；`FROM app-base + COPY v83 jar` = `v83-basecheck` **330MB**、镜像内 jar sha 与在任 v83 逐字一致；该验证镜像 8099 旁路实跑全绿（health UP、config 三开关、`?v=20261125a`，阅后即焚）。**自 v84 起每版体积恒定 ~330MB**，且新镜像只依赖 app-base——v81~v83 链镜像不再被发版链绑定（prune 仍属破坏性操作需点名）。**实测基线（2026-11-25 v84/v85/v86 三轮连发，见 §9 末行）**：build 0~3s（同 jar 层复用）、`save|ctr import` 12~14s、rollout ~86s、切流+验收每轮 ~2 分钟。**（2026-12-07 批次 C 起该基线前半作废：构建器换成 buildkit，导入段整体消失；新基线为 buildctl 120s（首跑含 `#5 resolve …app-base` 60.1s、`COPY` 层 CACHED）+ 零导入，rollout 实测 ~110s，见上方演练留痕。）**基座防误删：`docker save | gzip` 已落 `/opt/family-tree/backup/family-tree-app-base-20261125.tar.gz`（63MB，`gzip -t` 过，sha256 `7419cdca…`；⚠仍在同盘，异机副本挂 §11.4）。**该归档在批次 E（2026-12-07 15:14）之后确实取不出来**（要 dockerd），故 E-1 动手前已按上述导出另落一份 containerd 形态归档；`k3s ctr -n k8s.io images ls -q \| grep -c app-base` 动手前与事后均实测 = 1。重建配方细节见 `/root/ft-build/ft-make-base.sh`（已随基座完成而使命结束，留档可参考）。
- ~~构建完**必须**补 `docker save family-tree:vNNN-local | k3s ctr -n k8s.io images import -`~~ **已退役（2026-12-07 批次 C）**：`type=image,unpack=true` 让产物直接落在 k3s 读的 `k8s.io` 命名空间，导入步骤没有对象可导（演练反证：`k8s.io` 侧 1 条、docker 侧 0 条）。`imagePullPolicy: Never` 的约束不变，只是由构建器自身满足。复确认命令仍留一条：`k3s ctr -n k8s.io images ls -q | grep family-tree`（**buildctl 自称 `DONE` 不等于镜像存在**——该断言是演练脚本 step 3 的 `die "假绿"` 守卫，凡改输出形态都必须留着它，别用插件的退出码代替落点核验）。
- **旧形态（docker build，批次 E 已卸掉 dockerd → 本机不可执行，纯历史档案）**：本机 `docker build -t family-tree:vNNN-local .` 或实例侧 `printf "FROM family-tree:app-base\nCOPY app.jar /app/app.jar\n" > Dockerfile && docker build …`，再 `docker save | k3s ctr -n k8s.io images import -`。发版**不再**走这条；~~需要它的唯一场景是批次 E 之前临时回退发版链~~——该场景随 E 一并消失；现行发版链只有 §4c 的 buildctl 一条。

## 5. 这一版要不要 `repair`

规则只有一条：**`db/migration/mysql/` 里「已经被应用过的」文件内容变了没有**（新增 V41 不算，那走正常 migrate）。变了就必须在起新镜像前 `repair`，否则新容器启动即 `Migration checksum mismatch`，`validate-on-migrate` 直接把应用拦死。

本例：`V7__add_widowed_flag.sql` 去掉 MariaDB 的 `ADD COLUMN IF NOT EXISTS`（MySQL 8 报 1064，空库从零迁移卡在 V7）→ checksum 从 `-781586466` 变 `465406669`。

想手算复核 checksum：Flyway 按行切文件、**丢空行、行内首尾空格保留（注释行算数）**、行间不加分隔符拼接，取 CRC32 按有符号 int32 解释。

```bash
# 1) 传与新镜像同一份代码的迁移目录（tar 解出 /opt/family-tree/migrations/mysql）
tar czf /tmp/ft-ecs/migrations-mysql.tgz -C family-tree-web/src/main/resources/db/migration mysql
workbench upload /tmp/ft-ecs/migrations-mysql.tgz /opt/family-tree/ --instance-id <i-xxx> --region cn-shanghai

# 2) 停应用 → repair → 校验（脚本会把改写后的 V7 checksum 与 EXPECT_V7_CHECKSUM 比对，传错版本会停在这儿）
cd /opt/family-tree && tar xzf migrations-mysql.tgz
docker compose --env-file .env stop family-tree
./ecs-setup.sh repair          # 首次会拉 flyway/flyway:11.14-alpine（版本必须等于 Boot 4.0.8 管理的 Flyway 11.14.1，否则算出的 checksum 对不上）
```

> 若 `ecs-setup.sh` 还是实例上那份旧的（7KB，没有 `repair`/`tobind` 阶段），先把仓库版 19KB 的传上去再跑。脚本本身不参与运行时拓扑，传它不影响在跑的容器。
>
> 解包位置：打包命令用了 `-C ... db/migration mysql`，归档根是 `mysql/`，解出来是 `/opt/family-tree/mysql`，而脚本要的是 `/opt/family-tree/migrations/mysql`（`MIGRATIONS_DIR`）—— 解完补一句 `mkdir -p migrations && mv mysql migrations/mysql`。

`repair` 阶段要 `flyway/flyway:11.14-alpine`，而**基座镜像能不能拉到是这一版发版的最大变量**（2026-11-22 实测：实例直连 `registry-1.docker.io` 的默认 mirror 对这个仓库不起作用，`docker pull` 干等 600s 后超时且不落 tag）：

```bash
# 实例上走 daocloud 镜像源，名字必须再打回 flyway/flyway:11.14-alpine，否则脚本仍按原名去拉
docker pull docker.m.daocloud.io/flyway/flyway:11.14-alpine
docker tag docker.m.daocloud.io/flyway/flyway:11.14-alpine flyway/flyway:11.14-alpine
```

Workbench 的 exec 有会话超时，**大镜像拉取要脱离会话跑**（`docker pull` 被会话杀掉时层已下完也不会打 tag，等于白跑）：

```bash
nohup sh -c 'docker pull docker.m.daocloud.io/flyway/flyway:11.14-alpine >/tmp/flypull.log 2>&1; echo PULL_EXIT=$? >>/tmp/flypull.log' >/dev/null 2>&1 &
# 之后用独立短 exec 复查：docker images | grep flyway（别拿 exec 的返回文本判定成败）
```

**兜底（2026-11-22 实际用了）**：flyway 镜像拉不动、应用已经停着等不起时，本例的 `repair` 等价于一条带旧值守卫的 UPDATE —— 这一版只改了 V7 的内容，没有 `success=0` 的失败行要清，`description`/`type` 也没变：

```bash
# /tmp/ft-v7-checksum-fix.sh（仓库里没有，逻辑就是下面这三行）：先数一遍守卫行数必须为 1，再改，再回读
UPDATE family_tree.flyway_schema_history SET checksum=465406669 WHERE version='7' AND checksum=-781586466;
```

用这条的前提：**新 checksum 是从镜像里的 jar 反算的**（`unzip -p app.jar BOOT-INF/classes/db/migration/mysql/V7__add_widowed_flag.sql` + 丢空行拼接取 CRC32），不是抄文档。改完必须回读确认 `success=0` 的行数为 0、历史表仍 40 行、最高版本 40，然后才能起新镜像。等 flyway 镜像后续拉到了，再跑一次 `./ecs-setup.sh repair` 也无害（幂等）。

## 6. 切换镜像并启动

```bash
cd /opt/family-tree
sed -i.bak "s/^FT_IMAGE=.*/FT_IMAGE=family-tree:vNNN-local/" .env && rm -f .env.bak
./ecs-setup.sh app             # docker compose up -d 应用层 + 等 /actuator/health 200
```

`stage_app` 会打印「空库警告」：如果它说库里 0 张表而你明知不是空库，**立刻停手**，那是存储形态挂错（见第 0 节 tobind）。

## 7. 验收电池（顺序跑，任一项红就回滚，别边修边收工）

```bash
/opt/family-tree/ft-sentinel.sh          # 期望首行 mode 与当前拓扑一致 + 四行 OK，rc=0
```

再加四条业务侧读数，全部与第 1 步的基线对照：

```bash
cd /opt/family-tree && ./ecs-setup.sh status
# 注意：MySQL 默认 sql_mode 下 `||` 是 OR 不是字符串拼接（会输出 1 这种假读数），跨表计数必须用 CONCAT()
# 2026-12-06 22:03 起现网库是宿主原生 mysqld，root 走 /root/.my.cnf 免口令（见 §16）
mysql -N --default-character-set=utf8mb4 -e \
  "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema=\"family_tree\"; \
   SELECT CONCAT((SELECT COUNT(*) FROM family_tree.family),\",\" ,(SELECT COUNT(*) FROM family_tree.account)); \
   SELECT version,checksum FROM family_tree.flyway_schema_history ORDER BY installed_rank DESC LIMIT 1; \
   SELECT name FROM family_tree.family ORDER BY id DESC LIMIT 1;"   # 中文必须正常，乱码=字符集回归
curl -s -o /dev/null -w "nginx80=%{http_code}\n" http://127.0.0.1/
ls -lt /opt/family-tree/logs | head -3   # 日志在往前走，且没有 ERROR 刷屏
```

> ⚠️ **本行的容器读法自 2026-12-07 15:14 批次 E 起不可执行**（本机无 dockerd、锚点容器已删），保留仅为记录当时的对照手法：原写「要复核**冻结锚点**里那份旧库（回滚对照用），显式走容器：`docker exec family-tree-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N --default-character-set=utf8mb4 -e "…"'`」。两侧表数都应是 35（34 业务表 + `flyway_schema_history`），但锚点里的行数据自 22:03 起不再增长——**用表数判「连上了哪个库」是无效的，判据是 `SELECT @@datadir` = `/data/mysql-native/` 或 `information_schema.processlist` 里应用账号的来源**（取证口径见 §16）。


> k3s 形态下别拿 `./ecs-setup.sh status` 当应用状态：compose app 已退役，它恒显示 app 停。应用侧看 `k3s kubectl -n prod get deploy,pods -o wide` + `logs deploy/family-tree-app-<在任槽>`；`/opt/family-tree/logs` 仍是有效证据（pod 把 hostPath 同一目录挂进 `/app/logs`）。日志时间戳是 **UTC**，nginx access.log 是 **CST**，差 8 小时。

浏览器侧还有一项脚本量不到的：**真的登录一次、开一次族谱树**。会话在 redis 上，切镜像不该登出；若「登录成功、下一个请求就未登录」，那是 Cookie 属性（`Secure`）问题，见第 0 节 profile 行。

### 7b. 登录 IP 限流的验收（仅带 `@RateLimit` / `RateLimiter` 的版本起）

限流现在由 Controller 上的 `@RateLimit` 声明驱动（`/api/auth/login`、`/login-sms`、`/register` 各挂 60s/30 与 600s/120 两条），计数**本地 Caffeine 窗口 + Redis `INCR` 双写、判定取大**：Redis 挂了不再放开限制（旧口径是 fail-open），重启或双槽并行则由 Redis 账本补回额度。

用 TEST-NET 假 IP 当靶子，**不要用真实账号当探针用户名**（会锁住该标识 10 分钟），也不要打 `/api/auth/sms/send-code`（测试短信照常收费）：

```bash
# dash 兼容，直连在任槽端口；直连对端是环回，resolver 才会采信代理头
for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16 17 18 19 20 21 22 23 24 25 26 27 28 29 30 31; do \
  code=$(curl -s -o /dev/null -w '%{http_code}' -X POST -H 'Content-Type: application/json' \
    -H 'X-Forwarded-For: 203.0.113.250' -d '{"username":"__probe__","password":"x"}' http://127.0.0.1:8091/api/auth/login); done
echo "throttle_last=$code"   # 期望 429（第 31 次起）；若一直是 200 = 限流没生效
# 反证限流桶用的是解析后的 IP 而不是别的：换一个假 IP 立刻恢复可用
curl -s -o /dev/null -w "other_ip=%{http_code}\n" -X POST -H 'Content-Type: application/json' \
  -H 'X-Forwarded-For: 203.0.113.251' -d '{"username":"__probe__","password":"x"}' http://127.0.0.1:8091/api/auth/login   # 期望非 429
# Redis 侧账本（redis 无 requirepass；2026-12-06 22:03 起现网 redis 是宿主原生 6379，见 §16）：应看到短窗/长窗两个 key 且带 TTL，值等于打进去的次数
redis-cli -h 127.0.0.1 -p 6379 --scan --pattern 'rate:limit:auth-ip:203.0.113.250:*'
redis-cli -h 127.0.0.1 -p 6379 ttl "$(redis-cli -h 127.0.0.1 -p 6379 --scan --pattern 'rate:limit:auth-ip:203.0.113.250:*' | head -1)"
```

> 想立刻复白名单（把探针 IP 的额度清掉）只 `DEL` Redis key **不够**——本地 Caffeine 那份还在，判定取大。清不动就等 60 秒窗口翻篇，或滚动重启在任槽。
> 判据只看 **HTTP 状态**：业务失败（口令错、账号不存在）经全局异常处理照样回 HTTP 200，错误码在响应体 `code` 里；只有被限流才回 `429`。本机 2026-11-25 实测（H2 profile、Redis 故意指向空端口）：同一 XFF 连打 30 次全 200，第 31–33 次 `429 + Retry-After: 27` + 体 `{"code":429,"message":"登录尝试过于频繁…"}`，换 `203.0.113.251` 立即恢复 200——顺带证伪了「Redis 不可用就放开限流」的旧口径。
> 副作用：这会往 `operation_log` 灌 31 行 `LOGIN_FAIL`（target 为 `__probe__`、IP 为 `203.0.113.250`），并把标识 `__probe__` 自身锁 10 分钟——都不影响真实用户，正好也验证了「按 IP 的额度是各自独立的」。发版当天可用 `SELECT COUNT(*) FROM family_tree.operation_log WHERE username='__probe__'` 数一下。
> 顺带一条真流量证据：发版后新产生的 `operation_log.ip_address` 应是用户公网 IP，不再是清一色 `127.0.0.1`——这同时证明 nginx 那条链路把 `X-Real-IP`/XFF 传到了应用。
> redis 侧 `maxmemory 67108864`（64mb）+ `volatile-lru`（2026-12-06 22:08 复核：宿主原生实例与 compose 锚点两侧同名同值，见 §16）只淘汰带 TTL 的 key，限流键正在其列：内存吃紧时账本可能先掉限流键，这时靠本地窗口兜底——双写的意义之一。

补三条 2026-11-25 发 v82 时踩到的口径：

- **TTL 不是窗口长度，是「窗口 + 60」**（`RateLimiter.remoteCount` 首次自增时留跨界余量）。60s 窗口的 key 观测到 `ttl=117` 属正常，别当 bug 报。
- **抓 `Retry-After` 必须和 flood 在同一条 exec 里连着打**。`workbench exec` 一次调用几十秒，60s 窗口在两次调用之间就翻篇了——实测第一轮 flood 完（第 31–32 次已 `429`），隔约 90s 再打同一个 IP 回到 200：那不是限流失效，是 `rate:limit:auth-ip:<ip>:<slot>` 的 slot 换了（`--scan` 能看到相邻两个 slot 的 key 并存）。
- **宿主现在自带 mysql 客户端**（2026-12-06 22:08 复核：`/usr/bin/mysql`、`/usr/bin/mysqldump`、`/usr/bin/redis-cli` 三件齐全，随宿主原生 mysqld 的包一起装）——切换前该机器「宿主上没有 `mysql` 客户端（`mysql: command not found`），查库要 `docker exec family-tree-mysql …`」的写法自此只对**复核冻结锚点**时成立（见 §16）。现网查库直接 `mysql -N --default-character-set=utf8mb4 -e "…"`（root 免参数，凭据在 `/root/.my.cnf`，**严禁把该文件内容打进日志或提交**）；`operation_log` 的时间列是 **`create_time`**（不是 `created_at`），值是 **UTC**。生产实测一轮：同一 `X-Real-IP` 连打 34 次按窗口放行，第 35 次 `429 + Retry-After: 39`，账本值 35，换 IP 立即恢复；`operation_log.ip_address` 记的就是解析后的来源 IP（探针为 TEST-NET 段、真实用户为公网 IP）。

### 7c. Redis 失联时的降级验收（本机就能演，别拿生产 redis 试手）

起一版本机 jar 把 Redis 指到没人听的端口即可：`REDIS_HOST=127.0.0.1 REDIS_PORT=16399 java -jar family-tree-web/target/family-tree-web-1.0.0-SNAPSHOT.jar --spring.profiles.active=h2 --server.port=8126`。

**形态一：端口拒连（进程被停 / 容器没了）——这是线上最常见的那种，降级是成立的。** 2026-11-25 本机实测：

- `/api/auth/login` 口令错回 `{"code":400,…,"message":"用户名或密码错误"}`，**不再是 `{"code":500,"系统内部错误"}`**（改前 `LoginAttemptService` 的 `INCR`/`GET` 直接抛未捕获异常）；单请求 30ms（首个 1.4s 是 Lettuce 建连尝试）
- 同一 XFF 连打 33 次：30×200 → 第 31–33 次 `429`，换新 IP 立刻 200 —— Redis 账本缺席时本地 Caffeine 窗口独立守住额度

**形态二：黑洞（TCP 握手成功但永不回包，如 redis 进程假死、中间被 DROP）——限流管不了，别宣称已兜住。** 实测 40 并发下只有 10 个 `429`、30 个连接直接无响应，随后连不碰 Redis 的 `/api/auth/config` 都要 20s 不回。`jstack` 给的原因：请求线程停在 `io.lettuce.core.DefaultConnectionFuture.get()`（`StandaloneConnectionProvider.getConnection`），即**连接握手阶段没有超时**——`spring.data.redis.timeout` / `connect-timeout` 只管「已建立连接上的命令」和 socket 连接本身，命令在握手完成前根本没写出去，超时自然不触发；且它排在 `LettuceConnectionFactory` 的共享连接锁里，会连带卡住其它请求。要真收敛这条得用 `spring.data.redis.client-type: pool` + `ClientOptions/TimeoutOptions`（需要 Java 配置类，yml 配不出来），**属未做项**；眼下黑洞形态的正确处置是直接把该槽重启（§11.3），而不是指望降级。

> 演练时别用日志判定降级：`h2` profile 下 logback root 没挂 appender（§11.2 那条老坑），`LoginAttemptService` 的「Redis 不可用」WARN 在 h2 里看不到。生产 profile（`mysql` / `ecs` / `prod` 都是 root=WARN → FILE/CONSOLE）才会落盘，「日志没打」不等于「没降级」——判据用 HTTP 码和响应体。

## 8. 回滚

> ⚠️ **自 2026-12-07 15:14 CST（§17 批次 E）起本节整体作废为"历史路线"**：dockerd、五个 compose 容器、`docker-compose.yml`（改名 `.retired-s17e-*`）与 `/data/docker` 均已删除，`docker start` / `docker compose` / `docker save|load` / `FT_IMAGE` 一类动作在本机**不可执行**（`command -v docker` = absent）。现役回滚口径只有一处：**§11.3 的三级阶梯**。以下正文保留作历史手法留档。
> 本节原是 **compose 应用面**的回滚路线（2026-11-24 起应用面在 k3s，见 §11.3）。当时它仍然管用的是因为 `.env` + `ecs-setup.sh app` 这条链没拆——但要注意实例上当前发版链保留的 docker 镜像为 `app-base`（发版基座）、`v102-local`（蓝槽在任）、`v101-local`（上一版，containerd 侧仍可唤回作回滚锚）、`v100b-local`、`v99-local` 及更早的 `v98/v97/…/v88/v85/v86/v81-local`（仅因 Exited 容器 `family-tree-app` 的父镜像而保留）。被取代且缺 405 修复的 `v100-local` 已于 2026-12-01 经点名授权删除（docker 与 containerd 双侧，jar 归档见 [`RELEASE-LOG.md`](RELEASE-LOG.md)）。历史镜像不假定齐全，回滚前先按 [`RELEASE-LOG.md`](RELEASE-LOG.md) 与 §9 核对；回滚到 v81 之前得先用归档 jar（`backup/jars-pre-prune-20261124|20261126`、`jars-pre-retire-20261124`、`backup/jars-pre-prune-20261201`）走 §4c `FROM app-base` 重建镜像。

改回 `FT_IMAGE` 再 `./ecs-setup.sh app` 就行——**但第 5 步做过 `repair` 的话，旧镜像对不上被改写后的历史表，回滚同样是「起不来」**。所以：

- 回滚到 repair 之前的版本 = 再跑一次 `repair`，用的是**旧那份迁移目录**（`migrations/mysql` 得留一份旧版本的 tar，或从旧镜像里 `jar xf` 掏）。这也是第 4 步坚持「tar 与镜像同一份代码」的原因。
- 真正干净的回滚锚点是第 2 步的 dump：`restore.sh mysql <备份文件>` 会覆盖现有数据，属生产写入，需点名。
- 窗口期别 `docker rm -f` 正在启动的 app 容器：迁移中途 kill 会在 `flyway_schema_history` 留 `success=0`，下次启动报 `Detected failed migration to version N`，还得再 repair。

## 9. 发版记录

> **发布登记硬要求（2026-11-27 起）**：每次发版必须在独立台账 [`RELEASE-LOG.md`](RELEASE-LOG.md) 新增一条倒序记录，在首部明确写出 **发布时间（CST 与 UTC）** 和 **发布内容（用户可读的功能/修复摘要）**；时间以实际切流完成时刻为准，不能只写日期。代码 commit、镜像/jar 摘要、备份、验收结果、在任槽位与回滚锚也必须记录。本 §9 保留 2026-11-27 前的历史记录，v89 起以独立台账为准。

| 日期 | 镜像 | 代码 | repair | 备注 |
|---|---|---|---|---|
| 2026-12-23 | `family-tree:v110-local` | `5ab120c` + `d30f829`（V51 婚姻双历法批 18 文件 / +275 / −29，含双侧 `V51__add_relation_calendar.sql`；生日提醒弹窗单行化批 3 文件 / +91 / −14） | 否（携带双侧 V51 纯追加两支） | 蓝绿零停机：绿槽 8092 起 v110、V51 由起槽 21:40:54 自动执行、21:42:13 CST 切流至绿槽；旁路验收 26 项 OK、反证打 8091 得 rc=1。详见 [RELEASE-LOG.md](RELEASE-LOG.md) v110 段 |
| 2026-12-22 | `family-tree:v109-local` | `acb0485`（V50 农历口径批：忌日/纪念日按录入历法重复，时间线与生日提醒按农历序；54 文件 / +1298 / −509） | 否（携带 **V50** 双侧各 2 条纯追加 `ALTER`，由起槽启动时自动迁移，无 `repair`；预检 49 → 切流后 50） | 20:59:46 CST（12:59:46 UTC）切蓝槽 8091（nginx 三处 `proxy_pass` 8092→8091，`8091`=3 / `8092`=0，`nginx -t` 绿后 reload，**零停机**）；发版前备份 `backups/family_tree_native_20261222_205237.sql.gz`（**86,810B** / gz sha `c7a747a3…` / `tables=35` / GZIP_OK）＋ `config-20261222_205237.tar.gz`（112,132B / 20 sources / 26 members）；jar `b50e0fa0…`（**140,625,814B**）三点一致、相对在任 v108 的 `8bd21436…`（140,617,474B）**+8,340B 且 jar 内 mysql 迁移 49→50**——产物 delta 非零，不属「纯文档零 delta 拒发」；镜像 manifest `sha256:6d2d714f…` / config `sha256:400539fd…` / **306.0 MiB / 2 层**，§4c 四项自检全绿；`apply` 20:57:37 → pod `family-tree-app-blue-68f8df4bdf-wzwrz` ready **20:59:13**（96s、restarts=0）；**V50 由起槽自动执行**（`installed_on=2026-12-22 20:58:31` / `success=1` / `description=add death and anniversary calendar`，两列 `int NULL`）；旁路电池本批就地改两处、规模 **22→23 项**（`1b96b3306489c7ba…`），先在仍为 v108 的 8092 **反证 rc=1**、再在 8091 `FT_SIDECAR_ACCEPTANCE_OK port=8091` **rc=0**；哨兵四行 OK rc=0；公网复验 80→301、443 HTTP/2 四页全 200、`?v=20261222a` 现网命中、**入口与旁路 `index.html` 逐字节相同**、`/api/auth/status` 200、`/actuator/health` 经入口 **403 属 conf 的 CIDR allowlist**（见 §10 nginx 行）、`session:write:*` **0 键**、`family-tree` job 双槽 `up=1`；绿槽 `v108-local` 保留 `replicas=1` 作回滚锚（缩 0 需点名）；完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v109 |
| 2026-12-10 | `family-tree:v108-local` | HEAD `0e23238`（前端 ICP 悬挂批：`home.html` 页脚 `.footer-icp` 链向工信部、`login.html` 卡下一条、`home.css` 新增 `.footer-icp` 并把 `home.css?v=` 由 `20261128a` bump 到 `20261210a`）之上的镜像产物；同批 nginx 模板件 `d05de0b` 不进 jar | **否（本版零迁移 delta）**：jar 内 h2 49 + mysql 49、顶版 V49 == 现网 `schema_top=49`（蓝槽起来后复测 49/49/49），不需 `repair`、不触发 §11.3 破坏性迁移禁令 | **发布时间=2026-12-10 13:39:39 CST（05:39:39 UTC）**；**§11.2 蓝绿零停机全流程**（只读预检 13:28:34 → `backup.sh` 13:29:40 → `./mvnw -B -DskipTests clean package` BUILD SUCCESS 02:24 → workbench upload + `mv` → buildkit 产像 → 蓝槽 apply/rollout **96s** → 旁路验收 → 三处端口 sed → `nginx -t` 绿才 reload 13:39:39 → `/opt` 源头件同步 → 公网复验 → 绿槽 `scale 0` 13:41），无停机窗口。用户可读内容＝**首页与登录页页脚悬挂 `鄂ICP备2026074959号-1`（链向 `https://beian.miit.gov.cn/`）**，属备案合规可见性修复；**对外 wire 与 schema 不变**。 产物链：jar 140,617,474B / sha256 `8bd214360170fc3c…` **三点一致**（本机 `target` ＝实例 `/data/family-tree/buildctx/app.jar` ＝§4c ① 挂载直读的镜像内 `/app/app.jar`）；manifest `sha256:b2aefff0…` / config `sha256:76dcbfa0…` / **306.0 MiB、2 层**；`Dockerfile` 配方仍 `5f00dcedd98b361b…`（基座与配方未动）。 §4c 四项自检全绿（② CRI 命中 1 条；③ Config 四组字段与 `app-base` 逐字对照须经 content 两跳再进 `config` 子对象；④ 层数 = 基座 + 1）。 **产物级正证，区分"已改"与"已可见"**：切流前公网现算三处命中 **0**（且 80→301），切流后现算 `ICP` 命中 home **1** / login **1**、`footer-icp` **3**、`beian.miit.gov.cn` **1**，HTTP/2 与四项入口 200 照旧。 备份：`/opt/family-tree/backups/family_tree_native_20261210_132940.sql.gz`（86,451B / tables=35）——⚠️ 落点由 `backup.sh:27` 的 `BACKUP_DIR` 默认值定义，**不是** `/root/dbbackup`（本轮首次查错即因此）。 切流件：旧件 `/opt/family-tree/family-tree.conf.bak.pre-v108-20261210_133930`（8,356B / sha256 `1676f1668881636d…`）→ sed 后 `grep -c "127.0.0.1:8092"` = **0** / `8091` = **3** → live 与 `/opt/family-tree/nginx-family-tree.conf` 同 sha `303b7cf8143720df…`。 验收：`ft-sidecar-accept.sh 8091` 末行 `FT_SIDECAR_ACCEPTANCE_OK` rc=0（22 项）；`ft-sentinel.sh` 首行 `mode=k3s base=http://127.0.0.1:8091` 四行 OK rc=0；`session:write:*` **0 键**（只按该前缀逐键判，未碰 `spring:session:`）；`/opt/family-tree/logs/family-tree-error.log` **零新增**（mtime 仍 2026-12-10 07:55）；Prometheus `up{slot="blue"}=1` / `up{slot="green"}=0`、`/api/v1/alerts` 空；落槽**以线程名判**（空闲窗 `spring:session` 0 键既非证据也非反证）：首条 `http-nio-8091` 时刻 13:39:53，末 200 行 37×8091 / 2×8092。 ⚠️ **§10 的"每次发版改两处"本轮只兑现一半**：`?v=` 断言打在 js 资产（`api/core/portal/family-setup.js?v=20261201a`）上、本版 js 未动故未过期；**探针用户名仍 `__v102_sidecar_missing__` 未 bump**，且该电池**不含** `home.css?v=20261210a` 断言——本版新增资产由切流前后各一次的 ICP/`footer-icp` 直探补齐（数字见上）。补该断言列入未做事项。 ⚠️ **已知无害告警（本批不修）**：`nginx -t` 与 reload 打印 `conflicting server name "_" on 0.0.0.0:80, ignored`，**非本批引入**——`journalctl -u nginx` 自 2026-11-21 起累计 **92 次**，根因是发行版自带 `/etc/nginx/nginx.conf:37-40` 的 `listen 80; server_name _; root /usr/share/nginx/html` 块与本件 `default_server` 块同名；处置属主配置变更（与批 3 的 HSTS/安全头双发清理同批评估），**待点名授权**。 现网终态：blue `1/1` `v108-local` 在任、green `0` `v107-local`＝回滚锚（两版同 V49 schema ⇒ §11.3 第 1/2 级阶梯有效，第 3 级仍未演练）；containerd `k8s.io` 的 `family-tree:*` **26** 条＝`app-base` + 25 个 `vN-local`（v85–v108、缺 `v100`），`/` 可用 **21G / 46%** 未触发 §11.4 prune。完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v108 段 |
| 2026-12-10 | `family-tree:v107-local` | HEAD `f2c18a1`（G34 文档批）之上的镜像产物＝代码批 `f1659d1`（3 个新主源类 + 34 个 DO 的 68 处 `fill` + `WebMvcConfig` 注册 + 4 个新测试类） | **否（本版零迁移 delta）**：jar 内 h2 49 + mysql 49、顶版 V49 == 现网 `schema_top=49`，不需 `repair`、不触发 §11.3 破坏性迁移禁令 | **发布时间=2026-12-10 08:05:56 CST（00:05:56 UTC）**；**§11.2 蓝绿零停机全流程**（绿槽起 v107 → 22 项旁路验收 OK → 六处 sed 切流 → 蓝槽缩 0），无停机窗口。用户可读内容＝登录态写入的 `creator` / `modifier` 由出厂 `sys` 改为当前账号 ID（G34 / ADR-008），**对外 wire 与 schema 不变**。
| 2026-12-09 | `family-tree:v106-local` | HEAD `4a63201`（反向件 + SOP/LOG 登记批，零 `src/main` 改动）之上的镜像产物＝代码批 `358a4df`（双侧 V49 + 9 个 DO 的 `deleted` 字段 + `PlatformInspectionMapper` 显式谓词 + `LogicDeletePersistenceTest` 4 例与 `LegacyLogicDeleteGuardTest` 第 4 例） | **是（本版携带破坏性迁移 V49）**：双侧各 49 支、顶版 V49；发版由在任绿槽缩 0 后**由蓝槽首次启动自动执行**，现网 `flyway_schema_history` 复测 `MAX=49 / rows=49 / success=49`、V49 行 `success=1` / `installed_on=2026-12-09 20:21:46` / description `enable logic delete on content tables`；首装即成功不需 `repair` | **发布时间=2026-12-09 20:22:41 CST / 12:22:41 UTC；发布内容=G16 逻辑删除启用批（V49）上线**：9 张内容表（`family_photo` / `family_photo_tag` / `family_forum_topic` / `family_forum_reply` / `family_message` / `notification` / `family_anniversary` / `family_event` / `family_memorial_message`）补 `is_deleted TINYINT UNSIGNED NOT NULL DEFAULT 0`，DO 字段 `deleted` 经全局 `logic-delete-field` 让该 9 张表的 `deleteById` / `delete(wrapper)` 由 DELETE 转 UPDATE 且查询自动追加 `is_deleted = 0`；`PlatformInspectionMapper.listAttachedOrphan` 两条 `@Select` 分支补显式谓词，故 RQ-04「有附件的孤儿照片」不再把软删行判成孤儿。**对外 wire 不变**（无 VO/JSON 键变更）。**因该批改变写路径语义，本版按 §6 停机换版执行＝§11.3 禁令的第二次实际触发**：停机 20:20:53–20:22:41 CST＝**1m48s**。发版前 20:18:34 现跑 `backup.sh` 产出 `backups/family_tree_native_20261209_201834.sql.gz`（86,019B / sha256 `d828bdba2bfe6d09…` / tables=35）与 `config-20261209_201834.tar.gz`（111,787B）。jar 140,608,585B / sha256 `4d7eba2ff3b1ccad…` **三点一致**（本机 target＝实例 `/data/family-tree/buildctx/app.jar`＝镜像内 `/app/app.jar`），内含 h2 49 + mysql 49 迁移且 V49 在列（19:57 重新生成）；§4c buildkit 链 manifest `sha256:7d7c255f3cde9331…` / config `sha256:2a7fcea5d3930213…` / 层数 2，config 四项（entrypoint / workingdir / exposedports / env 五项）与 v105 逐字相同、基座层数 1，配方 `Dockerfile` sha256 `5f00dcedd98b361b…` 与 v105 登记值等值（基座与配方未动）。 本机 `./mvnw -B test` **1167 用例 / 0 失败**（web 287 含 6 跳过、测试文件 123、`src/main` Java 541）+ 四模块覆盖率过阈（common `0.1612`/`0.15`、domain `0.5710`/`0.55`、infrastructure `0.4720`/`0.45`、application `0.8187`/`0.7574`）+ Checkstyle 6×`0 violations`（绑 `validate`，本轮 `test` 与 `package` 各跑一遍）+ `MigrationConventionTest` 4/0/0 + `LegacyLogicDeleteGuardTest` 4/0/0。 现网复测（20:23 CST，只读直连宿主原生 mysqld）：35 表、`family`=19、`account`=204、`operation_log` 1694→**1699**（窗口内业务与验收写入）、该 9 张表软删行（`is_deleted=1`）合计 **0**。旁路 8091 验收 `FT_SIDECAR_ACCEPTANCE_OK` rc=0、亲族哨兵 `mode=k3s base=http://127.0.0.1:8091` rc=0、本机 `:80` 的 `/`（首页含"家族记忆"）与三项端点全 200、`up{slot="blue"}=1` / `up{slot="green"}=0`、`/api/v1/alerts` 空、`session:write:*` 0 键、`spring:session:*` 1 键存活（切流未强制登出）、error.log 无真实 `ERROR` 级命中（`grep` 的 2 条命中是 `WARN … code=BIZ_ERROR 用户名或密码错误`，属验收与哨兵假凭据）。 **本版回滚锚＝休眠绿槽但需先复原数据层**：绿槽 `family-tree-app-green`（`v105-local`、`spec.replicas=0`）的 DO 无 `deleted` 字段，V49 后新落的软删行对它可见＝"已删内容复现"，**未先跑 [sql/V49-reverse-logic-delete-columns.sql](sql/V49-reverse-logic-delete-columns.sql)（sha256 `11ad6b144db659fb…`、**未经演练**、件内先附 9 条软删盘点）或恢复 20:18 备份前不得 `scale --replicas=1`**；仓库 `k8s/deployment-blue.yaml` 已同步为 `v106-local`（在任槽）、`deployment-green.yaml` 为 `v105-local`（休眠锚）。另测（20:46 CST 复跑 §11.4 的取证命令）：containerd `k8s.io` 内 `family-tree:*` tag **24** 条＝`app-base` + **23 个 `vN-local`**（v85–v106、缺 `v100`），镜像库总目 66 条；按 §11.4「永久保留 `app-base` + 在任槽 + 回滚锚」口径，可删候选 **21** 个，而 §11.4 的触发条件是**空间压力**（`/` 使用率 ≥80% 或可用 <6G）而非条数阈值，当前可用 **21G** 未触发，故 prune 属破坏性操作**本轮不执行、需点名授权**。⚠️ 本行原记的「命中 **11** 个（镜像总目 24 条），已超 §11.2 步骤 7 的『>2』阈值」三处失实（11 无法复现、24 是 tag 数而非总目、§11.2 无该阈值），订正同上。完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v106 |
| 2026-12-09 | `family-tree:v105-local` | HEAD `c514bcc`（代码 `c5d04da`＝G16 存量审计列对齐批：双侧 V48 + 34 个 DO 的 57 处 `@TableField` + `MigrationConventionTest` 第 4 例 + `MysqlPersistenceIntegrationTest` 第 6 例；前置 `2664046` 护栏批、`10d5e77` 阈值批） | **是（本版携带破坏性迁移 V48）**：双侧各 48 支、顶版 V48；现网 `flyway_schema_history` 复测 `MAX=48 / rows=48 / success=48`、V48 行 `success=1` / `installed_on=2026-12-09 15:39:27`；首装即成功故不需 `repair` | **发布时间=2026-12-09 15:40:22 CST / 07:40:22 UTC；发布内容=G16 存量半边批上线**：34 张存量表 `create_time`→`gmt_create`、23 张 `update_time`→`gmt_modified`（11 张纯追加表改为补 `gmt_modified` 并收紧 `NOT NULL DEFAULT CURRENT_TIMESTAMP`）、34 张补 `creator`/`modifier`（`NOT NULL DEFAULT 'sys'`，用户选定出厂值），`family`/`family_snapshot` 由既有领域列 `creator_id` 回填；`is_deleted` 刻意不在本批。**对外 wire 与业务行为不变**（DO 属性名保留 `createTime`/`updateTime`，靠 57 处 `@TableField` 映射列名；唯一 SQL 字面列名 `RoleMapper`:25 改为 `gmt_create AS create_time` 保 `map-underscore-to-camel-case` 自动映射）。 **因该批改名会击穿仍在写的旧槽，本版不走 §11 的蓝绿零停机互切，而按 §6 停机换版路线执行＝§11.3 破坏性迁移禁令的首次实际触发**：停机 15:38:21–15:40:22 CST＝**2m01s**。发版前 15:09:29 现跑 `backup.sh` 产出 `backups/family_tree_native_20261209_150929.sql.gz`（79,313B）与 `config-20261209_150929.tar.gz`（111,782B）。jar 140,604,433B / sha256 `babcf373f7c0daf1…` **三点一致**（本机 target＝实例 `/data/family-tree/buildctx/app.jar`＝镜像内 `app/app.jar`，15:51 CST 现算复验）；§4c buildkit 链 manifest `sha256:08f1e42312657cb3…` / config `sha256:9e35602a085ef0ef…` / 层数 2 / config `created=15:15:48 CST`，配方 `Dockerfile.app` sha256 `5f00dced…` 与 v104 登记值等值（基座与配方未动，本版对 §4c 链零 delta）。 本机 `./mvnw -B clean verify` **1162 用例 / 0 失败**（web 282 含 6 跳过、测试文件 122、`src/main` Java 541）+ 四模块覆盖率过**上调后**阈值（common `0.1612`/阈 `0.15`、domain `0.5710`/`0.55`、infrastructure `0.4720`/`0.45`、application `0.8187`/`0.7574`）+ Checkstyle 6×`0 violations` + `MigrationConventionTest` 4/0/0 + `LegacyLogicDeleteGuardTest` 3/0/0。 现网列侧复测（15:55 CST，只读直连宿主原生 mysqld）：35 表、`create_time=0` / `update_time=0` / `gmt_create=34` / `gmt_modified=34` / `creator=34` / `modifier=34` / `is_deleted=0`、四列齐备 **34/34**、`creator` 为 `NOT NULL DEFAULT 'sys'` **34/34**。写入落在改名后列的正证＝`operation_log` 1694→**1697** 且最新行 `gmt_create=15:40:28`。旁路 8092 **22 项 OK**、亲族哨兵 `rc=0`、入口本机 `:80` 与四项端点全 200、`up{slot="green"}=1` / `up{slot="blue"}=0`、`/api/v1/alerts` 空、`session:write:*` 0 键、error.log mtime 仍 2026-12-06 12:31。 **⚠ 本版回滚锚不是休眠槽**：蓝槽 `v104-local`（manifest `sha256:61fa431443bb…`、`spec.replicas=0`）与 V48 后 schema **不兼容**，未先执行 [sql/V48-reverse-audit-column-renames.sql](sql/V48-reverse-audit-column-renames.sql)（57 条 `RENAME COLUMN`、sha256 `7166d33e3313dfdd…`、**未经演练**）或恢复上述备份前**不得 `scale --replicas=1`**。另：本轮发现仓库与实例的 `k8s/deployment-green.yaml` 仍停在 `v103-local`（照旧 `apply` 即降级在任槽），仓库侧已同步为 `v105-local`，纪律补记 §11 清单入库条。完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v105 |
| 2026-12-08 | `family-tree:v104-local` | HEAD `1c4db6f`（代码 `ce5aefa` 无用 import + `bc5870b`/`bcefffa` yml 注释与 Dockerfile TZ + `be6696b` G11 残余批，文档批若干） | 否（`d9a4fa3..HEAD` 迁移目录 delta = 0 文件；jar 内 h2 47 + mysql 47、顶版 V47 == 历史表顶 47、35 表） | **发布时间=2026-12-08 21:17:44 CST（13:17:44 UTC）**；发版链按 §4c buildkit 直写 `k8s.io`（103s、305.9 MiB、层数 2），jar sha256 `86eeadba…`（三点一致）；发版前 `backup.sh` 现跑（`family_tree_native_20261208_211221.sql.gz` / tables=35）；蓝槽 `scale` 起新版 → 旁路 22 项 OK → 六处 8092→8091 切流 → 绿槽 `scale 0` 作回滚锚；1157 用例全绿、Checkstyle 18 检查 × 6 模块 0 违规、四模块覆盖率过阈。**首次按 §17 批次 E 之后的纯 buildkit/containerd 链路发版**（docker 侧反证项已无对象）。详见 [RELEASE-LOG.md](RELEASE-LOG.md) v104 段 |
| 2026-12-06 | `family-tree:v103-local` | `d9a4fa3`（含功能 `e437ec3` G32/G33、门禁 `102feac` G17、整改批 `bff25b3`/`1027ca3`/`074ae3c`、文档 `d9a4fa3`） | 否（jar 内 MySQL 顶版 V47 == 历史表顶 47、`success=1`，迁移目录自 `ac7ea88` 起零变更） | **发布时间=2026-12-06 20:52:05 CST / 12:52:05 UTC；发布内容=上传图片未填标题时按文件名主干自动派生标题（超长夹到 100 字符、多段扩展名只剥末段），六类畸形请求由 500「系统内部错误」改判 400/415。** 本机 `./mvnw clean verify` **1151 用例**（0 失败，web 5 条 MySQL IT 默认跳过）+ 四模块覆盖率全过阈 + Checkstyle 17 检查 0 命中；`./mvnw -B -DskipTests clean package` → jar 140,597,091B / sha256 `f65928bc…` **三点一致**（本机 target＝实例 `/root/ft-build/app.jar`＝镜像内 `/app/app.jar` 掏检），`javap` 复核 `resolveTitle` 与 14 条 `@ExceptionHandler` 在字节码内（防旧 class 复用）。**§4c `FROM family-tree:app-base`**：镜像 `c199d42ddefb` 332MB、层数 2、Config 与 v102 逐字同；`docker save \| k3s ctr import`（containerd manifest `sha256:b027e8022469…`）。发版前备份 `backups/family_tree_20261206_204650.sql.gz`（78,847B / sha256 `4efbf60a…` / `gzip -t` 过 / 35 条 `CREATE TABLE` / 中文无乱码）。**发绿槽** apply 20:49:48（tag v102→v103，实例旧 manifest `/opt/family-tree/k8s/deployment-green.yaml.bak.pre-v103-20261206_204948`）→ 20:51:26 `Ready`（97s）；旁路验收 8092 → `FT_SIDECAR_ACCEPTANCE_OK`（22 项 OK、rc=0）。20:52:05 切流：备份 conf `/root/family-tree.conf.bak.pre-v103-20261206_205205` → sed 6 处 8091→8092（`old_left=0`/`new_cnt=6`）→ `nginx -t`+reload 零中断；入口本机与公网 `8.153.176.50` 的 `/`、`/login.html`、`/api/auth/config`、`/api/auth/status` 全 200；**切流强证据**：UTC 12:52:05 之后应用日志线程名 18/18=`http-nio-8092`、`8091` 0 条。蓝槽 `scale 0` 转休眠锚（docker+containerd 双在＝回滚锚）；哨兵 `mode=k3s base=http://127.0.0.1:8092` 四行 OK rc=0；**数据零变更**：切流前后读数逐字一致（35 表 / family 19 / account 204 / node 246 / member 211 / relation 236 / user_node 215 / flyway 47 行），仅 `operation_log` 1664→1665（哨兵假凭据 `LOGIN_FAIL`）；切流后 error.log `" ERROR "` **0 条**、`session:write:*` **0 键**；Prometheus `up{slot="green"}=1` / `{slot="blue"}=0`（休眠属预期）、`/api/v1/alerts` 空。会话侧 Redis `spring:session:*` 键数 0 属空闲窗口（TTL 30m），**不作端到端不掉线结论**。disk 17G/46%、avail 1,881MB。完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v103 |
| 2026-12-01 | `family-tree:v102-local` | `ac7ea88`（会话写闸门只读放行收紧 + 409 排队重试 + 写锁监控 + RG 电池） | 否（无新迁移，Flyway 顶版仍 47、35 表） | 19:08:45 CST（11:08:45 UTC）切绿槽 8092（nginx 六处 8091→8092，old_left=0/new_cnt=6，reload rc=0）；发版前备份 `backups/family_tree_20261201_190313.sql.gz`（78,655B / sha `4a6badde…` / 35 表）；jar `ea53c78a…`（140,533,299B）三点一致（镜像内用 `docker create`+`cp` 抽验，distroless 无 `sha256sum`）、镜像 `18071605e817` 332MB、containerd `13eb32046a11` 318.5MiB；`./mvnw clean package` **922 用例**（0 失败）；旁路验收 `sh /opt/family-tree/ft-sidecar-accept.sh 8092` → `FT_SIDECAR_ACCEPTANCE_OK`（含本版新增 `ungated-anonymous-write` 断言）；apply→rollout 91s；切流后 error.log 仍 11,567 行零新增、`http-nio-8092` 44 行、7 条请求 **409=0**、`session:write:*` **0 键**；哨兵 `mode=k3s base=http://127.0.0.1:8092` rc=0（缩 0 后复跑仍 rc=0）；本地空库 `rg_gate.py` 20/20 PASS、`lock_hits=10`、0 SKIP；蓝槽 `v101-local` scale 0 回滚锚；完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v102 |
| 2026-12-01 | `family-tree:v101-local` | `bbc5f20`（修复会话写锁在 Spring Session 包装外被判为换会话而泄漏） | 否（无新迁移，Flyway 顶版仍 47、V45–V47 checksum 未变、35 表） | P0 热修。08:01:38 CST（00:01:38 UTC）切蓝槽 8091（nginx 六处 8092→8091，old_left=0/new_cnt=6，reload rc=0）；发版前备份 `backup/pre-v101_20261201_075806.sql.gz`（78,567B / sha `ee2dc588…` / `GZ_OK`）；jar `e2a879bf…`（140,526,981B）三点一致、镜像 `f64524961c16` 层数 2、containerd `bdce40013880`；`./mvnw -o clean verify` **912 用例**（0 失败，含 `SessionWriteGateFilterTest` 12/12）；**反向证明**：还原修复后该测试类即 1 失败且失败签名与线上泄漏一致；线上实证切流前 Redis `session:write:85e43674-…` 剩余 TTL 95s、nginx 07:29:38–07:29:52 同一真实用户连续 8 次 HTTP 409（`PUT /api/family/switch/*`、`GET /api/auth/me`）即用户截图横幅；旁路验收 `sh /opt/family-tree/ft-sidecar-accept.sh 8091` → `FT_SIDECAR_ACCEPTANCE_OK`、18 项 OK；切流后 error.log 仍 11,567 行零新增、末 400 线程 45×`http-nio-8091`/0×`8092`、11 条请求 **409=0**、`session:write:*` 0 键；哨兵 `mode=k3s base=http://127.0.0.1:8091` rc=0；绿槽 `v100b-local` scale 0 回滚锚；完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v101 |
| 2026-11-30 | `family-tree:v100b-local` | `c4c1a33`（加固成员鉴权、并发控制与发布验证）+ `2e8d8ec`（补 405 语义并重打绿槽镜像） | 否（新增 V45 `1232538567` / V46 `1766355062` / V47 `-2105906110` 均正常迁移 `success=1`，V44/V43 checksum 未变） | 22:04:38 CST 切绿槽 8092（nginx 六处 8091→8092，old_left=0/new_cnt=6，切流耗时 1s 零中断）；发版前备份 `backups/family_tree_20261130_195736.sql.gz`（78,029B / sha `ab9d6554…`）；jar `949fc3ac…`（140,526,856B）三点一致、镜像 `42430194b930` 332,269,613B/层数 2、containerd `0e0ecc9fa9f2`；`./mvnw -B clean verify` **910 用例**（0 失败，web 5 条 MySQL IT 默认跳过、本地 Docker 单跑 5/5）；旁路验收用入库脚本 `sh /opt/family-tree/ft-sidecar-accept.sh 8092` → `FT_SIDECAR_ACCEPTANCE_OK`、18 项 OK；**首轮两处 FAIL 均为断言口径错而非应用缺陷**：`/actuator/prometheus` 匿名 403（v99 是 HTTP 200 包裹 `code:500` 并打 52 条堆栈）与登录失败 HTTP 400（v100 统一语义）；首轮真实缺陷 `GET /api/auth/my-node` 500 由缺 405 映射引起，修复后重打 `v100b`；哨兵 `mode=k3s base=http://127.0.0.1:8092` rc=0；切流窗口 error.log 零新增、`http-nio-8092` 0 条；公网 IP 侧 `GET /api/auth/my-node`=405 + `{"code":405,…}` 为新槽强证据、`/actuator/prometheus` 403；读数 35 表、`family/account/node/member/link/user_node/relation` = `19/204/246/211/30/215/236`、`uk_*` 16 个；蓝槽 `v99-local` scale 0 回滚锚；完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v100 |
| 2026-11-29 | `family-tree:v99-local` | `cc46ffa`（菜单置顶并移除添加始祖） | 否（新增 V44 正常迁移，V43 checksum `1436372546` 未变） | 20:09:57 CST 蓝槽 8091 同槽 Recreate Ready（停机 98s）；V44 含破坏性配置删除，按 §11.3 禁止蓝绿重叠；792 用例、哨兵/公网/日志验收通过；22 菜单/5 角色/64 授权、`ADD_ROOT` 清零，35 表；nginx 保持 8091 六处引用；绿槽 `v97-local` replicas=0 回滚锚，v98 镜像保留；完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v99 |
| 2026-11-29 | `family-tree:v98-local` | `6f2b248`（菜单 RBAC 下发与动态渲染） | 否（新增 V43 正常迁移，V42 checksum 未变） | 11:29:37 CST 切蓝槽 8091；792 用例、旁路/哨兵/公网验收通过；V43 写入 23 菜单/5 角色/66 授权，35 表；绿槽 `v97-local` replicas=0 回滚锚；完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v98 |
| 2026-11-29 | `family-tree:v97-local` | `1797007`（功能）+ `e830871`（V42 字典） | 否（新增 V42 正常迁移，V41 checksum 未变） | 08:44:11 CST 切绿槽 8092；752 用例、旁路/哨兵/公网验收通过；V42 写入 5 个角色，33 表；蓝槽 `v96b-local` replicas=0 回滚锚；完整摘要见 [`RELEASE-LOG.md`](RELEASE-LOG.md) v97 |
| 2026-11-21 | `family-tree:v71-local` | 初次落地（`docker save` 上传，不走 ghcr） | — | profile `mysql`，命名卷 |
| 2026-11-22 | `family-tree:v73-local` | HEAD `02b5b5c` + 工作区脏（含 V7 修复、`application-ecs.yml`/`application-h2.yml`、跨家族关联监听）；本机 `./mvnw -B test` 607 用例全绿后打包 | 是（V7 `-781586466` → `465406669`，走了第 5 节 SQL 兜底） | 基座镜像拉不动，用 4b 路线二换 jar 层；顺带装上网桥自愈 guard + 哨兵 |
| 2026-11-22 | `family-tree:v74-local` | 同 v73 工作树 + 亲族口径改造（`AffinityFamilyDomainService` 统一出身家族）；本机全量单测绿；4b 路线二换 jar 层（基座继承 v73-local） | 否（实例 V7 已是 `465406669`，历史表未动） | k8s prod 蓝绿先发同名镜像，再走本 SOP 切 ECS；17:03 停 app → 17:03:56 `200 OK`（约 48s）；哨兵四行 OK、读数与 v73 基线一致；两侧库同批补订正数据（同人链 5 条 + 母边 3 条，见 §9 附注） |
| 2026-11-22 | `family-tree:v75-local` | 全库亲族误显修复：父族行仅在有族内父边或链接回指证据时显示；入嫁方节点本族改以其妻族/夫族行显示（`AffinityFamilyDomainService` 2026-11-22 修订）；4b 路线二换 jar 层（基座继承 v74-local，jar sha `5328a640…`） | 否（本版无迁移内容变化，V7 仍 `465406669`） | k8s 先发蓝槽接流、绿槽 v74 休眠留回滚；ECS 18:22:59 停 app → 18:23:47 `200 OK`（约 48s）、哨兵四行 OK、读数 29 表/9 族/166 账号/7 链；两库同批手工补蒙永成同人链 `1:10↔40:316`（BLOOD、source=2、confirmed_by=1；k8s id=9 / ECS id=10，见 §9 附注） |
| 2026-11-22 | `family-tree:v76-local` | 母族证据化 v76b：母亲为本族亲生女（族内父边证据）时本族以其子女母族显示；4b 换 jar 层（基座继承 v75-local） | 否（无迁移变化） | k8s 绿槽在任、蓝槽 v75 休眠回滚锚；ECS 同镜像切流（回滚锚 v75-local）。首轮 jar 因未 `clean` 复用旧 class 被哨兵暴露，重打后二次发版 |
| 2026-11-24 | `family-tree:v77-local` | HEAD `2e2f74f` + 未提交短信认证批次（dypns 发码/短信登录/注册验证码，`ALIYUN_SMS_ENABLED` 默认 false，生产未启用）；本机 `./mvnw -B clean package` 全量单测绿；4b 换 jar 层（基座继承 v76-local，jar sha `04613e14…` 四处一致） | 否（迁移目录未动，最高 V40，历史表顶 `40`） | 上传仅 jar（避 save 761MB）；`.env` FT_IMAGE 切 `v77-local`，回滚锚 v76-local 镜像在实例保留；哨兵四行 OK rc=0；读数 29 表/9 族/167 账号/flyway 顶 40，最新家族名 UTF-8 正常（罗氏/胡氏/李氏）；公网 `/login.html` 200、实例内 nginx80=200、`/actuator/health` 外部 403（预期，仅本机 200）；启动后日志 `ERROR` 级 0 条（判定用 `grep " ERROR "` 匹配级别列，直接 `grep ERROR` 会被 `BIZ_ERROR` 业务文案污染）；login 页短信表单元素与 `login.js?v=20261123` 已出。仓库版 compose/.env.example 未上传（§0 空库陷阱） |
| 2026-11-24 | `family-tree:v78-local` | HEAD `2e2f74f` + 工作区（v77 全部内容 + 公开开关端点 `GET /api/auth/config`、注册页手机号/验证码按开关转必填、密码登录框手机号自动带入短信登录，`login.js?v=20261124b`）；本机 `./mvnw -B clean package` 全量单测绿；4b 换 jar 层（基座继承 v77-local，jar sha `c5cbe5eb…` 本地/实例/镜像内/运行容器四处一致） | 否（无迁移变化，历史表顶 `40`） | 发版前备份 `/opt/family-tree/backup/family_tree-pre-v78-20261124-082327.sql`（381K，backup 目录本次首建；容器名是 `family-tree-mysql` 非 `ft-mysql`，mysqldump 无 `--skip-lock-wait` 选项）；`.env` FT_IMAGE 切 `v78-local`（sed 留 `.bak-pre-v78`），回滚锚 v77-local 保留；哨兵四行 OK rc=0；`/api/auth/config` 返回 `registerSmsVerify:true`（生产 `SMS_VERIFY_ENABLED` 开，注册页已按必填口径显示）；读数 29 表/9 族/167 账号、flyway 顶 40；实例 nginx80=200、公网根 200、`/login.html` 已带 `?v=20261124b`；启动后 ` ERROR ` 仅 2 条且均为公网扫描器打 `/webui/`、`/favicon.ico` 的静态资源噪音（对应门控项 #203 未知路径语义），应用侧无异常。仓库版 compose/.env.example 仍未上传（§0 空库陷阱） |
| 2026-11-24 | `family-tree:v79-local` | HEAD `2e2f74f` + 工作区（v78 全部内容 + AI 配置状态端点 `GET /api/ai/status`（`ai.llm.enabled && AI_API_KEY 非空` 才 configured，需登录）、main.js 初始化按状态隐藏 `#btn-ai` 机器人浮动按钮（查询失败维持现状），`main.js?v=20261124a`；新增 AiControllerTest 4 用例）；本机 `./mvnw -B clean package` 全量单测绿；实例上 4b 换 jar 层（基座继承 v78-local，jar sha `650a602a…` 本地/上传件/镜像内/运行容器四处一致） | 否（无迁移变化，历史表顶 `40`） | 发版前备份 `/opt/family-tree/backup/family_tree-pre-v79-20261124-085123.sql`（390K/29 表）；`.env` FT_IMAGE 切 `v79-local`（sed 留 `.bak-pre-v79`），回滚锚 v78-local 保留；08:52:23 停 app → 08:53:12 `200 OK`（约 49s）；哨兵四行 OK rc=0；读数 29 表/9 族/167 账号、flyway 顶 40、最新家族「罗氏家族」UTF-8 正常；`/api/ai/status` 未登录 401（公网与实例内一致，端点已注册且受登录保护）；实例 nginx80=200、公网根 200、`/index.html` 已带 `?v=20261124a`；v79 启动窗口 ` ERROR ` 0 条。生产未配 `AI_LLM_ENABLED/AI_API_KEY` → AI 未配置态，前端机器人按钮应隐藏。仓库版 compose/.env.example 仍未上传（§0 空库陷阱） |
| 2026-11-24 | `family-tree:v80-local` | HEAD `98018fe`（已 commit+push，发版前置项已按新约定收口：v77~v80 全部代码在库）——v79 全部内容 + 短信登录开关下发前端：`SmsCodeApplicationService.isSmsLoginEnabled` 读 `SMS_LOGIN_ENABLED`，公开端点 `/api/auth/config` 增 `smsLoginEnabled` 字段，`login.js` 拉取为 false 时隐藏「短信验证码登录」切换入口（字段缺失/拉取失败维持现状），`login.js?v=20261124c`；本机 `./mvnw -B clean package` 全量单测绿；实例上 4b 换 jar 层（基座继承 v79-local，jar sha `c39e9763…` 本地/上传件/镜像内/运行容器四处一致） | 否（无迁移变化，历史表顶 `40`） | 发版前备份 `/opt/family-tree/backup/family_tree-pre-v80-20261124-122717.sql`（390,497B/29 表）；`.env` FT_IMAGE 切 `v80-local`（sed 留 `.bak-pre-v80`），回滚锚 v79-local 保留；12:29:24 停 app → 12:30:13 `200 OK`（约 49s）；`/api/auth/config` 返回 `{smsLoginEnabled:true, registerSmsVerify:true}`；`/login.html` 已带 `?v=20261124c`；哨兵四行 OK rc=0；启动窗口 ` ERROR ` 0 条；实例 nginx80=200。生产两开关均开，短信登录入口保持显示。仓库版 compose/.env.example 仍未上传（§0 空库陷阱） |
| 2026-11-24 | `family-tree:v81-local` | HEAD `8395f3b`（commit+push 前置）——首登强制改密自助绑定手机号（`login.html` 改密表单增选填手机号，`login.js` 先 `PUT /api/auth/profile` 绑定、失败可改正/留空重试，再提交改密）+ 短信发码防连点（点击即禁用、限流类拒绝进 60s 冷却）；本机 `./mvnw clean package` 全量单测绿；jar sha `5652347a…` 本地/上传件/镜像内/运行容器四处一致 | 否（无迁移变化，历史表顶 `40`） | **路线三首战**：实例上 `docker build FROM family-tree:v74-baseexport`（不再链式继承上一版镜像，Config 继承 baseexport 正确、层数 2）；发版前备份 `/opt/family-tree/backup/family_tree-pre-v81-20261124-132756.sql`（478,869B）；`.env` FT_IMAGE 切 `v81-local`（留 `.bak-pre-v81`），回滚锚 v80-local；13:29:05 停 app → 13:29:53 `200 OK`（约 48s）；哨兵四行 OK rc=0；`/api/auth/config`=`{smsLoginEnabled:true, registerSmsVerify:true}`；读数 29 表/9 族/167 账号/flyway 40；`login.html` 已带 `?v=20261124d` 且 `change-phone` 字段已出（实例内与公网 IP 双侧）；启动窗口 `" ERROR "` 0 条（注：`family-tree.log` 为跨版本累计文件，整文件 grep 会得到历史计数，判级必须按启动窗口时间戳切片，时间为 UTC）；nginx80=200、公网根 200 |
| 2026-11-24 | `family-tree:v81-local`（k3s 蓝绿演练，同镜像） | 无新代码（HEAD 不变，`1d2ae02` 登记在途）；机制验证=§11 全流程首跑：绿槽 8092 在任 → 蓝槽 8091 旁路拉起（87s Ready）→ 旁路验收全绿 → nginx 切流 8092→8091（reload 零中断）→ 绿槽缩 0 → 绿槽唤回演练（rollout OK、8092 health UP、期间蓝槽持续 200）→ 复归休眠锚 | 否（同镜像无迁移变化） | 切流后入口复验：root80=200、config 双开关 true、`?v=20261124d`、公网 200；~~蓝槽 stdout `" ERROR "` 0 条~~（当日登记原文，**19:50 更正为假绿**：profile `mysql` 下 stdout 只有启动横幅，业务日志一条不在里面。改按 §9 末条口径读文件，实数 = 演练窗口 08:00–09:00 UTC 切片 `family-tree-error.log` **2 条**、当日（UTC）累计 **150 条**，`No static resource` 计数同为 150 → **扫描器未知路径噪音 100%，应用异常 0 条**）；内存 avail 切流后 ~1.8G；conf 备份 `.bak.pre-k3s-*`（8090 版）与 `.bak.pre-blue-*`（8092 版）两级回滚链完整。compose app 本次仍 Up（同日稍后退役，见下一行） |
| 2026-11-24 | （无新代码）compose app 退役 + 历史镜像清理 | HEAD 不变；实例侧动作：`docker stop family-tree-app`（容器保留、`Exited (143)`，镜像 tag 已是 `family-tree:v81-local`），在任应用改由 k3s 蓝槽 :8091 承载；mysql/redis 与命名卷不动（§0） | 否 | 清理前把历史 jar 归档 `/opt/family-tree/backup/jars-pre-retire-20261124/`（与 13:12 的 `jars-pre-prune-20261124/` 两份）。实例现存镜像仅 `family-tree:v81-local`（455MB；containerd 侧同 sha256 `c502bea6…`）+ `family-tree:v74-baseexport`（318MB）——**v79/v80 镜像已不在实例上**，上一行写的「回滚锚 v80-local」自此只等于归档 jar，回滚更早版本 = 取 jar 走路线三重建。**（2026-11-25 发 v82 时复核：`v74-baseexport` 也已不在实例上，`docker images` 只剩 `v81-local` 一个 tag，路线三的基座断链随之失效，见 §4c）** |

| 2026-11-25 | `family-tree:v82-local` | HEAD `c1517ef` + **工作区 21 个文件未 commit 就上生产**（注解式限流 `@RateLimit`+`RateLimiter`（Caffeine 本地窗口与 Redis 账本双写、判定取大）、`ClientIpResolver` 口径修正并被 `BaseController.getClientIp`/`CsrfFilter` 采用、`LoginAttemptService` Redis 容错、`application.yml` 新增 `spring.data.redis.timeout`/`connect-timeout=500ms`、web 模块引入 caffeine、新增 3 个测试类 24 用例）；本机 `./mvnw -B test` = **417（application）+ 95（web）全绿** | 否（本版未动迁移，jar 内 `db/migration/mysql` 顶版 V40 == 历史表顶 `40`、`success=1`） | **实例侧构建（§4c，本机 Docker daemon 没起）**：只传 jar（137,878,209B / sha256 `e896a563…`，本地＝实例 `/root/ft-build/app.jar`＝镜像内 `/app/app.jar` 三处一致）→ `FROM family-tree:v81-local` 换 jar 层，镜像 `b0ff143c…`、层数 2→3、Entrypoint/Env/WorkDir/Expose 与 v81 逐字同 → `docker save \| k3s ctr -n k8s.io images import -`（containerd `a30a9aed…`，567MiB）；绿槽 apply→rollout ~90s；20:48:04 备份 conf `.bak.pre-v82-20261125_204804` → sed 6 处 8091→8092（`left_8091=0`）→ `nginx -t` OK → reload 零中断；蓝槽 `scale 0` 转休眠锚（v81 镜像 docker+containerd 双在 = 回滚锚）；哨兵 `mode=k3s base=http://127.0.0.1:8092` 四行 OK rc=0；入口复验 root80=200、`/api/auth/config` 双开关 true、`login.html` 200（`login.js?v=20261124d` 未变，本版无前端改动）、公网 `8.153.176.50` 200；日志切片按 **UTC** `12:44` 之后 `" ERROR "` **0 条**（线程名 `http-nio-8092` 仅 6 行，全是本次探针）；**§7b 限流首上生产即实测**：同一 `X-Real-IP: 203.0.113.242` 连打 34 次全按窗口计，第 35 次 `429 + Retry-After: 39` + 体 `{"code":429,"message":"登录尝试过于频繁，请稍后再试"}`，Redis 侧 `rate:limit:auth-ip:203.0.113.242:29926847` 值 35、`ttl=117`；换 IP 立即恢复；`operation_log` 里本版真实 LOGIN 的 `ip_address` 仍是真实公网（117.154.99.118 / 223.104.121.31）→ 环回对端采信 `X-Real-IP` 的链在 nginx 后成立。**偏差记账**：① 代码当时未 commit（用户只点名"部署"），**已于 2026-11-25 补账：commit `4223351`（含本批 21 文件，本机 `./mvnw -B clean test` 六模块全绿复核）已 push，镜像 ↔ commit 复现闭环**；② §4b 留存的 `v74-baseexport` 已不在实例上（见 §10 更正），本版退回链式继承 `v81-local`；③ 切流「不掉线」这一项今晚量不到——最后一次真实 LOGIN 是 09:45 CST、会话 TTL 30m，`spring:session:*` 键数 0 属空闲而非丢会话，需用户浏览器实测（§7 末段那条人工验收）；④ 探针在 `operation_log` 留下 123 行 `LOGIN_FAIL`（`__probe__`/`__probe2`/`__probe3`，IP 为 TEST-NET 段）不清理，保留审计原样；短窗 `rate:limit:auth-ip:203.0.113.2*` 与 `login:attempt:__probe*` 已 DEL，长窗 `auth-ip-slow:*` 故意留着（删了等于把刚建立的 10 分钟额度放回去） |
| 2026-11-25 | `family-tree:v83-local` | HEAD `ba169c8`（发版自带 commit+push：`e0fa38b` 开关批次——`/api/auth/config` 下发 `registerEnabled`+login.js 注册入口显隐、send-code REGISTER 场景补断言 `REGISTER_ENABLED`、`/api/ai/status` 纳入三级生效链、GEDCOM 导入接节点配额断言（`login.js?v=20261125a`）；`ba169c8` 巡检扩容——数据巡检 12→23 项只读探测，新增 `findFinding` 3 参重载承载 `InspectionQuota`，SQL H2+MySQL 双方言实测） | 否（本版未动迁移，jar 内 `db/migration/mysql` 顶版 V40 == 历史表顶 `40`） | 发版前备份 `backups/family_tree_20261125_220719.sql.gz`（57K/29 表）；本机 `./mvnw -B clean package` 全绿，jar sha256 `7e4667b8…`（本地＝实例 `/root/ft-build/app.jar`＝镜像内 `/app/app.jar` 三处一致；jar 内 `InspectionCheckEnum` javap 23 常量，防旧 class 复用）；**§4c 实例侧构建**：`FROM family-tree:v82-local` 换 jar 层，镜像 `cbfadf0d…`、层数=上版+1 → `docker save \| k3s ctr -n k8s.io images import -`（containerd `99c8eb26…`，698.6MiB）；蓝槽 apply→rollout ~86s；旁路验收：health UP、config 三开关 `registerEnabled:true` 已下发、`login.js?v=20261125a`、读数 29 表/10 族/171 账号/flyway 顶 40、蓝槽启动窗口（UTC 14:10 后）error 日志 0 条；22:13 备份 conf `.bak.pre-v83-<ts>` → sed 6 处 8092→8091（`old_left=0`/`new_cnt=6`）→ `nginx -t`+reload 零中断；绿槽 `scale 0` 转休眠锚（v82 docker+containerd 双在＝回滚锚）；哨兵 `mode=k3s base=http://127.0.0.1:8091` 四行 OK rc=0；入口 root80=200、公网 200、两处 `?v=20261125a`；**切流不掉线实证**：登录用户会话轮询线程名 14:12:49 还是 `http-nio-8092`、14:13:00 起为 `http-nio-8091`，同一 redis 会话跨槽存活。巡检 23 项接口需平台管理员登录，curl 不可测，由单测+H2 实测覆盖。 |
| 2026-11-25 | `v84/v85/v86-local`（基座路线三轮连发演练，同 jar=在任 v83 `7e4667b8…`，无新代码） | 用户口令"处理完成之后连续给我部署ecs 3次 验证基座的问题"。**§4c 新路线 `FROM family-tree:app-base` 首三次实战**：R1 v84→绿槽 8092（22:28 切流）、R2 v85→蓝槽 8091（22:30）、R3 v86→绿槽 8092（22:31 末切）。每轮实测：build 0~3s（COPY 层命中缓存，三 tag 同镜像 ID `2fb7760bc751`）、`docker save \| k3s ctr import` 12~14s、apply→rollout ~86s、旁路验收四项（health UP/config 三开关/`?v=20261125a`/读数 29-10-171-40）全绿、nginx 6 处 sed+reload 零中断（conf 备份 `.bak.pre-r1/r2/r3-<ts>` 三份）、切流后线程名逐轮易主（14:27→`http-nio-8092`、14:30→`8091`、14:31→`8092`）、哨兵每轮 4×OK rc=0、公网三轮持续 200。体积恒定实证：三镜像均 **330MB**（=基座 192 + jar 层 138，不再 +138/版递增）；同 jar 时层复用，docker/containerd 侧三 tag 零增量。演练窗口 error 日志无新增（14 时段仅 2 条 `favicon.ico` No-static=在任 v83 窗口 #203 噪音，早于 R1） | 否（同 jar，flyway 顶 40 不变） | 终态：**绿槽 8092 `v86-local` 在任 \| 蓝槽 `v85-local` scale 0 休眠锚 \| `v84-local` 次级**（三者同镜像同 sha，回滚任一切换皆等价）；链式旧镜像 v81/v82/v83 保留未动（prune 仍需点名）；磁盘 20G/53%（较演练前 +1G=基座备份 63MB+jar 上传件 131MB+containerd 清单等，镜像层复用未涨）；内存 avail ~2.0G；compose mysql/redis Up 3d 未受影响。仓库清单 `deploy/ecs/k8s/deployment-{blue,green}.yaml` image tag 已同步（blue=v85/green=v86） |
| 2026-11-26 | （无新代码）历史镜像清理（用户点名"清除历史发布不用的镜像，保留最新版本即可"） | 删除 docker `v82-local`/`v83-local`/`v84-local` + containerd `v81~v84-local` 四标签，并 `k3s ctr content prune references` 回收孤儿 blob。**保留边界**：docker `app-base`（发版基座，路线依赖）、`v86-local`（在任）、`v85-local`（蓝槽休眠锚 manifest 引用，与 v86 同镜像零占用）、`v81-local`（仅因 Exited 急锚容器 `family-tree-app` 的父镜像而留——连它一起删需点名 rm 该容器） | 否 | 删前把镜像内 jar 抽档 `/opt/family-tree/backup/jars-pre-prune-20261126/`（v81 `5652347a…` / v82 `e896a563…` / v83 `7e4667b8…`，sha 与历次发版登记逐一吻合）→ 回滚更早版本=取档 jar 走 §4c `FROM app-base` 重建。清理后 disk 20G/52%（余 19G）、containerd 目录 1.2G；哨兵 4×OK rc=0、在任绿槽 health UP |
| 2026-11-26 | `family-tree:v87-local` | HEAD `c1323f2`（发版自带 commit+push）：导出开关旁路修复——`/api/auth/me` 家族块下发 `dataExportEnabled`/`gedcomImportEnabled`（三级生效链 isEnabled）、main.js 按开关隐藏 PDF/GEDCOM 导出与 GEDCOM 导入共 6 入口（工具栏+侧边栏，判定在角色显示之后）、modal-tools.js `exportGedcom` 改 fetch+content-type 判别（错误 JSON 不再存成假 .ged），`main.js`/`modal-tools.js` bump `?v=20261126a` | 否（本版未动迁移，jar 内顶版 V40 == 历史表顶 `40`、`success=1`） | 发版前备份 `backups/family_tree_20261126_202908.sql.gz`（60K/29 表）；本机 `./mvnw clean package` 全量单测绿，jar sha256 `49b2dddff897…` 三点一致（本机 target＝实例 `/root/ft-build/app.jar`＝镜像内 `/app/app.jar` 掏检）；**§4c `FROM family-tree:app-base`** 构建 `ebb64f52…` 330MB、history=基座 import 层+COPY jar 层；`docker save \| k3s ctr import`（containerd `6a329d40…`）。蓝槽 apply（tag v85→v87）→rollout ~87s；旁路验收 8091：health UP、config 三开关 true、login.html 200、index 两 js `?v=20261126a`、**下发资产内容实证**（modal-tools `application/json` 判别×1、main `dataExportEnabled`×2）、匿名 `/api/auth/me`=401；error.log 蓝槽启动窗口零新增（19:40 CST 前仅 #203 扫描器噪音）。20:32 备份 conf `.bak.pre-v87-<ts>` → sed 6 处 8092→8091（old_left=0/new_cnt=6）→ `nginx -t`+reload 零中断；绿槽 `scale 0` 转休眠锚（v86 docker+containerd 双在＝回滚锚）；哨兵 `mode=k3s base=http://127.0.0.1:8091` 四行 OK rc=0；入口 root80/login=200、在任 index `main.js?v=20261126a`、公网 200；**切流强证据**：12:33:01 UTC error.log `favicon.ico` 条目线程名=`http-nio-8091-exec-5`（新流量落蓝槽）。仓库 manifest blue tag 已同步 v87 |
| 2026-11-26 | `family-tree:v88-local` | HEAD `6527598`（发版自带 commit+push）：详情弹窗按钮列对齐——`.affinity-title .btn-sm` 右移 13px（= 行卡片 1px 边框 + 12px 内边距，标题行本身无边框/内边距），使「关联亲族」与 `.spouse-row`/`.affinity-row` 内的婚姻设置/解除关联/切换查看内容右缘齐平；index/admin/portal 三页 `style.css?v=20261126b`（`modal-node.js` 未改故未 bump） | 否（本版纯静态，jar 内顶版 V40 == 历史表顶 `40`） | 发版前备份 `backups/family_tree_20261126_210908.sql.gz`（gzip -t 过、29 表、中文无乱码）；`./mvnw -B test` 688 用例 0 失败 + `./mvnw -B clean package -DskipTests`（带 clean）→ jar 137,889,855B / sha256 `23027ae1…` **三点一致**（本机 target＝实例 `/root/ft-build/app.jar`＝镜像内 `/app/app.jar` 掏检）。**§4c `FROM family-tree:app-base`**：镜像 `8164049460f5` 330MB、`docker history` 层数=2（基座 import + COPY jar）、Config 与基座一致；`docker save \| k3s ctr import` 13s（containerd `b4fd8eed…`）。**发绿槽** apply（tag v86→v88，实例 `/opt/family-tree/k8s/deployment-green.yaml` 同步）→rollout 86s；旁路验收 8092：health UP、config 三开关 true、login.html 200、匿名 `/api/auth/me`=401，**三页均下发 `style.css?v=20261126b`** 且 `curl .../css/style.css` 尾部实证含 `margin-right: 13px`；绿槽启动窗口（13:13 UTC 之后）error.log ` ERROR ` 0 条。21:15 备份 conf `.bak.pre-v88-20261126-211507` → sed 6 处 8091→8092（old_left=0/new_cnt=6）→ `nginx -t`+reload 零中断；入口 root80/login/config=200、经 nginx 的 index 与 CSS 同为新版、公网 200；**切流强证据**：末 400 行线程名 7/7 = `http-nio-8092`（无 8091 残留）；蓝槽 `scale 0` 转休眠锚（v87 docker+containerd 双在＝回滚锚）；哨兵 `mode=k3s base=http://127.0.0.1:8092` 四行 OK rc=0；切流后读数 29 表/family 10/account 171 与预检逐字一致（注：`MAX(version)=9` 属 VARCHAR 字符串序假象，顶版仍 40）。内存 avail 2.0G、disk 21G/55%。仓库 manifest green tag 已同步 v88。**未做**：登录后真机点击流复核（本机登录需 Redis，Docker Desktop 保持关闭），仅静态资产下发与几何实测双重证据 |
| 2026-11-27 | `family-tree:v89-local` | HEAD `28c02a0`（平台管理员 A/B 图谱批次：A 治理型跨族图谱、B 单家族人物网络；跨族边颜色/异常样式修复；`admin-graph.js?v=20261126d`） | 否（本版未动迁移，jar 内顶版 V40 == 历史表顶 `40`、`success=1`） | **发布时间=2026-11-27 12:28:09 CST / 04:28:09 UTC；发布内容=平台管理员 A 治理型跨族图谱与 B 单家族人物网络上线，含跨族边颜色、异常虚线与筛选修复。** 本机 `./mvnw -B clean package` 全量 **708/708** 通过，jar 137,925,755B / sha256 `8f3e07d3…` 三点一致（本机 target＝实例 `/root/ft-build/app.jar`＝镜像内 `/app/app.jar`）；发版前备份 `backups/family_tree_20261127_110227.sql.gz`（60K/29 表/gzip 完整/中文正常）。**§4c `FROM family-tree:app-base`**：镜像 `14dcf6293da2` 330MB、history=2、Config 与基座一致；`docker save \| k3s ctr import`（containerd manifest `6f1d2043…`）。**发蓝槽** apply（tag v87→v89）→rollout ~86s；旁路验收 8091：health UP、config 三开关 true、admin.html 与 graph.js 版本 `20261126d`、TYPE_CODES/数值过滤/issues 虚线/姻亲颜色资产实证、匿名 overview/family/network 三端点均 401、读数 29 表/10 族/171 账号/flyway 顶 40、启动窗口 error 0。**04:28:09 UTC 切流**：备份 conf `.bak.pre-v89-20261127_042809` → sed 6 处 8092→8091（old_left=0/new_cnt=6）→ `nginx -t`+reload；入口 root80/login/config/graph.js 与公网 80 全 200。切流前 Redis 活跃会话 1、切流后仍 1（TTL 1791s）；末 80 行线程名 80/80=`http-nio-8091`（末 400 行为 8091=324、8092=76，旧槽停写后迅速归零）。绿槽 `scale 0` 转休眠锚（v88 docker+containerd 双在＝回滚锚）；哨兵 `mode=k3s base=http://127.0.0.1:8091` 四行 OK rc=0；切流后读数与基线逐字一致，内存 avail 2.0G、disk 21G/56%。**唯一 error**=04:28:09.855 切流瞬间探针在旧槽 8092 打到尚未下发的 `/js/ft/admin-graph.js` 产生 1 条 No-static-resource；同一探针随后经新槽返回 200 且内容核验通过，非应用异常。仓库 manifest blue tag 已同步 v89 |
| 2026-11-27 | `family-tree:v90-local` | HEAD `39d0f34`（新增公开邀请短链 `/s/{inviteCode}`；邀请链接与二维码统一短地址；旧长链接兼容；大小写规范化；未知码 404；`modal-family.js?v=20261127a`） | 否（本版未动迁移，jar 内顶版 V40 == 历史表顶 `40`、`success=1`） | **发布时间=2026-11-27 21:48:33 CST / 13:48:33 UTC；发布内容=邀请码短链接服务上线。** 本机 `./mvnw clean package` 全量 **711/711** 通过，短链专项 13 个用例通过，jar sha256 `ac856138…` 三点一致（本机 target＝实例 `/root/ft-build/app.jar`＝镜像内 `/app/app.jar`）。发版前备份 `backups/family_tree_20261127_214242.sql.gz`（gzip 完整、29 表、中文正常，sha256 `2ec9e57c…`）。**§4c `FROM family-tree:app-base`**：镜像 `3a140de5f7eb` 330MB、history=2、镜像内 jar 摘要一致；`docker save \| k3s ctr import`（containerd manifest `6a39513a…`）。**发绿槽** apply（tag v88→v90）→rollout 87s；旁路验收 8092：health UP、config 200、login 200、`modal-family.js?v=20261127a`、有效码/大小写变体 302 且 `Location=/login.html?invite=665AYXS6`、未知码 404、旧长链 200、读数 29 表/10 族/181 账号/flyway 顶 40。**13:48:33 UTC 切流**：备份 conf `.bak.pre-v90-20261127_214833` → sed 6 处 8091→8092（old_left=0/new_cnt=6）→ `nginx -t`+reload；入口 root80/login/config/短链与公网 80 全通过，公网短链最终到达 `https://msjzp.xyz/login.html?invite=665AYXS6`。切流前 Redis 活跃会话 2、切流后仍 2（TTL 1799s/1732s）；切流后 42 条应用日志均为 `http-nio-8092`，无 8091 残留。蓝槽 `scale 0` 转休眠锚（v89 docker+containerd 双在＝回滚锚）；哨兵 `mode=k3s base=http://127.0.0.1:8092` 四行 OK rc=0；切流后 error.log 新增 0 条。仓库 manifest green tag 已同步 v90 |
| 2026-11-28 | `family-tree:v94-local` | 未提交工作区，HEAD `853795d`；新增公开 Home、匿名/已登录根路由分流、登录页返回首页、注册开关与邀请码入口；本机 `./mvnw -B clean package` 747 用例全绿 | 否（无新增迁移，Flyway V41 `success=1`） | **发布时间=2026-11-28 17:33:16 CST / 09:33:16 UTC；发布内容=公开 Home 与会话感知根路由上线。** jar SHA256 `8d0fe214…` 本地/实例/镜像内一致；发版前备份 `backups/family_tree_20261128_172114.sql.gz`。`FROM family-tree:app-base` 镜像 `c050a3f7…`、containerd manifest `c681e9a8…`。绿槽 8092 apply Ready 后旁路验收通过；nginx 六处 8091→8092，备份 `.bak.pre-v94-20261128_173316`；蓝槽 v93 缩容 0 为回滚锚。哨兵 rc=0；公网 IP 根/Home/登录/config 通过，匿名受保护端点 401；读数 32 表/19 族/205 账号/Flyway V41 success。切流前后 Redis 活跃会话均 0，不作会话连续性结论。绿槽仅有 favicon 静态资源噪音 1 条，切流瞬间旧蓝槽 home.html 静态资源噪音 1 条。生产浏览器视觉验收被 `ERR_BLOCKED_BY_CLIENT` 阻断；本批未 commit/push，详见 `RELEASE-LOG.md` v94 |
| 2026-11-28 | `family-tree:v95-local` | 发布时为未提交工作区，HEAD `853795d`（v91~v94 未提交基线 + 本批）；发布后补提交 `f0ccb6a` + 登记 `e07b1d6` 已 push；登录态可进 Home（`GET /home` 固定进公开页，不再按会话分流）、新增不建会话也不轮换 CSRF 的 `GET /api/auth/status`、`PUBLIC_API_PATHS` 纳入该端点、导航文案「产品首页」统一为「首页」并在 index 下拉/抽屉、portal、admin 补齐首页入口、五页 `style.css?v=20261128d`；本机 `./mvnw -B clean package` **752** 用例全绿 | 否（无新增迁移，jar 内 MySQL 顶版 V41 == 历史表顶 `41`、`success=1`） | **发布时间=2026-11-28 18:08:37 CST / 10:08:37 UTC；发布内容=登录态 Home 与「首页」导航统一。** jar SHA256 `56ec457a…` 本地/实例/镜像内三点一致，`javap` 复核 `publicHome`/`authStatus` 在字节码内；发版前备份 `backups/family_tree_20261128_180031.sql.gz`（74,848B/32 表/gzip 完整/中文正常）。`FROM family-tree:app-base` 镜像 `be3ba6fa83e1` 330MB、层数 2、containerd manifest `d6eb71ba…`。蓝槽 8091 apply→rollout 86s，旁路验收：health 200、config 三开关 true、匿名 `/home` 200、`/api/auth/status` 回 `loggedIn:false`、index/admin/portal/login 四页 `产品首页` 0 处且含 `href="/home"`、四个匿名受保护端点 401、蓝槽启动窗口 `" ERROR "` 0 条。nginx 六处 8092→8091（old_left=0/new_cnt=6），备份 `.bak.pre-v95-20261128_180837`→`nginx -t`+reload 零中断；绿槽 v94 缩 0 为回滚锚。入口本机与公网 IP 双侧 `/ /home /index.html /login.html /admin.html /portal.html` 全 200、CSS 已是 `20261128d`（v94 只能出 `20261128b`＝新流量落蓝槽）。哨兵 `mode=k3s base=http://127.0.0.1:8091` 四行 OK rc=0；读数 32 表/19 族/205 账号/Flyway 41 与预检逐字一致；切流后 `" ERROR "` 0 条；内存 avail 2.0G、disk 64%。**会话连续性**：切流前后 Redis 活跃会话均为 1、同一键摘要 `5466dff3…`（TTL 119s→94s 自然递减＝空闲未续期），只证数据跨槽存活，不作端到端不掉线结论。发布后按用户口令「push」补提交：功能 `f0ccb6a` + 登记 `e07b1d6` 已 push `origin/main`，v95 镜像自此可由 commit 复现，详见 `RELEASE-LOG.md` v95 |
| 2026-11-28 | `family-tree:v96b-local` | 发布时为未提交工作区，HEAD `3c4c509`；发布后补提交：功能 `fd6fd88` + 登记 commit，均已 push。内容=**退出登录落地页改为公开 Home**：`js/ft/api.js` 新增 `logout()`（`LOGOUT_TARGET='/home'`、`LOGOUT_NAV_TIMEOUT=1500`、带 CSRF 头 + `keepalive` 的 `POST /api/auth/logout`，落定或超时后单次导航）并在 `main.js` 两处 + `admin.js` 一处调用；`api.js?v=20261128c`/`main.js?v=20261128a`/`admin.js?v=20261128c`。**「删掉 `FT.api` 透传层」按实测推翻**：全站 137 处调用/21 文件且各 js 独立 IIFE，删层即全站 `api is not defined`，故仅把登出收进 `api.js`。本机 `./mvnw -B clean package` 全量 **752** 用例绿；§4c `FROM family-tree:app-base`（Config 与基座逐字同、层数 2、jar 内 `LOGOUT_NAV_TIMEOUT`×2） | 否（jar 内 MySQL 顶版 V41 == 历史表顶 `41`、41 条 `success=1`，V7 校验和与 v95 一致） | **发布时间=2026-11-28 22:03:17 CST / 14:03:17 UTC**。jar SHA256 `5900f30e…`（138,013,355B）本地/实例/镜像内三点一致；镜像 `1ff25d28fcd4` 330MB、containerd `sha256:de9d2a94…`（316.1MiB）。发版前备份 `backups/family_tree_20261128_212631.sql.gz`（74,987B / sha `849a1ce0…` / `gzip -t` 过）。蓝槽 apply 22:00:25 → rollout 22:01:56（~91s）；旁路验收 8091 全绿（health/config 三开关/`/home`/蓝槽窗口 `Session was invalidated` 0 条）。切流：备份 `/root/family-tree.conf.bak.v96.20261128_220314` → sed 6 处 8092→8091（old=0/new=6）→ `nginx -t`+reload 零中断；入口本机与公网 IP 双侧 `/ /home /login.html /api/auth/config /api/auth/status` 全 200、两侧 `api.js?v=20261128c` 均含 `LOGOUT_NAV_TIMEOUT`（v95 只能出 `20261128a`）。**切流强证据**：UTC 14 时段日志线程名 52/52=`http-nio-8091`。绿槽 `v95-local` scale 0 转休眠锚（回滚锚 docker `be3ba6fa83e1`）；哨兵 `mode=k3s base=http://127.0.0.1:8091` 四行 OK rc=0；读数 32 表/19 族/205 账号/Flyway 41 与 v95 逐字一致；UTC 14 时段 error 0 条（13 时段 118 条全为扫描器 `NoResourceFoundException`，门控项 #203）。会话：切流后活跃会话 1 个、TTL 776s（最后访问 ≈21:46 CST 早于切流）＝数据跨槽存活，不作端到端不掉线结论。资源 disk 15G/39%（系统盘已扩到 40G）、avail 2,025MB。**公网复验走 ECS 公网 IP**（本机 cloudflared quick tunnel 自 11-23 起未运行）；详见 `RELEASE-LOG.md` v96 |

> **v74 数据订正附注（蒙斌/胡兰亲族案例，两库同口径）**：`family_node_link` 补 `1:54↔39:296`（手工链，ECS 缺）、`1:12↔40:305`、`1:21↔39:298`、`1:21↔40:328`、`1:56↔39:304`（`link_type=1`，`source=1 ACCOUNT`，ECS 首条为 `source=2/confirmed_by=1`）；`family_relation` 补 family 1 母边 `12→20`、`12→21`、`54→56`（`relation_type=1`，`user_id=1`）。回滚镜像不回滚这份数据（多行数据新代码不依赖旧行为，旧代码读到也只是多显示亲族行，不报错）。

v73 一层的实测数（下次发版拿它当对照，别看旧文档里的数）：

- 停机窗口：15:47 停 app → 16:00:03 `app 200 OK`，**约 13 分钟**，其中 11 分钟卡在 flyway 镜像拉取（应用本身 40.4s 起来）
- 切换前后业务读数一字不差：`29 表 / family 9 / account 166 / max(family.id)=40 / 最新家族「罗氏家族」`；`is_widowed tinyint(1) default 0` 在位
- `ft-sentinel.sh` 四行全 OK、`rc=0`（mysql/redis TCP 通、health 200、假凭据登录 2s 返回）；`http://8.153.176.50/` 200、`/login.html` 200、实例内 443 自测 200（**2026-12-10 批 2 起该 IP 的 80 端口返回 301 到 `https://msjzp.xyz/`，本行为改前历史读数**，见 §10 的该件行）
- 日志文件里 15:55 之后 ERROR = 0；redis `dbsize=1`（只有哨兵留下的 `login:attempt:__sentinel__`，说明事故期间 + TTL 30m 后旧会话本就已过期，不是这次重启弄丢的）
- 应用日志时间戳是 **UTC**（`07:59:56` = CST 15:59:56），比对停机窗口时别按本地时间读
- **日志只在宿主文件里，两个面的「容器日志」都不能当验收**：profile 仍是 `mysql` → logback 只挂文件 appender（`ecs` profile 才挂 CONSOLE）。compose 形态 `docker logs family-tree-app` 是空的；**k3s 形态更坏——`k3s kubectl logs` 不是空而是有内容**（Spring 启动横幅 + 一条 logback 内部 WARN），看着像有日志，实则运行期一条业务日志都不在里面，`grep -c " ERROR "` 恒为 0 = 假绿。验收口径统一为读文件：`/opt/family-tree/logs/family-tree.log`（全级别）与 `family-tree-error.log`（仅 ERROR），按日切成 `*.YYYY-MM-DD.log`；蓝绿两槽共用同一 hostPath（清单 `volumeMounts: logs=/app/logs` ↔ `hostPath: /opt/family-tree/logs`），谁在任谁写，线程名 `http-nio-809x-exec-*` 可反查是哪个槽。

> 脏工作区构建出来的镜像**不可从任何 commit 复现**。要么发版前先 commit，要么在第 4 步把 `git status --porcelain` 一并存档；本表只记事实，不代表认可长期跳版本发布。

## 10. 实例上这些东西的来历

| 路径 | 作用 |
|---|---|
| `/opt/family-tree/ft-sentinel.sh` | 第 3/6/7 步的验收脚本 |
| `/opt/family-tree/ft-sidecar-accept.sh` | 空闲槽切流前的旁路验收电池（**26 项 OK 断言**，参数为槽口 8091/8092；机判口径 `grep -cE '^ *check_'` 含两个函数定义行：2026-12-06 复测 = 19 个 `check_status` + 3 个 `check_method`＝22 项，2026-12-22 随 v109 增 1 个 `check_status`（`/js/ft/birth-calendar.js?v=20261222a`）后为 20 个 `check_status` + 3 个 `check_method`＝23 项，**2026-12-23 随 v110 再增 3 个 `check_status`（`/css/style.css?v=20261223a`、`/js/ft/modal-node.js?v=20261223a`、`/js/ft/modal-birthday.js?v=20261223a`）后为 23 个 `check_status` + 3 个 `check_method`＝26 项**，本轮复测同值），源头见下表 `ops/ft-sidecar-accept.sh` |
| `/usr/local/sbin/ft-firewall-guard.sh` | 网桥 → trusted 的幂等重绑。**2026-12-07 15:14:36 随批次 E 改名退役**（`ft-firewall-guard.sh.retired-s17e-20261207_151436`）：dockerd 与三个网桥已删，该故障族不复存在，见 §3 顶部横幅与 §16.7 批次 E 闭环记录第 6 项 |
| `/etc/systemd/system/ft-firewall-guard.{service,timer}` | 开机 60s + 每 5min 兜底（面板重启 firewalld 会自己长回来）。**同批随批次 E 改名退役**（各加 `.retired-s17e-20261207_151436`），实测 `is-active` / `is-enabled` = `inactive`、`systemctl list-timers` 已无该条 |
| `/etc/systemd/system/ft-boot-recover.service` | 开机自愈：补数据盘 bind → 清陈旧 trusted 绑定 → 拉起数据面 → 确认在任应用槽 health（见 §12、§13）。**2026-12-07 14:11:36 CST 批次 D 起实例版 = 仓库版**（`c2744d9d09237b5a`）：四级形态为「守原生 datadir → 起宿主 `mysqld`/`redis`（失败即中止）→ 锚点 best-effort → 确认在任应用槽」，且不再因 docker 缺席而整体中止；unit 侧同步删掉 `Wants=docker.service`。换装取证与首轮失败见 §16.7 批次 D 闭环记录，台账另见 §16.1 |
| `/usr/local/sbin/ft-boot-recover.sh` | 上面那个 unit 的执行体，日志 `/opt/family-tree/logs/ft-boot-recover.log`，可手动重跑（幂等）——⚠️ 该 unit 是 `Type=oneshot`+`RemainAfterExit`，`systemctl start` 是静默 no-op，须用 `restart` 并读 `ExecMainStatus`（见 §12.3） |
| `/etc/firewalld/zones/trusted.xml` | `--permanent` 落盘的网桥名。**2026-11-28 实测它才是重启不自恢的根因**（陈旧名撞上同名新网桥 → ZONE_CONFLICT），现由 `ft-boot-recover.sh` 每次开机剪掉指向已死网络的条目 |
| `/opt/family-tree/RELEASE-SOP.md` | 本文件的实例侧副本（systemd unit 的 `Docs:` 指这儿）。真源 = [`deploy/ecs/RELEASE-SOP.md`](RELEASE-SOP.md)；**托管方式为"仓库改动即重传 + 现算 hash 复验"，无自动同步**（不在 `ecs-setup.sh` 的拷贝清单里）。**本文件自身的 hash 不在本行登记**——写这行就是对本文件的改动，属 §16.8 同一自指陷阱（此前本行钉过 `a40795419be08d82`、`aa2ae2eff853a5c8` 两个"等值"值，两者都随后续编辑当场失真，是这条规则的反面教材）。现行做法：每轮重装后的 SOP 现算值登记在 [RELEASE-LOG.md](RELEASE-LOG.md) 同日批的「实例侧文档副本」行（LOG 不钉自身 hash，SOP 不钉自身 hash，两侧互不自我引用），复验一律现算并与 `git show HEAD:<path>` 逐字节比对 |
| `/opt/family-tree/RELEASE-LOG.md` | 2026-11-27 起的独立发版台账，每次发版追加记录并重传。真源 = [`deploy/ecs/RELEASE-LOG.md`](RELEASE-LOG.md)；随本文件同轮重传（12-08 当日 SOP 每次重装均一并覆盖，最近一轮旧件 `.bak.pre-docsync<N>-<ts>`，时刻见 LOG），**该件的 hash 与字节数均不在本表登记**——本表任何一行被编辑都会同时改写本文件与（对 LOG 而言）该件自身，登记即自指失效，属 §16.8 同一限制；复验只比实例件与 `git show HEAD:deploy/ecs/RELEASE-LOG.md` 的逐字节等值 |
| `/opt/family-tree/README.md` | 实例速览（入口/端口/数据面形态）。真源 = [`deploy/ecs/README.md`](README.md)，**不是仓库根同名件**（根 README 是另一份、不参与本托管）。此前该副本既无落位记录也无同步机制，实测分叉为 2026-11-28 21:08 快照（185 行 / 19,207B，无顶部横幅）；**2026-12-08 11:07:22 重装对齐**，三向等值 `bd25c00c2cb9b2d3`（25,756B / 193 行）；同日 SOP 副本的后续三轮重装**均未涉及该件**（内容未变，末轮现算复测仍 `bd25c00c2cb9b2d3`）。**V49 批后已再次失效并重传**：该件 :148 / :161 两段随 V49 改写（迁移数 48 → 49 与"仓库/生产顶版分叉"口径），现算 `bba7402d959076a9…` / 26,705B，实例副本 20:20 CST 起等值；`k8s/deployment-green.yaml`（tag `v103-local` → `v105-local`）现算 `54c67e0c09d6142c…` / 1,750B，实例 `/opt/family-tree/k8s/` 副本同刻等值。**v106 文档批再次改写本件**：`deploy/ecs/README.md` :148 的「生产顶版仍 V48 / 待停机窗口」口径作废（两侧同为 V49、生产侧已随 v106 执行），本批工作树现算 `defeecc46c49e05c…` / 26,827B（`HEAD` `4a63201` 仍 `bba7402d959076a9…` / 26,705B）；同时 `k8s/deployment-blue.yaml` 按 §11 清单纪律第 3 次兑现——20:36 实测仓库与实例副本逐字节等值（`17ed30d616d3db9e…` / 1,746B）却停在 `v104-local`，而 live blue 已是 `v106-local`，**照该文件 `apply` 会把在任槽降级两版且在 V49 后按已删列名报错**，故仓库侧订正为 `v106-local`（现算 `16d86b45a98eca10…` / 1,746B）。本批提交后五件（SOP / LOG / README / 两份 manifest）同轮重装实例，旧件留档 `.bak.pre-docsync5-<ts>`，逐件 `cmp` 与 `git show HEAD:<path>` 对照后在本行末追加「重装时刻 + 现算」一句作为等值真源——该追加只改 SOP 自身，不触及 README / 两份 manifest 已登记的 hash，故不会再制造失配。 **重装留痕（2026-12-09 20:42:58 CST，实例本地时钟）**：五件按上述顺序重装，旧件留档 `.bak.pre-docsync5-20261209_204258`（实测 5 个），逐件 `cmp` 全为 `BYTE_EQUAL`；本行所在件随后于 **20:43:38** 再重装一轮（旧件 `.bak.pre-docsync6-20261209_204338`），⚠️ 该「代数」后缀在 12-08 已用过（现存 `*.bak.pre-docsync5-20261208_*` 2 个、`*.bak.pre-docsync6-20261208_*` 3 个），故留档计数**必须带完整时刻**，只按代数统计会重复计入历史轮次；实例现算 LOG `50cf9f85bdca49f2` / 272,006B、README `defeecc46c49e05c` / 26,827B、`k8s/deployment-blue.yaml` `16d86b45a98eca10` / 1,746B、`k8s/deployment-green.yaml` `54c67e0c09d6142c` / 1,750B，四值与本机 `shasum -a 256` 及 `git show 9acd6b5:<path>` 三方同值。**SOP 自身的现算值不记在本行**（同上面两行的自指规则，本行刚被编辑即失效）；本轮 SOP 的等值证据是 `cmp /tmp/RELEASE-SOP.md.docsync5 /opt/family-tree/RELEASE-SOP.md` 无差异。同轮实测 live：`family-tree-app-blue` `replicas=1` / `v106-local`、`family-tree-app-green` `replicas=0` / `v105-local`——**manifest 与在任槽自此一致，照件 `apply` 不再降级**。 **重装留痕（2026-12-09 20:48:49 CST，镜像数字订正批 `8927602`）**：仅 LOG / SOP 两件随该批改动，旧件留档 `.bak.imgfix-20261209_204849`（本轮改用「用途 + 完整时刻」后缀而非「代数」，避开上面记录的 12-08 同名冲突），重装后 `cmp` 两件均 `BYTE_EQUAL`；实例现算 LOG `9cbbc7a08f8f509e…` / 272,843B（**取代上一轮的 `50cf9f85bdca49f2` / 272,006B**）、与本机 `shasum -a 256` 及 `git show 8927602:deploy/ecs/RELEASE-LOG.md` 三方同值；本批改动未触及 README 与两份 manifest，同轮实测其哈希仍为登记值（README `defeecc46c49e05cea…` / 26,827B、blue `16d86b45a98eca10a8…` / 1,746B、green `54c67e0c09d6142c68…` / 1,750B，实例侧与本机逐件同值），故三件的 pin 未失效；SOP 自身现算值不登记（同上面两行的自指规则）。**重装留痕（2026-12-10 v107 登记批）**：本批改动 SOP / LOG / `k8s/deployment-green.yaml` 三件（green 件在切流前 08:00:22 即已等值落位，故该轮只需重装 SOP / LOG 两件），旧件留档 `.bak.pre-v107-docsync-<实例本地时刻>`，逐件 `cmp` 与 `git show HEAD:<path>` 三方等值复验——**留档时刻不在本行钉死**（登记即自指失效，同上面两行的 hash 规则），现列以 `ls /opt/family-tree/*.bak.pre-v107-docsync-*` 为真源；green 件现算 `58d64ebcde1a4ea3b5f1ae8165cd35ea919d3417e6eb0afce7f6051e79ca1877` / **1,750B**（`image: docker.io/library/family-tree:v107-local`），blue 件未变——现算 `16d86b45a98eca10…` / **1,746B**（`image: …v106-local`）——**两份 manifest 与 live `kubectl get deploy` 自此逐槽一致**；`README.md` 本批未触及，实测现算仍 `defeecc46c49e05ceab4cfceef357406df253d11db2b44bc41d280c6fde5dc1e` / 26,827B。**SOP / LOG 自身 hash 仍不在本表登记**（同上面两行的自指规则）；[RELEASE-LOG.md](RELEASE-LOG.md) v105 批「实例侧文档副本（V49 批）」行所述 SOP / LOG 两件等值已在 v106 文档批前失效（该行内已就地订正），原因是**登记动作自身推进了仓库 blob**，与本行无关；**⚠ 本行不是 `apply` 源**：它只描述 manifest 已入库，真正下发仍须 §4c/§11 的 `kubectl set image` 或经核实的 `apply`，照本行 `apply` 会让镜像层重跑 Flyway（V49 已给 9 张表补 `is_deleted`，历史表仍记 48 时 `validate` 报 `Detected resolved migration not applied to database: 49` 而启动失败）； **重装留痕（2026-12-10 nginx 入口批）**：本批把 README 的「域名 HTTPS」整节改写（备案已通过、批 1 开 HTTP/2、批 2 上 301、公网端到端实测与三项待办）并订正 profile 段一行，README 于 **12:19:34 CST** 重传实例（旧件留档 `.bak.pre-nginx-entry-20261210_121934`），`cmp` 结果 `README_BYTE_EQUAL`，实例现算 `1f609df029502ad3…` / **28,497B**——**取代上面登记的 `defeecc46c49e05c…` / 26,827B**，与本机 `shasum -a 256` 同值。SOP / LOG 两件随该批在其后重传，二者自身 hash 不在本行登记（同上面的自指规则）。 **重装留痕（2026-12-10 v108 文档批）**：本批改动四件——`README.md`（待办 ③ 由「已改，待发版」改为「已随 v108 发版、对外可见」并修掉一处重复句号）、`RELEASE-LOG.md`（新增 v108 段 + 三处 ICP 口径订正）、`RELEASE-SOP.md`（§9 新增 v108 行、§10 nginx 行现值、§11 当前在任槽、§11.3 新增 v108 条）、`k8s/deployment-blue.yaml`（`v106-local` → `v108-local`，切流前 13:37 即已落位）。README 与 LOG 于 **13:47:57** 先留档 `.bak.pre-v108-docsync-20261210_134757`（实测两件均在，`README.md` 旧件 28,703B、`RELEASE-LOG.md` 旧件 298,811B）再重传，随后现算 `sha256sum` 与本机同值：**README `ed3340d25c077cb6…` / 28,788B**（取代上一轮的 `1f609df029502ad3…` / 28,497B）、LOG 与本机同值（**LOG 的 hash 与字节数均不在本行钉**，理由见上表 `/opt/family-tree/RELEASE-LOG.md` 行的自指规则——本批 LOG 的 v108 段又为该件新增一行，任何钉值都会随该次编辑失真）；两件权限 `root:root 644`。两份 manifest 现算 `k8s/deployment-blue.yaml` **`04eb8e89a62b826d…` / 1,746B**（`image: docker.io/library/family-tree:v108-local`）与 `k8s/deployment-green.yaml` **`58d64ebcde1a4ea3…` / 1,750B**（`…v107-local`），与同刻 `kubectl -n prod get deploy -o custom-columns=…` 的 `IMG` 列逐槽等值（blue `replicas=1/ready=1`、green `replicas=0`）⇒ 照件 `apply` 不再降级或越级。**SOP 自身的 hash 仍不在本行登记**（本行刚被编辑即失效，同上面三行的自指规则）；本轮的等值证据是上传后现算 `sha256sum` 与本机同值，该值连同与 `git show HEAD:deploy/ecs/RELEASE-SOP.md` 的 `cmp` 结果登记在 [RELEASE-LOG.md](RELEASE-LOG.md) v108 段的「实例侧文档副本」行——LOG 不钉自身、SOP 不钉自身，两行互不自我引用。 **v109 文档批重装（实例本地时刻 21:14:43 CST）**：本件随 V50 口径改写重传，旧件留档 `.bak.pre-v109-docsync-20261222_211443`（该轮 `BAK_COUNT=3`），`cmp` = BYTE_EQUAL，实例现算 **`e6cfc60f8580f5bd…` / 29,753B**——**取代上面登记的 `ed3340d25c077cb6…` / 28,788B**，与本机 `shasum -a 256` 同值；同轮实测另两件 manifest：`k8s/deployment-blue.yaml` **`d1361fe3e9117416…` / 1,746B**（`v109-local`＝live blue `replicas=1`）与 `k8s/deployment-green.yaml` **`b1ca02eeef8c15fc…` / 1,750B**（`v108-local`＝live green `replicas=1`，该 tag 由 12-11 env 注入批改写，故上面几行的 `58d64ebc…` / `v107-local` 只作当轮快照成立）⇒ **两份 manifest 与 live 逐槽等值**；SOP / LOG 两件同轮重装、`cmp` 均 BYTE_EQUAL，二者自身 hash 不在本行钉（自指规则），LOG 随后因补写该行再重传一次。 **v110 文档批重装（实例本地时刻 22:04:20 CST 留档 / 同分落位）**：本件随 V51 口径改写重传，旧件留档 `.bak.pre-v110-docsync-20261223_220420`（该轮 `BAK_COUNT=3` 现算），落位后 `chmod 644` + `chown root:root`，实例现算 `sha256sum` 与本机 `shasum -a 256` **逐值等值**＝**`5bf36f1a36ef54b7…` / 30,883B**——**取代上一轮登记的 `e6cfc60f8580f5bd…` / 29,753B**（该等值判据覆盖全文件，强于只读前缀的比对，故本轮未另跑 `cmp`）。同轮只读复测（22:04 CST）：`k3s kubectl -n prod get deploy` 为 blue `replicas=1/ready=1` `v109-local`（回滚锚）、green `replicas=1/ready=1` `v110-local`（在任），两份清单仓库＝实例逐槽等值（blue `d1361fe3e9117416…` / 1,746B、green `0c44c74e1062d7d6…` / 1,750B），`/opt/family-tree/ft-sidecar-accept.sh` 现算 `1ced99116a944911…` / 5,830B＝仓库工作树同值（21:41 落位）。SOP／LOG 两件因本行与该段「文档同步补写」行的补写**再重传一轮**，两件自身 hash 依自指规则均不登记，该轮判据同为上传后实例现算与本机逐值等值（同 v109 段口径）。 |
| `/etc/nginx/conf.d/family-tree.conf` | 公网入口反代，**2026-12-10 起形态为「80 只做 301 入口 ＋ 443 承载全部反代」**：**80 块** `listen 80 default_server` ＋ `server_name _` ＋ 唯一一条 `return 301 https://msjzp.xyz$request_uri;`（目标写**字面域名**而非模板 [`../nginx/family-tree.conf`](../nginx/family-tree.conf) 的 `$host`——80 是 `default_server`，裸 IP 与任意 Host 头都会命中，用 `$host` 等于把请求方的 Host 头反射进 301；该块**无任何 location**，server 级 `return` 在 SERVER_REWRITE 阶段先于 location 匹配执行，保留 `proxy_pass` / `/actuator/` / `/h2-console` 只会是死配置，证书续期走 DNS-01 也不需要 ACME HTTP-01 例外），**443 块** `server_name msjzp.xyz www.msjzp.xyz` ＋ `listen 443 ssl http2` ×2（安全头 / gzip / `client_max_body_size` / 超时与三个 location 全部只在此块）。反代目标 `127.0.0.1:809<在任槽>` 现仅 **3 处**（全在 443 块；批 2 之前是两块共 6 处），§11.2 步骤 5 的 sed 一次改全 3 处。<br>**2026-12-10 两条漂移已闭合（原登记的三条取证事实逐条处置，留档见 [RELEASE-LOG.md](RELEASE-LOG.md) 同日「运维变更」批）**：① **批 1（HTTP/2）**：443 两行 `listen` 补 `ssl http2` 并归一 4 行缩进，此前现网 443 实际跑 HTTP/1.1；现网 nginx = **1.24.0**（编译期 OpenSSL 1.1.1），独立的 `http2 on;` 需 1.25.1+，故只能写在这种 listen 形态上（升级 nginx 大版本时可改写）。② **批 2（80→443）**：80 块整块替换为最小跳转块，旧件留档 `.bak.pre-redirect-20261210_121617`。两批之后现网件与仓库件 [`nginx-family-tree.conf`](nginx-family-tree.conf) 达到**端口归一后逐字节等值**：批 2 之后现网 `1676f1668881636d…` / **8,356B** / `grep -c "127.0.0.1:8092"` = **3** / `grep -c "^    listen.*ssl http2"` = **2**；仓库件 `b8444a1acc859646…` / 同字节数（8090 模板口径）。 **v108 切流后现值（2026-12-10 13:46 现算）**：在任槽回到 8091，live 与 APP_DIR 源头件**同 sha** `303b7cf8143720df…` / 8,356B / `grep -c "127.0.0.1:8091"` = **3**、`8092` = **0**；端口归一后与仓库件逐字节等值（把 live 的 `8091` 换成 `8090` 再 `cmp` 无差异）。 **⚠ `reload` 时的 `conflicting server name "_" on 0.0.0.0:80, ignored` 属既有告警、非本批引入**：`journalctl -u nginx` 自 2026-11-21 起累计 **92 次**，根因是发行版 `/etc/nginx/nginx.conf:37-40` 自带 `listen 80; server_name _; root /usr/share/nginx/html` 块与本件 `default_server` 块同名（该块现被本件的 80 跳转块遮蔽，属死配置）；清它属主配置变更，与批 3 的 HSTS / 安全头双发同批评估，**待点名授权**。原登记的 24B 漂移（4 行 `listen` 各少 3 空格 ＋ 443 两行缺 `http2`）归零。③ **`stage_nginx` 源头件**（[ecs-setup.sh](ecs-setup.sh):201 拷 `${APP_DIR}/nginx-family-tree.conf`）原为 2,052B 的 compose 时代最小版（无 443 块、指 8090），现与 live 逐字节等值（同 sha，旧件留档同名后缀），故 `./ecs-setup.sh nginx` 由「入口级生产事故」变为**幂等**。⚠ 但幂等只对**当前在任槽**成立：该件钉死了端口字面量，每轮 §11.2 切流后必须把 APP_DIR 副本同步成新的 live，否则重跑该 stage 会把流量静默切回旧槽。<br>**纪律**：常规发版只做 §11.2 步骤 5 的端口 sed；**HSTS 仍未下发**（备案虽已通过，按观察窗后单独一批，取 30 天、不带 `includeSubDomains` / `preload`）。<br>**复验命令**：现算 `grep -c "127.0.0.1:809<在任槽>" /etc/nginx/conf.d/family-tree.conf` **应 = 3**（2026-12-10 实测 3）、`grep -c "^    listen.*ssl http2" /etc/nginx/conf.d/family-tree.conf` **应 = 2**（不可用裸 `grep -c "ssl http2"`，该字面在本文件注释里出现，实测会得 3）；端口归一后与仓库件比对（在任槽 8092 时把 live 的 `8092` 换成 `8090` 再 `cmp`，8091 时方向相反）。 **2026-12-11 07:05:43 现值（env 注入批切回绿槽）**：在任槽＝**8092**，live 与 `/opt/family-tree/nginx-family-tree.conf` 同 sha **`1676f1668881636d…` / 8,356B**、`grep -c "127.0.0.1:8092"` = **3** / `8091` = **0**；旧件留档 `/opt/family-tree/family-tree.conf.bak.pre-pool30-20261211_070535`（即上一行的 `303b7cf8143720df…`）。⚠ 该 sha 与本行前段「12-10 批 2」处登记的终值 `1676f166…` 逐字相同——两轮之间只有 `proxy_pass` 的端口字面量被改回原态，故 sha 一致不等于 conf 未变，判据只用上一步的 `grep -c` 计数。⚠ 本文件 :439 与 §17.9.3 的 `http://8.153.176.50/`＝200、"三份 `proxy_pass … 8092`" 均为**批 2 之前的历史读数**：现该地址返回 **301**，3 处全在 443 块。 **v109 切流后现值（2026-12-22 20:59:46 CST）**：在任槽＝**8091**，live 与 `/opt/family-tree/nginx-family-tree.conf` 同 sha **`303b7cf8143720df…` / 8,356B**、`grep -c "127.0.0.1:8091"` = **3** / `8092` = **0**；旧件留档 `/opt/family-tree/family-tree.conf.bak.pre-v109-20261222_205941`（8,356B / `1676f1668881636d…`，即改前 live 与 APP_DIR 副本同值）。⚠ 该改后 sha 与 12-10「v108 切流后现值」逐字相同——两轮之间只把 `proxy_pass` 的端口字面量改回原态，判据仍只用上一步的 `grep -c` 计数。 **⚠ `/actuator/health` 经公网入口 = 403 属既有设计而非回归**：conf 的 `/actuator/` 块是内网 CIDR allowlist（`allow 127.0.0.1; allow 10.0.0.0/8; allow 172.16.0.0/12; allow 192.168.0.0/16; deny all;`），故 §11.2 的入口健康复验在公网侧只能取静态页 200，`/actuator/**` 须走旁路槽口（v109 实测 `127.0.0.1:8091/actuator/health` → `{"groups":["liveness","readiness"],"status":"UP"}`）；本 SOP 早先段落隐含的「经入口 `/actuator/health` 200」口径与现网 conf 不符，属 12-10 nginx 加固留下的既有状态、非 v109 引入，登记不修 |

> **这三份文档的共同复核口径**（2026-12-08 第 3 组项 3 正式入表，此前只在 LOG 里留痕；**本口径不含上表的 `/etc/nginx/conf.d/family-tree.conf`**——该件是 `ecs-setup.sh` 的 `stage_nginx` 落位件、非文档副本，其漂移判据与处置纪律另有专行）：三件都不是 `ecs-setup.sh` 部署的托管件，改动后不会自己跟上，**分叉只能靠"重传 + 现算"发现**。实例侧只读枚举 `workbench exec -i i-uf62f6628at8ehgwonbg -r cn-shanghai --command 'cd /opt/family-tree && sha256sum RELEASE-SOP.md RELEASE-LOG.md README.md'`（取前 16 位）对照本地 `for f in deploy/ecs/RELEASE-SOP.md deploy/ecs/RELEASE-LOG.md deploy/ecs/README.md; do shasum -a 256 "$f"; done`；任一份再次改动后须重传并在本表与 LOG 的「实例侧文档副本」行同步回填，不得留旧值。旧件留档命名沿用 `.bak.pre-docsync<N>-<ts>`（`N` 为空或 1~4）：12-08 当日 SOP 副本被覆盖四次（首轮 11:07:22 含三件、`-153951` 与 `-200412` 为 SOP+LOG、其余仅 SOP），各轮时刻只在 [RELEASE-LOG.md](RELEASE-LOG.md) 对应批的「实例侧文档副本」行登记，本表不再内嵌——**本表内嵌的任何"当前值"都会随该次编辑自身失效**；README 自 11:07 起内容未变，故只有第一代。
> 未纳入本托管的三个 `deploy/` 上层文档（`deploy/DEPLOY.md`、仓库根 `README.md`、`AGENTS.md`）实例侧**无副本**，故不构成漂移；不要把"实例上没看到"当成需要补装的待办。

脚本的**源头在仓库** [`ops/`](ops)（改完重传实例，别只在 `/tmp` 里留一份）：

| 仓库文件 | 实例落位 | 用途 |
|---|---|---|
| `ops/ft-preflight.sh` | `/tmp/`（一次性） | 第 1 步只读预检 |
| `ops/ft-release-check.sh` | `/tmp/` | 发版过程中的状态复查（容器/镜像、Flyway 读数、业务基线、`is_widowed`、80/443 健康、日志尾部） |
| `ops/ft-firewall-guard.sh` | `/usr/local/sbin/`（**2026-12-07 15:14:36 起实例侧改为 `.retired-s17e-20261207_151436`，即已停装**） | 网桥自愈。⚠️ 仓库文件仍入库（`09f07d7149a11e3d`）而现网不再安装——重装实例时**不要**照本行装它，docker 已退役；本行只作 §3 那个历史故障期的追溯入口 |
| `ops/ft-firewall-guard.{service,timer}` | `/etc/systemd/system/` | guard 的开机/定时触发。service 自 **2026-12-07 批次 D** 起去掉 `After=docker.service` + `Wants=docker.service`（只剩 `After=firewalld.service`），实例/工作树 sha256 前缀 `6b874e2237e24073`（`HEAD` 仍是含 docker 依赖的 `7ef6d4e99bf06ef8`，随本批提交对齐）；脚本本体未改（`09f07d7149a11e3d`），它在 docker 缺席时本就第 18 行 `exit 0`。**其后于 2026-12-07 15:14:36 随批次 E 整体改名退役**（service/timer 两文件加 `.retired-s17e-20261207_151436`），故本行 hash 描述的是退役前形态；现役事实是"该单位不存在"，`HEAD` 与实例的差异随之关闭（不再有"照 HEAD 重装"的歧义，因为不重装） |
| `ops/ft-sentinel.sh` | `/opt/family-tree/` | 验收哨兵（2026-11-24 重写为形态自适应，入库 `681d974`；实例上旧 compose-only 版留 `/opt/family-tree/ft-sentinel.sh.bak-20261124`，`md5 10d5ab9a…`）。**2026-12-07 14:11:36 CST 随 §17 批次 D 换装**为仓库版 `98636a046a95dffb`（k3s 形态的探针默认目标由锚点 3308/6381 改为原生 **3306/6379**），换装前件留 `/opt/family-tree/ft-sentinel.sh.bak.pre-s17d-20261207-141136`（`e4d86775701b6e9f`）；复测与反证见 §16.7 |
| `ops/ft-v7-checksum-fix.sh` | `/tmp/` | 第 5 节的 SQL 兜底（带旧值守卫，只对 V7 这一行） |
| `ops/ft-boot-recover.sh` | `/usr/local/sbin/`（755） | 开机/手动自愈执行体（见 §12、§13）。**2026-12-07 14:11:36 CST 随 §17 批次 D 换装**，现装 sha256 前缀 `c2744d9d09237b5a` = **仓库工作树**版（守原生数据面判据 + 去掉 docker 硬依赖）。✅ **该版已随 `f3b1e72` 入库**（2026-12-07 17:53 CST 复核）：`HEAD` = 工作树 = 现装 = `c2744d9d09237b5a`，"照 `HEAD` 重装"不再回退（此前 `HEAD` 仍是 `9322c600e9b2118b` 的隐患已关闭）。换装前件（compose 时代版，以锚点 `healthy` 作放行条件）留 `/usr/local/sbin/ft-boot-recover.sh.bak.pre-s17d-20261207-141136`（`4a35c8d1744666a3`）；更早的 `c841381a19d134c0` 留 `.bak.pre-datadisk`。演进：`4a35c8d1744666a3`（2026-11-28 20:29，数据盘 bind 守卫 + 槽位自适应）→ `9322c600e9b2118b`（2026-12-06，补 §16 原生判据，已随 §16/§17 批入 `HEAD`）→ `0d8c16bd39340a69` → **`c2744d9d09237b5a`**（后两版属批次 D：去掉 docker 硬退出 + 原生探针改走 `--defaults-extra-file`，原因见 §16.7 批次 D 闭环记录第 3 条） |
| `mysql/family-tree-native.cnf` | `/etc/my.cnf.d/zz-family-tree.cnf` | 宿主原生 `mysqld` 的 drop-in（datadir / 仅环回 / collation / `default-time-zone` / 认证插件 / `performance_schema`）。**2026-12-07 17:39 CST 起现网 `default-time-zone` 已翻为 `+08:00`；与仓库副本的按字节等值做过两次**：17:53:01 首次（两侧 `2d4ee642d55a7fdc…`，1994 字节）、18:07:50 二次（两侧 **`24ae8244dd6241c3dbf0e1823da2d9b464871f929a8de4716dba19fab0425b7a`**，1997 字节/26 行——差异只是把头注里的 `17:5x` 写成 `17:53:01`，注释级）。两次覆盖的**生效指令 10 行 md5 均为 `c9a644ddfee12dbafed267c597c97573`**，故全程未重启 `mysqld`（18:07:53 复测 `active`、`@@global.time_zone=+08:00`、`NOW()` 与宿主同秒）。二次覆盖前的 1994B 那份另备份为同目录 `zz-family-tree.cnf.bak-pre-s17tz-comment2-20261207_180750`——换装过程与对齐取证见 §17.9.5（窗口内三次中止逐条在 §17.9.1）；覆盖前的原件（`+00:00`，sha256 前缀 `91b7fec1d5d03480`，1040 字节）备份在 `backup/s17tz-window-20261207_1739/`。✅ **头注分歧已随 `ceb907e`（2026-12-07 19:45:35 CST）入库**：此前 `HEAD` 停在 `c0d64018363b20c5`（副本值对、注释还写着"待切换"），照 `HEAD` 重装会盖回一份自相矛盾的注释（值不变、不影响运行）；该分歧自此关闭，`HEAD` = 工作树 = 现网 = `24ae8244…`。现网快照全文见 §16.5 |
| `ops/ft-boot-recover.service` | `/etc/systemd/system/` + `enable`（进 `multi-user.target.wants`） | 上面脚本的开机触发，`Type=oneshot`+`RemainAfterExit`，`TimeoutStartSec=1800`。**2026-12-07 批次 D** 起 `Description` 改为原生数据面口径、`Wants=docker.service` 删除（`After=network-online.target firewalld.service k3s.service`），实例/工作树 sha256 前缀 `162cefde5934136a`（`HEAD` 仍是 `2db871c943bc24b1`）；换装前件留 `.bak.pre-s17d-20261207-141136`（`2db871c943bc24b1`，即当时的 `HEAD` 版）。换装后 `systemctl restart` 空跑复测见 §16.7 批次 D 闭环记录 |
| `ops/ft-sidecar-accept.sh` | `/opt/family-tree/ft-sidecar-accept.sh`（755） | 空闲槽切流前的旁路验收电池：health/公开开关/静态页与 `?v=` 资产/匿名 401/405/403/指标不泄露/登录失败语义/匿名写不进闸门，**23 项 OK 断言**（v109 起含农历批新增的 `birth-calendar.js?v=` 与五个 `modal-*.js?v=20261222a` 的 grep、`getCalendarCode` / `buildField` 内容断言），末行 `FT_SIDECAR_ACCEPTANCE_OK port=`。2026-11-30 发 v100 时由 `/tmp/ft-v100-sidecar.sh` 转正入库。**每次发版必须就地改两处**：静态资产的 `?v=` 缓存版本号与探针用户名（形如 `__vNNN_sidecar_missing__`），否则会把上一版的资产当成新版；HTTP 语义断言随本版错误映射变化同步调整（v100 起登录失败 = HTTP 400/429、`/actuator/prometheus` 匿名 = 403）。两处并非都要动——v101 是纯 Java 侧热修、静态资源未变，故只把探针用户名改成 `__v101_sidecar_missing__`，`?v=` 断言保持 `20261130a`。v102 补写锁自愈断言：portal/family-setup 不加载 `api.js`，靠 `core.js` 的 `FT.retryAfterLock`，故逐页 grep 各脚本 `?v=` 与 `retryAfterLock`，并断言匿名 `POST /api/auth/login` 既不 409 也不带 `X-Session-Lock-Remaining`；当前口径 `?v=20261201a`、探针 `__v102_sidecar_missing__`、仓库 SHA256 `0ca26693c46ff86d55d5dc53151a6883a30b6df57a6dc1f27983c3cad1b7ed67` |

| `sql/V48-reverse-audit-column-renames.sql` | **有实例副本（2026-12-09 15:17 落位，20:36 复测等值）**：`/opt/family-tree/backup/V48-reverse-audit-column-renames.sql`，4,814B / sha256 前缀 `7166d33e3313dfdd`＝仓库件同值（**此前本行写「无实例副本」系失实，v105 段已就地订正**） | V48 的精确逆（57 条 `RENAME COLUMN`，把 `gmt_create`/`gmt_modified` 改回 `create_time`/`update_time`；刻意**不删** `creator`/`modifier` 与 11 张新补的 `gmt_modified`——对 v104 惰性，见 §11.3 的破坏性迁移两条）。入库 sha256 `7166d33e3313dfddab4f6d997c08b8974e74169a8715db2d5afae0559c1e6db7` / 63 行 / 4,814B，由 V48 语句集程序化派生并断言为其精确逆；**未经演练**，且**该演练已于 2026-12-09 经用户裁决取消**（原话「V49之后不需要再回到V48」）——仓库与实例副本仅作留档，**不作为回滚路径**（订正见 §11.3 末「回滚口径订正」条）。留档用法：`mysql --defaults-extra-file=/root/.my.cnf family_tree < 本文件`（该选项必须是第一个，否则报 `unknown variable`）。
| `sql/V49-reverse-logic-delete-columns.sql` | **有实例副本（2026-12-09 20:23 落位）**：`/opt/family-tree/backup/V49-reverse-logic-delete-columns.sql`，3,679B / sha256 `11ad6b144db659fb7813dfb6069f36d7b2a38b06676e51595266ee70a0335253` / 44 行，随 `4a63201` 入库并同轮上传后 `cmp` 逐字节等值 | V49 的精确逆（9 条 `ALTER TABLE … DROP COLUMN is_deleted`，顺序与 V49 的 ADD 逐条等集，三方断言 mysql 9 = h2 9 = `LOGIC_DELETE_ALLOWLIST` 9）。⚠️ **回滚 V49 ≠ 回滚 V48**：DROP 之前 v105 会把窗口内软删的行重新显示（已删内容复现），故件内前 9 条是**只读盘点** `SELECT … WHERE is_deleted = 1`，须先跑盘点、确认现值为 0 或已决定复现，再执行 DROP；DROP 之后还须按 §5 处理 `flyway_schema_history` 的 49 行。MySQL 8.0.46 的 `DROP COLUMN` 为 **INPLACE + 表重建**（非 INSTANT，且该表级锁风险未在现网实测）；**未经演练**（v106 当刻 9 张表软删行实测 0），且**该演练已于同日经用户裁决取消**（原话「V49之后不需要再回到V48」）——本件同样仅作留档、**不作为回滚路径**（订正见 §11.3 末条）。留档用法同上一行（`mysql --defaults-extra-file=/root/.my.cnf family_tree < 本文件`） |
> ⚠️ 本表的 hash / md5 记录取证于 2026-11-24 ~ 11-30，**2026-12-06 数据面迁移后已就地复测一遍**（三方对照：仓库工作树 / `HEAD` / 实例已装），结论是 `ft-boot-recover.sh` 与 `ft-sidecar-accept.sh` 两条记录准确、其余脚本因当日改动而两侧分叉——复测表与「换装需点名授权」的口径见 **§16.7**；换装任一脚本时**本表与 §16.7 两处都要改**。
> **2026-12-07 提交后复核**：本批 §16/§17 改动已 commit，故对 `backup.sh` / `ft-sentinel.sh` / `ft-boot-recover.sh` / `family-tree-native.cnf` 而言 **`HEAD` = 工作树**（哈希取 §16.7 的「仓库工作树」列）。**实例侧只有 `backup.sh` 跟上**（实测 `/opt/family-tree/backup.sh` = `48f20308ff9ce59b`），`ft-sentinel.sh` 仍 `e4d86775701b6e9f`、`/usr/local/sbin/ft-boot-recover.sh` 仍 `4a35c8d1744666a3`、`/etc/my.cnf.d/zz-family-tree.cnf` 仍 `91b7fec1d5d03480`——三条差异全部属**待换装**（批次 D 与时区批），不是文档漂移。
> **2026-12-07 14:42 CST 批次 D 后复测（覆盖上段的实例侧结论）**：`ft-sentinel.sh` 与 `ft-boot-recover.sh` 两个常驻件**已换装**（`98636a046a95dffb` / `c2744d9d09237b5a`），两个 unit 的 `After=/Wants=docker.service` 亦已清理并 `daemon-reload` + `restart` 复测通过（`162cefde5934136a` / `6b874e2237e24073`）。**上表的"实例 = `HEAD` = 工作树"关系对这四个文件当场失效**：`HEAD` 仍是批次 D 之前的版本，故**换装件此刻跑在未入库的脚本/单元上**，与 `backup.sh` 提交前那条隐患同族——随本批 commit 关闭，未提交前不得照 `HEAD` 重装。仍待换装的只剩一条：`/etc/my.cnf.d/zz-family-tree.cnf`（`91b7fec1d5d03480`，属时区批而非批次 D，apply 前必读 §17.4）。**该条已于同日 17:39（值）/17:53:01（整份对齐）执行完毕，见下一段。** **本段的"未入库"已于 17:32:59 CST 随 `f3b1e72` 提交关闭**（`origin/main` 同值）：四个脚本/单元的 `HEAD` = 工作树 = 现装三方可对照关系自此恢复，仅 drop-in 的头注另见下段。
> **2026-12-07 17:53 / 18:07 CST 时区批后复测（覆盖上段末句）**：`/etc/my.cnf.d/zz-family-tree.cnf` **已换装两次**，现网 sha256 `24ae8244dd6241c3…`（1997 字节）= **本工作树副本**；副本的头注改动此前属"实例 = 工作树 ≠ `HEAD`"（`HEAD` 停在 `c0d64018363b20c5`），**已随 `ceb907e`（19:45:35 CST）提交闭合**——本表"实例 = `HEAD` = 工作树"的三方可对照关系对 `backup.sh` / `ft-sentinel.sh` / `ft-boot-recover.sh` / 两个 unit / 本 drop-in 六件全部成立。至此 §16/§17 的待换装与未入库清单均为空。

## 11. ECS 单机 k3s 蓝绿发版（2026-11-24 起新增部署面）

ECS 上另装了单机 k3s v1.30.14（cgroup v1 主机锁 1.30；严禁升 1.31+）。**数据面自 2026-12-06 22:03 CST 起是宿主原生 mysqld（`127.0.0.1:3306`）+ redis（`127.0.0.1:6379`）**（现网真源与迁移台账见 §16）；~~compose 栈的 MySQL(:3308)/Redis(:6381) 降级为冻结回滚锚~~ **该锚点已随 §17 批次 E（2026-12-07 15:14 CST）连同 dockerd 一并删除**，`:3308` / `:6381` 现无监听、锚点 datadir 已于 17:51 CST 复验后回收（见 §16.7 批次 E 闭环记录与 §17.9.4），**不得再把它当回滚件**；应用层在 k3s 蓝绿双槽（蓝 :8091 / 绿 :8092）间零停机互切。当前在任=**蓝槽 8091（`family-tree:v109-local`）**：**2026-12-22 20:59:46 CST（12:59:46 UTC）** 按 §11.2 蓝绿互切上线 v109（V50 农历口径批，携带两条纯追加 `ALTER`，由起槽在启动时自动迁移，切流后复测 `schema_top=50`），**零停机、停机窗口 0s**；回滚锚=**绿槽 `family-tree-app-green`（`v108-local`、`replicas=1` 未缩 0）**，两版差异仅 V50 这两列且旧槽 DO 不引用 ⇒ §11.3 第 1/2 级阶梯可用。蓝槽 pod 重启后仍取 `ft-app-env` secret 的 Hikari 池 **30** 与 `server.tomcat.mbeanregistry.enabled`（两份 deployment 共用该 secret，`envFrom` 而非 `env`），但**该槽作为「改前配置（池 10）活体对照」的作用随本次重启结束**。上一轮在任=**绿槽 8092（`family-tree:v108-local`）**：**2026-12-11 07:05:43 CST（23:05:43 UTC）** 为注入应用侧环境变量（Hikari 池 30 + `server.tomcat.mbeanregistry.enabled`，见 §11.1 末条）把流量由蓝槽切到绿槽，**零停机且零镜像 delta**（两槽同为 `v108-local`、manifest 同 sha，代码与 schema 一字未动，故本动作不是发版、只在 [RELEASE-LOG.md](RELEASE-LOG.md) 同日「运维变更」批登记）。再上一轮在任=**蓝槽 8091（`family-tree:v108-local`）**：v108 于 2026-12-10 13:39:39 CST（05:39:39 UTC）按 §11.2 蓝绿互切上线，**无停机窗口**——该版**零迁移 delta**（jar 内两侧各 49 支、顶版 V49 == 现网 `schema_top=49`），用户可读内容＝首页与登录页页脚悬挂 `鄂ICP备2026074959号-1`（ICP 合规可见性，wire 与 schema 不变）；**2026-12-11 本批之后**回滚锚=**蓝槽 `family-tree-app-blue`（`v108-local`、`replicas=1`，且该槽未重启故仍持改前的池 10）**，本批零 schema / 零镜像变更 ⇒ 复原只需 §11.1 末条的 `set env` 反向操作或把 nginx 上游指回 8091（秒级）；v108 当刻的回滚锚=**绿槽 `family-tree-app-green`（`v107-local`、`spec.replicas=0`）**，两版同持 V49 schema ⇒ §11.3 第 1/2 级阶梯自 v107 起的复原状态**继续有效**；本次切流备份 `/opt/family-tree/family-tree.conf.bak.pre-v108-20261210_133930`（8,356B / sha256 前缀 `1676f1668881636d`），切流后 live 与 `/opt/family-tree/nginx-family-tree.conf` 同 sha `303b7cf8143720df`（`8091`×3、`8092`×0）。上一轮=**绿槽 8092（`family-tree:v107-local`）**：v107 于 2026-12-10 08:05:56 CST（00:05:56 UTC）按 §11.2 蓝绿互切上线，**无停机窗口**——该版**零迁移 delta**（jar 内两侧各 49 支、顶版 V49 == 现网 `schema_top=49`），故 §6 停机路线与「破坏性迁移禁用蓝绿重叠」条件不适用；用户可读内容＝台账 G34 / ADR-008 的审计填充器（登录态写入的 `creator` / `modifier` 由出厂 `sys` 改为当前账号 ID），**对外 wire 与 schema 均不变**。该轮回滚锚=**蓝槽 `family-tree-app-blue`（当时 `v106-local`、`spec.replicas=0`；该槽其后于 v108 被复用为在任槽，本句只作 v107 当刻的历史读数）**，且**§11.3 的第 1/2 级「秒级/分钟级」阶梯自本版复原**（两版同持 V49 schema、v106 的 DO 已含 `deleted` 字段，起旧槽既不报未知列也不让软删行重新可见；连续两版 v105/v106 因各带 V48/V49 而不适用）。本次切流备份 `/root/family-tree.conf.bak.pre-v107-20261210_080556`（9,137B / sha256 前缀 `dfa670c6da19392b`）。上一轮=**蓝槽 8091（`family-tree:v106-local`）**：v106 于 2026-12-09 20:22:41 CST（12:22:41 UTC）切流上线，**不走 §11.2 的蓝绿零停机互切而按 §6 停机换版执行**——该版携带 V49（9 张内容表补 `is_deleted`，该 9 张表的删除语义由物理变逻辑），属 §11.3 破坏性迁移禁令的**第二次实际触发**，停机 20:20:53–20:22:41 CST＝**1m48s**；现网 `schema_top=49 / rows=49 / success=49`、`is_deleted` 命中 9 张。该轮回滚锚=**绿槽 `family-tree-app-green`（`v105-local`、`spec.replicas=0`）＝同样属数据层复原**：v105 的 DO 与查询不含 `deleted` 字段，全局 `logic-delete-field` 触发面消失，V49 窗口内软删的行会重新出现在旧槽可见集，**未先跑 [sql/V49-reverse-logic-delete-columns.sql](sql/V49-reverse-logic-delete-columns.sql)（sha256 `11ad6b144db659fb…`、未经演练且演练已于 2026-12-09 经裁决取消＝仅作留档、不作为回滚路径，故本条的复原手段现只剩恢复备份、件内附软删行盘点）或恢复 `/opt/family-tree/backups/family_tree_native_20261209_201834.sql.gz` 前不得 `scale --replicas=1`**；本次切流备份 `/root/family-tree.conf.bak.pre-v106-20261209_202241`。**故 §11.3 的第 1/2 级阶梯对 v105 与 v106 两版不适用**（连续两版携带破坏性迁移）；该限制已于 2026-12-10 随 v107（零迁移）复原，见 §11.3 的 v107 条。再上一轮=**绿槽 8092（`family-tree:v105-local`）**：v105 于 2026-12-09 15:40:22 CST（07:40:22 UTC）上线，**不走本节的蓝绿零停机互切而按 §6 停机换版执行**——该版携带 V48（34 张存量表时间列改名 + 补 `creator`/`modifier`），改名会击穿仍在写旧列名的另一槽，属 §11.3 破坏性迁移禁令的**首次实际触发**，停机 15:38:21–15:40:22 CST＝**2m01s**；用户可读内容＝G16 存量半边批，**对外 wire 与业务行为不变**（DO 属性名保留 `createTime`/`updateTime`，列名由 57 处 `@TableField` 映射）。上一轮：v104 于 2026-12-08 21:17:44 CST（13:17:44 UTC）发蓝槽并切流（用户可读内容＝台账 G11 残余批的转换下沉与新契约 `common.dto.PhotoCreateDTO`、`src/main` 七处无用 import 删净、`application.yml` 两处注释订正，均不改对外 wire）。该版无迁移变更（`git diff --name-only d9a4fa3..HEAD -- '*/db/migration/*'` = 0 文件、jar 内 MySQL 顶版仍 V47 == 历史表顶 47、35 表），故蓝绿同库重叠安全、无需 `repair`。v105 当刻的回滚锚＝**数据层复原，而非休眠槽**：蓝槽 `family-tree-app-blue`（spec.replicas=0、镜像 `v104-local`，manifest `sha256:61fa431443bb…`）**与 V48 后的 schema 不兼容**（v104 的 DO 无 `@TableField`，会按 `create_time`/`update_time` 生成列清单而报未知列），**未先执行 [sql/V48-reverse-audit-column-renames.sql](sql/V48-reverse-audit-column-renames.sql)（57 条 `RENAME COLUMN`、sha256 `7166d33e3313dfdd…`、**未经演练**、2026-12-09 15:17 起实例 `/opt/family-tree/backup/` 亦有等值副本）或恢复 `/opt/family-tree/backups/family_tree_native_20261209_150929.sql.gz` 前不得 `scale --replicas=1`**；本次切流备份 `/root/family-tree.conf.bak.pre-v105-20261209_154022`。**故 §11.3 的第 1/2 级“秒级/分钟级”阶梯对本版不适用**（其前提是两版共享兼容 schema，本版即该前提的首个反例）。v104 当时的回滚锚是绿槽 `v103-local`（manifest `sha256:b027e8022469…`）、切流备份 `/root/family-tree.conf.bak.pre-v104-20261208_211744`，第 1/2 级已于同日 20:22–20:23 的回滚演练与 21:15–21:18 的该次发版各实做一遍（方向相反）。再上一轮：v103 于 2026-12-06 20:52:05 CST（12:52:05 UTC）发绿槽 8092 并切流、回滚锚为蓝槽 `v102-local`；更早一轮：v102 于 2026-12-01 19:08:43 CST 首发绿槽 8092（`GET /api/auth/me` 不再占用会话写闸门且只纠偏失效会话，前端撞锁改为按锁剩余时长排队重发一次，并新增写锁四项指标），同日 21:10:38 CST（13:10:38 UTC）为给应用注入 `PROMETHEUS_SCRAPE_TOKEN`（§15）而重建 secret 并把蓝槽 `set image v102-local` + `scale 1`、nginx 六处上游 8092→8091 回切、绿槽缩 0；更早的 `v101-local`（containerd `sha256:bdce40013880…`）与 `v100b-local`（`0e0ecc9fa9f2`）镜像仍在实例，但已非首选回滚锚。v102 基于 v101 `bbc5f20`（+文档 `d868ed4`）之上的 `ac7ea88`，无新迁移，故蓝绿可同镜像重叠（与 §11.3 那条破坏性迁移禁令不冲突）。被取代且缺 405 修复的 `v100-local`（docker `40e2a52e3ebd` / containerd `a869a23b3e74`）已于 2026-12-01 20:44 CST（归档目录 mtime 20:43:58）经点名授权删除，jar 先归档到 `/opt/family-tree/backup/jars-pre-prune-20261201/v100.jar`（sha256 `1007fb89271dd4b5…`）。镜像摘要与验收见 [`RELEASE-LOG.md`](RELEASE-LOG.md)。**compose app 已于 2026-11-24 退役，其容器与父镜像 `v81-local` 已随 §17 批次 E（2026-12-07 15:14 CST）删除**，本 SOP 中一切 `docker start family-tree-app` / `docker compose` 类动作在本机不可执行。

> ⚠️ 退役前的 compose app **从来不是版本回滚锚**：它的镜像停在 `family-tree:v81-local`，`docker start family-tree-app` + nginx 切回 8090 只是把「应用跑在哪个面」换回去（拓扑回滚）。**该路径自 2026-12-07 15:14 批次 E 起连拓扑回滚都不再可用**（dockerd 与容器已删）；真要回旧版本按 [`RELEASE-LOG.md`](RELEASE-LOG.md) 的镜像/jar 记录重建（v79/v80 镜像已 prune，只有归档 jar）。

### 11.1 一次性环境（已就绪，重建实例才需要重跑）

- k3s 安装：本机下载二进制+sha256 校验→workbench upload→`INSTALL_K3S_SKIP_DOWNLOAD=true INSTALL_K3S_SKIP_SELINUX_RPM=true INSTALL_K3S_EXEC="--disable=traefik --disable=servicelb --write-kubeconfig-mode=644"`；系统镜像走 `/etc/rancher/k3s/registries.yaml` daocloud 镜像。
- namespace `prod`；secret：`k3s kubectl -n prod create secret generic ft-app-env --from-env-file=/opt/family-tree/k8s/green.env`（env 源自 `docker inspect family-tree-app`，**2026-12-06 22:03 起 `DB_URL` 指向宿主原生 `127.0.0.1:3306`、`SPRING_DATA_REDIS_HOST/PORT` 指向 `127.0.0.1:6379`**（该时刻之前是改写 DB→`127.0.0.1:3308`、Redis→`127.0.0.1:6381`，即 compose 锚点端口；现值与切换证据见 §16），**删掉裸 `-XX:` 行否则 key 名非法**；green.env chmod 600，严禁入库）。
  - ⚠️ **该命令是数据面陷阱（2026-12-07 21:32 CST 实测登记）**：`--from-env-file` 读的是**磁盘上的 `green.env`**，而 12-06 22:0x 那次切换只改了 **secret**（`k3s kubectl -n prod create secret … --dry-run=client -o yaml | kubectl apply -f -` 或直接 patch），**没有回写这个文件**——实测该文件 mtime 仍是 `2026-12-01 21:08`，内容仍是 compose 口径 `SPRING_DATA_REDIS_PORT=6381` + `DB_URL=jdbc:mysql://127.0.0.1:3308/…`。照本行原样重跑 `create secret`（先 `delete secret` 再建，或 `--dry-run | apply`）会把应用同时指回 3308 与 6381，而这两个端口自批次 E 起**连容器都不存在**（实测 6381 `Connection refused`）⇒ 全员登录失效、页面 500。**故本行命令只在"全新实例首次建 secret"时用**；已有实例上任何 secret 重建，必须先 `kubectl get secret ft-app-env -o jsonpath='{.data.SPRING_DATA_REDIS_PORT}'`（6379）与 `.data.DB_URL`（3306）对照磁盘副本，或直接改用 `--from-literal` 覆写那两个键。修复磁盘副本（改 2 行）**已于 2026-12-08 08:09:37 CST 经用户点名授权执行完毕**：`SPRING_DATA_REDIS_PORT` `6381`→`6379`、`DB_URL` 的 `:3308`→`:3306`，其余 17 键一字未动（`diff` 恰好 4 行 = 2 增 2 删），权限全程保持 `root:root 600`（`sed -i` 经临时文件重命名会把 0600 洗成 umask 默认值，故显式补 `chown`/`chmod` 并复验 `stat`）；改前件留 `/root/green.env.bak.pre-s17env-20261208_080937`（sha256 前缀 `23c4ac16bb4014b2`，改后 `b9cdfa98e43cab7a`）。**闭合判据不是"看了那两行"而是逐键全量比对**：19 键与 secret **19/19 等值、diff=0**（值不打印，只报键名），并做**反向对照**——同一比对器跑改前那份备份立刻报 `diff=2 / DB_URL,SPRING_DATA_REDIS_PORT`，证该判据非恒真。逐键等值即蕴含"照本行 `--from-env-file` 重建所得 secret 与现状相同"，该陷阱自此解除；但**本行的对照动作不得省**——文件与 secret 是两个对象，任一侧单独改动即重新分叉。现网零扰动佐证：pod 未重启（`1/1 Running`）、`8092` 与 nginx `80` 均 **200**，且实测**没有任何 systemd 单元或脚本以 `EnvironmentFile` 读这个文件**（引用者只有本 SOP 与台账，故改它无运行时副作用）。连带口径见 §16.9。
- **应用侧池与 Tomcat 指标注入（2026-12-11 07:02:59 CST，经用户点名「1设置30，开server.tomcat.mbeanregistry.enabled 处理之后再测试一遍」）**：`green.env` 追加两键 **`SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=30`** 与 **`SERVER_TOMCAT_MBEANREGISTRY_ENABLED=true`**，件由 19→**21 键**（现算 `945B / 22 行 / root:root 600 / sha256 cc72bea3d54ea1c8a103350757a625f4fb7a2bca988ec751c7a2cf35d7f21b95`；改前件留 `/root/green.env.bak.pre-pool30-20261211_070259`，858B / 前缀 `b9cdfa98e43cab7a`——**上一条把该前缀钉为"改后"，自本刻作废**）。secret 按上一条的逐键对照法重建并 apply：**21/21 等值、diff=0**，且现算 `DB_URL` 仍含 `127.0.0.1:3306`、`SPRING_DATA_REDIS_PORT` 仍 `6379` ⇒ 上一条陷阱未触发（判据是这两键，非"读过"）。仓库 [`k8s/app-env.keys.txt`](k8s/app-env.keys.txt) 同步 21 键，与实例从 secret 现算的 sorted 键名清单 sha256 逐字相同（`943ecfc32c7e3af3…`）。
  - ⚠️ **`envFrom` 不热更**：改 secret 后必须重启槽才生效（本轮同 tag `set image` 重启绿槽）。由此留下的**天然 A/B 反证**：未重启的蓝槽仍 `hikaricp_connections{pool="HikariPool-1"}=10.0` 且 `grep -c "^tomcat_threads_busy" /actuator/prometheus` = **0**，绿槽同刻为 `30.0` 与 `tomcat_threads_config_max_threads=200.0` 成行——**注入是否生效只能这样正证，不能凭"改了 secret"推断**。
  - ⚠️ **`DB_POOL_SIZE` 与 `application-ecs.yml` 在当前 profile 下整体惰性（2026-12-11 实测登记）**：现网 `SPRING_PROFILES_ACTIVE=mysql`（**非** `mysql,ecs`、**非** `prod`），故 [application-ecs.yml](../../family-tree-web/src/main/resources/application-ecs.yml) 的 `${DB_POOL_SIZE:8}`、`minimum-idle: 2`、tomcat `threads.max: 50 / max-connections: 200` **一行都没加载**，真值是 Spring Boot 默认（池 **10**、线程 **200**、连接 **8192**；指标侧 `hikaricp_connections=10.0`）。⇒ **调池 / 调 Tomcat 一律走 relaxed binding 的 `SPRING_DATASOURCE_HIKARI_*` 与 `SERVER_TOMCAT_*`**，写 `DB_POOL_SIZE` 或改 ecs.yml 都不动现网。连带口径：`minimum-idle` 未加载 ⇒ 默认 = `maximumPoolSize`，故池 30 会让绿槽**空闲也常驻 30 条 MySQL 连接**（2026-12-11 现算 `family_tree_app` processlist **40** = 绿 30 + 蓝 10，`max_connections` 实测 **151**；该文件 :43 注释写的 100 系错，订正需 jar delta，随下批发版）。
  - **复测结论（勿再当"池是瓶颈"）**：整页混合负载全程 `db_pending=0`、`db_active` 峰仅 **18** ⇒ **池 10 不是串行点**；抬池只把纯 DB 混合的 c=16 档由 181.7 抬到 **202.6 rps（+11.5%）**、并把 c=64 的 p95 / p99 削 **26% / 33%**，静态与整页各档差值落在噪声带内。真天花板是 **pod 的 1 vCPU cgroup 配额**（30s c=96 窗口 `nr_periods +306 / nr_throttled +244`＝**79.7% 周期被限流**）叠加**宿主仅 2 核**（`nproc` = 2），公网侧另由 **~3Mbps 带宽**封顶。数字、命令与副作用（444 条压测断连产生的 `ClientAbortException` 落兜底 handler）见 [RELEASE-LOG.md](RELEASE-LOG.md) 同日「运维变更」批。

- 清单入库：本目录 [`k8s/`](k8s)（`deployment-green.yaml`/`deployment-blue.yaml`/`app-env.keys.txt` 仅键名），实例落位 `/opt/family-tree/k8s/`。**发版后必须把在任槽的 tag 同步回仓库清单并重装实例副本**——2026-12-09 v105 复核发现 `deployment-green.yaml` 的仓库与实例副本**逐字节等值**（sha256 前缀 `10c3de69abf164d2`）却停在 `v103-local`，而 live green 已是 `v105-local`：**照该文件 `apply` 会把在任槽降级到旧版**，V48 之后属破坏性动作（比回滚锚还危险，因为 v103 同样读不到改名后的列）。仓库侧已订正为 `v105-local`（新 sha256 前缀 `54c67e0c09d6142c`），实例副本随同轮文档重传后按 §10 现算复验。
- 网络约束（实测）：pod overlay 无 SNAT、pod→宿主 eth0 端口不通 → app pod 必须 `hostNetwork: true + dnsPolicy: Default`；镜像 `imagePullPolicy: Never`，每版的镜像须在 containerd 的 `k8s.io` 命名空间里（2026-12-07 批次 C 起由 §4c 的 buildkit 直接建到该命名空间，不再事后导入）。

### 11.2 每次发版（蓝绿互切，零停机）

> **2026-11-27 授权规则**：用户已明确后续 ECS 常规发版按既有 SOP 自动执行，不再逐次确认切流/部署；`clean package`、备份、旁路验收、六处全量切换、旧槽缩容、哨兵/公网复验、SOP/manifest 登记、commit+push 仍是硬门槛；用户明确要求暂不提交的批次除外，并须在独立台账注明。破坏性迁移、清理生产资源、修改安全/网络配置等超范围动作仍按原有点名授权边界处理。

1. 第 1~4 步照旧（预检/备份/jar 按 §4c 的 **buildkit 链**构建：配方入库件 [`Dockerfile.app`](Dockerfile.app) + `buildctl --output type=image,name=docker.io/library/family-tree:vNN-local,unpack=true`，产物直落 `k8s.io`；体积恒定 ~330MB，演练实测 305.9 MiB、构建 120s）。
2. ~~导入 k3s：`docker save family-tree:vNN-local | k3s ctr -n k8s.io images import -`~~ **自 2026-12-07 批次 C 起无此步**（构建器已直写 CRI 命名空间）。改为两条复确认：`k3s ctr -n k8s.io images ls -q | grep family-tree:vNN-local` 命中 1 条（buildctl 的 `DONE` 不等于镜像存在），再跑 §4c 的四项自检（镜像内 jar sha 等值 / docker 侧无该镜像 / Config 逐字对照 / 层数 = 基座 + 1）。
3. 起**空闲槽**（当前在任的反面）：`sed 's/green/blue/g; s/8092/8091/g' deployment-green.yaml > deployment-blue.yaml`（反向同理），改 image tag 后 `k3s kubectl -n prod apply -f` + `rollout status --timeout=180s`（实测 ~87s）。
4. 旁路验收打空闲槽端口（8091/8092）：直接跑 `sh /opt/family-tree/ft-sidecar-accept.sh <槽口>`（先按 §10 说明把 `?v=` 与探针用户名改成本版），期望末行 `FT_SIDECAR_ACCEPTANCE_OK`、`rc=0`；任一项 FAIL 先判是断言口径过期还是应用缺陷，再决定改脚本还是重打镜像（v100 首轮两处 FAIL 是口径，一处 500 是真缺陷）。同时补读数。日志按 §9 的口径读**宿主文件**（`/opt/family-tree/logs/family-tree-error.log` 切启动时间戳之后的切片），**不要用 `k3s kubectl logs` 的 stdout 判 ERROR**——profile 是 `mysql`，stdout 里只有启动横幅，`grep " ERROR "` 恒 0 属假绿。
5. 切流：备份 conf → `sed -i 's|127.0.0.1:809X|127.0.0.1:809Y|g' /etc/nginx/conf.d/family-tree.conf`（**2026-12-10 起 3 处全量**，80 块改纯跳转前是 6 处；sed 后要拿 `grep -c 127.0.0.1:809X` 复确认 =0、新端口 =3，**并把 `/opt/family-tree/nginx-family-tree.conf` 同步成新的 live**，否则 `ecs-setup.sh nginx` 的源头件会停在旧槽；**该件与仓库份的漂移、以及 `stage_nginx` 源头件陈旧到足以打坏入口，见 §10 的 `/etc/nginx/conf.d/family-tree.conf` 行——任何情况下不得用 `./ecs-setup.sh nginx` 代替本步的 sed**）→ `nginx -t && systemctl reload nginx` → 入口复验（root80/config/login.html/公网）。会话在 Redis，切流本身不销毁会话数据——**但「用户端不掉线」要能验才有意义**：`redis-cli -h 127.0.0.1 -p 6379 --scan --pattern "spring:session:sessions:*" | wc -l` 得 >0 才有活会话可对照（2026-12-06 22:03 起现网会话落在**宿主原生 redis**，命令此前写作 `docker exec family-tree-redis …`；锚点里那份是冻结副本，扫它恒 0 属假绿/假红，见 §16）；用户空闲（会话 TTL 30m）时键数本来就是 0，既不能当证据也不能当反证，那种窗口只能靠「流量确实落到新槽」间接判：`grep -oE "http-nio-809[12]" /opt/family-tree/logs/family-tree.log | tail -400 | sort | uniq -c` 看线程名（2026-11-25 20:48 那次切流即属此类：入口四项 200、末 400 行里 351 行是 `8092`，`spring:session` 0 键是因为最后一次真实 LOGIN 在 09:45 CST）。
   - 若要用 nginx access log 的时间戳做「切流之后」切片，nginx 格式是 `01/Dec/2026:07:29:38 +0800`，**小时从第 13 位开始**：`awk -F"[][]" '{t=substr($2,13,5); if (t>="08:01") …}'`。取 14 位会截成 `7:29:`，字符串比较恒真，把切流前的 409 记成切流后的假绿/假红（v101 首轮即如此，408 行全落进「切流后」）；报告里的「切流后 409=0」必须是改正偏移后的数。
   - **切流后立即扫一次残留写锁**（固定动作，不等告警）。锁键在 Redis，切流不会带走它，旧槽未释放的锁会跟着会话继续挡新槽的写请求，表象就是切流后仍有用户报「另一请求处理中」：

     ```bash
     redis-cli -h 127.0.0.1 -p 6379 --scan --pattern 'session:write:*' \
       | while read k; do echo "$k ttl=$(redis-cli -h 127.0.0.1 -p 6379 ttl "$k")"; done
     ```

     租约 30m，正常持有时间等于请求耗时，故按 **held = 1800 − ttl > 90s 判可疑**（无业务写会跑 90 秒）；
     可疑键要先确认该会话**没有在途写请求**（看切流后 nginx 访问日志该用户/会话的请求是否已停）再逐键
     `del`，否则等于给正在跑的写解锁、让两个写并发落库。**只删 `session:write:` 前缀，严禁碰 `spring:session:`**
     （后者删了把在线用户踢下线）。全量口径与告警联动见 [`../DEPLOY.md`](../DEPLOY.md) §5.3。
     v102 起 `GET /api/auth/me` 已从写闸门例外里摘出（只读方法一律放行，且只纠偏失效会话、正常请求不回写），
     所以空闲窗口扫到任何 `session:write:*` 都是需要查的残留，不再是 v101 那种「/me 占锁属残余」的解释空间。
6. 旧槽 `scale --replicas=0` 转休眠锚（内存即回 ~700MB）。数据面自 2026-12-06 22:03 起为宿主原生 mysqld/redis（见 §16），全程不动；**批次 E 之后已无 compose 锚点可提**，本步的"不动"对象只剩原生实例。
7. 登记 [`RELEASE-LOG.md`](RELEASE-LOG.md)：记录实际切流完成的 **CST/UTC 发布时间**、用户可读的 **发布内容**、commit、镜像/jar 摘要、备份、验收结果、在任槽位与回滚锚；台账与 SOP 同步上传实例后按 ECS 发版约定 commit+push。

### 11.3 回滚

- ~~终极兜底：compose app :8090 已退役但可随时复活（`docker start family-tree-app` 等 ~50s health，再切回 `.bak.pre-k3s-*` conf + reload）~~ **该路径已随 §17 批次 E（2026-12-07 15:14 CST）消失**：dockerd、五个容器、`docker-compose*.yml`（改名 `.retired-s17e-*`）与 `/data/docker`（7.0G）均已回收，锚点 datadir 亦于 17:51 CST 复验后删除。批次 E 之后**没有"一键回退"这回事**，回滚阶梯缩为三级：
  1. **秒级**＝nginx 反向 sed（或 `cp` 最近一份 `.bak.pre-*-<ts>`）+ reload 回休眠/在任的另一槽；
  2. **分钟级**＝旧槽已休眠则 `scale --replicas=1`（冷启 ≤2min，实测 rollout OK 后探针 UP）再切回，前提是旧版镜像仍在 containerd 的 `k8s.io`。现窗实测（2026-12-08 10:18 CST 只读枚举 `k3s ctr -n k8s.io images ls -q | grep family-tree | sort`）共 **21 个 tag**：`app-base` + `v85`~`v103` 全序列（缺 `v100`，其被 `v100b` 取代后于 2026-12-01 经点名授权删除，见 §11 首段），**但"回滚目标可下探到哪一版"要按 blob 完整性而非 tag 列表判定**——2026-12-08 14:00 CST 逐 tag 审计（`content get <manifest>` 的每个 digest 比对 `content ls`）显示 `v85-local` 与 `v86-local` 各缺 1 个 blob，缺的正是 jar 层（`2689b8be…`，manifest 声明 137,891,328B，`content get` 返回 `not found`），即**这两版 tag 在列表里却起不来**；实际可下探的最旧目标是 **`v87-local`**。其余 19 个 tag 层齐备。这些 tag 全部仍在 containerd 侧，**历史镜像 prune 属待点名授权项**（判据与点名边界见 §4c「基座防误删」条、§9 的历次清理记录、**§11.4 的阈值策略条**与 [RELEASE-LOG.md](RELEASE-LOG.md) 2026-12-08「文档口径对齐」条），未 prune 前不要宣称"只剩近三次"；
  3. **十分钟级（k3s 或整节点不可用）**＝重装/拉起 k3s → 用 §4c 的 buildkit 链重建目标版镜像（`buildctl --output type=image,name=docker.io/library/family-tree:vNN-local,unpack=true` 直写 `k8s.io`），或把归档 tar 导入 containerd（`k3s ctr -n k8s.io images import <tar>`）。归档侧实测（2026-12-08 10:18–10:19 CST 只读枚举 + `tar` 元数据探测）：`/opt/family-tree/backups/rollback-20261128/` 内有 `family-tree-v95-local.tar`、`app-v95.jar`、`config-snapshot-20261128.tar.gz`、`RESTORE.md`、`SHA256SUMS`、`ft-make-base.sh`；`/opt/family-tree/backup/` 内有 `family-tree-app-base-20261125.tar.gz`（63,323,878B）与 **`family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，批次 E 当日为断链另做的 containerd 侧副本）**。三份 tar **同时含 `index.json` 与 `manifest.json`**（OCI 布局 + docker-archive 兼容元数据），故 `ctr images import` 与 `docker load` 两种读法都吃得下——这证到"归档未截断、元数据齐备"为止，**不证导入后 pod 能起**（第 3 级未演练，见下条）。导入后须核 `images ls -q` 的名字（落库名带 `docker.io/library/` 前缀，而 deployment 的 `image:` 写 `family-tree:vNN-local`）与 `SHA256SUMS` 一致。数据侧：现网库在 `/data/mysql-native`（不在批次 E 删除范围）；datadir 若也不可用，从 `backups/family_tree_native_*.sql.gz` 最近一份重建（现窗实测最新 `family_tree_native_20261208_030001.sql.gz`，即批次 A 换装后 cron 产出的**原生库**副本；12-06 22:03 之前那批无 `native` 前缀的产物是锚点旧副本，不可用于现网回灌）→ 按 §11.1 重建 secret（**必须先做磁盘副本与 secret 的逐键对照**，见 §11.1 的 2026-12-07 陷阱条）→ `apply` 蓝绿清单；
  ⚠️ **第 3 级自批次 E 之后从未演练**（原演练窗口用的还是 docker 路径，见 §12.5 / §14.5），属已知未验证兜底；按新链路做一次回滚演练已登记为待办（[RELEASE-LOG.md](RELEASE-LOG.md) 2026-12-08 文档批条的「本次执行后仍剩余」第 3 组）。执行该演练属生产写入，需点名授权。**范围收窄（2026-12-08 20:24 CST）**：本条未演练对象只剩第 3 级（tar 导入／buildkit 重建后 pod 能否起）；第 1/2 级已按新链路实做并通过，见下下条。
- **第 1/2 级的前提出具（2026-12-08 14:04 CST 只读实测）**：`v102-local` 与 `v103-local` 两个镜像里的 `app.jar` 抽出来对读，`BOOT-INF/classes/db/migration/` 均为 **h2 47 + mysql 47、顶版 V47、文件名集合等集**——当前在任版本相对回滚锚**未带迁移**，故本窗口回滚不触发上一条「禁用蓝绿重叠」的破坏性迁移条件；内存侧 `free -m` 可用 2002MB、现役 JVM RSS 427MB、两槽 `limits.memory=768Mi`，蓝槽 `scale 1` 的增量落在余量内。取证链与清理见 [RELEASE-LOG.md](RELEASE-LOG.md) 同日「第 3 组项 3/4」批的「回滚演练前提核实」行。
- **第 1/2 级回滚演练已执行并通过（2026-12-08 20:22:24–20:23:30 CST，蓝槽在任 66 秒）**：预检 → `/opt/family-tree/backup.sh` 现跑一份（`family_tree_native_20261208_202023.sql.gz` / `config-20261208_202023.tar.gz`，`tables=35`）→ `scale deploy/family-tree-app-blue --replicas=1`（rollout 96s，`/actuator/health` UP）→ `sh /opt/family-tree/ft-sidecar-accept.sh 8091` 全 22 项 OK、`FT_SIDECAR_ACCEPTANCE_OK rc=0`（**验收未过即不切流，该中止分支未触发**）→ 备份 conf 为 `family-tree.conf.bak.pre-rollback-drill-20261208_202224` → `sed 8092→8091`（6 处全量，复确认 `8092=0 / 8091=6`）→ `nginx -t` 通过才 reload → 复验（入口五项 200、公网两项 200、哨兵首行 `mode=k3s base=http://127.0.0.1:8091` 四行 OK `rc=0`、`session:write:*` 0 键）→ 回切 `sed 8091→8092`（与备份件 `diff` 无差异）→ `scale --replicas=0` 复原。**落到旧槽的判据用线程名，不用会话键数**：该窗口 `spring:session` 为 0 键（空闲），按本文件 §11.2 第 5 步属"既不能当证据也不能当反证"；实测切流后应用日志切片 44 行**全为 `http-nio-8091`**、最后一条 `8092` 停在切流前 19:59:16，回切后 `8091` 止于 20:23:30.954、`8092` 自 20:23:40.658 恢复。数据面证据：`flyway_schema_history` 在蓝槽启动后仍为 `MAX(version)=47 / rows=47 / success=47`（旧版无待应用迁移，与上条的 jar 内容对读互证）；`operation_log` 窗口内仅 3 条 `LOGIN_FAIL` 审计（旁路验收与哨兵的假凭据探针，每次发版同此副作用）；`family-tree-error.log` mtime 仍为 2026-12-06 12:31:54，**当日零新增 ERROR**；复原后 `up{slot="green"}=1 / up{slot="blue"}=0`、`/api/v1/alerts` 空、可用内存回到 1994MB。两次自纠（切流后状态分布首采用了 `substr($2,14,8)`，正撞本文件 §11.2 :498 记录的时间戳偏移坑，把全天日志算进"切流后"得出一组假数，改正为 `substr($2,13,8)` 后真值为 8 条请求全 200；`diff` 首跑用回切当刻重算的 TS 拼旧件名，指向不存在的文件）与完整时刻链见 [RELEASE-LOG.md](RELEASE-LOG.md) 同日「第 3 组项 5」批。
- 切流/回滚之后一律重跑 `/opt/family-tree/ft-sentinel.sh`（自适应形态，期望首行 `mode=k3s` + 四行 OK、`rc=0`）。它报 FAIL 时**先确认闸门本身是否与拓扑匹配**，再动生产（§3 的反面教材）。
- **含破坏性 Flyway 迁移的版本禁用蓝绿重叠**（新槽跑迁移时旧槽还在写），走 §6 停机换版路线。**首次实际触发＝2026-12-09 的 v105（V48 把 34 张存量表的时间列改名）**：蓝槽 `scale 0`（15:38:21）→ 绿槽独占起 v105 落迁移（15:39:27 V48）→ 旁路验收 → nginx 六处 sed 切流（15:40:22），停机 **2m01s**；蓝槽保持 `replicas=0` 不发版。
- **⚠ 该类版本同时让上面两级阶梯失效**——第 1/2 级都默认“两版共享兼容 schema”，而破坏性迁移落地后旧槽（本例 `v104-local`，更早 `v103-local`）按旧列名生成 SQL，`scale --replicas=1` 会当场报未知列而**不是**回滚成功。故破坏性迁移版的回滚必须先做**数据层复原**：跑该迁移的反向件（本批＝[sql/V48-reverse-audit-column-renames.sql](sql/V48-reverse-audit-column-renames.sql)，由 V48 语句集程序化派生、断言为其精确逆、**未经演练**，且演练已于 2026-12-09 经用户裁决取消、该件不再作为回滚路径）或恢复发版前备份，之后才可切槽——订正后本条只有一条可执行路径（恢复备份），见本节末「回滚口径订正」。两份反向件均已按 §10 上传至实例 `/opt/family-tree/backup/` 并逐字节等值复验（V48 `7166d33e3313dfdd…` / 4,814B，2026-12-09 15:17；V49 `11ad6b144db659fb…` / 3,679B，同日 20:23），仓库与实例双在。
- **V49（逻辑删除启用批）已随 `v106` 在生产执行（2026-12-09 20:21:46 CST，经用户点名授权）**：仓库两侧各 **49** 支脚本、顶版 V49，给 **9 张白名单内容表**补 `is_deleted`（mysql `TINYINT UNSIGNED NOT NULL DEFAULT 0`、h2 无 `UNSIGNED`/`COMMENT` 故取 `TINYINT NOT NULL DEFAULT 0`）并同步 9 个 DO 字段 `deleted`；现网复测 `schema_top=49 / rows=49 / success=49`、`is_deleted` 命中 **9** 张，两侧顶版同为 V49、此前的分叉已闭合。**本版仍必须走 §6 停机路线，不得按 §11 做蓝绿重叠**——理由与「旧槽起不起得来」无关（纯追加列，v105 的 SQL 不引用它），而在**双槽语义分叉**：重叠窗口内旧槽对该 9 张表的 `deleteById` 仍是物理 DELETE、新槽已是 UPDATE，两套语义混写会让被物理删掉的行无法复原。它与 V48 的差别也只在**回滚侧**：V48 改名会直接让旧槽报未知列（上条），V49 落地后旧槽可正常起，但新槽软删的行在旧版会重新可见，故该版回滚同样按「数据层复原」处理（恢复发版前备份 `/opt/family-tree/backups/family_tree_native_20261209_201834.sql.gz`，或（仅留档描述、非回滚路径，见本节末订正条）跑 `DROP COLUMN is_deleted` ×9 的反向件 [sql/V49-reverse-logic-delete-columns.sql](sql/V49-reverse-logic-delete-columns.sql)（sha256 `11ad6b144db659fb7813dfb6069f36d7b2a38b06676e51595266ee70a0335253` / 3,679B / 44 行，由 V49 的 ADD 语句集程序化派生并三方断言等值——mysql 9 = h2 9 = 护栏白名单 9；**未经演练，且演练已于 2026-12-09 经用户裁决取消＝仅作留档、不作为回滚路径**；已按 §10 上传至实例 `/opt/family-tree/backup/` 并逐字节等值复验）。**该反向件与 V48 那份的性质不同**：DROP 列会把 V49 窗口内落下的软删行（`is_deleted = 1`）**重新放回可见集**，故件内先给 9 条只读盘点语句，非 0 即须先与使用者确认这些删除是否保留，再决定是否 DROP；件内刻意不含任何 `DELETE`——数据销毁不由反向件顺带完成）。
- **v107 让第 1/2 级阶梯复原（2026-12-10 08:05:56 CST 蓝绿零停机上线）**：v107 相对回滚锚 v106 **零迁移 delta**（两侧各 49 支、顶版 V49 == 现网 49），两版共享同一 schema，故 ① nginx 反向 `sed`（备份件 `/root/family-tree.conf.bak.pre-v107-20261210_080556`）与 ② `scale deploy/family-tree-app-blue --replicas=1`（该槽 `v106-local`，DO 已含 V49 批的 9 个 `deleted` 字段）均重新可用——上文两条粗体限制的作用域自此是「跨 V49/V48 的 schema 复原」，不含 v107↔v106 这一对。**回滚的已知代价**：v107 期间由登录用户写入的 `creator` / `modifier` 账号 ID 在 v106 上仍照常读写（两列自 V48 起存在、DO 无改名），只是回滚后的新写入退回 `sys`，不丢既有值。**第 3 级仍从未演练**（下下条），且若要回到 **V48 / V47 schema** 依旧只剩恢复发版前备份一条（下条订正不受本条影响）。
- **v108 延续该复原（2026-12-10 13:39:39 CST 蓝绿零停机上线）**：v108 相对回滚锚 v107 **零迁移 delta**（两侧各 49 支、现网 49/49/49），且改动全为静态资源（三份 HTML/CSS），故 ① nginx 三处端口 `sed`（备份件 `/opt/family-tree/family-tree.conf.bak.pre-v108-20261210_133930`）与 ② `scale deploy/family-tree-app-green --replicas=1`（该槽 `v107-local`，与 v108 同 schema 且 DO 已含 9 个 `deleted` 字段）均可用，回滚无数据层代价、也不改变已写入的 `creator` / `modifier` 语义。**第 3 级（整库恢复到 `backups/family_tree_native_20261210_132940.sql.gz`）仍未演练，需点名授权。**

- **V50（农历口径批）已随 v109 在生产执行（2026-12-22 20:58:31 CST）**：切流前预检读到的是仓库两侧各 **50** 支而现网 `schema_top=49`，属**预期的待发布分叉而非漂移**；起槽（蓝槽 8091）自动迁移后复测 `schema_top=50 / rows=50 / success=50`、V50 行 `success=1` / `description=add death and anniversary calendar`、两列均 `int NULL`、表数仍 **35**，两侧顶版自此一致。该批＝`family_node.death_calendar` + `family_anniversary.anniversary_calendar` 两条纯追加 `ALTER`（双侧同批、不建表、不建索引、不回填），按 §11.3 **不属破坏性迁移**——不改写入语义，旧槽 SQL 也不引用新列，故本版按 §11 蓝绿零停机上线（**非 §6 停机路线**），并按 §15.1 复验 `up` 指标指向新在任槽。**与 V48 / V49 的关键差别在回滚侧**：旧槽（绿槽 `v108-local`）的 DO 不含这两列、查询照常，故第 1/2 级阶梯对本版仍然可用，不需要数据层复原，也**不产出反向件留档**（`DROP COLUMN` 即逆操作且现网无依赖该列的写入路径）。登记见 [RELEASE-LOG.md](RELEASE-LOG.md) v109 段。
- **V51（婚姻双历法批）已随 v110 在生产执行（2026-12-23 21:40:54 CST）**：仓库两侧各 **51** 支、文件名集合等集，切流前预检读到现网 `schema_top=50`（与仓库顶版的差＝待发布分叉，非漂移）；起槽（绿槽 8092）自动迁移后复测 `schema_top=51 / rows=51 / success=51`、V51 行 `success=1` / `description=add relation calendar`、`family_relation.marriage_calendar` 与 `divorce_calendar` 均 `int NULL`、表数仍 **35**。该批＝`family_relation` 两条纯追加 `ALTER`（双侧同批、不建表、不建索引、不回填），按 §11.3 **不属破坏性迁移**、也不属 V49 那类「双槽语义分叉」（新列在 v109 侧无人读写），故按 §11 蓝绿零停机上线；回滚侧与 V50 同论——旧槽（蓝槽 `v109-local`）的 DO 不含这两列，第 1/2 级阶梯仍可用，**不产出反向件**。顶版断言的同步点见 [docs/code-review-checklist.md](../../docs/code-review-checklist.md) 清单 #33（本轮的 50→51 由 V51 代码 commit `5ab120c` 同批携带，非事后补改；该常量只在 CI 的 `MYSQL_IT_ENABLED` job 生效，本机 `clean verify` 整类跳过，故顶版上抬必须与迁移同批手改）。**该 CI 兜底本轮已兑现**：CI run `51352199469` 的 `MySQL 8 集成测试` job `158651480423` 于 **2026-12-23 22:11:00–22:12:25 CST** 在批次 ③ 的 push 提交 `4c30816` 上 `completed success`，且该 job 末步「确认 MySQL 集成测试实际执行且未跳过」按 surefire XML 断言 `tests` 大于 0 且 `failures` / `errors` / `skipped` 均为 0。登记见 [RELEASE-LOG.md](RELEASE-LOG.md) v110 段。
- **回滚口径订正（2026-12-09 经用户裁决，原话「V49之后不需要再回到V48」）**：上面两条列出的**两份反向件**（V48 `7166d33e3313dfdd…` / V49 `11ad6b144db659fb…`）**不再做隔离副本演练**——件继续入库并保留实例副本（§10 表两行与本节 V49 条已就地标注）但**不作为回滚路径**。故 v106 及之后要回到 V48 / V47 schema，只有**恢复发版前备份**一条：`/opt/family-tree/backups/family_tree_native_20261209_201834.sql.gz`（v106 前）或 `/opt/family-tree/backups/family_tree_native_20261209_150929.sql.gz`（v105 前），按本节三级阶梯的**第 3 级**执行（`gunzip` 导回宿主原生 mysqld + 起槽 + 重跑 §3 验收与 §11.2 步骤 7 的三项复验）。**代价已写明**：① 该裁决使「改库型回滚」失去第二兜底，只剩整库覆盖；② 备份之后落库的业务数据全部丢失；③ 第 3 级本身仍未演练（见 RELEASE-LOG v104 遗留③沿用条），首次实操须现场逐步核对。**若将来仍需反向件路径，须重新点名授权并要求先演练。**

### 11.4 已知挂起项

metrics-server 0/1（pod 网段打不到宿主 10250，不影响发布链）；overlay 无 SNAT 不修；~~`v74-baseexport` 单副本待 `docker save` 异备份~~（baseexport 已断链作废，**2026-11-25 由 `family-tree:app-base` 接替**，其实例本地 gzip 备份已落 `/opt/family-tree/backup/family-tree-app-base-20261125.tar.gz`——⚠仍与镜像库同盘同机，误删实例/整盘故障时无异地副本，异机落点待点名）；compose app 已于 2026-11-24 退役、其容器与镜像已随 §17 批次 E（2026-12-07 15:14）删除，见 §11.3 的三级回滚阶梯。

**历史镜像 prune 改为"带阈值的策略"，2026-12-08 判定为不执行**（取证见 [RELEASE-LOG.md](RELEASE-LOG.md) 同日"第 3 组项 3/4"批）。实测事实：containerd `k8s.io` 内共 **21 个** `family-tree` tag（`app-base` + `v85`~`v99` + `v96b` + `v100b`/`v101`/`v102`/`v103`，缺 `v100`）；`/opt/family-tree/backup/jars-pre-*` 与 `backups/rollback-20261128/` 合计 **11 份**归档 jar，**与现役 tag 的交集只有 `v95`**（`v100.jar` 不是 `v100b-local` 那个构建）。`v85-local`/`v86-local` 的 jar 层 blob 已不在内容库（`k3s ctr -n k8s.io content get <digest>` → `not found`），即**这两版既抽不出 jar、删了也不回收空间**——悬空元数据，是"prune 不可逆"的现成反例。可删上限约 **2.0GiB**（18 个候选中 16 个各带一条 ~131.5MiB 私有层），而当时 `/` 余 **20G**（47% 使用）、`/data` 余 37G、containerd 目录 7.2G，**无空间压力**；换取 2G 需先新增约 2.1G 的 jar 归档（同盘）并承担不可逆风险，净收益为负。 **2026-12-09 20:46 CST 复测（随 v106 发版后）**：`family-tree:*` tag 由本条的 21 条升至 **24** 条（本条枚列举无 `v104`，+v104／v105／v106 三次发版各 +1 条自洽）、镜像库总目 **66** 条；可删候选相应为 **21** 个（24 − `app-base` − 在任 `v106-local` − 锚 `v105-local`），`/` 可用 **21G** 仍未触发本条阈值，**判定不变（不执行）**。取证命令（须写绝对路径，`sudo` 会丢 PATH；其 CRI v1alpha2 DEPRECATION 警告走 stderr、不污染统计）：

```bash
sudo /usr/local/bin/k3s ctr -n k8s.io images ls | awk '{print $1}' \
  | grep '^docker.io/library/family-tree:' | sed 's#^docker.io/library/##' | sort -V
```


- **触发条件**：`df -h /` 使用率 ≥80% 或可用 <6G 时才做，且按 §13 优先排查可再生件（`/tmp` 探针、`backups/rollback-20261128/family-tree-v95-local.tar` 331M 这类 docker 时代死件）。
- **执行顺序（不得跳步）**：① 逐 tag 抽 jar——`M=$(k3s ctr -n k8s.io images ls | awk -v R=<ref> '$1==R{print $3}')`，`k3s ctr -n k8s.io content get $M` 取 manifest 末层 digest，`content get <digest> > /tmp/<v>.tar`，`tar -xOf /tmp/<v>.tar app/app.jar > backup/jars-pre-prune-<ts>/<v>.jar`（未压缩层，`app-base` 那条共享层不要抽）；② `sha256sum` 落 `<ts>.SHA256SUMS` 并逐份 `python3 -c "import zipfile;print(zipfile.ZipFile(f).testzip())"` 判损坏；③ 只删已抽出的 tag：`k3s ctr -n k8s.io images rm <ref>`；④ `k3s ctr -n k8s.io content prune`；⑤ 复跑 blob 审计确认剩下的每个 tag 层齐备。
- **永久保留**：`app-base`（§4c 基座，断链即失去离线重建能力，见 §4b/§4c）、在任槽镜像、回滚锚槽镜像。

## 12. 实例重启后的自愈（2026-11-28 实测）

### 12.1 现象与根因

2026-11-28 19:04 CST 左右实例重启后，公网入口全量 502，`k3s kubectl -n prod get pods` 蓝槽 `CrashLoopBackOff`，而 nginx / k3s 本身都正常起来、镜像与数据卷完好。**不自恢的是 compose 数据面**：`family-tree-mysql` / `family-tree-redis` 停在 Exited，`restart=unless-stopped` 白写了——docker 起容器时报网络不存在：

```
ZONE_CONFLICT: 'br-98737a40d76d' already bound to a zone
failed to create endpoint family-tree-mysql on network family-tree_default: network ... does not exist
```

链路：docker 按重启前的记录用**旧网络 ID** 重建网桥 `br-<12位ID>` → firewalld 的 **permanent** 配置里还留着同名网桥绑到 `trusted` 区 → 创建网络被 `ZONE_CONFLICT` 打断 → `family-tree_default` 没建出来 → 两个数据面容器被跳过 → app 连不上 3308/6381 → 崩溃重启 → nginx 502。这也正是 §10 里 `ft-firewall-guard.sh` 头部注释坚持「不做 `--permanent`」的原因：**落盘的网桥名下次重启不一定是它**，陈旧绑定反而是毒。后来由 `compose up` 重建的网络会拿到**新 ID**，而 redis 容器还钉在死掉的旧 ID 上，`docker start` 直接 `Error response from daemon: network 98737a40d76d… not found`。

### 12.2 手工恢复三拍（应急用，日常已由 §12.3 的 unit 接管）

```sh
firewall-cmd --permanent --zone=trusted --remove-interface=br-<陈旧ID> && firewall-cmd --reload
docker compose --project-directory /opt/family-tree -f /opt/family-tree/docker-compose.yml up -d mysql
docker network disconnect -f family-tree_default family-tree-redis   # 容器还钉在死网络上，必须先摘再接
docker network connect family-tree_default family-tree-redis
docker start family-tree-redis
```

MySQL 起来后蓝槽 pod 会自己收敛（探针转 ready），**不需要**动 nginx、不需要切槽、不需要 `rollout restart`；只在 pod 卡住时才 `k3s kubectl -n prod rollout restart deployment/family-tree-app-blue`。恢复完复跑 §7 的哨兵与读数（`/opt/family-tree/ft-sentinel.sh` 期望 `mode=k3s` + 四行 OK、`rc=0`）。

### 12.3 固化：`ft-boot-recover.service`

`ops/ft-boot-recover.sh` + `ops/ft-boot-recover.service` 已上传实例并 `systemctl enable`（见 §10 落位表），每次开机 `multi-user.target` 后跑一遍，幂等可手摇重跑（须用 `systemctl restart`，日志 `/opt/family-tree/logs/ft-boot-recover.log`）。**本节描述的就是现装行为**：2026-12-07 14:11:36 CST 批次 D 已把实例版换到仓库原生判据版（`c2744d9d09237b5a`，含 `--defaults-extra-file` 修复），故 12.2/12.3 末尾那段 2026-11-28 留痕是**旧 compose 版**的历史证据，只用于说明幂等空跑零副作用，不再描述现装形态。

现装版（= 批次 D 后的仓库版）做四件事，**不再有「等 docker daemon 就绪」这个前置**——docker 缺席时记 `docker 不在 PATH：按已卸载处理` 并跳过锚点段继续（批次 D 去掉的正是这条硬退出，否则批次 E 之后重启无人拉起应用槽）：

1. **补数据盘 bind + 剪根因**：先查 `/proc/mounts` 有没有 `/data`（ fstab 的 `/dev/vdb1` 行没生效时只告警继续），再补挂 `/data/family-tree/{logs,data,backup,backups}` → `/opt/family-tree/…`；随后遍历 `firewall-cmd --permanent --zone=trusted --list-interfaces`，只挑 `br-*` 且对应 docker 网络已不存在的条目删掉（runtime 绑定同删），若网桥已无成员口则 `ip link delete` 收孤儿网桥；
2. **拉起宿主原生 mysqld / redis（失败即中止）**：先 `guard_native_datadir`——`/data/mysql-native/ibdata1` 不存在即判「数据盘没挂上」并**拒绝启动**原生 mysqld（否则它会对着空 datadir 初始化出一套新库）；通过后 `systemctl start mysqld redis`（⚠️ `RemainAfterExit` 的 oneshot 单元下 `start` 是静默 no-op，要看 `journalctl -u ft-boot-recover.service` 与 `ExecMainStatus`），再等 `$MYSQL_NATIVE -e "SELECT 1"`，即 **`mysql --defaults-extra-file=/root/.my.cnf`**（≤60s，就绪时日志带 `原生 mysqld 可查询（8.0.46//data/mysql-native//3306）`，2026-12-07 14:41:12 实测原文）。⚠️ **单元内 `$HOME` 为空，裸写 `mysql` 读不到 `/root/.my.cnf`**，会 60s 全报 `ERROR 1045 … (using password: NO)` 而被误判成「mysqld 不可查询」——该坑实测记录见 §16.7 批次 D 闭环记录第 3 条与 `redis-cli -h 127.0.0.1 -p 6379 ping` = `PONG`（≤60s）；任一不就绪即 `exit 1` 并**跳过**应用槽检查——应用依赖的就是这一对原生实例；
3. **compose 数据栈四级兜底（批次 E 起整段不再执行——本机无 docker 时脚本记 `docker 不在 PATH：按已卸载处理` 并 `跳过 compose 锚点`，15:18:48 实测末次运行 `ExecMainStatus=0`；以下为 E 之前形态）**：`/data/family-tree/data/ibdata1` 存在时才按 `compose up -d <svc>` → `docker start` → `network disconnect -f` + `connect` + `start` → `compose up -d --force-recreate`（正是 12.2 那套 ladder 的代码化）拉起 `family-tree-mysql` / `family-tree-redis`，日志前缀改为 `compose 锚点 …`；失败写「锚点容器 … 未拉起（不影响应用，回滚时需人工处理）」并**不计入返回码**——锚点里的库自 2026-12-06 22:03 起就不再增长，它的 `healthy` 早已不代表应用可用，绝不能拿来做就绪判据；
4. **确认应用槽**：遍历 `8091 / 8092` 任一端口出 200（≤300s），仍不通才**只对 `spec.replicas>0` 的那个 deployment** `rollout restart`（在任方随蓝绿切流换位，脚本只处理 `spec.replicas>0` 的槽，不按固定蓝绿槽位判断）。

作用范围严格限定在这一套：不启动已退役的 compose app、不碰绿槽 `replicas=0`、不改 nginx 与防火墙端口/服务策略（只动指向已死网络的 trusted 区网桥条目）；对 systemd 单元（含原生 `mysqld` / `redis`）**只做 start，绝不改 enable 状态**，发现未开机自起只写「提醒：$unit 未设置开机自起」。

2026-11-28 19:34 在**当前健康状态**下手跑一次（**实例上装的 compose 版**，故第 2/3 步仍是容器 ladder 与 `healthy` 判据），全绿且零副作用：

```
19:34:37 已清除陈旧 permanent 绑定 br-98737a40d76d（对应 docker 网络已不存在）
19:34:38 已删除孤儿网桥 br-98737a40d76d
19:34:38 family-tree-mysql 已在运行 / family-tree-redis 已在运行
19:34:38 mysql 已 healthy / redis 返回 PONG / 应用槽 8091 health=200
19:34:38 === ft-boot-recover 结束，返回码 0 ===
```

跑完 `firewall-cmd --permanent --zone=trusted --list-interfaces` 为空，即下次重启不再有陈旧名可撞。

### 12.4 重启的固有副作用（不是 bug，别当故障查）

- **会话会不会丢，先查 TTL 再下结论**（2026-11-28 21:0x 复核，推翻本条原判「容器重启 = `dbsize` 归零，所有在线用户需重新登录」）：redis 以 `--appendonly yes` + `appendfsync everysec` 运行，AOF 重载**实测有效**——把 `appendonlydir` 副本挂进一次性 `redis:8.8.0` 容器，`DBSIZE` 与键名同线上一致；受控 `docker restart family-tree-redis`（1.022s）后，带 TTL 的探针键（`rate:limit:*` 剩 578/600s）与用户真实会话键（`spring:session:sessions:*` 剩 1792s）都原样存活。所以判断「重启是否踢掉在线用户」的正确动作是：先查重启时刻往前 **30m** 内有没有成功 `LOGIN`（`operation_log.operation_type LIKE '%LOGIN%'`，⚠️ 库时钟是 UTC，`@@system_time_zone=UTC`，要换算）。会话是 30m 滑动 TTL（`application-prod.yml`），窗口内无登录 = `dbsize` 掉的全是自然过期的限流探针键，**当时根本没有活会话可丢**，不是 AOF 失效。真正会丢的只有 `everysec` 之后那 ≤1s 的写。⚠️ **上述实测对象是 compose 容器 redis（AOF 在 `appendonlydir/`）；现网会话自 2026-12-06 22:03 起在宿主原生 redis（`dir /data/redis-native`，AOF 是单文件 `appendonly.aof` 而非目录，属 6.2 的旧布局），重启后是否保会话须按同一套「先数活会话再断言」的动作对原生实例重查，别把容器侧结论直接搬过来（见 §16）。**该重查已于 2026-12-07 21:29–21:33 按同一套动作对宿主原生实例做完，结论是「AOF 路径对重启保会话成立」**——单文件 AOF 重载有日志锚（`DB loaded from append only file: 0.008 seconds`）、重载前存活键 3 个与服务端自计 `expired_keys:3` 互证、`evicted_keys:0` 排除 LRU 淘汰，判据与前向路径实测见 §16.9；**其唯余的活会话样本已于 2026-12-08 08:14–08:18 补齐**（用户 08:09 真实登录后只读取证，见 §16.10：`ttl + age(lastAccessedTime) = 1800` 精确、AOF 内 17 次 `HMSET`+`PEXPIREAT` 刷新、活会话经冷拷一次性实例原样重载复原），原生侧自此不再缺样本。**该「先数活会话再断言」口径的原始出处见 §11.2 第 5 步。
- **活动表天然清空**：带 TTL 的临时键（限流、验证码）会自然过期，重启前后看到的数量差异多半来自这里，不必当成故障。
- **备份与照片不受影响**：`/opt/family-tree/backups`（cron `0 3 * * * backup.sh` 的落点，与存镜像 tar 的 `/opt/family-tree/backup` 是两个目录，见 §14 末「单/复数」条）与 hostPath `data/photos`、`logs` 都在宿主盘上。⚠️ 但**备份文件里装的是哪个库**要看实例上装的 `backup.sh` 版本：**2026-12-07 11:57 起现装那份已是原生口径**（默认 `FT_BACKUP_TARGET=native`，dump 的是 `127.0.0.1:3306` 的现网库）；在那之前每天 03:00 产出的是**冻结锚点的旧副本**而非现网库，取证与换装记录见 §2、§16.7 与 §17.0 批次 A。

### 12.5 演练状态（原「尚未做的验证」）

**真实重启演练已完成**：2026-11-28 20:49:38 整实例 `reboot`，开机 46s 数据面就绪、1min43s 应用槽 200、`ExecMainStatus=0`、`ZONE_CONFLICT` 未复现，见 §14.5。残留容器 `serene_easley`（Created）已于同日 20:54 `docker rm -f` 清理，见 §14.4。另：宝塔面板仍可能自己往 trusted 区加 permanent 绑定，但每次开机都会被本 unit 剪掉。

## 13. 磁盘与数据落位（数据盘 bind，2026-11-28）

### 13.1 磁盘现状

实例是**一系统盘 + 一数据盘**：`vda` 40G（`vda3` ext4 = `/`，迁移前 24G used / 64%）与 `vdb` 50G（`vdb1` ext4 = `/data`，此前空盘，fstab 里已有 `UUID=8b1a89e4-08ac-4036-9edb-0cf557072ede /data ext4 defaults 0 2`）。两块盘的 `queue/rotational` 都是 1（高效/普通云盘，不是 ESSD）。系统盘上的大户：`/var/lib/docker` 4.6G、`/var/lib/rancher/k3s` 4.0G、`/usr` 5.1G、`/root` 2.3G、`/opt/family-tree` 1.3G。

本轮先只把**业务数据**挪到数据盘：日志、照片、备份、MySQL datadir、Redis AOF。`/var/lib/docker` 与 k3s 的 data-root 当时仍在系统盘（挪它们要停 docker/k3s 并重建 containerd store，属另一个窗口）——**该窗口已于同日 20:36–20:43 走掉，见 §14**。

### 13.2 落位方式：bind 挂载，不改任何路径

```
/data/family-tree/{logs,data,backup,backups}   →（bind）   /opt/family-tree/{logs,data,backup,backups}
```

fstab 追加四行 `/data/family-tree/<d> /opt/family-tree/<d> none bind,nofail 0 0`，systemd-fstab-generator 生成四个 `opt-family\x2dtree-*.mount`。**用 bind 而不是改 compose / k8s 清单里的路径**，是为了让仓库侧每一处路径字符串保持原样（`./logs`、`./data/photos`、清单里的 hostPath、`backup.sh`、`ft-boot-recover.sh`），diff 面只有一个 fstab + compose 的两行卷声明。

`nofail` 的取舍是分层的：`/data` 本身**不带** `nofail`（数据盘挂不上就让开机失败，好过 mysqld 对着空目录初始化出一套新库），四条 bind 带 `nofail`（避免个别 bind 异常把整个开机卡进 emergency mode，由 `ft-boot-recover.sh` 开机补挂并判定）。

### 13.3 数据面从 named volume 切到 bind

实例上那版 compose 是老变体（`mysql-data:/var/lib/mysql`、`redis-data:/data`），仓库版早已是 bind。迁移动作：

```sh
docker stop -t 120 family-tree-mysql family-tree-redis          # 优雅停，InnoDB 要干净落盘
cp -a /var/lib/docker/volumes/family-tree_mysql-data/_data/. /opt/family-tree/data/mysql/
cp -a /var/lib/docker/volumes/family-tree_redis-data/_data/. /opt/family-tree/data/redis/
chown -R 999:999 /opt/family-tree/data                          # mysql/redis 官方镜像都以 uid 999 跑
sed -i 's|^      - mysql-data:/var/lib/mysql|      - ./data/mysql:/var/lib/mysql|' docker-compose.yml
sed -i 's|^      - redis-data:/data|      - ./data/redis:/data|' docker-compose.yml
docker compose --project-directory /opt/family-tree -f /opt/family-tree/docker-compose.yml up -d mysql redis
```

实测 InnoDB 191M + AOF 7.0M 复制约 1s。**迁移当时旧的两个 named volume（`family-tree_mysql-data` / `family-tree_redis-data`）留着不删**，作为「bind 侧出问题就回切卷声明」的对照副本；compose 末尾那份 `volumes:` 声明也原样保留（不被引用即无害）。对照副本的回收条件是「整实例重启演练通过」——**该条件已于 20:5x 满足，两个卷已 `docker volume rm`，见 §14.4**（compose 里的 `volumes:` 声明保留，重建即回到卷形态）。

⚠️ **compose 网络接管坑**：`family-tree_default` 是 19:2x 重启自愈时 `docker network connect` 建的，**没有 compose 标签**，`compose up` 直接拒绝：

```
network family-tree_default was found but has incorrect label com.docker.compose.network set to ''
```

处置：把挂在这个网络上的容器（`family-tree-app` / `-mysql` / `-redis`）全部 `docker network disconnect -f` → `docker network rm family-tree_default` → 让 compose 自己重建（文件里已声明 `networks: default.name: family-tree_default`）→ 再把退役的 `family-tree-app` 重新 `docker network connect` 回去，保持回滚容器可用。

### 13.4 为什么顺带做了一次蓝绿切流

k3s pod 的 hostPath 是**建容器时解析到 inode** 的，事后在底下挂 bind 不会改写已运行 pod 的指向——蓝槽当时仍把日志写进原 inode（落在 `logs.old-20261128_202100`）。要让应用侧真正写到数据盘，必须重启一个槽，于是按 §11.2 走绿槽：改 `deployment-green.yaml` 的 tag 到 `v95-local`（清单备份 `deployment-green.yaml.bak.pre-datadisk-<ts>`）→ 绿槽 8092 旁路验收 → nginx 六处 8091→8092 → reload → 蓝槽 `scale 0`。整窗零 502，**代价是数据面重启那 ~40s 内 redis 不可用**（读写请求会失败，会话本身靠 AOF 不丢，见 §12.4 的复核结论；该窗口最后一次真实 `LOGIN` 在 17:40:37 CST，距切流已超 30m TTL，所以当时并没有在线用户被踢）。

### 13.5 验收证据

```
findmnt：四个 /opt/family-tree/{logs,data,backup,backups} 全部 SOURCE=/dev/vdb1[/family-tree/...]
df：/dev/vda3 40G 24G 64% /        /dev/vdb1 49G 1.5G 4% /data
/data/family-tree：backup 1.2G / data 212M / logs 48M / backups 1.5M
ft-sentinel.sh：mode=k3s base=http://127.0.0.1:8092 + 四行 OK，rc=0
DB 读数迁移前后一致：32 表 / 19 家族 / 205 账号 / 246 节点 / 211 成员 / 29 跨族链；flyway success=1 计 41
公网 / /home /login.html = 200，前端指纹仍是 style.css?v=20261128d（v95）
```

`backup.sh` 的 cron 写的是 `/opt/family-tree/backups`（复数），与历史遗留的 `/opt/family-tree/backup`（单数，存镜像 tar）是两个目录——所以 bind 是**四条**而不是三条，漏一条 nightly dump 就还在系统盘上。

### 13.6 `ft-boot-recover.sh` 随之加固的两点

数据落位让原脚本的两条假设失效，已修（sha256 `4a35c8d1744666a3…`，20:29 重传并 `systemctl restart ft-boot-recover.service` 空跑 `ExecMainStatus=0`，日志末行 `应用槽 8092 health=200`）：

> ⚠️→✅ 本行的 `4a35c8d1744666a3` 当时是**实例已装版**，2026-12-06 起仓库另有守原生 datadir 的 `9322c600e9b2118b`（新增 §16 数据面判据）。**2026-12-07 14:11:36 CST 随 §17 批次 D 完成换装**：现装 `c2744d9d09237b5a`（在 `9322c600…` 之上再去掉 docker 硬退出、原生探针改走 `--defaults-extra-file=/root/.my.cnf`），旧件留 `.bak.pre-s17d-20261207-141136`。两侧对照与换装后的 `restart` 复测见 §16.7 批次 D 闭环记录；本节的**两点加固（槽位自适应、数据盘守卫）在新版中原样保留**——14:41:12 那次空跑没打印补挂/守卫行属正常（两条守卫只在失败时输出，bind 当时已就位），但顺序已按 §16 倒置为「原生先、锚点后」：日志依次是 `原生 mysqld 可查询（8.0.46//data/mysql-native//3306）` → `compose 锚点 family-tree-mysql 已 healthy` → `应用槽 8092 health=200`。

1. **槽位自适应**：不再写死 `8091` / `family-tree-app-blue`，改为探测 8091 与 8092，卡住时只对 `spec.replicas>0` 的 deployment `rollout restart`（休眠槽是回滚锚，绝不拉起）。
2. **数据盘守卫**：开机先 `ensure_datadisk_mounts`（`/data` 未挂即报警、四个 bind 缺失即补 `mount --bind`），再 `guard_mysql_datadir`——`/opt/family-tree/data/mysql/ibdata1` 不存在就**中止，拒绝启动数据面**，防止 mysqld 在空 datadir 上安静建出一套新库（README「已知限制」里那个最贵的事故）。

### 13.7 收尾（同日已完成，见 §14）

- 回收系统盘：`/opt/family-tree/{logs,data,backup,backups}.old-20261128_202100` 与两个不再引用的 named volume —— §14.4。
- scope ③：`/var/lib/docker`（4.6G）与 k3s image store（4.0G）的 data-root 迁到 `/data` —— §14.1~§14.3。
- ⚠️ 备份单点风险仍在：备份、数据库、照片如今同处 `vdb1` 一块盘，`df /` 变松不等于多副本；跨盘/异地副本仍是缺口（`release.yml` 的产物在 ghcr，数据没有）。**此项已由用户知情决定保持现状，且 2026-12-08 在第 3 组清单中点名"不处理"再次确认，见 §14.7**。同日在数据盘重建的镜像/配置回滚锚见 §14.4（只防误删误改，不防整盘故障）。

## 14. scope ③：docker/k3s 数据根迁盘 + 真实重启演练（2026-11-28 20:36–20:56 CST）

### 14.1 动作与时间窗

停机窗口 **20:37:43 → 20:43**（约 5.5min，nginx 侧全程 502，属计划内中断；`/opt/family-tree` 应用面在 k3s，随 k3s 一起停）。

| 时刻（CST） | 动作 |
|---|---|
| 20:36:26 | 迁移前全量备份落数据盘：`backups/family_tree_20261128_203626.sql.gz`（74,879B，sha256 `8b6fd98f67f6…`，32 表，GZIP_OK） |
| 20:37:43 | 停 k3s → 杀孤儿 shim → 停 containerd/docker（见 §14.3 坑 1） |
| 20:38:27 → 20:40:05 | `cp -a /var/lib/docker/. /data/docker/` + `cp -a /var/lib/rancher/k3s/. /data/k3s/` + `sync`（98s，实测 `/data` 写速 ~141MB/s） |
| 20:40:39 | apply：原目录 `mv` 成 `.pre-datadisk`、建挂载点、fstab 追加两行、`mount -a` 断言、写三个 systemd drop-in |
| 20:40:50 | `systemctl start containerd docker` → `docker info` 确认根目录 → `systemctl start k3s` |
| ~20:43 | 修 libnetwork 与端口发布（坑 2/3） |
| 20:47 | 绿槽 `rollout restart` → `1/1`、`8092/actuator/health=200`、`root=200`、`ft-sentinel.sh rc=0` |
| 20:49:38 | 整实例 `reboot`（演练） |
| 20:52:21 | 自愈 unit 判定完成，rc=0 |
| 20:54 | 回收旧副本，`df /` 24G/64% → 14G/38% |

### 14.2 落位与加固

延续 §13.2 的 bind 手法（路径字符串零改动，daemon.json / k3s `--data-dir` 一律没碰）：

```
/data/docker  /var/lib/docker        none bind 0 0
/data/k3s     /var/lib/rancher/k3s   none bind 0 0
```

这两行**故意不带 `nofail`**（与四条业务 bind 相反）：数据根挂不上就让服务起不来，好过 mysqld / k3s 对着空目录初始化出一套新库新集群。`/data` 本身同样不带。

配套三份 drop-in（`/etc/systemd/system/{docker,containerd,k3s}.service.d/datadisk.conf`）：

```ini
[Unit]
RequiresMountsFor=/data
```

让这三个 unit 排在 `/data.mount` 之后且要求它已成功。SELinux 为 `Disabled`，无 restorecon/label 顾虑。

一次性脚本留档在本地 `/tmp/scope3-{copy,apply,start}.sh`（sha256 `b09ea29e…` / `9f06d215…` / `186121e2…`，均有前置守卫：目标目录必须为空、`.pre-datadisk` 不得已存在、服务必须已停、`COPY_ALL_DONE` 标记必须在）。

### 14.3 三个坑（都花掉了窗口，别再踩）

1. **`systemctl stop k3s` 不等于应用停了**。k3s 退出后遗留 `containerd-shim-runc-v2` 孤儿进程，容器里的 java 继续以 hostNetwork 占着 8092 —— 站点仍返回 200，看着像"没停"。数据根手术前必须 `pkill -f containerd-shim-runc-v2`，并确认 `8092` 监听消失（此时 nginx 才真的 502），否则是在对活的 overlay store 做 `cp -a`。
2. **libnetwork 持久化对象加载不完整**。daemon 重启后 `docker network ls` 的 ID 与容器 pin 的 `NetworkSettings.Networks.*.NetworkID` 一致、bridge 设备也在，但起容器仍报 `failed to create endpoint … on network family-tree_default: network <id> does not exist`；`systemctl restart docker` **无效**。处置：`docker network disconnect -f` 摘掉全部容器 → `docker network rm family-tree_default` → `docker compose up -d mysql redis` 让 compose 自建带标签的网络（本次新 ID `4e9267793297`）。
3. **compose `up -d` 复用旧 sandbox 时端口不出现**。`HostConfig.PortBindings` 有值而 `NetworkSettings.Ports = {}`，`docker port` 空、宿主 `127.0.0.1:3308/6381` 无监听，于是应用连不上库、pod 卡 CrashLoop——**光看 compose 输出 "Starting" 会误判成已恢复**。处置：`docker compose up -d --force-recreate mysql redis`，之后 `ss -ltn` 必须看到两个环回监听。

### 14.4 旧副本回收（20:54）

删除前逐项验过安全性：`.old-*` 四个目录与 live 目录做**文件名级 `comm` 比对，only-in-old = 0**（即无独有内容）；两个 named volume 的 `.Containers` 为空；旧数据根已不是任何挂载点（`findmnt -T` 落在 `/`）。回收清单：

```
/opt/family-tree/{logs,data,backup,backups}.old-20261128_202100   ~1.3G
docker volume rm family-tree_mysql-data family-tree_redis-data    ~207M
/var/lib/docker.pre-datadisk (4.6G)  /var/lib/rancher/k3s.pre-datadisk (4.0G)
docker rm -f serene_easley                                        （Created 状态残留）
```

结果：`/dev/vda3` 24G/64% → **14G/38%**，`/dev/vdb1` 9.7G/21%。回收后复验 `docker`/`k3s` 均 `active`、两容器 `Up (healthy)`、`volume ls` 已无 family-tree 卷、哨兵 rc=0、公网 200。

⚠️ **代价**：scope ③ 的回滚副本（`.pre-datadisk`）已随清理消失。今后若要把数据根挪回系统盘，只能反向 `cp -a /data/docker/. /var/lib/docker/`（需再次停服），没有秒级回切开关。

**回滚锚已在数据盘重建**（同日 21:03，补上删掉 `.pre-datadisk` 后缺的「镜像 / 配置可复原」这一环）：`/opt/family-tree/backups/rollback-20261128/`，448M，目录 700 / 文件 600，内容 `SHA256SUMS` 校验全 OK。

```
family-tree-v95-local.tar     331,418,112B  k3s ctr -n k8s.io images export 出来的在任镜像（docker 库里只剩 app-base + v81，v85~v95 只在 containerd）
app-v95.jar                   138,000,240B  = /root/ft-build/family-tree-web-1.0.0-SNAPSHOT.jar
config-snapshot-20261128.tar.gz    82,765B  fstab / ft-boot-recover.{sh,service} / {docker,containerd,k3s}.service.d/datadisk.conf / nginx conf / /opt/family-tree 全套配置与清单
RESTORE.md                        4,184B  A 镜像丢失 / B 配置改坏 / C 退回系统盘 三套动作 + 现状基线
ft-make-base.sh                   基座重建脚本
```

⚠️ 这套锚**只覆盖镜像与配置，不含业务数据**（库、照片、备份在 `backups/` 同级，恢复动作绝不能覆盖它们）；且与数据同盘，只防误删/误改，不防 `vdb1` 整盘故障。

### 14.5 真实重启演练结果（首次，非幂等空跑）

`reboot` 20:49:38 下发 → 实例 20:49:52 完成引导 → `ft-boot-recover.service` 20:50:32 起跑：

```
20:50:32 === ft-boot-recover 开始 ===
20:50:38 family-tree-mysql 已在运行 / family-tree-redis 已在运行
20:50:38 mysql 已 healthy / redis 返回 PONG
20:52:21 应用槽 8092 health=200
20:52:21 === ft-boot-recover 结束，返回码 0 ===
```

即**开机 46s 内数据面就绪、1min43s 内应用槽自愈**，无需人工。§12 那次的 `ZONE_CONFLICT` / 网络 ID 错配没有复现（unit 的剪陈旧绑定 + 四级兜底起作用）。绿槽 pod 期间 `RESTARTS 1`（应用先于数据面就绪失败一次），随后 `1/1`。

**会话并非「必丢」**（本段原写「`dbsize` 从 3 → 2，AOF 没有捞回旧 key…这是既定代价」，2026-11-28 21:0x 复核已推翻）：重启时刻 20:49:52，而窗口内最后一次成功 `LOGIN` 是 17:40:37 CST（`operation_log`，库内 UTC 09:40:37），距重启 3h09m，远超 30m 滑动 TTL——掉的那 1 个键是 10m 窗口的探针 `rate:limit:*`，**当时没有活会话可丢**。AOF 重载与跨重启存活已在 §12.4 用两组实测（副本容器 + 受控 `docker restart family-tree-redis`）证明。整实例重启真正的风险只有 `appendfsync everysec` 之后 ≤1s 的写未落盘。

### 14.6 验收证据（迁移后与重启后各一次，读数逐字一致）

```
findmnt -T：/var/lib/docker /var/lib/rancher/k3s /opt/family-tree/data /opt/family-tree/logs
            全部 SOURCE=/dev/vdb1[/<子路径>]，dev=64785
docker info：DockerRootDir=/var/lib/docker（bind 后实为数据盘）；13 个 family-tree 镜像在库
DB：tables=32 families=19 accounts=205 nodes=246 members=211 links=29 flyway_ok=41（与 §13.5 基线逐字一致）
照片：data/photos 2 个文件 / 1.2M，与迁移前副本计数一致
哨兵：mode=k3s base=http://127.0.0.1:8092，四行 OK，rc=0
槽位：family-tree-app-green 1/1（v95-local，在任）/ family-tree-app-blue 0/0（v95-local，休眠锚）
公网：/ /home /login.html = 200，前端指纹仍是 style.css?v=20261128d（v95）
日志：当前 pod `--since` 窗口内 " ERROR " 计数 = 0
```

### 14.7 残余

- 备份/数据库/照片同盘的单点风险（§13.7）**已由用户明确决定保持现状**（2026-11-28 指令「3 保持原状」，**2026-12-08 在六组待办清单里再次点名"不处理"予以确认**，故第 3 组运维加固不再列该项）：不配云盘快照、不加 OSS 异地副本。今后再提这条时按「知情接受的风险」处理，别当成待办漏项；真要改，最小动作是 `backup.sh` 之后把 dump 传一份到桶里——**且必须先加密或排除本批新增的 `config-<TS>.tar.gz` 配置快照**，它含明文 `scrape-token` 与 `.env`/`.sms.env`/`green.env`/`.monitoring.env`，原样同步等于把密钥搬到第二处。
- AOF 已做一次性整理（同日 21:0x）：`BGREWRITEAOF` 把 7.2MB 的历史 incr 流压成 base 971B + incr 0B，`aof_last_bgrewrite_status:ok`、`dbsize` 不变、在线会话未被踢。原因是 `appendfsync everysec` 下 rewrite 由 `auto-aof-rewrite-min-size`（64MB）门控，会话键量级永远够不到阈值，**不主动 rewrite 就会一直让冷启动重放上万条历史写**。重启前若在意加载耗时，可人工 `redis-cli BGREWRITEAOF`。
- `/root/ft-migrate/` 的镜像 tar、`/opt/family-tree/*.bak.pre-datadisk-*` 文档副本留着未清，属主动保留。
- 数据根手术只在「整机停机窗口」做过一次；如果将来想不停机迁盘，得改用 `docker daemon` 迁移或 lvm/卷级快照，不要拿 `rsync`（实例上没装）+ 在线 `cp -a` 赌一致性。


## 15. 生产监控栈（Prometheus + Grafana，2026-12-01 上线）

与 §13 的数据面、§11 的应用面完全隔离：独立编排文件、独立容器名、独立数据目录，不参与数据面 compose 的 profile，`docker compose ps` 在 `docker-compose.yml` 里看不到它。

**在任形态自 2026-12-07 起是宿主原生 systemd 单元**（§17 批次 B），compose 保留为回滚锚且挂载同一份 `/etc` 真源，因此不再有两套配置副本。

### 15.1 落点

| 内容 | 位置 |
|---|---|
| 运行形态 | `prometheus.service` / `grafana-server.service`（均 `active` + `enabled`）。Prometheus 以 `User=nobody` 运行，`MemoryMax=384M` / `CPUQuota=50%`；Grafana 以 `grafana:grafana`（uid/gid **472**，本机该用户由批次 B 新建）运行，`MemoryMax=256M` / `CPUQuota=50%`。二者上限与 `Restart=on-failure` 逐字取自换装前容器的 `HostConfig`，不是新设策略 |
| 二进制 | `/usr/local/prometheus/{prometheus,promtool,console_libraries,consoles}` 与 `/usr/share/grafana/{bin,conf,public}`，**由 `docker cp` 从同版本镜像取出**（`prom/prometheus:v2.53.0` / `grafana/grafana:11.1.0`）。选这条路的原因：**这两个官方 tarball 域名**实测 `github.com` ~18KB/s、`dl.grafana.com` ~19.4KB/s（100MB 需约 90 分钟），当时判断直下载不可行；且镜像取出物的版本与生产在跑值天然一致，无额外供应链核验。**（2026-12-07 批次 C 补注：18KB/s 是按域名的观测，不是本机全局出网上限——`docker.m.daocloud.io` 同日实测 1.0 MiB/s，见 17.8。本段的结论"从镜像取二进制"因附带版本天然一致这层理由，仍是对的；但别把它读成"实例下载不动东西"。）**两者都是静态链接 ELF（Grafana 镜像虽基于 Alpine，其 `grafana` 二进制静态链接，可在 glibc 宿主直接执行） |
| 配置真源 | `/etc/prometheus/`：`prometheus.yml`（仓库 `prometheus.ecs.yml`）、`family-tree-alerts.yml`、`scrape-token`；`/etc/grafana/`：`grafana.ini`（docker cp 取自镜像默认配置）与 `provisioning/{datasources,dashboards}/family-tree.yml`。面板 JSON 在 `/data/family-tree/monitoring/grafana/dashboards/family-tree.json` |
| 编排文件（回滚） | `/opt/family-tree/docker-compose.monitoring.yml`（仓库 [`monitoring/docker-compose.monitoring.yml`](monitoring/docker-compose.monitoring.yml)）——volumes 源已改指上述 `/etc` 路径。**仓库真源分两处，勿混**：`/etc/prometheus/prometheus.yml` ← 本目录 [`prometheus.ecs.yml`](monitoring/prometheus.ecs.yml)；`/etc/grafana/provisioning/datasources/family-tree.yml` ← 本目录 [`grafana-datasource.ecs.yml`](monitoring/grafana-datasource.ecs.yml)（`url: http://127.0.0.1:9090`）；而 `/etc/prometheus/family-tree-alerts.yml`、`provisioning/dashboards/family-tree.yml`、面板 JSON ← [`deploy/monitoring/`](../monitoring/) 的 `family-tree-alerts.yml` / `grafana-dashboard-provider.yml` / `grafana-dashboard.json`。⚠️ [`deploy/monitoring/grafana-datasource.yml`](../monitoring/grafana-datasource.yml) 是 `url: http://prometheus:9090` 的**本地 DD 栈版本**，传上 ECS 会在 host 网络下解析不到服务名、数据源直接失效 |
| 旧配置目录 | `/opt/family-tree/monitoring/` 已改名为 `/opt/family-tree/monitoring.retired-20261207_132228`（**未删除**）；换装前六个文件的 sha256 已记录在批次 B 留痕里 |
| 口令/env | `/opt/family-tree/.monitoring.env`（0600，实测只有 `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` 两个键）；Grafana 原生单元经 `EnvironmentFile` 读同一份文件，**口令值不进脚本、不进日志、不进仓库**；另存副本 `/root/grafana-admin-password.txt`（0600，SOP 里的 curl 命令按 `$(cat …)` 引用它，故命令本身可复现且不落值）。**2026-12-07 19:51:54–19:53:00 CST 因旧值曾在一次 `workbench exec` 的命令行里回显而完成轮换**（登记见 [RELEASE-LOG.md](RELEASE-LOG.md) 同日「Grafana admin 口令轮换」条；新值只存在于上述两份 0600 文件）。⚠️ **改 env 或改文件都换不掉登录口令**：`GF_SECURITY_ADMIN_PASSWORD` 只在 `grafana.db` 首次创建管理员时起作用，库已初始化后它退化为一个死变量（与 §17.9 里 `JAVA_OPTS` 同族的"全绿但没生效"），真判据只能是 `curl -u ftadmin:<新值> /api/org` 由 401 变 200 **且旧值转 401**。故轮换程序 = `PUT /api/user/password`（body 写进 `mktemp` + 0600 临时文件、`--data-binary @文件`，避免口令进 `ps` 与 shell history）→ 验证 → 再同步两份文件 → `systemctl restart grafana-server` 让进程 env 与文件同源。轮换后残留复扫：`/root`、`/opt/family-tree`、`/etc`、`/var/lib/grafana`、`/var/log`、`/data/family-tree`、`/backup` 七处 `grep -rlF <旧值>` 命中 **0**（只有轮换前那两份文件命中）、`journalctl --since 2026-12-01` 命中 **0**、`/root/.bash_history` 命中 **0**；新值同样只落那两份文件。⚠️ **另一项待处置（未做）**：`/etc/grafana/grafana.ini` 未显式设 `secret_key`、env 亦无 `GF_SECURITY_SECRET_KEY`（两处实测 0 命中）⇒ 实际生效的是该发行版**出厂公开默认值**（字面值不入库；复核在实例侧 `grep -n '^\s*secret_key' /etc/grafana/grafana.ini` 看是否被注释掉即可判定），而该键是会话 cookie 签名与数据源凭据加密的密钥。本机仅环回监听、数据源 `basicAuth:false` 且 `jsonData:{}`（无加密字段），风险有限；设置该键会使既有加密字段失效并需重启，属独立变更，**待点名授权** |
| 数据目录 | `/data/family-tree/monitoring/{prometheus,grafana}`（数据盘），属主分别 `65534:65534` / `472:472`；原生 Grafana 经 `/var/lib/grafana → /data/family-tree/monitoring/grafana` 符号链接复用同一个 `grafana.db`（用户/组织/面板设置未重建） |

~~启动（回滚形态）：先 `systemctl disable --now prometheus grafana-server`（**不得与容器同端口并存**），再 `cd /opt/family-tree && docker compose -f docker-compose.monitoring.yml --env-file .monitoring.env up -d`~~——**该回滚形态已于 2026-12-07 15:14 随批次 E 失效**：dockerd 卸载、两个监控容器删除、编排文件改名 `docker-compose.monitoring.yml.retired-s17e-20261207_151436`。配置与数据目录（`/etc/prometheus`、`/etc/grafana`、`/data/family-tree/monitoring`）仍在，监控只能按本节上表的宿主原生单元形态恢复。

### 15.2 抓取链路（为什么必须带 Token）

`/actuator/prometheus` 由 `PrometheusController` 代理并被 `@RequireSystemAdmin(allowMetricsToken = true)` 保护：只认 **`Authorization: Bearer <PROMETHEUS_SCRAPE_TOKEN>`** 或平台管理员会话，匿名与错 Token 一律 403。因此：

- Token 三处必须同源：secret `ft-app-env` 里的 `PROMETHEUS_SCRAPE_TOKEN`（应用侧）、`/etc/prometheus/scrape-token`（抓取侧，批次 B 前为 `/opt/family-tree/monitoring/scrape-token`）、`app-env.keys.txt`（清单）。改应用侧 Token 要重建 secret 并**重启在任槽**（`envFrom` 不热更），否则抓取侧拿旧值 → 403；抓取侧换值后 `systemctl reload prometheus`（unit 的 `ExecReload=/bin/kill -HUP $MAINPID`）即可，不必重启进程。
- `prometheus.ecs.yml` 用 `authorization.type: Bearer` + `credentials_file`（**不是 `credentials`**，后者是字面量，填路径等于把路径当 Token 发出去）。
- ⚠️ `scrape-token` 属主必须是 `nobody:nobody`（uid 65534）+ 0400。`root:root 0400` 时 Prometheus 日志与 `/api/v1/targets` 的 `lastError` 报 `open /etc/prometheus/scrape-token: permission denied`，两个 target 同时 down——这个形态在 2026-12-01 首启时真实发生过，别当成应用侧故障去查。

### 15.3 蓝绿切流与告警规则

- 两个槽（`127.0.0.1:8091` / `:8092`）**常驻抓取**，切流时不改本目录、不重载 Prometheus。休眠槽 `up=0` 属预期，所以 `FamilyTreeTargetDown` 必须用 `max by (job) (up{job="family-tree"}) == 0`（只有两槽同时抓不到才告警）。仓库与实例的 `family-tree-alerts.yml` 之前写的是 `min by (job)`，在蓝绿形态下任一休眠槽就必然误报——2026-12-01 已双侧改正（`af6d43bdc9bbe80c…`）。
- ⚠️ **容器形态下改完规则文件 `/-/reload` 可能不生效**：单文件 bind mount 绑的是 inode，`sed -i` 或覆盖上传都会产生新 inode，容器里看到的仍是旧文件（`promtool check config` 在容器内跑也是 SUCCESS，容易误判成"已经生效"）。判据用 `/api/v1/rules` 里的 `query` 字段（**该响应字段名是 `query`，不是 `expr`**，按 `expr` 取值会 `KeyError` 而误读成"规则没加载"）；确认没换就用 `up -d --force-recreate prometheus`。**批次 B 的原生形态无此坑**：进程直接读 `/etc/prometheus/`，改完 `systemctl reload prometheus` 即生效；此条保留是给回滚到容器形态时看的。

### 15.4 验收口径（2026-12-01 13:16–13:18 UTC 首验；2026-12-07 13:05–13:25 CST 批次 B 换装后复验）

```bash
promtool check config /etc/prometheus/prometheus.yml                     # 原生：SUCCESS: 8 rules found（容器形态改 docker exec）
curl -s "http://127.0.0.1:9090/api/v1/targets" | tr "," "\n" | grep -E "instance|health|lastError"
curl -s "http://127.0.0.1:9090/api/v1/alerts"                            # 期望 {"alerts":[]}
curl -s 'http://127.0.0.1:9090/api/v1/query?query=ft_session_write_lock_keys' | head -c 400
uid=$(curl -s "http://127.0.0.1:3000/api/datasources/name/Prometheus" -u "ftadmin:$(cat /root/grafana-admin-password.txt)" | python3 -c 'import sys,json;print(json.load(sys.stdin)["uid"])')
curl -s "http://127.0.0.1:3000/api/datasources/proxy/uid/$uid/api/v1/query?query=up%7Bjob%3D%5C%22family-tree%5C%22%7D" -u "ftadmin:$(cat /root/grafana-admin-password.txt)" | head -c 300   # 端到端：经 Grafana 代理真取到序列
curl -s "http://127.0.0.1:3000/api/dashboards/uid/family-tree-overview" -u "ftadmin:$(cat /root/grafana-admin-password.txt)" | head -c 200
systemctl is-active prometheus grafana-server; ss -ltn | grep -E "9090|3000"      # 只允许 127.0.0.1
```

三个易误判点（都实际踩过）：**`/api/datasources/proxy/` 要的是 `uid` 不是数字 `id`**，用 `id=1` 会 404 `Unable to find datasource`——先经 `/api/datasources/name/Prometheus` 取 uid；**服务刚启动数秒内 `/api/v1/targets` 会是空的、`health` 为 `unknown`**，那是服务发现还没跑完，不是抓取失败，判 `down` 要等一轮 scrape interval；面板 JSON 的 10 个 panel **没有 `datasource` 字段**，走的是 `isDefault: true` 的那个数据源，所以 provisioned datasource 的 default 标记不能丢（丢了表现为面板全空而非报错）。

`curl` 里的 URL 含 `&` 时必须整体加引号，否则会被 shell 当命令分隔；JSON 用 `grep -o` 抓嵌套字段常落空，改 `tr "," "\n"` 线性化再判读。

**批次 B 换装后的实测证据（2026-12-07，OS 时钟 CST）**：`promtool` 8 条规则 SUCCESS；`/api/v1/alerts` `{"alerts":[]}`；targets `active=3`——green `127.0.0.1:8092` up、blue `:8091` down（休眠槽，预期）、`127.0.0.1:9090` up；经 Grafana 代理（uid `PBFA97CFB590B2093`）取到 `up{job="family-tree"}` 2 条序列与业务指标 `http_server_requests_seconds_count` 33 条序列；`/api/health` 返回 v11.1.0 且 `database: ok`；冷启动演练 `systemctl restart prometheus grafana-server` 后 8s 内 ready=200、db=ok。`MemoryCurrent` 为 Prometheus ~58–61MB、Grafana ~56–57MB（`MemoryMax` 分别 384M/256M，余量充足）。历史连续性另测：`query_range` 取 `up` 近 3 天得 3 条序列 / 145 个点，证明复用旧 TSDB 而非新建。

### 15.5 对每次发版的影响

常规发版**不需要**动监控栈，只有一条硬要求：**发版后确认 `up{job="family-tree",slot="<新在任槽>"}==1`**（新槽起来后 Prometheus 15s 内自动抓到，无需 reload）。若改动 Token 或 `application-*.yml` 的 `family-tree.monitoring.*`，按 §15.2 同步三处，抓取侧原生形态 `systemctl reload prometheus` 即可（回滚到容器形态才需 `--force-recreate`，原因见 §15.3 的 inode 坑）。资源上限：原生单元 `MemoryMax` 384M / 256M、`CPUQuota=50%`（容器 compose 里对应 `PROM_MEM_LIMIT:-384m` / `GRAFANA_MEM_LIMIT:-256m` 与 `cpus 0.5`）。**宿主内存是 3563MB 而非 8GB**（2026-12-07 13:22 CST 实测 `free -m` 总 3563 / available 1846；原文"8GB 单机"与"占 22.7MiB、available ~1935MB"是 2026-12-01 首验时的错误记载，实际该测点从未有 8GB）——两个监控进程稳态各 ~57MB，占 available 约 3%，仍属可忽略，但**换装类操作必须串行**（不得同时起两份 Prometheus 或两份 Grafana），该余量前提正是这么来的。

## 16. 宿主原生数据面迁移台账（2026-12-06）

> 本节是「数据面从 compose 容器换成宿主原生 `mysqld`/`redis`」这件事的**唯一真源台账**。§0 适用范围行、§2 备份目标、§3 哨兵默认端口、§6/§7b 查库口径、§10 落位表、§11/§11.1/§11.2 secret 与切流、§12.3/§12.4 开机自愈与会话、[`../DEPLOY.md`](../DEPLOY.md) 第 8 项端口条，全部指向这里；任一处与本节读数冲突，以本节的实测值为准并回改它。

### 16.1 做成了什么

ECS `i-uf62f6628at8ehgwonbg` 的数据面自 **2026-12-06 22:03 CST** 起由 compose 容器（`family-tree-mysql` :3308 / `family-tree-redis` :6381）换成宿主 RPM 原生实例：

| 对象 | 现网真源（2026-12-06 22:03 起） | ~~冻结回滚锚~~（**自 2026-12-07 15:14 批次 E 起不存在**，下列内容只记录迁移当口的对象形态） |
|---|---|---|
| MySQL | `mysqld 8.0.46`，`127.0.0.1:3306`，`datadir=/data/mysql-native`，drop-in `/etc/my.cnf.d/zz-family-tree.cnf`（**`default-time-zone='+08:00'`，2026-12-07 17:39 CST 生效、17:53 与仓库副本 [`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf) 按字节对齐**，取证见 §17.9.5；快照期现网曾为 `+00:00`，见 16.5 的只读快照注） | `mysql:8.0` 镜像（实跑 **8.0.27**），宿主 `:3308`，数据目录 `/data/family-tree/data/mysql` |
| Redis | `redis-server 6.2.24`，`127.0.0.1:6379`，`dir=/data/redis-native`，配置文件 `/etc/redis.conf` | `redis:8.8.0` 镜像（实跑 **8.8.0**），宿主 `:6381` |
| 开机自起 | `mysqld.service` 与 `redis.service` 均 `active` + **`enabled`**（实测符号链接在 `multi-user.target.wants/`：`mysqld` mtime **Dec 6 21:38**（本次迁移所加）、`redis` mtime **Nov 22 00:39**（早于本次迁移，装包时就已 enable）） | `docker compose up` + `ft-boot-recover.sh` 四级兜底（见 §12.3） |
| root 访问 | `/root/.my.cnf`（键 `user` / `password` / `socket`），故 `mysql -N -e "…"` 免参数直连；**该文件内容严禁打进日志或提交** | `docker exec family-tree-mysql` + 容器内 `$MYSQL_ROOT_PASSWORD` |
| 应用账号 | `family_tree_app`@`%`：`GRANT USAGE ON *.*` + `GRANT ALL PRIVILEGES ON \`family\_tree\`.*`；`skip-name-resolve` 下不做反查 | 同名 |

`/data` 独立数据盘（`/dev/vdb1` 49G，实测 used 16G / avail 32G / 33%）；原生 datadir 也在其上，与 §13 的 bind 目录同盘。

### 16.2 时间线（每个时刻都有磁盘 mtime 佐证）

| 时刻（CST） | 动作 | 佐证文件 / mtime | 该 dump 的 `-- Server version` |
|---|---|---|---|
| 13:50:16 | 迁移前基线备份（容器库） | `/opt/family-tree/backup/family_tree-pre-hostmig-20261206-135016.sql.gz` | `8.0.27` |
| 21:38 → 21:57 | 钉 `mysqld` 配置（drop-in）+ `systemctl enable` + 重启；宿主 redis 首次落盘 | `multi-user.target.wants/mysqld.service` = Dec 6 21:38；`/data/redis-native/dump.rdb` = 21:57 | — |
| 22:02:54 | **恢复演练**：把容器 dump 灌进原生实例，验「目标库真能吃下这份数据」 | `family_tree-rehearsal-20261206-220254.sql.gz`（+ `.sha256`） | `8.0.27` |
| 22:03:10 | **切换前正式备份**（含明文 `.sql` 与 `.sha256` 三件套） | `family_tree-pre-cutover-20261206-220310.sql{,.gz,.sha256}` | `8.0.27` |
| ~22:05 | 改 secret 两个 key（`DB_URL` → `127.0.0.1:3306`、`SPRING_DATA_REDIS_HOST/PORT` → `127.0.0.1:6379`）+ 在任槽 `scale 0` | — | — |
| 22:05:58 | 应用落到原生实例；探针登录写入 `operation_log` id=**3629** | `mysql -N` 读数（见 16.4） | — |
| ~22:07 | 稳定 200，**中断窗口 ≈104s**（`scale 0` → 首次稳定 200） | — | — |
| 22:08:01 | **原生库验证备份** | `family_tree-native-verify-20261206_220801.sql.gz` | **`8.0.46`** ← 截至 2026-12-06，全实例 8 份近三日 dump 里**唯一**一份原生（2026-12-07 11:57 起 cron 口径换装，原生份成为日常产出，见 §16.7 末尾闭环记录） |

### 16.3 判据：怎么确认应用连的是哪个库（**表数无效**）

两侧表数**都是 35**（34 业务表 + `flyway_schema_history`），Flyway 顶版两侧都是 47、历史 47 行全 success——**所以「表数/Flyway 版本」根本判不出连的是哪个库**，这是本次切换最容易得出假结论的地方。有效判据按强度排序：

1. **`SELECT @@datadir`** → `/data/mysql-native/` 即原生，容器侧是 `/var/lib/mysql/`。一条命令定论。
2. **`information_schema.processlist` 里应用账号的来源与条数** → 原生侧 `family_tree_app` 有连接（实测 **10** 条，全来自 `127.0.0.1:*`），锚点侧 **0** 条。
3. **mysqldump 文件头的 `-- Server version`** → `8.0.27` = 锚点，`8.0.46` = 现网。判「每天 03:00 那份备份里装的是哪个库」只能用它（或文件名前缀，见 16.6）。
4. **计数器增量** → 打一次请求，看原生侧 `Questions` / `Com_select` 是否跟着涨。
5. 反向证据：**`MAX(id)` 错位**。原生 `3629` vs 锚点 `3628`，多出的那行正是探针自己写的，说明写入确实落在原生侧。

```bash
# 一屏判定「现在活的是哪个库」
mysql -N -e "SELECT @@datadir, @@port, (SELECT COUNT(*) FROM information_schema.processlist WHERE user='family_tree_app')"
docker exec family-tree-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "SELECT @@datadir, (SELECT COUNT(*) FROM information_schema.processlist WHERE user=\"family_tree_app\")"'   # ⚠️ 2026-12-07 15:14 批次 E 起不可用（锚点容器已删），只作历史命令留档；现役判据是同段宿主原生那条
```

### 16.4 验证链（V.1~V.7，切换当轮 + 2026-12-06 复盘复测 + 2026-12-07 的 V.5 会话侧复验，见 §16.9）

| 项 | 断言 | 实测 |
|---|---|---|
| V.1 连接归属 | 原生侧有应用连接、锚点侧没有 | 原生 `family_tree_app`=**10**（`127.0.0.1:*`，`db=family_tree`）/ 锚点=**0**（复盘复测同值） |
| V.2 写读真的落到原生 | 一轮 curl 前后计数器增量 | `Questions` 2042→2051、`Com_select` 230→235；累计 `Com_insert`=72、`Com_commit`=5 |
| V.3 数据一致 | 两侧结构/关键读数等值 | 表数 35=35、Flyway 顶 47=47、历史 47 行/47 success、`family_node` 246、`account` 204、`family` 19、`operation_log` 1677 |
| V.4 反向证据 | 探针行只在原生 | 原生 `max(id)`=3629 / 锚点=3628（复盘：末三行为 3629 `LOGIN_FAIL` 14:05:58 UTC、3628 `NODE_VIEW` 13:20:30、3627 `NODE_VIEW` 13:20:27） |
| V.5 会话落到原生 redis | 假账号 `POST /api/auth/login` → 原生侧出现限流键 | 建出 `login:attempt:__ft_hostmig_probe__ = 1 ttl=599`，验后已删。**该行只证"写路径落原生"，不证会话持久性**——会话侧的完整复验（TCP 归属、AOF 重载、TTL 保留）见 §16.9（2026-12-07 21:29–21:33 CST） |
| V.6 对外无回归 | 匿名入口四项 200 | `/api/auth/config`、`/api/auth/status`、`/index.html`、`/` 全 200 |
| V.7 无新错误 + 锚点仍在 | pod 日志、容器状态 | 切换后日志窗口 ERROR **0** 命中；~~`family-tree-mysql` / `family-tree-redis` 仍 `Up 8 days (healthy)`~~ 该判据的"锚点仍在"半条**自 2026-12-07 15:14 批次 E 起不可判**（两个锚点容器已删除）；现役等价物是 `systemctl is-active mysqld redis` + §16.7 批次 E 的终验读数。本行其余部分（ERROR 0 命中）为切换当轮的历史结论，仍成立 |

**复盘读数（同日晚些）**：`operation_log` 原生 `cnt=1678 / max=3629`，与 V.4 之后完全一致 ⇒ **自 22:03 切换起零真实用户写入**（末条真实用户行是 21:20:30 CST 的 `NODE_VIEW`，id=3628，切换前）。原生 redis `dbsize=0`、`spring:session:sessions:*` 0 个、`requirepass` 空（与容器一致，见 §7b 口径）。

### 16.5 引擎差异（含一处必须记住的**降级**）

| 项 | 锚点（旧） | 原生（现） | 性质 |
|---|---|---|---|
| MySQL 版本 | 8.0.27 | 8.0.46 | 升级（同 8.0 线，无 SQL 语义风险） |
| Redis 版本 | **8.8.0** | **6.2.24** | ⚠️ **跨两个大版本降级**——RDB/AOF 文件格式只向后兼容，**原生 6.2 无法加载容器 8.8 的持久化文件**，这正是 16.6「会话必然为空」的直接原因，不是「选择不清空」 |
| AOF 布局 | `appendonlydir/`（7.0+ 多文件） | 单文件 `appendonly.aof`（实测 `/data/redis-native/appendonly.aof`，2026-12-07 21:32 为 100,019B；同日 21:29 首测 99,874B / mtime 17:53——**无 RDB 前导、自实例建立起未 rewrite**，故整份就是从 22:0x 到现在的连续增量流） | §12.4 那条「重启后是否保会话」的实测对象因此必须重做，不能沿用容器结论——**该重做已于 2026-12-07 完成**，判据与残留项见 §16.9；其残留的活会话样本已于 2026-12-08 补齐（§16.10），当日 08:16 该 AOF 已增至 **181,049B** |
| `max_connections` | 100 | **151**（RPM 默认） | 上调，单机无压力 |
| `performance_schema` | OFF | **OFF**（drop-in 显式钉；宿主可用内存仅 ~1.5G，开着多占数百 M） | 刻意对齐容器，非疏漏 |
| 时区 | UTC | **`default-time-zone='+08:00'`**（2026-12-07 17:39 CST 前为 `'+00:00'`，见下方快照与 §17.9） | 必须钉：不钉则 `NOW()` 跟随 `@@system_time_zone`（本机为 CST）而非固定偏移口径。列普查实测（2026-12-06 夜间只读，明细见 §17.1）：全库 350 列中 `datetime` **58 个（32 张表）**、`timestamp` **4 个**、`date` **6 个**；`column_default LIKE '%CURRENT_TIMESTAMP%'` **58**、`extra LIKE '%CURRENT_TIMESTAMP%'`（即 `ON UPDATE`）**22**——§16.5 初版的「63 个列」是估数，已由该实测替换。**该值现列为 §17 待改项**（目标 `+08:00`，须与 JVM `TZ` 同窗口切） |
| collation | `utf8mb4_unicode_ci` | `character-set-server=utf8mb4` + `collation-server=utf8mb4_unicode_ci` | 必须钉：MySQL 8 默认 `0900_ai_ci`，不钉会让新建表与存量表混排 → `ERROR 1267` |
| 认证插件 | `caching_sha2_password` | 同（drop-in 覆盖回上游默认，RPM 自带文件强制 `native`） | 不钉则 Lettuce/Connector 侧行为改变 |
| redis 内存策略 | `maxmemory 67108864` + `volatile-lru` | 同名同值（两侧复核一致） | §7b 关于「限流键可能被淘汰」的口径不变 |
| `bind-address` | 容器 `127.0.0.1:3308/6381` 映射 | 原生 `127.0.0.1:3306` / `6379`（`mysqlx-bind-address` 同样钉环回） | 公网仍不可达，§2 防火墙与 [`../DEPLOY.md`](../DEPLOY.md) 第 8 项「仅开放 80/443」口径不变 |

`/etc/my.cnf.d/zz-family-tree.cnf` 全文（2026-12-06 从实例只读取得，注释即原作者写的理由；sha256 `91b7fec1d5d03480…`，1040 字节，无 CRLF）：

> **该文件已有仓库副本** [`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf)。下面这份代码块是 **2026-12-06 的只读快照**（`+00:00`，1040 字节，sha256 前缀 `91b7fec1d5d03480`），保留以记录当时的取值与原作者注释；**现网自 2026-12-07 17:39 CST 起已翻为 `+08:00`，并于 17:53 与仓库副本按字节对齐**（见 16.5 末尾的现值注与 §17.9.5）——快照与现值之差曾长期是"有意登记的待切换态"，自该窗口起两侧已等值。窗口顺序仍须先读 §17.4（57 列回填集与其不幂等性见 §17.3），重放本批时若先改值后回填，会造出"历史行 UTC + 新行 CST"的混合语义。

```ini
# Family_Tree 宿主原生 MySQL（2026-12-06 自 docker compose 栈迁移）
# 依据：与 family-tree-mysql 容器逐项 SHOW GLOBAL VARIABLES 比对，只改差异项
[mysqld]
datadir=/data/mysql-native
# 仅环回：app 走 hostNetwork 经 127.0.0.1 连接，替代容器的 127.0.0.1:3308 映射
bind-address=127.0.0.1
mysqlx-bind-address=127.0.0.1
# 对齐容器与库默认，避免新建表静默落到 0900_ai_ci 与存量表混排（ERROR 1267）
character-set-server=utf8mb4
collation-server=utf8mb4_unicode_ci
# 容器 mysqld 为 UTC，宿主 OS 为 CST；63 个列依赖 CURRENT_TIMESTAMP/ON UPDATE，
# 显式钉 UTC 以保持 NOW() 与应用写入值的语义不变
default-time-zone='+00:00'
# 容器账号插件是 caching_sha2_password，RPM 自带文件强制 native，此处覆盖回上游默认
default_authentication_plugin=caching_sha2_password
# 与容器一致：授权按 %/IP，不做反向 DNS
skip-name-resolve
# 容器为 OFF；宿主 ON 在本机仅 1.5G 可用内存下多占数百 M
performance_schema=OFF
```

> **现值（2026-12-07 18:07:50 CST 实测，取代 17:53:01 的首次对齐值）**：`/etc/my.cnf.d/zz-family-tree.cnf` 已整体替换为仓库副本，两侧 sha256 同为 `24ae8244dd6241c3dbf0e1823da2d9b464871f929a8de4716dba19fab0425b7a`（1997 字节/26 行，属主 `mysql:mysql`，0644；17:53:01 首次等值时为 `2d4ee642d55a7fdc…`/1994 字节，二者只差头注一个时间占位）。该覆盖**只改注释**——生效指令 10 行的 md5 在覆盖前后同为 `c9a644ddfee12dbafed267c597c97573`，故**无需重启**，覆盖后 `@@global.time_zone` 仍是 `+08:00`、`NOW()` 与宿主同秒（17:53:01）。窗口内第一次改动（只动取值行）的产物 sha256 前缀 `c1d7388b7aef7341`，改动前的原件备份在 `backup/s17tz-window-20261207_1739/zz-family-tree.cnf.bak-pre-s17tz`。


宿主 `/etc/redis.conf` 未内嵌（本次只读了判据所需的四项：`dir=/data/redis-native`、`appendonly=yes`、`appendfsync=everysec`、`maxmemory=67108864`，`requirepass` 为空）。要重建原生 redis 时按 `docker inspect family-tree-redis` 的命令行参数与上面四项比对，别照抄发行版默认。

### 16.6 用户可见影响与回滚规则

- **全员需重新登录**（已实际发生）：宿主 redis 是全新空实例，且因 16.5 的格式不兼容**无法**把容器里的会话搬过来。切换时刻 `dbsize=0`，会话数据没有迁移、只有自然重建。
- **中断 ≈104s**：`scale 0` 到首次稳定 200 的窗口。这是本次唯一的对外不可用时段。
- **回滚动作（仅记录迁移当口，2026-12-06 22:03 → 12-07 15:14 之间有效）**：把 secret `ft-app-env` 的两个 key 改回 `DB_URL=…127.0.0.1:3308…` 与 `SPRING_DATA_REDIS_HOST/PORT=127.0.0.1:6381`，再 `k3s kubectl -n prod scale` 起在任槽（冷启动 ≤3.5min，`type: Recreate`）。当时锚点容器全程 `Up (healthy)`，数据停在 22:03。**该条自批次 E 起作废**：容器与 dockerd 已删、`:3308`/`:6381` 无监听（实测 6381 `Connection refused`，见 §11.1 陷阱条）、锚点 datadir 于 17:51 回收，现网回滚只能走 §11.3 的三级阶梯。
- **回滚代价随时间累积**：22:03 之后的任何写入**只存在于 `/data/mysql-native`**，锚点里没有。按 16.4 复盘读数，截至该次复测这类写入为**零**（唯一新增行 id=3629 是探针自身），所以**当下回滚仍是不丢数据的**；一旦有真实用户写入，回滚即等于丢那部分数据，须先做「原生 → 锚点」的反向 dump/restore。**每次真要回滚前必须重跑 16.3 判据第 5 条比对 `MAX(id)`，而不是引用本节的快照值。**
- **切换前那份 dump 是回滚的唯一完整副本**：`family_tree-pre-cutover-20261206-220310.sql.gz`（sha256 同目录）+ 演练份 `…rehearsal-20261206-220254.sql.gz`。

### 16.7 工具链漂移：脚本改了，实例上还是旧版

仓库侧四个脚本已随迁移改默认目标（`native` 优先），并已于 **2026-12-07 随本批提交进入 `HEAD`**。**实例侧的换装进度是分开的**：`backup.sh` 已于 **2026-12-07 11:57:37 CST** 换装并三分支实测通过（用户在 §17 批次表前选定「先只跑批次 A」后执行，实测记录见下）；另两个**常驻**脚本（`ft-sentinel.sh` / `ft-boot-recover.sh`）实例上仍是 compose 时代版，`ft-preflight.sh` / `ft-release-check.sh` 无常驻落位（每次从仓库取到 `/tmp` 跑），故无"版本漂移"但**运行前提变了**（见下表末两行）。换装属生产写入，**每批各需点名授权**。sha256 前 16 位实测对照（2026-12-07 双侧复测，**批次 D 已于当日 14:11:36–14:42 CST 执行**，下表 `ft-sentinel.sh` / `ft-boot-recover.sh` 两行与末两行的工作树值即换装后复测结果，换装过程见本节末闭环记录）：

| 文件 | 仓库工作树 | 仓库 `HEAD` | 实例安装位置 → 实测 | 结论 |
|---|---|---|---|---|
| `backup.sh`（本行前三列取证于 2026-12-07，当前值见结论列末句） | `48f20308ff9ce59b` | 本批提交后 = 工作树（提交前 `d03c77bd8ca9e5f3`） | `/opt/family-tree/backup.sh` → **`48f20308ff9ce59b`** | ✅ **三方一致（2026-12-07 11:57:37 换装 + 本批提交）**。此前为 ⚠️ **三值互异**（实例那份连 `HEAD` 都不是，第 14 行硬编码 `docker exec family-tree-mysql`）；旧件留存 `/root/backup.sh.pre-native-20261207` → `2205a02bf3ef00cf`。**本批提交消除了"照 `HEAD` 重装即静默回退成容器版"这条隐患**——在提交之前，实例真源跑在未入库的脚本上。**2026-12-08 13:56:14 CST 再次换装（配置快照批）**：该件三值同为 `a9e42910e329f8a4`（工作树 = 实例 = 换装后提交进 `HEAD`；换装前件留 `/opt/family-tree/backup.sh.bak.pre-g3cfg-20261208_135614`，即本行前半段那个 `48f20308ff9ce59b`）。新增 `FT_BACKUP_CONFIG`（默认 on）在同一次 cron 里额外产出 `config-<ts>.tar.gz`（实测 sources=20 / members=26 / 112K / mode 600，含 grafana.db、告警与抓取规则、nginx 与 k8s 清单、四个 env、四个自建 unit、root crontab）；反证三条已跑：锚点改名 → `rc=1` 报「配置锚点缺失」、`FT_BACKUP_CONFIG=off` → 只出库不出快照、非法值 → `rc=1`。**该 tar 含明文凭据，只允许同盘存放，异地同步前必须加密或排除**。另注：本行以上那句「当前保留 N 份」由 `ls -1 backups | wc -l` 得出，会把 `rollback-20261128/` 目录计入，实测 18 = 17 份库备份 + 该目录，属既有口径瑕疵，未随本批改命令。
| `ops/ft-sentinel.sh` | `98636a046a95dffb` | 同（本批提交后 = 工作树，提交前 `e4d86775701b6e9f`） | `/opt/family-tree/ft-sentinel.sh` → **`98636a046a95dffb`**（2026-12-07 14:11:36 CST 批次 D 换装） | ✅ **三方一致**。此前 ⚠️「实例仍是 compose 时代版」（`e4d86775701b6e9f`，探针默认打 3308/6381 即锚点，属"通但证明不了应用可用"的假绿），随批次 D 关闭；旧件留 `/opt/family-tree/ft-sentinel.sh.bak.pre-s17d-20261207-141136`。换装后正向跑 `rc=0`（`mode=k3s`，探 3306/6379），并把端口改成死值 `3399/6399` 反证 `rc=1`，见下「批次 D 闭环记录」 |
| `ops/ft-boot-recover.sh` | `c2744d9d09237b5a`（批次 D 后；`HEAD` 仍 `9322c600e9b2118b`） | 本批提交后 = 工作树（提交前 `4a35c8d1744666a3`） | `/usr/local/sbin/ft-boot-recover.sh` → **`c2744d9d09237b5a`**（2026-12-07 14:11:36 CST 批次 D 换装） | ✅ **已换装**，判据改为原生优先。**⚠️ 实例/工作树等值但 `HEAD` 落后两版**（`9322c600…` 缺 docker 硬退出解除与 `--defaults-extra-file` 修复），照 `HEAD` 重装即静默回退，随本批 commit 关闭。换装**之前**的形态是 ⚠️「实例版判据仍指向锚点」：它 `ensure_up` 的是 compose `family-tree-mysql`/`-redis`，并以锚点 `healthy`/`PONG` 作为放行应用槽的条件，完全不碰原生 `mysqld`/`redis` 单元。现网原生单元已 `enabled`（§16.1）所以重启通常无事，但**真源起不来时这个脚本既不会拉起它、也不会判失败**——脚本报绿而应用连不上。仓库版把顺序倒过来（原生先、失败即中止，锚点降级为尽力恢复且只告警）。已随批次 D 与 `ft-boot-recover.service` **同批改完**（§10 落位表、§13.6、本节三处旧值 `4a35c8d1744666a3` 已同步），换装过程与首轮失败见下「批次 D 闭环记录」 |
| `ops/ft-sidecar-accept.sh` | `1b96b3306489c7ba`（v109 批；该批之前 `HEAD` 与工作树同为 `0ca26693c46ff86d`） | 同 | `/opt/family-tree/ft-sidecar-accept.sh` → `1b96b3306489c7ba` | 三方一致：2026-12-22 随 v109 就地改两处（`?v=` 断言与探针用户名 `__v109_sidecar_missing__`）后重传，旧件留档 `.bak.pre-v109-20261222_210109`，装前实测实例副本 == 仓库 `HEAD` 值（无既存漂移），`cmp` = BYTE_EQUAL；全文 **5,177B**、`git diff --stat` = 13 insertions / 1 deletion |
| `ops/ft-firewall-guard.sh` | `09f07d7149a11e3d` | 同 | `/usr/local/sbin/ft-firewall-guard.sh` → `09f07d7149a11e3d` | 三方一致 |
| `ops/ft-preflight.sh` | `c3b5c87a8d2260aa`（批次 D 后；`HEAD` 仍 `f433cdaccaa3e44b`） | 提交前的 `HEAD` 是容器口径版；本批提交后方等于工作树 | `/tmp/` 一次性上传，无常驻。批次 D 把 §1 容器段与 §9 镜像段改为「有 docker 才查」，批次 E 之后应显示 `本机无 docker（§17 批次 E 之后属预期）` 而非报错 | 无版本漂移，但**运行前提变了**：库读数默认走宿主 `mysql -N`（靠 `/root/.my.cnf`，命令行不出口令），**必须以 root 跑**且只在原生实例在跑时有输出；要复核锚点用 `FT_DB_TARGET=container`。新增的第 1 节会打印 `native_server=` / 3306 / 6379 监听与两个 systemd 单元状态；批次 D 换装后实测跑通一次（见下闭环记录第 5 条） |
| `ops/ft-release-check.sh` | `b91072ef9c6d5cb6`（批次 D 后；`HEAD` 仍 `0aa753325da63b2f`） | 同上（`HEAD` 落后批次 D 的 docker 段清理） | 批次 D 把镜像/容器段的真源改为 `k3s ctr -n k8s.io images ls`，两个 docker 段与日志尾分支都套上 `command -v docker` 守卫 | 同上：`Q()` 由 `docker exec` 改为宿主直连，并**删掉了从容器 env 抽 `MYSQL_ROOT_PASSWORD` 再 export 那两行**（原写法把口令放进进程 env）；首行改打印 `server=/datadir=/port=` 以自证读的是 `/data/mysql-native` 而非锚点 |

**换装前的实际后果（2026-12-06 取证）**（cron `0 3 * * * /opt/family-tree/backup.sh >> /var/log/family-tree-backup.log 2>&1`，实测在 `/var/spool/cron/root` 第 3 行）：每天 03:00 产出的是**冻结锚点的旧副本**。`/opt/family-tree/backups/` 在 `-mtime -3` 窗内的四份（cron 的 `20261204_030001` / `20261205_030002` / `20261206_030002`，加一份 20:46:50 的手工份）**头部全是 `Server version 8.0.27`**，且文件名是裸 `family_tree_` 前缀而非仓库版新命名的 `family_tree_native_` / `family_tree_container_`（更早的 `20261203_030002` 也在同目录，只是没进那次 `-mtime -3` 扫描）。⇒ **现网库当时没有任何自动化备份**，只有手工 dump；在换装完成之前，任何发版第 2 步都必须手工确认 dump 头部是 `8.0.46`。

**批次 A 闭环记录（2026-12-07 11:57 CST，全程实测非推断）**：

1. **换装前提先核**：宿主 `mysqldump` = `Ver 8.0.46 for Linux on x86_64`，与 `SELECT VERSION()`=`8.0.46` **同版本**（客户端版本低于服务端是本类切换最常见的静默截断源）；`/root/.my.cnf` 实测 `-rw------- root root`、键为 `user` / `password` / `socket`（内容严禁外传，故脚本不在命令行写口令）；`@@datadir`=`/data/mysql-native/`、`family_tree` 表数 **35**。
2. **先只读产出原生份**：`/opt/family-tree/backups/family_tree_native_20261207_115713.sql.gz`，sha256 `eebbc969726e8141158c4d241b4534530f46b4d7ac894b2885dc05b556d45149`，头部 `-- Server version	8.0.46`、`CREATE TABLE` **35**、含现网最新行 `operation_log` id=**3633**。**同窗反证**：cron 当天 03:00 的容器份 `family_tree_20261207_030001.sql.gz` 头部仍是 `8.0.27` 且**不含 3633**——两份大小只差 274 字节、文件名都在 `backups/` 里排着，光看目录根本判不出，这是"真空"的直接证据而不是推断。
3. **换装**：`install -m 755 /tmp/ft-backup-native.sh /opt/family-tree/backup.sh`，上传件与安装后 sha256 均 `48f20308ff9ce59b`（与工作树逐字节相等），`bash -n` 通过；旧件先 `cp -a` 留存 `/root/backup.sh.pre-native-20261207`（`2205a02bf3ef00cf`）。
4. **三分支各跑一次**：默认 → `family_tree_native_20261207_115737.sql.gz size=80K tables=35`；`FT_BACKUP_TARGET=container` → 头部 `8.0.27`、不含 3633（证明锚点分支仍可用，验证份已删）；`FT_BACKUP_TARGET=bogus` → 当场 `失败：… 既不是 native 也不是 container`、`rc=1`。
5. **cron 未改动**：`/var/spool/cron/root` 第 3 行仍是 `0 3 * * * /opt/family-tree/backup.sh >> /var/log/family-tree-backup.log 2>&1`（同一路径，换的是脚本内容），故 **2026-12-08 03:00 起自动份即为现网库**。交互式通过不等于 cron 通过——脚本依赖 `/root/.my.cnf`（靠 `HOME`）且 `command -v mysqldump`（靠 `PATH`），故另按 cron 等价环境复跑一次：`env -i HOME=/root PATH=/usr/bin:/bin SHELL=/bin/sh /opt/family-tree/backup.sh` → 12:01:16 输出 `备份成功 … size=80K tables=35`、`rc=0`，且该份 `gzip -t` 通过、头部 `8.0.46`、含 3633（验证份已删，保留 115737 那份作换装后首份）。
6. **换装后仍存的两点，别当成已全绿**：① 脚本第 59 行（工作树版行号，旧容器版是第 22 行）的 `find "${BACKUP_DIR}" -name "family_tree_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete` 会把 nightly 份删掉，**长期回滚副本必须另拷进 `/opt/family-tree/backup`（单数、无保留策略）**，发版 SOP 第 2 步仍是手工 dump；② 备份与数据库同盘（`/dev/vdb1`）的单点风险按用户 2026-11-28 的决定保持现状（见 §11.4 与 §14 末），本轮未改。③ 实例份与工作树等值（`48f20308ff9ce59b`）；**本批提交后 `HEAD` 亦等于该值**——提交前 `HEAD` 是容器版 `d03c77bd8ca9e5f3`，那段时间"照 `HEAD` 重装"会静默回退，隐患已随本批关闭。

**批次 D 闭环记录（2026-12-07 14:11:36–14:42 CST，全程实测非推断）**：

1. **换装前先证"实例版 = 仓库改前版"**：四个待换件在安装前逐一取 sha256，`ft-boot-recover.sh` 实测 `4a35c8d1744666a3`、`ft-boot-recover.service` `2db871c943bc24b1`（= 当时 `HEAD`）、`ft-firewall-guard.service` `7ef6d4e99bf06ef8`、`ft-sentinel.sh` `e4d86775701b6e9f`。这一步是为了排除"实例上有仓库没有的现场改动"——若有，覆盖即丢修复。**实测无现场漂移**，本批改动的净效果只有依赖行与判据顺序。四个现装件均 `cp -a` 留存为 `<文件>.bak.pre-s17d-20261207-141136`。
2. **上传与安装**：六个文件（5 脚本 + 2 unit，sentinel 与脚本共 6 件）先传 `/opt/staging-d`，与工作树复算 hash 等值后才 `install -m 755` / 写 `/etc/systemd/system/`，随后 `systemctl daemon-reload`。`sh -n` 对全部改动脚本通过。
3. **首轮 `systemctl restart ft-boot-recover.service` 失败（这是本批最有价值的一条）**：14:12:19 起、14:13:21 结束，`ExecMainStatus=1`、`Result=exit-code`，日志 `原生 mysqld 60s 内不可查询` → `原生数据面未就绪，跳过应用槽检查`。**根因不是 mysqld**：单元内 `$HOME` 为空（`systemd-run` 探针打印 `HOME=`），`mysql` 客户端因此从不读 `/root/.my.cnf`，报 `ERROR 1045 (28000): Access denied for user 'root'@'localhost' (using password: NO)`——交互式 `mysql -N -e "SELECT 1"` 却返回 `1`（`HOME=/root`）。同族坑在批次 C 已踩过两次（§4c 取证订正 ③），本批是第三次，**说明它是这台机器上 systemd 单元调 `mysql` 的默认陷阱**，故脚本一律显式 `--defaults-extra-file=/root/.my.cnf`（口径同 `backup.sh` 与 §16.7 批次 A）。修复后先在 `systemd-run` 里用一条**故意写坏的查询**反证凭证已通：返回 `ERROR 1054 Unknown column 'ok'` 而非 1045，即认证阶段已过，才上传安装。
4. **换装后复测（14:41:10→14:41:12）**：`restart rc=0`、`Result=success`、`ExecMainStatus=0`、`ActiveState=active SubState=exited`；日志顺序自证判据已倒置为「原生先」：`mysqld 已在运行` / `redis 已在运行` → `原生 mysqld 可查询（8.0.46//data/mysql-native//3306）` → `原生 redis 返回 PONG` → `compose 锚点 family-tree-mysql 已 healthy` → `应用槽 8092 health=200` → `返回码 0`。两个"已在运行"证明它是**幂等空跑**；末行前无 `执行 rollout restart`，即**没有误拉休眠蓝槽**。
5. **哨兵三跑（含反证）**：14:41:48 默认 → `mode=k3s base=http://127.0.0.1:8092`、`OK mysql: 能建 TCP -> 127.0.0.1:3306`、`OK redis -> 127.0.0.1:6379`、`health=200`、`login 0s HTTP 400`、`sentinel rc=0`；14:42:04 死值反证 `MYSQL_HOST_PORT=3399 REDIS_HOST_PORT=6399` → `FAIL mysql` + `FAIL redis`、`rc=1`（**证该换装非恒绿**）；锚点口径 `3308/6381` 另跑一次亦全 OK（**该"保留可用"仅对批次 D 当刻成立：同日 15:14 批次 E 删除容器与 dockerd 后，脚本第 42 行 `command -v docker` 守卫直接跳过该分支，见 §17.0 与 README「数据与备份」**）。`ft-preflight.sh` / `ft-release-check.sh` 亦各跑一次：docker 段在有 docker 时仍出输出、原生段与 `native_server=8.0.46` 正常打印。
6. **`ecs-setup.sh` 经判定不改写（本批唯一的"不做"）**：工作树 35 处 `docker`（非注释行 31 处），集中在 compose 起栈与镜像 `docker load`——那是它的**装机语义**而非漏改的调用点。把它改成原生口径等于伪造"它仍适用于现网"，比留旧更坏。处置：保持原样，§10 与本节记录其为 compose 时代装机脚本，批次 E 之后不得再照它重装机；~~`deploy/ecs/README.md` 首屏"实例已装 Docker + Compose v2"在 E 之前仍是真话~~——**E 已于当日 15:14 执行，该句随之失真，同批已在 README 顶部加 compose-时代横幅并把「前置条件」首条改写成现役形态**（见 README 该行）。
7. **换装后仍未消掉的两点**：① **`HEAD` 落后于实例与工作树**（`ft-boot-recover.sh` 差两版、两个 unit 各差一版、`ft-preflight.sh` / `ft-release-check.sh` 各差一版），随本批提交关闭——在提交之前"照 `HEAD` 重装"会静默回退掉第 3 条那个 `--defaults-extra-file` 修复，即**重启后开机自愈会判数据面失败**；② ~~**`ft-boot-recover.sh` 的 `HAVE_DOCKER=0` 分支尚未演练**：dockerd 仍在装，`command -v docker` 恒真，该分支只经过代码走查~~ **已随同日批次 E 闭环**（见下「批次 E 闭环记录」第 4 项）。**批次 E 卸掉 docker 后的第一次 `systemctl restart ft-boot-recover.service` 才是它的真判据**，届时须看到 `docker 不在 PATH：按已卸载处理` 与 `跳过 compose 锚点：本机无 docker` 两行且 `ExecMainStatus=0`。**→ 该判据已于同日 15:12:35（藏 docker 可逆演练）与 15:18:48（卸载后真跑）两次满足，本条遗留关闭**，取证见下「批次 E 闭环记录」第 4、7 项。另注：本次 `firewall-cmd --permanent --zone=trusted --list-interfaces` 实测为**空**，故 `prune_stale_zone_bindings` 整轮是 no-op——不能把"没报错"读成"清理生效"。

**批次 E 闭环记录（2026-12-07 15:10–15:22 CST，全程实测非推断）**：

> 授权口径：用户 15:0x 指令「先确定好依赖的服务组件已经完备就直接处理 E」＝**把前置门禁的判定权交给执行方，门禁绿即视为 E 的点名授权**。因此本批的第一件事不是动手，而是把"绿"逐条量出来；下列第 1、2 条即门禁本体。

1. **前置实测（E-0/E-0b，15:10–15:11 CST）**：八个宿主单元 `mysqld` / `redis` / `prometheus` / `grafana-server` / `k3s` / `nginx` / `buildkitd` / `ft-boot-recover` 全部 `active` 且 `enabled`；`k3s ctr -n k8s.io images ls -q \| grep -c app-base` = **1**；原生库 `SELECT @@datadir, @@port, VERSION()` = `/data/mysql-native/` / `3306` / `8.0.46`，`tables=35`、`flyway_top=47`、`MAX(operation_log.id)=3636`；nginx `/api/auth/status` = 200、`8092/actuator/health` = 200、`8091` = `000`（蓝槽休眠，符合 §16 在任口径）；蓝槽 `replicas=0` 且镜像 `v102-local` 仍在 `k8s.io`。**这五条是"删 docker 后现网仍能跑、且能回滚"的全部依据，任何一条不绿就不该执行 E。**
2. **两条必须提前拆的雷（E-0c/E-0d，本批真正的判断价值所在）**：
   - **`containerd` 有两个 daemon，删错一个就断发版链**。`pid 825` 是包 `containerd.io-1.6.32` 的 `/usr/bin/containerd`（socket `/run/containerd/containerd.sock`，namespace **只有 `moby`**，即 dockerd 自用）；`pid 3599` 是 k3s 内嵌 containerd（v1.7.27-k3s1，socket `/run/k3s/containerd/containerd.sock`，namespace `k8s.io` + `k8s.io_history`，61 条镜像行）。`buildkitd.service` 的 `ExecStart` 显式写 `--containerd-worker-addr /run/k3s/containerd/containerd.sock`，[`buildkit/buildkitd.toml`](../../deploy/ecs/buildkit/buildkitd.toml) 为 `[worker.containerd] enabled=true namespace="k8s.io"`、`root="/data/family-tree/buildkit"`、`[worker.oci] enabled=false`。**⇒ 卸掉 `containerd.io` 不触碰发版链**；反之若只凭"卸载 docker 会连带 containerd"的字面担心而放弃 E，属不必要的保守。
   - **`mysql` / `mysqldump` 来自宿主包 `mysql-8.0.46-1.0.1.1.al8`，不是 docker 里的客户端**（`rpm -qf $(command -v mysqldump)`）。备份链（批次 A 的原生分支）与 §12/§16 全部判据因此在 E 之后不变。此项若不查，容易误以为删容器会删掉命令行工具。
3. **回滚件先落盘再动手（E-1，15:11–15:12 CST）**：落点遵 §17.4 单复数规则——手工份进**单数** `/opt/family-tree/backup/` 且用**连字符**名（`family_tree-pre-s17e-*.sql.gz`），避开复数 `backups/` 第 59 行 `-mtime +7` 的下划线 glob。产出：`family_tree-pre-s17e-native-20261207_151155.sql.gz` + `.sha256`（restore 到临时库后**逐表行数复算，6 表全等值**，含 `family_node=246`）；`family_tree-pre-s17e-anchor-20261207_151155.sql.gz` + `.sha256`（该份同时**反证锚点库早已陈旧**：`(3636,` 在其内命中 0，即最新 oplog 只在原生库）；`family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，`gzip -t` 过，sha256 前缀 `d608fd4f…`）；锚点 datadir **保留未删**（`/opt/family-tree/data/mysql` **204M** + `/redis` **2.3M**，合计 208M）——**该冷副本已于 2026-12-07 17:51 CST 经临时实例复验后删除，见 §17.9.4；本行保留 15:12 当时的处置决定**——⚠️ 它不是一份独立副本：`/opt/family-tree/data` 与 `/data/family-tree/data` 经 fstab 第 17 行 bind 指向**同一目录**（实测 `stat -c "%d:%i"` 两侧同为 `64785:2490372`，其下 `mysql` 同为 `64785:2490414`），"两个路径"不等于"两份数据"；pre-state 归档 `s17e-pre-state-20261207_151044/`（10 个文件：两侧 `iptables-save`、`ip link`、fstab、`dnf list installed`、redis AOF/RDB 等）。
4. **可逆演练先于不可逆动作（E-2）**：把 `/usr/bin/docker` 临时改名 5 分钟后还原，跑 `systemctl restart ft-boot-recover.service` → `ExecMainStatus=0` 并打印 `docker 不在 PATH：按已卸载处理` / `跳过 compose 锚点：本机无 docker`。这一步专门补 §16.7 批次 D 遗留 ② 的未演练分支，**目的是在还能撤销时验证撤销路径**；真卸之后（15:18:48）再跑一次同判据。
5. **卸载与回收（E-3，15:14:36 起）**：先 `docker rm` 五个容器（app 两个槽的容器早已不存在，栈内 mysql/redis 两个 + 监控 prometheus/grafana），再 `dnf remove docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin docker-ce-rootless-extras` → 六包 + **连带移除 6 个自动依赖**；删 fstab 的 `/data/docker /var/lib/docker none bind 0 0`（**原第 20 行**，取证于 pre-state 的 `fstab.txt`；删后 `grep -n docker /etc/fstab` 返回空、`rc=1`）；`rm -rf /data/docker` → `/dev/vdb1` 用量 **17G → 9.8G，回收 7.0G**（与删除前 `du -sh /var/lib/docker` = **7.0G** 一致，口径见 §17.5 末段），`/dev/vda3` 40G 用量 18G（47%）不变（docker 层全在数据盘）。**未删** `/data/family-tree/data`——那是锚点 mysql/redis 的 datadir，不是 docker 层目录（详见第 3 项）。
6. **残留清理（E-4/E-5/E-7，15:18–15:21 CST）**：`/run/docker/netns/default` 是 `nsfs` 挂载（`nsfs[net:[4026531994]]`），直接 `rm -rf /run/docker` 报 `Device or resource busy`——须先 `umount`，之后目录与陈旧 `/var/run/docker.sock` 均确认消失、`grep -c docker /proc/mounts` = 0；iptables **两个后端**（nft `iptables` 与 `iptables-legacy`）逐条 `-D` 只删含 docker 的行，filter 148→127、nat 65→58，其中 `comm` 前后差集显示删除行**全部**含 `docker` / `br-*`（k3s 侧 filter 96→96、nat 50→50 未动）；三个 DOWN/NO-CARRIER 网桥 `docker0` / `br-4983c7b08226` / `br-98737a40d76d` 删除；`/usr/libexec/docker` 改名 `docker.retired-20261207_151848`（15:18:48 单独一步，故时间戳与 15:14:36 那批不同）、`/etc/docker` 改名 `docker.retired-s17e-20261207_151436`；`docker` 组 gid **992 保留**（`/usr/libexec` 下 group=docker 的文件已 0 个，删组属无收益的额外动作）。另清掉一条**不在预期清单里的残留**：`/etc/systemd/system/docker.service.d/datadisk.conf`（31B，2026-11-28 数据盘迁移遗留 drop-in），随批次 E 改名 `docker.service.d.retired-s17e-20261207_152137` + `daemon-reload`；清理后 `systemctl list-unit-files 'docker*' 'containerd*'` 输出 **0 条**。同批把**已无职责的网桥自愈三件**改名退役（`/usr/local/sbin/ft-firewall-guard.sh` 与 `/etc/systemd/system/ft-firewall-guard.{service,timer}` → 各加后缀 `.retired-s17e-20261207_151436`；批次 D 的备份 `.bak.pre-s17d-20261207-141136` 亦在其旁），事后 `is-active` / `is-enabled` 均 `inactive`、`list-timers` 无该条——它服务的故障族（docker 网桥被面板绑进 permanent `trusted`）随 dockerd 与三个网桥消失而不复存在（见 §3 顶部横幅）。批次工作目录 `/opt/staging-c` / `-d` / `-e` 收尾后全部删除（实测 `ls -d /opt/staging-*` 无命中）。四个后端（`iptables` / `ip6tables` / `iptables-legacy` / `nft list ruleset`）的 docker 行数均为 **0**，`firewall-cmd --get-active-zones` 只剩 `public: eth0`。
7. **终验（15:18:48–15:19:13 CST）**：`restart ft-boot-recover` `Result=success` / `ExecMainStatus=0`（15:18:48→15:18:49，日志 `mysqld 已在运行` → `redis 已在运行` → `原生 mysqld 可查询（8.0.46//data/mysql-native//3306）` → `原生 redis 返回 PONG` → `跳过 compose 锚点：本机无 docker` → `应用槽 8092 health=200` → `返回码 0`）；哨兵 `rc=0`；15:19:12 无 docker 下 `backup.sh` 产出 `family_tree_native_20261207_151912.sql.gz`（`gzip -t` 过、`tables=35`、`server=8.0.46`）；`nginx=200` / `health8092=200` / `health8091=000`、green pod 仍 `1/1 Running 17h`、`up{job="family-tree"}=1`、`up{job="prometheus"}=1`。**三处自造假阳性值得留档**：① 首轮 `command -v docker` 仍报 `/usr/bin/docker`，是 **bash 命令 hash 表**在作怪（同一 shell 先前执行过该命令），改用 `env -i PATH=… /bin/sh -c 'command -v docker'` 后为 `absent`——凡"删了没删干净"的判定都要用干净 shell 复验；② `iptables -S` 前后 diff 把 `KUBE-POD-FW-<hash>` 链显示成"删了又加"，实为 kube-proxy 对同一 pod/IP 重新生成链名，故稳定判据取 **k3s 侧规则条数**而非文本 diff。另 E-5 首轮把日志路径写成 `/opt/family-tree/ft-boot-recover.log`（真路径 `/opt/family-tree/logs/ft-boot-recover.log`），脚本无 `set -e` 故只吐 `awk: fatal` 继续跑，差点把"读不到"当成"没打印"。
8. **与时区批的顺序偏离（对 §17.7 末行原约束的有意违反，须留痕）**：原约束「时区批必须早于 E 删锚点」的**目的**是保证"出问题时有完整可回滚副本"，而非顺序本身。E-1 已把该目的逐条兑现（原生份 restore 复算等值、锚点份实测陈旧、基座离线归档、锚点 datadir 原样保留），故先做 E 不使时区批失去回滚能力。**但代价是真实的**：自 15:14 起，「退到 compose 锚点库」这条退路在本机不存在，时区批 §17.4 第 1 步的备份只能在原生库上现 dump 现校验，回填一旦出问题只能按 17.4 末段的单向门口径**向前修**。该偏离已在 17.0 时区行、17.7 末行与 §17 状态段三处同步登记，不得只在日志里说一句。**→ 后续兑现（同日 17:38–17:53 CST）**：时区批按本行口径执行，回滚副本取原生库现 dump（`family_tree-pre-s17tz-20261207_173913.sql.gz`），未依赖锚点库；本行的"锚点 datadir 原样保留"仅指 15:14 当时的处置，该份已于 17:51 CST 经临时实例复验后回收（§17.9.4）。

### 16.8 残余（已知未做，勿当成已完成）

- **jar 内默认值仍指锚点端口**：[`docker-compose.yml`](docker-compose.yml) 的 3308/6381、[`application-mysql.yml`](../../family-tree-web/src/main/resources/application-mysql.yml) 的 `localhost:3308`、[`application.yml`](../../family-tree-web/src/main/resources/application.yml) 的 `REDIS_PORT: 6381`。现网靠 secret 显式覆盖，**不依赖这些默认**；但用 compose 起栈或漏配 env 时会连回锚点，属陷阱而非待修项（~~改默认值会让 compose 锚点失去「一键回滚」意义~~ **该理由已随批次 E 失效**：锚点栈已删，compose 起栈这条路径本机不可用；`docker-compose.yml` 与 jar 内默认值此后只作历史与"重装实例时的参考形态"保留，不再构成回滚手段）。
- **`/etc/my.cnf.d/zz-family-tree.cnf` 的仓库副本已于 2026-12-06 补齐**：[`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf)（内容差异只有一处：`default-time-zone` 取 §17 目标值 `+08:00`，其余逐项与现网等值，见 16.5 上方注）。此前该条写的是「仓库里没有副本」（实测 `find . -name "*family-tree*.cnf"` 仅命中 `ft-boot-recover.sh` 里那句日志文案）。16.5 表里时区 / collation / 认证插件 / `performance_schema` 四项**全靠这个文件钉**，宿主重装或换机后若照 RPM 默认起 `mysqld`，会静默得到 CST 时钟 + `0900_ai_ci` 新表 + `native` 认证插件——**没有报错，只是数据慢慢错位**。副本入库只是消除「现网真源无对照」，**不等于已 apply**：真源仍是实例上那份，重传前必须先 `diff`，别拿副本盖住现网已漂移的值。**该口径于 2026-12-07 17:39（值）/17:53 与 18:07（整份按字节对齐，两次）后完成闭环**——现网 = 副本 = `24ae8244dd6241c3…`，且本条"副本 ≠ 现网"的前提（副本 `+08:00` vs 现网 `+00:00`）已不存在，保留原文是为记录当时的判据来源。
- ~~**compose 数据栈继续跑着**（`Up 8 days (healthy)`，2026-12-07 10:25 CST 只读复核读数一致）：这是设计如此，它是冻结回滚锚，不是遗留进程。回收它属破坏性动作，需点名授权；回收的前置之一「16.7 的备份真空」**已于 2026-12-07 11:57 随批次 A 解除**（cron 现在 dump 的是原生库），其余前置已逐项解除：监控栈迁宿主原生随批次 B（13:22:37 CST）、发版链改 buildkit 随批次 C（13:52:33 CST）、脚本与 systemd 单元不再硬依赖 docker 随批次 D（14:42 CST）。⇒ **批次 E 的拦路只剩它自身的不可逆性**（删锚点 = 回滚点消失），不再是四项现场依赖。**用户已于 2026-12-06 提出「切换之后直接删除 docker」**~~——**该状态已于 2026-12-07 15:14 CST 随批次 E 终止**：五个容器与 dockerd 一并删除、`/data/docker`（`/var/lib/docker` 的 bind 源）回收 **7.0G**、`docker-compose.yml` 与 `docker-compose.monitoring.yml` 在实例侧改名退役（`.retired-s17e-20261207_151436`）。**"一键回退 compose 数据栈"自此失效**，回滚只能走 §11.3 的**第 3 级（十分钟级）**：重装/拉起 k3s + 用 §4c 的 buildkit 链或归档镜像 tar 重建产物 + 现网原生 datadir `/data/mysql-native`（或 `backups/` 最近一份 `family_tree_native_*.sql.gz` 回灌）。**本条原写的「用 §17.5 的归档镜像与 `/data/family-tree/data`（= `/opt/family-tree/data`，同一目录）那套 datadir 重新起」有两处失真，2026-12-08 订正**：① §17.5 是「JVM 侧为什么用 `TZ`」而非镜像归档，正确锚点是 §4c「基座必须在 `k8s.io` 命名空间」条与本节下条；② 该锚点 datadir（`/opt/family-tree/data/mysql` 与 `/opt/family-tree/data/redis`）**已于 2026-12-07 17:51 CST 复验后删除**（见下条与 §17.9.4），`/opt/family-tree/data` 现只剩在用的 `photos/`，照原句去"重新起"会指向不存在的目录。取证见 §16.7 批次 E 闭环记录。
- **§10 落位表里的 hash 记录原为 2026-11-28/11-30 取证**，与 16.7 的 2026-12-06 复测并存不冲突（那次复测恰好证实 `ft-boot-recover.sh` 与 `ft-sidecar-accept.sh` 两条记录准确）；**2026-12-07 批次 D 换装后，§10 与 §13.6/§16.7 三处已同步为新值**（`c2744d9d09237b5a` 等），后续任一处换装仍须**三处一起改**。另新增一条口径：**实例侧的 `/opt/family-tree/RELEASE-SOP.md` 副本也要随文档提交重传**（`ft-boot-recover.service` 的 `Documentation=file:` 指它），批次 D/E 两轮文档改动**当时均未回传**，属本批提交后的收尾动作（原写"重传后把新 sha 写回 §10 落位表"，该口径已被本条末段的自指规则取代）。**该收尾已于 2026-12-07 兑现**（首次 17:33 CST 传 §16/§17 批定稿，本批定稿随后在 17:59–18:08 连续覆盖多跳，中间副本在分钟内失效）；**本表不逐份枚举 `/opt/family-tree/RELEASE-SOP.md.bak.pre-s17*-doc-*` 旧副本、也不写现行副本的 sha**——该清单随每次重传增长且随每次改 SOP 失效，属自指；现行副本的 sha、逐次时刻与可辨识旧副本只在 [RELEASE-LOG.md](RELEASE-LOG.md) 同日条目的「实例侧文档副本」行登记，后续每次改 SOP 都要重传并更新那一行。
- **`/opt/family-tree/data`（mysql 204M + redis 2.3M，合计 208M）是批次 E 之后残留的锚点 datadir，非现网数据**：它与 `/data/family-tree/data` 是**同一目录**（fstab 第 17 行 bind，实测 inode `64785:2490372` 两侧相同）；现网原生库在 `/data/mysql-native`（202M），三者大小相仿、路径相像，极易被误认成互为备份。它当时按保守偏好**保留未删**（删属不可逆且需点名授权），但**不得当作可用回滚件**——E-1 已实测其 oplog 停在 3636 之前。**⚠️ 本条原句有一处会导致误删的失真，2026-12-07 17:43 复核时订正**：原写"`/opt/family-tree/data` 是批次 E 之后残留的锚点 datadir，非现网数据"，实测该目录下还有**在用的 `photos/`**（两份 manifest 的 hostPath 都指 `/opt/family-tree/data/photos`，`findmnt -T` 落在 `/dev/vdb1`）——照原句整目录删除会连照片一起清掉。待删集合因此当场缩为 `data/mysql`（204M）+ `data/redis`（2.3M），且先就地改名隔离（`*.retired-s17tz-20261207_174303`）再谈删除。**2026-12-07 17:51 CST 已删除**（复验链与注入反证见 §17.9.4，`/data` 用量 9.8G→9.6G），本条与 §16.7 批次 E 第 3 项至此一并收口。
- **宿主 redis 会话保活已按原生实例重验（2026-12-07 21:29–21:33 CST，见 §16.9）**，本条原判「尚未重验」自此关闭；**其唯残留「活会话样本」亦已于 2026-12-08 08:14–08:18 补齐**（见 §16.10）——真实登录后抓到活会话，`spring.session.timeout: 30m` 的滑窗刷新（`ttl + age(lastAccessedTime) = 1800` 精确、AOF 内 17 次 `HMSET`+`PEXPIREAT`）与 `spring:session:sessions/<uuid>` 哈希形态（7 字段）均为原生实例实测，且该活会话经 AOF 冷拷一次性实例**原样重载复原**。**§16.8 至此无会话侧残留**（本条此前写的"须等一次真实登录"已兑现）。

### 16.9 原生 redis 会话持久性复验（2026-12-07 21:29–21:33 CST）

> 触发：§16.8 末条原判「未按原生实例重验」。执行边界：**不重启服务、不切流、不动容器**，对生产 redis 的唯一写入是一条 60s TTL 的探针键（验后立即 `DEL`，收尾 `dbsize` 回到 **0**）。取证脚本走 `workbench upload` + `sh /tmp/…`，用完即删（`scripts_removed=yes`）。

- **连接归属：应用真源是 secret，不是磁盘 env**。绿槽 pod `envFrom` 只有 `secretRef: ft-app-env`；secret 实测 `SPRING_DATA_REDIS_HOST=127.0.0.1` / `SPRING_DATA_REDIS_PORT=6379`（`SPRING_DATA_REDIS_DATABASE` **不存在**，走 yml 的 `0`）。TCP 侧独立复核：`ss -tnp state established '( dport = :6379 )'` 命中 java pid **7080**（`java -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -jar app.jar`）**2** 条连接；`ss -ltnp` 只有 `redis-server` pid 793 听 `127.0.0.1:6379` 与 `[::1]:6379`；**6381 `Connection refused`**（compose redis 已随批次 E 删除，"锚点"此后不是可连对象）。
- **持久化形态**：`appendonly=yes`、`appendfsync=everysec`、`aof-use-rdb-preamble=yes`、`save=3600 1 300 100 60 10000`、`dir=/data/redis-native`、`maxmemory=67108864` + `volatile-lru`、`redis_version=6.2.24`、`executable=/usr/bin/redis-server`、`config_file=/etc/redis.conf`、`uptime` 起点 17:44:03 CST。落盘件 `appendonly.aof` 100,019B + `dump.rdb` 197B（197B = **空库**快照，成因见下条）。
- **主证据：重启瞬间"仍存活"的键数与 `expired_keys` 精确对上**。`/var/log/redis/redis.log`：旧进程 17:43:49.023 `Saving the final RDB snapshot before exiting` → 17:43:49.059 `Redis is now ready to exit` → 新进程 17:44:13.303 **`DB loaded from append only file: 0.008 seconds`** → 17:44:13.304 `Ready to accept connections`。把 AOF 按 RESP 逐条解析（以 `aof_base_size=99,687` 为重启边界，重启后累计 append 332B）得重启前 **200** 条命令：`PEXPIREAT` 85 / `HMSET` 69 / `INCR` 21 / `DEL` 17 / `SET` 3 / `HSET` 1 / `MULTI`+`EXEC` 各 1 / `SELECT` 2，其中 `spring:session:*` 出现 **139** 次、`session:write:*` **2** 次。按**绝对到期时刻**筛出到期时间 > 17:44:03 的键只有 **3 个**（`rate:limit:auth-ip-slow:127.0.0.1:*` → 17:53:20、`login:attempt:__sentinel__` → 17:52:21、`rate:limit:auth-ip:127.0.0.1:*` → 17:44:20），**会话键 0 个**；同刻 `INFO stats` 的 **`expired_keys:3`**、`evicted_keys:0`。⇒ 三件事同时成立：① AOF 重载把重启时活着的键如实放回内存（3 进 3 出，非恒真判据——它把"没键可恢复"和"恢复了但立刻过期"区分开了）；② **重启前本就没有活会话**，那次 17:44 的重启没有会话代价可付；③ 当前 `dbsize=0` 是 TTL 到点，不是丢数据。边界近似不影响结论：`expired_keys` 是服务端自计，与我的解析独立。
- **前向路径实测（写入 → AOF → 冷拷可重载 → TTL 保留）**：`SET ft:reload-probe:<ts> persistent-probe EX 60` → 2s 后 `ttl=58` 且该键在 AOF 文本中命中 **1**；冷拷 AOF 到一次性实例（`127.0.0.1:6399`、`dir=/tmp/redis-reload`、`save ""`、`appendonly yes`）→ `dbsize=1`、值与 TTL 均恢复（`ttl=57`）；**同参数但空目录的对照实例（6398）`dbsize=0`**——反证键来自 AOF 重载而非脚本常量。两台一次性实例均 `shutdown nosave`、目录 `rm -rf`（`throwaway_left=0`），生产探针键 `DEL` 后 `exists=0`。
- **结论**：宿主原生 redis 6.2.24 的 AOF 路径对"重启保会话"是**成立的**（`appendfsync=everysec` 的代价是最多丢 1s 内的写）。§12.4 容器时代那条"重启后会话未必丢"的结论自此由原生实例接管，不必再沿用容器读数。本批唯余的「活会话样本」已于次日 08:14–08:18 补齐，见 §16.10。
- ⚠️ **本轮新发现 → 已于 2026-12-08 08:09:37 CST 处置完毕**：磁盘副本 `/opt/family-tree/k8s/green.env` 曾与 secret 分叉（前者仍 `6381`/`3308`、mtime 2026-12-01 21:08），照 §11.1 的 `create secret --from-env-file` 重跑会把应用指回两个已不存在的端口。告警于本轮先就地写进 §11.1，改文件本身属现网写故先求授权；次日经用户点名授权后改动那 2 行（其余 17 键未动、`root:root 600` 保持、改前件留 `/root/green.env.bak.pre-s17env-20261208_080937`），闭合判据是**逐键与 secret 全量比对 19/19 等值**并附反向对照（同比对器跑改前备份报 `diff=2`），取证与现网零扰动佐证见 §11.1 该条。

### 16.10 活会话样本取证（2026-12-08 08:14–08:18 CST，关闭 §16.9 唯余项）

> 触发：§16.9 的「活会话样本」残留——真实登录由用户在 08:09 完成，本批只做**只读取证**（对生产 redis **零写入**、不重启、不切流）。会话 ID 与属性值全程不回显，ID 只以 sha256 前 8 位指代。

- **会话形态**：键 `spring:session:sessions:<uuid>`（UUID 36 位），`TYPE=hash`、`HLEN=7`，字段为 `creationTime` / `lastAccessedTime` / `maxInactiveInterval` 加 `sessionAttr:SESSION_USER_ID` / `SESSION_FAMILY_ID` / `SESSION_USERNAME` / `CSRF_TOKEN`。属性值**只记字节数与 sha8**（两个 `Long` 各 83B、`CSRF_TOKEN` 44B），未打印内容。
- **时间字段是 JDK 序列化，不是纯数字**：`HGET … lastAccessedTime` 返回 `…sr java.lang.Long…xp` 加 8 字节大端，直接进 shell 算术会当场报语法错（本批首探即踩中），须解 `xp` 之后的定宽字段。解码得 `creationTime` = 08:09:05、`lastAccessedTime` = 08:09:15、`maxInactiveInterval` = **1800s**。
- **30m 滑窗得证（此前只从 yml 推断）**：采样时刻 `ttl_s=1378` 与「距 `lastAccessedTime` 的 422s」相加 **= 1800 精确**，说明 TTL 锚在 `lastAccessedTime` 而非创建时刻；`maxInactiveInterval` 的实测值与仓库口径一致：现网 JVM 进程环境（`/proc/7080/environ`，与 §16.9 同一 pid，佐证 pod 未重启）实测 `SPRING_PROFILES_ACTIVE=mysql`——**不是** `mysql,ecs`（§0 表内那行"切档"仍标暂缓），故 [application-ecs.yml](../../family-tree-web/src/main/resources/application-ecs.yml) 未被加载、[application-mysql.yml](../../family-tree-web/src/main/resources/application-mysql.yml) 亦无 `servlet.session` 覆写，生效的是 [application.yml](../../family-tree-web/src/main/resources/application.yml) 的 `spring.session.timeout: 30m`（此前该 30m 只从配置推断，自本批起有原生实例实测）。
- **刷新轨迹**：AOF 内该会话键共 **34** 条命令 = `HMSET` **17** + `PEXPIREAT` **17**，17 个 `PEXPIREAT` 的绝对到期值整体随访问时间上移（首 **08:39:05**、末 **08:39:15**，跨 9s）⇒ 每个认证请求都重写 `lastAccessedTime` 并重置 TTL，"滑窗刷新"自本日起有活样本证据，不再依赖历史侧写。**非严格单调**：序列里出现过相邻 **-63ms**（两次并发请求各按自身处理时刻设到期，且 Spring Session 的读改写彼此独立），故判据取"到期值数量 = 访问次数且整体前移"，不取"逐条递增"。
- **会话写闸门生命周期**：08:14:50 探到 `session:write:*` **1** 个，08:16 复探该会话对应键 `exists=0`，AOF 对该键为 `SET` 1 + `DEL` 1 ⇒ 租约获取与释放成对、无残留锁（与 §12.4 的扫锁口径互证）。
- **持久性实证（不必真重启现网）**：把**当前** AOF 冷拷进一次性实例（`127.0.0.1:6399`、`dir /tmp/redis-reload-sess` 0700、`save ""`、`appendonly yes`、daemonize）→ 其日志 `DB loaded from append only file` 命中 **1**、`dbsize=3`（`spring` / `family` / `rate` 前缀各 1）、会话键 **sid 与现网同一**（两侧 sha8 均为 `47d2ec74`）、`type=hash`、`hlen=7`、`ttl=1343` vs 现网同刻 **1345**（2s 自然倒计时）。临时实例 `SHUTDOWN NOSAVE` + 目录 `rm -rf`（复核端口监听 **0**、目录已删）。⇒ **活会话可被 AOF 重载原样复原**，此结论不再需要一次破坏性重启去换。
- **现网未扰动**：prod `DBSIZE` 取证前后均为 **3**、该键 TTL 连续递减、`127.0.0.1:8092/api/auth/status` = **200**、经 nginx 的 `80` = **200**；本批对生产 redis 无任何写命令。
- **临时件与卫生**：会话 ID 经 0600 文件 `/tmp/.sid2.$$` 传给 `grep -f`（不进命令行 argv），用后即删；冷拷副本含用户名与 CSRF，故目录 0700 / 文件 0600 且**用后 `rm -rf`**，严禁落仓库（含 `.workbuddy/` 之类中转）。三个探测脚本执行完自删。
- **观测留痕（不作结论）**：`sessionAttr:SESSION_USER_ID` 与 `sessionAttr:SESSION_FAMILY_ID` 的序列化字节**完全相同**（同 83B、同 sha8），即该账号此会话内两值相等；是否应相等属账号模型口径（`family_user_node` 绑定关系），本条只记录现象。

---

## 17. 时区统一（东八区）与 docker 退役批次（2026-12-06 立案）

> 用户 2026-12-06 提出两件事：**① JVM 与 MySQL 的默认时区设为东八区；② 数据面切换完成后直接删除 docker**。
> **本节的执行状态（2026-12-07 17:53 CST 更新）：只读取证 17.1~17.5 已完成；批次 0（仓库侧）改动已 commit 进入 `HEAD`（manifest 的 `TZ` 已于 17:41 CST apply、drop-in 已于 17:39 CST 生效并于 17:53/18:07 CST 两次与仓库副本按字节对齐，唯镜像未重建，故 `Dockerfile` 的 `ENV TZ` 还没进产物）；批次 A 已执行（现网文件系统写入 + 一次只读 dump，取证见 §16.7 末尾闭环记录）；批次 B 已执行（监控栈迁宿主原生 systemd，取证见 §15.1/§15.4 与 17.8）；批次 C 已执行（发版链改 buildkit→containerd，装构建器 + 基座导入 + 一次完整发版演练全绿，取证见 §4c 与 17.7#3）；批次 D 已执行（常驻脚本 `ft-sentinel.sh` / `ft-boot-recover.sh` 换装 + 两个 unit 的 `After=/Wants=docker.service` 清理 + `systemctl restart` 与哨兵复测，取证见 §16.7 批次 D 闭环记录与 17.7#4）；批次 E 已执行（15:14:36 起卸载 dockerd 与锚点栈，15:18–15:22 CST 清残留并终验，回收 `/data/docker` 7.0G；取证见 §16.7 批次 E 闭环记录）；时区批次已执行（17:38:55–17:41:10 CST 停写窗口实测 2min15s：drop-in 翻 `+08:00` + 32 条 UPDATE 回填 57 列 / 3416 行 + 绿槽 apply / 蓝槽 patch `TZ=Asia/Shanghai`；17:43:45 CST 起整机重启演练全绿；17:51 锚点 datadir 经临时实例复验后回收）——docker 退役五阶 + 时区共六阶至此全部落地，§17 无未动批次。** 引用本节任何一条为"已生效"之前，先看 17.0 的状态列。

### 17.0 状态一览

| 批次 | 动作 | 现网 delta | 状态（2026-12-07 17:53 CST） |
|---|---|---|---|
| 0 | 仓库侧：drop-in 副本入库、`TZ` 注入 Dockerfile + 两个 manifest、16.5/16.8 订正、本节立案 | **本批自身零 delta**（只改仓库文件；其对现网的 delta 由"时区"行兑现：drop-in 已 apply、manifest 已重跑，镜像仍未重建） | ✅ **已 commit（2026-12-07 本批）**，含 `deploy/ecs/mysql/family-tree-native.cnf` 首次入库；manifest 的 `TZ` env 已于 2026-12-07 17:41 CST 随 §17.9 的窗口 apply 进现网（`Dockerfile` 的 `ENV TZ` 要等下一次重建镜像才带上，v103 镜像内仍无） |
| A | 换装 `/opt/family-tree/backup.sh` 为原生实例口径，并产出可验证的 8.0.46 dump | 写实例文件系统 + 一次只读 dump | ✅ **已于 2026-12-07 11:57:37 CST 完成**（16.7 备份真空随之解除；六步取证见 §16.7 批次 A 闭环记录） |
| B | Prometheus/Grafana 从 docker 迁到宿主原生 systemd | 新增 2 个 unit + 下载二进制 | ✅ **已于 2026-12-07 13:05–13:25 CST 完成**（二进制未"下载"——改由 `docker cp` 取自同版本镜像，原因见 17.8；落点/单元/验收见 §15.1 与 §15.4 的 2026-12-07 复验段；两个监控容器 `Exited (0)` 曾保留为回滚件，**已随批次 E（15:14 CST）与 compose 编排文件一并删除**——两个进程此后属宿主单元，删除不影响监控） |
| C | 发版链路 `docker build/save` → **buildkit containerd worker 直写 `k8s.io`**（原设想的 `nerdctl` 经实测不需要，未安装） | 新增 2 个二进制（`/usr/local/bin/buildkitd`、`buildctl`）+ 1 个 systemd 单元 + `/etc/buildkit/buildkitd.toml` + 基座导入 `k8s.io`；配方入库件 [`Dockerfile.app`](Dockerfile.app) | ✅ **已于 2026-12-07 完成**：C-1 构建器 13:35:23 CST `active`+`enabled`（`MainPID=3132294`、`NRestarts=0`）；C-2 完整发版演练 13:48:31→13:52:33 CST（unit `ft-c2c`，`C2_DONE` / `Succeeded`），蓝槽就地验收 health 200、在任槽与 nginx 全程未扰动、结束复原 `replicas=0` + `v102-local`、演练镜像已回收（现 `k8s.io` 无 `bcitest` 残留）。取证与四项自检见 §4c，拦路解除见 17.7#3。**下一次真实发版即走该链**（尚未用它发过生产版本） |
| D | 剩余脚本换装：常驻两个（`/opt/family-tree/ft-sentinel.sh`、`/usr/local/sbin/ft-boot-recover.sh`）+ 无常驻两个（`ft-preflight.sh`、`ft-release-check.sh` 随取随用）；`ecs-setup.sh` **经判定不改写**（compose 时代装机脚本，35 处 docker 引用是它的装机语义，改写等于伪造适用性——判定见 §16.7 批次 D 闭环记录第 6 条）+ 两个 unit 的 `After=/Wants=docker.service` 清理 | 替换 `/usr/local/sbin` 与 `/opt/family-tree` 下的脚本；`ft-boot-recover` 换装须 `systemctl restart` 空跑复测 | ✅ **已于 2026-12-07 14:11:36–14:42 CST 完成**：四件安装前均实测「实例版 = 仓库改前版」再覆盖，旧件留 `.bak.pre-s17d-20261207-141136`；`daemon-reload` 后 `systemctl restart ft-boot-recover.service` 首轮因**单元内 `$HOME` 为空致 `mysql` 读不到 `/root/.my.cnf`** 而 `ExecMainStatus=1`，改走 `--defaults-extra-file` 后 14:41:12 转 `ExecMainStatus=0`；哨兵三跑（原生 3306/6379 绿、死值 3399/6399 红、锚点 3308/6381 绿）证明非恒绿。§10 落位表、§13.6、§16.7 三处 hash 已同步。**`backup.sh` 不在此批**——已随批次 A 于 2026-12-07 11:57 换装，其实例版仍留 2 处 docker 引用（`FT_BACKUP_TARGET=container` 的锚点分支，属有意保留） |
| E | 卸载 dockerd + 删 compose 锚点栈 + 回收 `/var/lib/docker`（**实测 7.0G**，2026-12-07 `du` 复测；原记 7.7G 系 2026-12-06 快照） | **不可逆**（回滚锚消失） | ✅ **已于 2026-12-07 15:14:36 CST 越过不可逆点，15:18–15:22 CST 完成残留清理与终验**（用户 15:0x 指令「先确定好依赖的服务组件已经完备就直接处理 E」＝本批点名授权）。前置逐条实测后才动手：八个宿主单元 `active`+`enabled`、`k8s.io` 里 `app-base` 命中 **1**、原生库 `tables=35` / `flyway_top=47` / `MAX(operation_log.id)=3636`、nginx 与 8092 均 200、蓝槽 `replicas=0` + `v102-local` 仍在 containerd。回滚件先落 `/opt/family-tree/backup/`：原生份 restore 复算 6 表行数等值、锚点份实测**已缺最新 oplog**（`(3636,` 命中 0）、基座另从 containerd 侧导出归档、锚点 datadir（`/data/family-tree/data`，208M）**原样保留**（**→ 该 208M 与锚点 dump 已于同日 17:51 CST 经临时实例逐表复验后回收，见 §17.9.4；本行保留执行当时的处置决定**）。执行体：`dnf remove` 六包（连带 6 个依赖）→ 删 fstab docker bind 行 + `rm -rf /data/docker` 释放 **7.0G**（`/dev/vdb1` 用量 17G→9.8G，与删除前 `du -sh /var/lib/docker` 等值）；`iptables` filter 删 36 行 / nat 删 16 行且全部含 docker 或 `docker0`/`br-*`（k3s 侧 filter 96→96、nat 50→50 未动），四个后端 docker 行均 0；三个 DOWN 网桥删除；`systemctl list-unit-files 'docker*' 'containerd*'` = **0 条**；`firewall-cmd --get-active-zones` 只剩 `public: eth0`。终验：`restart ft-boot-recover` 末次运行命中两行判据 = **2** 且 `ExecMainStatus=0`（即 17.7#4 那条未演练分支已闭环）、无 docker 环境下 `backup.sh` 仍产出 35 表原生份、preflight 显示 `本机无 docker（§17 批次 E 之后属预期）`、release-check 从 `k8s.io` 列出 app-base/v102/v103、nginx+8092+prometheus+grafana 全 200、`up{job="family-tree"}=1`。全程零切流、零 pod 重启。取证与两处自作假阳性见 §16.7 批次 E 闭环记录；⚠️ **本批先于时区批执行，属对 §17.7 末行顺序约束的有意偏离**，理由与代价记在该条第 8 项 |
| 时区 | drop-in 改 `+08:00` + 重启 mysqld + 57 列回填 + JVM `TZ` 上线 | **写生产数据**（预测 1.5~4min 停写窗口，**实测 2min15s**：17:38:55→17:41:10 CST） | ✅ **已于 2026-12-07 17:38–17:43 CST 执行完毕**，回填与否由用户点名选择「回填」（见 17.6 定夺结果），逐步判据、三次中止留痕与重启演练见 **§17.9**。原「必须早于 E」的顺序约束因 E 于 15:14 先行执行而偏离（订正见 17.7 末行）：本窗口的回滚副本只能在原生库上现 dump 现校验（已照此产出），「退到 compose 锚点库」这条路自 15:14 起不存在——**17:51 起连锚点冷副本也已回收**，此后只能向前修 |

### 17.1 取证：现在每一个时间都比墙上时钟早 8 小时

三个时钟各说各话，实测于 2026-12-06 22:41:25 CST：

| 侧 | 读数 / 配置 | 结论 |
|---|---|---|
| 宿主 OS | `date` = `2026-12-06 22:41:25 CST` | 基准 |
| mysqld | `@@global.time_zone`=`+00:00`、`@@session.time_zone`=`+00:00`、`@@system_time_zone`=`CST`、`NOW()` = `UTC_TIMESTAMP()` = **`2026-12-06 14:41:25`** | 服务端按 drop-in 钉在 UTC |
| JVM | 镜像 `gcr.io/distroless/java21-debian12` 无 `TZ`；两个 manifest 只有 `SERVER_PORT` + `envFrom: ft-app-env`（仓库与 `k3s kubectl get deploy -o yaml` 双向核对，无 `-Duser.timezone`、无 `/etc/localtime` hostPath） | `ZoneId.systemDefault()` = **UTC** |

**写库路径全是无时区的本地字面值**（这决定了不能只改一侧）：`LocalDateTime.now()` **116 处**；`Instant.now()` / `ZonedDateTime.now()` / `ZoneId` **0 处**；`java.util.Date` / `java.sql.Timestamp` / `new Date(` **0 处**；**没有** MyBatis-Plus `MetaObjectHandler` / `FieldFill`。所以时间落库只有两条路：① 代码显式赋值（`set(CreateTime|UpdateTime)(LocalDateTime.now())` 68 处，`setCreateTime/UpdateTime/Gmt*` 调用共 231 处）→ 取 JVM 时钟；② DDL `DEFAULT CURRENT_TIMESTAMP` / `ON UPDATE CURRENT_TIMESTAMP` → 取 MySQL 会话时区。**两条现在都是 UTC，必须同窗口一起翻，否则同一列会混两种口径。**

用户可见缺陷证据：`operation_log` 第 3629 行由 22:05:58 CST 的探针写入，库里存的是 `2026-12-06 14:05:58`。前端 [application.yml:12-13](../../family-tree-web/src/main/resources/application.yml) 配了 `date-format: yyyy-MM-dd HH:mm:ss` + `time-zone: Asia/Shanghai`，但 Jackson 的 `time-zone` 只作用于 `Date`/`Instant`，`LocalDateTime` 按字面值原样序列化 → **页面显示即库内 UTC 字面值，早 8 小时**。第三处不一致：`DB_URL` 已声明 `serverTimezone=Asia/Shanghai` 而服务端跑 `+00:00`。

**2026-12-07 11:57 CST 复测（证明这不是历史遗留而是仍在累积的缺陷）**：原生库 `MAX(id)` 已从切换当日的 3629 推进到 **3633**（即切换后新增 4 行真实用户写入），最新三行的 `create_time` 字面值是 `2026-12-07 02:09:29` / `02:08:58` / `02:08:43`。这三行**不是**凌晨写的——承载写入的那个 java 进程实测环境里 `TZ=[]`、其容器 rootfs 无 `/etc/localtime`（见 17.5 的 `/proc/<pid>/root` 复测），故 `LocalDateTime.now()` 取的就是 UTC 时刻：**字面值比业务时区整差 8 小时**（真实 CST 时刻分别约为 10:09:29 / 10:08:58 / 10:08:43，均落在探针复测前约 1h48m）。判据不要用"字面值 vs 我查表的时刻"相减，那两者本就不同刻；要用**同一行**的 `NOW()`（会话时区 `+00:00`）与宿主 `date` 对照，或直接读该进程的 `TZ`/`/etc/localtime`。这 4 行本身也在 17.3 的 57 列回填射程内（`operation_log.create_time` 属 `datetime`），拖得越久需要平移的行越多——**回填集随时间增长**，17.6 的决策不宜长期挂起。

Redis 与本批次无关：Redis 无时区概念，TTL 全是相对值。16.6 那次「全员重新登录」是 Redis 8.8.0 → 6.2.24 跨两个大版本降级 + AOF 布局差异所致，不是时区。

### 17.2 订正一条上一轮的结论（重要，别照旧结论办事）

本轮复测**推翻**了先前"这台 mysqld 拒绝运行期改时区、报 ERROR 1270"的记录：

| 动作（2026-12-06 22:41 实测，逐字） | 结果 |
|---|---|
| `SET time_zone='+08:00'`（单连接内） | **成功**：同连接内 `@@session.time_zone`=`+08:00`、`NOW()`=`2026-12-06 22:41:43`、`UTC_TIMESTAMP()`=`2026-12-06 14:41:43` |
| `SET time_zone='Asia/Shanghai'` | **`ERROR 1298 (HY000): Unknown or incorrect time zone: 'Asia/Shanghai'`**（不是 1270） |
| `CONVERT_TZ('2026-01-01 00:00:00','+00:00','+08:00')` | `2026-01-01 08:00:00`（**可用**） |
| `CONVERT_TZ(...,'UTC','Asia/Shanghai')` | **`NULL`（静默，不报错）** |
| `mysql.time_zone_name` / `mysql.time_zone` 行数 | **0 / 0** ⇒ tz 表从未导入 |
| 连接结束后新会话 | 回到 `+00:00`（session 级改动不留痕） |
| 3306 是否真是宿主原生 | `VERSION()`=8.0.46、`@@datadir`=`/data/mysql-native/`、`@@hostname`=`iZuf62f6628at8ehgwonbgZ`、`ss` 显示 `127.0.0.1:3306` 由 `mysqld` pid 2901229 持有 |

**这条订正改变的是风险形态，不改变做法**：固定偏移在运行期可用，但 `SET GLOBAL` 不持久（重启即回到 drop-in 的 `+00:00`），所以仍然只能**改 drop-in + `systemctl restart mysqld`**。真正要记住的新事实是最后两行——**具名区时区在这台库上会静默变 NULL**，回填语句若写成 `CONVERT_TZ(col,'UTC','Asia/Shanghai')`，不会报错，只会把 57 个列全刷成 `NULL`，属于"全绿但数据没了"的最坏形态。

### 17.3 列普查与回填集（57 列，32 张表）

`information_schema` 实测（库内共 **350** 列）：`datetime` **58**、`date` **6**、`timestamp` **4**；`column_default LIKE '%CURRENT_TIMESTAMP%'` **58**、`extra LIKE '%CURRENT_TIMESTAMP%'` **22**。58 个 `datetime` 分解为：**54 个** `create_time`/`update_time` + **3 个** `now()` 派生的业务列（`family_member.joined_time`、`family_node_link_proposal.expire_at`、`.reviewed_at`）+ **1 个用户录入列**（`family_event.event_time`，见 [FamilyEventApplicationService.java:71](../../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyEventApplicationService.java) 的 `event.setEventTime(parseEventTime(dto.getEventTime()))`）。

| 处置 | 对象 | 理由 |
|---|---|---|
| **回填 `+ INTERVAL 8 HOUR`** | 上述 **57 列**（58 减 `event_time`） | 这些值是"写入那一刻的 JVM 时钟"，当时 JVM=UTC，所以字面值比业务时区早 8h |
| **严禁回填** | `family_event.event_time` | 族人在表单里填的"事件发生日期时间"是**意图值**不是时刻快照，平移会让用户亲眼看到自己录的历史被改 |
| **严禁回填** | 4 个 `timestamp`：`family_offering.{create_time,update_time}`、`family_message_like.create_time`、`flyway_schema_history.installed_on` | `TIMESTAMP` 按会话时区换算存储，global 翻到 `+08:00` 后**显示值自动 +8h**；再手写 UPDATE 就是**双重平移**（偏 16h） |
| **不受影响** | 6 个 `date`：`family_anniversary.anniversary_date`、`family_node.{birth_date,death_date}`、`family_relation.{divorce_date,marriage_date}`、`family_timeline.event_date` | 无时间分量，`DATE` 不参与时区换算。族谱里 1949 年前的出生年也不会踩到"具名区历史 LMT 偏移"，正因为它们落在 `date` |

现网行数极小（实测 `SELECT COUNT(*)`）：`operation_log` **1678**、`family_node` 246、`account` 204、`family_member` 211、`family_timeline` 78、`family_offering` 63、`family_node_link` 30、`family_message` 16，`family_photo` / `family_anniversary` / `family_snapshot` 为 **0** ⇒ 回填是**亚秒级**，不是长事务。

**回填语句不手写、由查询生成**（避免人抄 57 个列名抄错，且 `NULL + INTERVAL` 仍是 `NULL`，天然不污染空值）：

```sql
SELECT CONCAT('UPDATE ', TABLE_NAME, ' SET ',
       GROUP_CONCAT(CONCAT(COLUMN_NAME, ' = ', COLUMN_NAME, ' + INTERVAL 8 HOUR')
                    SEPARATOR ', '), ';') AS stmt
FROM information_schema.COLUMNS
WHERE TABLE_SCHEMA = 'family_tree' AND DATA_TYPE = 'datetime'
  AND NOT (TABLE_NAME = 'family_event' AND COLUMN_NAME = 'event_time')
GROUP BY TABLE_NAME ORDER BY TABLE_NAME;
```

期望输出 **32 行语句、覆盖 57 个列**；生成后先 `SELECT` 抽样对照（同一批主键的改前值），再执行。**该语句不幂等**——跑两遍就是 +16h，所以执行前必须先有一份当日 dump，执行后立刻用 17.4 的判据复验。

### 17.4 切换窗口顺序（一个窗口内做完，任一项不过即停止不硬切）

> **本表已于 2026-12-07 17:38:55–17:41:10 CST 按序执行完毕**（实测停写 2min15s，落在预测区间内；窗口内 nginx 零请求），全文留作"下一次同类窗口"的模板。执行读数与三次中止见 §17.9——其中两次中止是**脚本自身守卫的假阳性**，不是现网判据不过。

| 步 | 动作 | 判据（写进当轮记录） |
|---|---|---|
| 1 | 手工 dump 原生库到 **`/opt/family-tree/backup/`（单数）**，确认头部 `Server version 8.0.46` | sha256 落纸；这是本次唯一回滚副本。**落点必须是单数目录**：`backup/` 不受 `backup.sh` 管辖，历次命名份与 `.sha256` 全在此处（实测含 `family_tree-pre-cutover-20261206-220310.sql{,.gz,.sha256}` / `family_tree-native-verify-20261206_220801.sql.gz` / `family_tree-pre-hostmig-…`）；而 `backups/`（复数）是 cron 落点、末段带 `find … -name 'family_tree_*.sql.gz' -mtime +7 -delete`，**下划线命名**的份满 8 天即被静默删（批次 E 的手工回滚份据此改用连字符名 `family_tree-pre-s17e-*.sql.gz`，不在该 retention glob 射程内）（实测该目录里 `family_tree_native_20261207_11*` 两份就是这种命名，`family_tree_20261130_030001` 因恰好 7.0 天当轮未被删，次日即删） |
| 2 | `k3s kubectl -n prod scale deploy/family-tree-app-<在任槽> --replicas=0` 停写 | 原生库 `family_tree_app` 连接数=0（16.3 判据第 5 条），且**不许**在这一步打生产接口 |
| 3 | 改 `/etc/my.cnf.d/zz-family-tree.cnf` 的 `default-time-zone='+08:00'` → `systemctl restart mysqld` | `SELECT @@global.time_zone, NOW(), UTC_TIMESTAMP()` → `+08:00` / 与宿主 `date` 同分同秒 / 仍 UTC |
| 4 | 跑 17.3 生成的 32 条 `UPDATE` | 影响行数合计与 17.3 行数表一致；抽样 3 张表的 `MAX(create_time)` 落在"停写前 8h+现在"的合理区间 |
| 5 | `k3s kubectl apply -f` 带 `TZ=Asia/Shanghai` 的 manifest，起在任槽，等探针 200 | 容器内 `ZoneId`：以应用日志/`/actuator/info` 或新建一行 `operation_log` 的字面值==宿主 CST 为准，**用例全绿不等于时区生效**，必须看落库字面值 |
| 6 | 页面复验 + 哨兵 + `up{slot="新在任槽"}==1`（§15.5） | 新的写库行、`NOW()`、宿主时钟三者同秒 |

预计停写窗口 **1.5~4min**（16.6 的 104s 是同形态冷启动的先例；本次多一步 mysqld 重启与 32 条 UPDATE）。
**代价必须写明**：翻完之后，任何"回滚到 v102/v103 旧镜像"或"restore 一份切换前的 dump"都会重新引入混合语义（旧 JVM=UTC 写 UTC 字面值进一个 `NOW()` 已是 +08 的库）。所以本批次实际是**单向门**，缓解手段是把 `TZ` 烧进 Dockerfile，让后续镜像自带。

### 17.5 JVM 侧为什么用 `TZ` 而不是 `-Duser.timezone`

**先订正本节原句**：此前写的是"JDK 用的是自带 `lib/tzdb.dat`，**不依赖 distroless 里不存在的 `/usr/share/zoneinfo`**——实测该镜像内无任何 zoneinfo 文件也能生效"。**后半句是未经核实的断言，2026-12-07 实测推翻**：经 `/proc/<java pid>/root` 直读 v103 运行容器的 rootfs，`/usr/share/zoneinfo` **存在**且含 **71** 个条目、`Asia/Shanghai` 是一份 561 字节的真文件（mtime 2025-08-25），`/usr/lib/jvm/temurin21_jre_amd64/lib/tzdb.dat`（102,492 字节）也在——**两套 tz 数据都在**。对照组：宿主 `/etc/localtime` 是指向 `/usr/share/zoneinfo/Asia/Shanghai` 的符号链接、宿主 `/usr/lib/jvm` 是 `java-11-openjdk-…` 与 `jdk-21.0.12+8`，而容器内是 `temurin21_jre_amd64` 且 **`/etc/localtime` 不存在**，故读到的确是容器 rootfs 而非宿主。**这不改变做法，只改变依据**：JVM 落 UTC 的真因是 `TZ` 未设**且** `/etc/localtime` 缺失（两个来源都读不到才回落 UTC），实测该进程环境里 `TZ=[]`、`LANG=C.UTF-8`。

**本地同 major JDK 21（`openjdk 21.0.11`，单文件源码启动）实测 `TZ` 真被读取**，四次读数：

| 注入 | `ZoneId.systemDefault()` | `LocalDateTime.now()` | 结论 |
|---|---|---|---|
| `TZ=Asia/Shanghai` | `Asia/Shanghai` | `2026-12-07T12:06:19` = 宿主墙钟 | 生效 |
| `TZ=America/New_York` | `America/New_York` | `2026-12-06T23:06:20` | 跟着变 ⇒ 不是巧合 |
| `TZ=Etc/UTC` | `Etc/UTC` | `2026-12-07T04:06:20` | **复现现网"早 8 小时"的形态** |
| `-Duser.timezone=Asia/Shanghai` | `Asia/Shanghai` | `2026-12-07T12:06:21` | **同样有效** |

末行是必须写明的一条：**"为什么用 `TZ` 而不是 `-Duser.timezone`"的真实理由不是"另一条不通"**，而是代价不同——实测现网 java 进程 cmdline 为 `java -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -jar app.jar`，与 [`Dockerfile`:55](../../Dockerfile) 的 **exec 形式** `ENTRYPOINT` 逐字一致，而该形式不经 shell、**永远不会展开 `$JAVA_OPTS`**；尽管 `Dockerfile`:49 有 `ENV JAVA_OPTS=…`、`ft-app-env` secret 里也确有 `JAVA_OPTS` 这个键（实测键名清单含它），**它在运行时是一个死变量**（cmdline 里那两个 flag 来自 ENTRYPOINT 字面量，不是来自该键）。⇒ 想走 `-Duser.timezone` 必须改 `ENTRYPOINT` = **重建镜像**才能生效，而 `TZ` 走 manifest env **当场生效**。误以为可以靠改 secret 里的 `JAVA_OPTS` 调 JVM 参数，属"全绿但没生效"的静默失败，故在此留档。

两处注入都已落在仓库批次 0：[`Dockerfile`](../../Dockerfile) 的 `ENV TZ=Asia/Shanghai`（**只对重建后的新镜像生效，v103 镜像里没有**——实测该进程 `TZ=[]` 即反证）+ [`deployment-blue.yaml`](k8s/deployment-blue.yaml) / [`deployment-green.yaml`](k8s/deployment-green.yaml) 的 `TZ` env（两份清单已用 YAML 解析复验：容器 `env` 键名依次为 `SERVER_PORT` / `TZ`，`envFrom` 仍是 `ft-app-env`，`strategy=Recreate`；蓝槽 image `v102-local`/replicas 0、绿槽 `v103-local`/replicas 1。2026-12-07 17:41 CST 前两个 deploy 的 `env` 实测只有 `SERVER_PORT`（`TZ` 未 apply），且 `ft-app-env` 的键名清单里没有 `TZ`，故不存在同名覆盖冲突；**该状态已随 §17.9 的窗口结束**——绿槽 apply、休眠蓝槽 `kubectl patch` 同一 env 并保持 `replicas=0`）。JVM 用 `Asia/Shanghai` 与 MySQL 用 `+08:00` 的不对称是**有意的**：中国大陆自 1991 年后无 DST，本库不存在 1986–1991 年的时间戳，两者等价；而库侧的具名区时区因 tz 表为空会**静默变 NULL**（见 17.2），没有第二条路可走。

### 17.6 一个不默认替你定的点

**57 个历史列到底回不回填。** 两个选项的真实差别：

- **回填（推荐）**：历史行与切换后的新行同口径，页面上"祖先 2025-03-05 14:00 录入"就是当时真实的 CST 时刻。代价：一次不幂等的生产数据 UPDATE（需先 dump），且切换前那份 dump 与旧镜像从此带混合语义（见 17.4 末段）。
- **只往前（不回填）**：零数据改写、随时可回滚。代价：**1678 条操作日志 + 246 个节点 + 211 个成员等全部历史时间戳在页面上永久比真值早 8 小时**，且"标记为我""提案过期"这类按时间比较的功能会带着 8h 偏差继续跑。

按"用户可见数据一致性优先"我默认按**回填**编排，但这属生产数据迁移，**要你在 17.0 批次表上点名才动**。

**定夺结果（2026-12-07，用户点名选择「回填（推荐）」）**：已按回填执行，32 条 UPDATE / 57 列 / 3416 行，回填前后逐表 `COUNT(*)` 全等，"未来时间行" `bad_rows=0`。据此 17.4 末段的单向门正式生效——切换前那两份 dump（`family_tree-pre-cutover-20261206-220310`、`family_tree-pre-s17tz-20261207_173913`）与 v102/v103 旧镜像自此带混合语义，回滚只指向代码版本、不再指向时间语义。取证见 §17.9。

### 17.7 删除 docker：四项当场拦路（都实测过）

「mysql 和 redis 切换之后直接删除 docker」的前提是这四件事先有着落，否则删的是生产能力而不是残余：

| # | 拦路 | 实测证据 | 后果 |
|---|---|---|---|
| 1 | ~~**备份真空**~~ **已解除（2026-12-07 11:57，批次 A）** | 换装前：cron `0 3 * * * /opt/family-tree/backup.sh`（`/var/spool/cron/root` 第 3 行）指向的实例版第 14 行硬编码 `docker exec family-tree-mysql`；`-mtime -3` 窗内 4 份 dump 头部全是 `Server version 8.0.27`。换装后：实例版 sha256 `48f20308ff9ce59b` = 工作树版，默认走 `/root/.my.cnf` + unix socket 直连原生 3306，产出份头部 `8.0.46` 且含现网最新 `operation_log` id=3633（六步取证见 §16.7 末尾） | ~~删 docker 当天，"唯一在跑的自动备份"变成一条必然失败的命令~~ 删 dockerd 后 cron 不再受影响（E-4 实测无 docker 环境仍产出 `tables=35` 原生份）；**但 8.0.27 那批历史份仍是锚点副本，不可当作现网回滚件**——锚点容器已于 15:14 删除、其 datadir 冷副本已于 17:51 回收（见 §17.9.4），此后该形态只剩 dump 归档（`family_tree-pre-s17e-native-*.sql.gz` 与 cron 份） |
| 2 | ~~**监控栈本身就跑在 docker 上**~~ **已解除（2026-12-07 13:22 CST，批次 B）** | 换装前：`family-tree-prometheus`（`prom/prometheus:v2.53.0`，host network，`--web.listen-address=127.0.0.1:9090`，`restart=unless-stopped`）与 `family-tree-grafana`（`grafana/grafana:11.1.0`，`GF_SERVER_HTTP_ADDR=127.0.0.1`，`:3000`）由 `/opt/family-tree/docker-compose.monitoring.yml` 管；`rpm -q grafana prometheus` = not installed、无 `prometheus.service`、无 `ft-monitoring-boot.service`（即拦路确实成立）。换装时沿用同一对 tag，镜像实测与 §15 记载逐字一致、无漂移（批次早期口头提到的 `v2.55.1` / `11.4.0` 是我误记，非文档失真）。换装后：`prometheus.service` / `grafana-server.service` 均 `active`+`enabled`、只绑环回、`ExecMainStartTimestamp` 13:22:29 CST | ~~删 docker 当天，"唯一在跑的自动备份"变成一条必然失败的命令~~（该行属 #1）dockerd 一停即失去监控、§15.5 的 `up{slot}==1` 断言失效——此风险自批次 B 起消除：两个进程已属宿主单元，`docker stop dockerd` 不再带走它们。容器曾作为**已停用的回滚件**保留（`Exited (0)`），**已随批次 E 删除**（`docker-compose.monitoring.yml` 同批改名退役）；监控进程此后只有宿主单元一条路。落点与验收见 §15.1/§15.4 |
| 3 | ~~**发版链在 docker 里**~~ **已解除（2026-12-07 13:35–13:52 CST，批次 C）** | 换装前：§4b/§4c 的 `docker build -t family-tree:vNNN-local .` 以 `FROM family-tree:app-base` 起，`app-base`（192MB）**只在 docker 镜像库**；k3s containerd 有 20 条 `docker.io/library/family-tree:*`（v85…v103）但**没有 app-base**，故 `docker save \| k3s ctr -n k8s.io images import -` 这一步当时确实不能省——该拦路成立。换装后：buildkitd（**v0.13.2**，`2e18d709…`）以 containerd worker 挂 k3s 的 `/run/k3s/containerd/containerd.sock`、命名空间写死 `k8s.io`，`buildctl --output type=image,name=…,unpack=true` 让产物直接就是 CRI 可拉的镜像；`app-base` 已导入 `k8s.io`（实测 1 条）。2026-12-07 13:48:31→13:52:33 用休眠蓝槽跑完一次完整发版演练（构建 120s、产物 305.9 MiB、四项自检全绿、health 200、复原无残留），取证见 §4c | ~~直接删 = 下一次发版做不了~~ **删 dockerd 前复核的两件事（E-1 已逐项落实，见 §16.7 批次 E 闭环记录第 1/3 项）**：① `k3s ctr -n k8s.io images ls -q \| grep app-base` 命中 1（基座副本原先只在 docker 归档里，E 之后就取不出来——**E-1 已先从 containerd 侧导出 `/opt/family-tree/backup/family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，sha256 前缀 `d608fd4f…`）补上这条**）；② 演练证的是链路可用，**尚未用它发过生产版本**，下一次真实发版首个产物要照 §4c 重跑四项自检。**两处原设想已被实测推翻**：(a) 「迁 `nerdctl`+`buildkitd` 且 nerdctl-full 版本必须配 containerd **1.7.27**」——**nerdctl 不需要**（`command -v nerdctl` = absent，链路以 buildctl 直达），buildctl 只与 buildkitd 的 grpc 通信，无客户端版本耦合；(b) 「制品改走本地下载 + `workbench upload`」——C 批实际走的是**从 daocloud 镜像 `k3s ctr images mount` 掏出静态二进制**，与 B 批同路。⚠️ 而 B 批那句「实例出网 **~18KB/s**」本身是按域名分的观测，不可当全局带宽，见 17.8 的订正 |
| 4 | ~~**脚本与 systemd 单元仍调 docker**~~ **已解除（2026-12-07 14:42 CST，批次 D）** | 工作树计数：`ecs-setup.sh` 35、`ops/ft-boot-recover.sh` 17、`ops/ft-firewall-guard.sh` 7（实例版 57）、`ops/ft-preflight.sh` 7、`ops/ft-release-check.sh` 6、`ops/ft-sentinel.sh` 4、`backup.sh` 2；常驻单元 `ft-boot-recover.service`、`ft-firewall-guard.service` | ~~删完这些脚本会在开机自愈链里静默失败——最坏情形是重启后 ZONE_CONFLICT 复发而 `ft-boot-recover` 已看不见数据面~~ 换装后：常驻两个脚本与两个 unit 已改完（`ft-boot-recover.sh` `c2744d9d09237b5a`、两个 unit `162cefde5934136a` / `6b874e2237e24073`），原生判据在前、锚点 best-effort 在后，docker 缺席不再中止。**残余的 docker 引用不再是拦路**：`ops/ft-preflight.sh` 15 处 / `ft-release-check.sh` 9 处 / `ft-sentinel.sh` 4 处 / `backup.sh` 2 处均已套在 `command -v docker` 守卫或 `FT_DB_TARGET=container` 一类的显式锚点分支里（批次 D 后计数，含注释行）；`ecs-setup.sh` 35 处（非注释 31）按判定保持原样（装机脚本，E 之后不得再照它装机）；`ft-firewall-guard.sh` 7 处（与工作树 sha 等值，见 §16.7 该行）第 18 行 docker 缺席即 `exit 0`。✅ **原 ⚠️「`HAVE_DOCKER=0` 分支尚未演练」已随批次 E 闭环**：15:12:35 用「临时藏起 `/usr/bin/docker`」可逆演练一次，15:18:48 卸载后再真跑一次，两次均 `ExecMainStatus=0`；末次运行窗口内两类判据行计数 = **2**（用 `tail -12` 会跨到上一轮运行而得 3，属窗口假象） |

**唯一的好消息（也已实测）**：`k3s.service` 对 docker **0 引用**（`After=` 只有 `network-online.target`），pod 走自己的 `/run/k3s/containerd/containerd.sock`（containerd `v1.7.27-k3s1`），nginx 反代的是 `hostNetwork` 的 `127.0.0.1:809x`。⇒ **删 dockerd 不动在跑的应用，也不动蓝绿回滚锚（v102/v103 镜像都在 containerd 里）**。另外 `/var/lib/docker` 是 **7.0G**（2026-12-07 13:5x `du -sh` 复测；2026-12-06 立案时记 7.7G，两数差属期间 docker 层回收，取新值），且经 fstab 第 20 行 `/data/docker /var/lib/docker none bind 0 0` 落在数据盘 —— 卸载后要一并回收这条 bind 与 `/data/docker`，否则这 7.0G 白占。

批次顺序按影响面升序即 17.0 表的 A → B → C → D → E。**原写"时区批次必须早于 E 里对锚点的删除，因为 dump 一旦要回滚，唯一完整副本只能落在原生库上"——该顺序已于 2026-12-07 被有意偏离**（用户指令是先确认依赖组件完备即直接处理 E，故 E 先于时区批）。偏离的依据不是"该约束可忽略"，而是它的目的已由 E-1 达成：原生份经 restore 逐表行数复算（6 表全等值）、锚点份实测已缺最新 `operation_log` 行、基座与 redis 各有归档副本、锚点 datadir 冷副本当时保留未删（**17:51 CST 已复验后删除，故本窗口之后连这层"当时还有"的余地也不存在**）。**约束仍成立但换了形态**：时区批 §17.4 第 1 步那份"唯一回滚副本"只能在原生库上现 dump 现校验，不存在"退到锚点容器库"这条退路；回填一旦出问题只能按 17.4 末段的单向门口径向前修（详见 §16.7 批次 E 闭环记录第 8 项）。

### 17.8 制品取件：这台实例"能连通"不等于"能下载"（批次 B 实测）

退役批次里每一批都要往实例放新制品（B 是 Prometheus/Grafana 二进制，C 是 `buildkitd`/`buildctl`）。2026-12-07 批次 B 首次真下载时量到：

| 探测 | 结果 |
|---|---|
| `github.com` / `api.github.com` 连通性 | HTTP 200，小响应毫秒级 |
| 实拉 prometheus 2.53.0 linux-amd64 tarball | 前 2MB 用掉约 100s ⇒ **~18KB/s** |
| `dl.grafana.com`（grafana OSS tarball） | 同量级 **~19.4KB/s**（100MB 级制品需约 90 分钟） |
| **`docker.m.daocloud.io`（批次 C 拉 `moby/buildkit:v0.13.2`）** | **1.0 MiB/s**——`k3s ctr images pull` 结尾自报 `elapsed: 85.7s total: 87.1 M (1.0 MiB/s)`，`rc=0`，13:32:50 CST 完成，随后 unpacking 2.577s（日志 `/opt/staging-c/pull.log`，1.1MB） |
| 镜像源 TUNA `github-release/prometheus/prometheus/v2.53.0/…`、`github-release/grafana/oss/release/…` | 两条路径均 **404**（该源的目录结构与此拼接方式不同，不是"镜像慢"） |
| 代理环境变量 | 无 |
| 本机 → 实例 `workbench upload` | 可用（数千 KB/s 级，是这批制品的正确通路） |

> ⚠️ **本表前四行按域名分，不是全局带宽**——"这台实例出网 ~18KB/s"是批次 B 期间的口径外推，批次 C 当场证伪：`docker.m.daocloud.io` 实测 **1.0 MiB/s**，比 github/grafana 快约 **55 倍**。凡后续批次需要制品，先按**目标域名**试一次再决定通路，别拿 18KB/s 直接否掉"实例侧下载"。也正因为这条，批次 C 的 buildkit 二进制**没有**走"本机下载 + `workbench upload`"（那是 B 时的预案），而是实例侧从 daocloud 拉镜像后 `k3s ctr -n k8s.io images mount` 直接掏 `/usr/bin/buildkitd`、`/usr/bin/buildctl`。

因此批次 B 的最终取件方式是 **`docker cp` 自实例上已在跑的官方镜像**，而不是下载。这条路同时解决三件事：零出网、版本与生产在跑值天然一致（不必另做供应链核验）、无需先把 tarball 过一遍 OSS 中转。**核验不能省**：取出后用 `file` 确认 ELF 静态链接、`--version` 确认版本（`prometheus, version 2.53.0` / `Version: 11.1.0`），Grafana 那侧尤其要确认——镜像基于 Alpine，若二进制是动态 musl 就在 glibc 宿主跑不起来，实测它是**静态链接**故可用。

踩到的两个非制品坑，记下来避免重复付费：

1. **`grafana server` 的 homepath**：`GF_PATHS_HOME` 环境变量**不生效**，必须 `--homepath <dir>` 或让 cwd 等于 homepath（镜像靠 `WORKDIR` 侥幸，宿主单元要显式写 `WorkingDirectory=` + `--homepath` + `--config`）。首轮单元因此以 `Could not find config defaults` 反复重启，脚本自带的 `rollback()` 当场把单元卸掉并 `docker start` 回容器，现网未受影响——**每批带自动回退件这条纪律是被验证有效的**。
2. **落点选择要先看相邻权限**：本可把原生配置放 `/opt/family-tree/monitoring/`，但 `namei -l` 显示 `/opt/family-tree` 是 `drwx------ root` 且目录树内含**全库 SQL dump、`data/mysql/*.pem`、照片与日志**（均 0644）。让 `nobody` 能穿越就得把上层降到 `711`，那是把 PII 与私钥降级成"靠文件名保密"。**否决该方案，改落 `/etc/prometheus` + `/etc/grafana`**（`prometheus.ecs.yml` 本来就按这两个绝对路径写规则与 token，零配置改动）。凡后续批次想复用 `/opt/family-tree` 下的目录给低权限进程读，先跑一次 `namei -l`。
3. **`systemd-run` 才是 workbench 里的后台正确形态**：`setsid nohup … &` 仍占着 exec 管道直到 `--timeout`；`systemd-run --unit=x --collect bash /path/x.sh` + `journalctl -u x` 轮询才干净。另 systemd 239 **无** `StandardOutput=journal-plus-file`（写上去直接 `Failed to start transient service unit`，且此时什么都没跑）。

### 17.9 时区批 + 锚点回收 + 重启演练闭环记录（2026-12-07 17:38–17:53 CST，全程实测）

> 17.0 表里"时区"那行的 ✅ 指向本节。凡与本节冲突的旧表述（"`TZ` 尚未 apply""现网仍 `+00:00`""锚点冷副本保留未删"）已在原处就地订正，不留两处口径。
> 取证目录：`/opt/family-tree/backup/s17tz-window-20261207_1739/`（窗口逐步读数）、`s17tz-window-20261207_1738/`（首次被自身守卫拦停那一跑）、`s17b-verify/`（锚点复验）、`s17tz-reboot-baseline.txt`（重启前基线，17:43:27 取）。

#### 17.9.1 时刻线（每行是读数，不是推断）

| 时刻（CST） | 事件 | 读数 / 判据 |
|---|---|---|
| 17:38:53 | 首跑窗口脚本被**自身守卫**拦停 | `ABORT: updates.sql not 57 cols`——**零生产写入**即停。根因：守卫写成 `grep -c 'INTERVAL 8 HOUR'`，`-c` 数的是**行**（32 条 UPDATE＝32 行）而不是**出现次数**（57 列）。改 `grep -o … \| wc -l` 后放行。**教训**：守卫本身也会造假阴性，写生产前先让守卫打给自己看 |
| 17:38:55 | 停写开始 | dump 已落盘（见 17.9.4 末段），绿槽 `scale --replicas=0` |
| 17:39:1x | drop-in `+00:00`→`+08:00` + `systemctl restart mysqld` | `SELECT @@global.time_zone, NOW(), UTC_TIMESTAMP()` → `+08:00` / `17:39:18` / `09:39:18`，`NOW()` 与宿主 `date` 同秒；原件备份 `zz-family-tree.cnf.bak-pre-s17tz`（sha256 前缀 `91b7fec1d5d03480`，1040 字节） |
| 17:39:2x | **第二次中止，位置在停写之后** | anchors 快照 SQL 给 `operation_log` 写了 `update_time` → `ERROR 1054`。该表只有 `create_time`（17.3 列普查可复核）。修 `anchors.sql` 后续跑；站已停写但应用未起，无对外影响 |
| 17:39–17:40 | 回填执行 | 32 条 UPDATE / 57 列 / **3416 行**；逐表 `COUNT(*)` 前后全等；`family_event.event_time` 不在回填集（脚本内 `grep -c event_time` = 0 作硬守卫） |
| 17:40:5x | **第三次中止，且是假阳性、发生在回填之后** | "未来时间行"检查我把**生成器** `gen_future.sql` 直接喂给 `mysql`，它输出的 57 行是 SQL 文本、不是异常行。回填已执行 ⇒ **禁止整脚本重跑**（回填不幂等，重跑＝二次平移成 +16h）；改跑另写的 `s17tz_continue.sh`（**刻意不含任何 UPDATE**）完成 STEP5/6，未来行检查改两段式（先生成、再执行）→ `bad_rows=0` |
| 17:41:10 | 写恢复 | 停写窗口 **17:38:55→17:41:10 ≈ 2min15s**（预测 1.5~4min，16.6 的 104s 是同形态冷启动先例）。窗口内 nginx **零请求**——17:37 那条在缩容之前，故实际对外影响比窗口更短 |
| 17:41–17:43 | JVM `TZ=Asia/Shanghai` 上线 | 绿槽 `apply` 后 `1/1 Ready`；休眠蓝槽 `kubectl patch` 加同一 env 且**保持 `replicas=0`**（回滚锚不动）。distroless 无 `sh`/`/bin/cat`，`kubectl exec` 不可用 ⇒ 从宿主读 `/proc/<java pid>/environ`，实测含 `TZ=Asia/Shanghai`。**注意 selector 真名是 `app=family-tree-green`**，`-l app=family-tree-app-green` 匹配 0 个 |
| 17:42:21 | 第一条切换后真实写库 | `operation_log` id=3638 `create_time=2026-12-07 17:42:21`（宿主 17:43:28 读数）——**落库字面值即 CST**。这正是 17.4 第 5 步"看落库字面值而不是看用例全绿"的兑现 |
| 17:43:45 | 下达整机重启演练 | `systemctl reboot`（基线 17:43:27 已落盘，见 17.9.3） |
| 17:51 | 锚点数据回收 | 见 17.9.4 |
| 17:53:01 | drop-in 与仓库副本按字节对齐 | 见 17.9.5 |

#### 17.9.2 三类时间列分开证——这才是"没有双重平移"的证据

| 列类型 | 样本 | 翻转前 | 翻转后 | 解读 |
|---|---|---|---|---|
| `datetime`（回填集内） | `operation_log` id=3637 `create_time` | `07:18:50` | `15:18:50` | +8h 来自 UPDATE |
| `datetime` | `family_node` 抽样 `update_time` | `08:15:45` | `16:15:45` | 同上 |
| `timestamp`（**不 UPDATE**） | `family_offering` | `13:27:57` | `21:27:57` | 存的是 UTC 瞬间，翻 `time_zone` 后显示自动 +8h。**没被 UPDATE 也 +8h＝纯显示效应**；若被误更新会显示 +16h，实测没有 |
| `timestamp` | `family_message_like` / `flyway_schema_history.installed_on` | `03:22:33` / `13:47:36` | `11:22:33` / `21:47:36` | 同上 |
| `date`（6 个，回填集外） | 祖先生卒日抽样 | `2018-02-24` / `2020-06-15` / `1988-10-18` | 逐字不变 | 无时区语义 |

其余同轮判据：`UNIX_TIMESTAMP(NOW())-UNIX_TIMESTAMP(UTC_TIMESTAMP())=28800`；哨兵 `rc=0`；`up{slot="green"}=1` / `blue=0`；抽样 3 表 `MAX(create_time)` 落在"停写前"合理区间；`bad_rows=0`。

**17.2 那条口径同时得证**：具名区时区在本机不可用（`mysql.time_zone*` 表为空，`CONVERT_TZ(...,'UTC','Asia/Shanghai')` 静默返回 NULL），所以库侧只能走固定偏移 `+08:00`，JVM 侧走 `TZ=Asia/Shanghai`——两侧不对称是**有意的**（中国大陆 1991 年后无 DST，本库不存在 1986–1991 年的时间戳）。

#### 17.9.3 整机重启演练：自愈链在真实冷启动下成立

| 项 | 基线（17:43:27） | 重启后（实测） |
|---|---|---|
| 可用性 | uptime `1w20h53m` | 17:45:55 回线，`up 1 minute`；`8092` 首次 200 在 **17:46:31**，自 boot 约 1m50s |
| 宿主单元 | 九个在跑 | `mysqld redis k3s nginx buildkitd prometheus grafana-server firewalld` 全 `active`。⚠️ 单元名是 **`buildkitd.service`**（不是 `buildkit`），照 `buildkit` 查会得 `inactive` 的假警报 |
| 自愈单元 | — | `ft-boot-recover.service`：17:44:44 起、17:46:35 结束，`ExecMainStatus=0`，`active (exited)`；日志末两行 `应用槽 8092 health=200` / `=== ft-boot-recover 结束，返回码 0 ===`。**这是"无 docker 分支"在真实重启下的第二次运行**（第一次是 15:18:48 卸载后），亦即批次 D 遗留 ①「`HAVE_DOCKER=0` 分支待首跑演练」就此关闭 |
| pod | green 1/1 | 同名 pod `1/1 Running`，`RESTARTS 1`。⚠️ `AGE` 仍从 17:39 起算（6m22s 而 uptime 才 1 分钟）——**pod 对象在 etcd 里没重建，是 kubelet 重启了容器**；据此别把 AGE 当"重启后新建" |
| 时区持久性 | `+08:00` | `@@global.time_zone` 仍 `+08:00`、`NOW()` 与宿主同秒（`17:46:47`）⇒ **drop-in 持久，不是 `SET GLOBAL`** |
| 数据 | oplog 1687 行 / MAX(id)=3638 / MAX(create_time)=17:42:21 / `family_node` 246 / Flyway success=1 顶版 47 | 六项读数一字未动 |
| redis | `dbsize=3`、`spring:session:*`=0 | `dbsize=2`（自然过期）、`spring:session:*`=1（本轮探测自身产生） |
| 监控 | `up{green}=1`、`blue=0` | 同值（prometheus 是宿主单元，重启后自动回来） |
| 入口 | nginx 80/443 反代 200 | `http://127.0.0.1/…`=200、`https://127.0.0.1/…`=200；`/etc/nginx/conf.d/family-tree.conf` 三份 `proxy_pass http://127.0.0.1:8092` 未被重启改动（**2026-12-10 注**：该「三份」只覆盖 80 块，是本演练当刻的历史读数；2026-12-10 批 2 后现值口径为**仅 443 块的 3 处**指向在任槽，80 块已无 `proxy_pass`（改前才是两块共 6 处），取证与复验命令见 §10 的 `/etc/nginx/conf.d/family-tree.conf` 行，不得把本行当现值引用） |
| 挂载 | — | `findmnt -T /opt/family-tree/data/photos` → `/dev/vdb1[/family-tree/data]`；fstab 四条业务 bind（第 16~19 行 `logs/data/backup/backups`）**逐行都带 `nofail`**；docker 依旧缺席 |

**顺带订正一条我自己在批次 E 叙述里带出的错误模型**：曾按"prod 命名空间有 Service、切流是 `kubectl patch svc` 改 selector"描述本实例。实测 **`prod` ns 一个 Service 都没有**（`kubectl get svc -A` 只有 `default/kubernetes` 与 kube-system 两个），两个 deploy 都是 `hostNetwork: true` + containerPort 8091/8092，流量入口是 nginx 里的**字面端口号**。⇒ §11.2 第 5 步（备份 conf → `sed` 换端口 → `nginx -t && reload`）才是本机唯一切流路径，DD 那套 svc selector 心智模型在这里不适用。

#### 17.9.4 锚点回收：先复验再删（用户口径"先 dump 复验再删"）

复验方法刻意**不碰生产实例**：把退役 datadir `cp -a` 到 `/tmp/s17b-dd`，用 `mysqld --no-defaults --skip-networking --skip-grant-tables --user=root --datadir=/tmp/s17b-dd --socket=/tmp/s17b.sock` 起一次性临时实例（`--no-defaults` 防继承生产 drop-in，`--skip-networking` 只留 unix socket，副本内 root 仍需 compose 时代口令——**口令不进命令行也不落日志**，故用 skip-grant 而非明文），再把锚点 dump 恢复进该实例的 `anchor_reload` 库逐表 `COUNT(*)` 对照。脚本：`/tmp/s17b_verify.sh`（start/check/probe/stop）、`/tmp/s17b_cmp.sh`。

| # | 复验项 | 实测结论 |
|---|---|---|
| 1 | dump 完整性 | `sha256sum -c` = OK、`gunzip -t` = OK；`CREATE TABLE` 35 条、`USE`/`CREATE DATABASE` **0** 条（故可导入任意库名）；对象类型扫描 `VIEW/TRIGGER/PROCEDURE/FUNCTION/EVENT` 全 0，生产库同样全 0 ⇒ 该 dump 没有漏掉任何对象类别（mysqldump 默认不带 `--routines`，此处因两侧本就是 0 而无影响） |
| 2 | 退役 datadir ↔ 锚点 dump | 表名集合**双向等集**（35/35，差集均为空），35 张表逐表 `COUNT(*)` **全等**，`mismatch=0` |
| 3 | 反证（注入法） | `probe` 从 `anchor_reload.account` 删 3 行，比对器立刻输出 `MISMATCH:account datadir=204 dump=201` ⇒ 第 2 条的"0 mismatch"**不是恒真** |
| 4 | 文件系统多出 11 个 `.ibd` | 全是 `fts_0000000000000459_*`（`index_1..6` / `config` / `deleted` / `being_deleted` / `*_cache`）——InnoDB **全文索引辅助表**，非用户数据；无 `#sql-*` 中间残留；DD 有而文件系统无 = 0 |
| 5 | 锚点 ↔ 原生（live）dump | 表集合等集（35/35），总行 3518 vs **3526**，**锚点行数反超原生的表 = 0**，唯一差异 `operation_log` anchor=1677 / native=1685（迁移后新增）。⇒ 锚点内容已被**保留的那份 native dump** 完全覆盖 |
| 6 | 退役 redis 目录 | 不逐字节等于 `backup/redis-20261207_151044/`（其 `dump.rdb` 799B vs 备份 93B，另含 2,378,441 字节的 `appendonly.aof.2.incr.aof`），故先整体归档 `backup/s17b-verify/redis-retired-s17tz-20261207.tar.gz`（**112,598B，sha256 `031e87909b568945eaed00f8200d574b3b78f3bcd95108c594b761535bfda56e`**）再删 |
| 7 | 现役路径复核（删前最后一眼） | `@@datadir=/data/mysql-native`（port 3306）、`redis dir=/data/redis-native`、`systemd` 单元无一处引用 `/opt/family-tree/data/mysql`、k8s 唯一挂载是 `/opt/family-tree/data/photos` |

**已删**：`/opt/family-tree/data/mysql.retired-s17tz-20261207_174303`（204M）、`/opt/family-tree/data/redis.retired-s17tz-20261207_174303`（2.3M）、`backup/family_tree-pre-s17e-anchor-20261207_151155.sql.gz{,.sha256}`。`df /data` **9.8G → 9.6G**；`/opt/family-tree/data` 现只剩 `photos`。
**保留**：`family_tree-pre-s17e-native-*.sql.gz{,.sha256}`（sha 校验 OK）、`family-tree-app-base-20261125.tar.gz` 与 `family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，sha 前缀 `d608fd4f…`）、`redis-20261207_151044/{appendonly.aof,dump.rdb}`、两份 `s17tz-window-*` 取证目录、`s17b-verify/`（含 `VERDICT.md`、逐表行数表 `n_vs.txt`）。删除后复测 `8092=200`、pod `1/1`。

窗口自身的回滚副本（**不是**上面删掉的那份）：`backup/s17tz-window-20261207_1739/family_tree-pre-s17tz-20261207_173913.sql.gz`，**79,240B，sha256 `cf661c965fdd6b372c38603bcd7782d0f17e95ac415ca35258a8734de90af6f8`**，头部 `Server version 8.0.46`、`tables=35`。它带的是**翻转前**的 UTC 字面值，按 17.4 末段属"混合语义"件，只在"确认回填本身错了"时使用。

#### 17.9.5 drop-in 与仓库副本对齐

窗口内第一次改动只 sed 了取值行，于是现网那份文件的**注释还在说"显式钉 UTC"**、与取值自相矛盾。17:53:01 用仓库副本 [`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf) 整体覆盖两侧对齐：覆盖前后**生效指令 10 行的 md5 同为 `c9a644ddfee12dbafed267c597c97573`**（故不需重启，`mysqld` 仍 `active`、`@@global.time_zone` 仍 `+08:00`），两侧 sha256 同为 `2d4ee642d55a7fdc735c86ebe74fb4bc37360405f0eeec466e435beba18d8f80`（1994 字节，`mysql:mysql` 0644）。

该等值只维持到 18:07:50 CST：头注里那句 `17:5x 起再以本副本整体覆盖` 属占位而非实测时刻，按本批「台账时刻必须实测」口径改正为 `17:53:01` 后，仓库副本与现网再次**只按注释**分叉，遂以同一程序二次覆盖对齐——现网 = 副本 = **`24ae8244dd6241c3dbf0e1823da2d9b464871f929a8de4716dba19fab0425b7a`**（1997 字节/26 行），非注释 10 行 md5 仍为 `c9a644ddfee12dbafed267c597c97573`（未重启，`mysqld` `active`、`@@global.time_zone` 仍 `+08:00`、`NOW()` 与宿主同秒＝18:07:53）；17:53 那份（1994B）备份为 `backup/s17tz-window-20261207_1739/zz-family-tree.cnf.bak-pre-s17tz-comment2-20261207_180750`。§10 落位表与 16.5 的 hash 记录以 **`24ae8244…`** 为准。

#### 17.9.6 本批的方法教训

1. **"我自己写的实测"仍然是假的最常见来源**：本批三次中止里两次是脚本自身缺陷（`grep -c` 数行 vs 数次、把生成器的输出当成品执行），零条是现网判据不过。守卫与检查语句要和被检对象**同一次**验证，否则它会替你制造假事故或假平安。
2. **不幂等的生产改写一旦中途假失败，唯一正确的动作是"换一个不含写操作的续跑脚本"**，而不是重跑整脚本——回填若重跑就是 +16h，且这个错误在页面上表现为"时间又对了/又错了"级别、极易被当成噪声放过。
3. **删目录前先读挂载真相**：`data/mysql` 死、`data/photos` 活，同处一个父目录。批次 E 的叙述把整目录判成"非现网数据"，如果照它执行 `rm -rf /opt/family-tree/data`，用户照片当场消失。**任何"这只是锚点/冷副本"的断言都要回查 hostPath 与 `findmnt`**（该订正已写进 16.7 批次 E 第 3 项）。
4. **不可逆删除的复验要能证伪**：临时实例 + 注入 3 行让比对器变红，比"两边行数都是 35 张表"强得多。这条同样适用于门禁类断言（见 AGENTS.md 的 G17 探针反证）。
