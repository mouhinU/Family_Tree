# ECS 发版 SOP（阿里云单机形态）

> 适用范围：阿里云 ECS `i-uf62f6628at8ehgwonbg`（cn-shanghai，`8.153.176.50`）。**2026-11-24 起有两个部署面**：应用层在单机 k3s 蓝绿双槽（蓝 :8091 / 绿 :8092，见 §11），数据面自 **2026-12-06 22:03 CST 起是宿主原生 mysqld（`127.0.0.1:3306`）与 redis（`127.0.0.1:6379`）**（现网真源，见 §16）；compose 栈（`/opt/family-tree/`）的 MySQL(:3308)/Redis(:6381) 已降级为**冻结回滚锚**，不再承接应用写入。发版第 1~5 步（预检/备份/迁移判断）两个面共用，第 6 步起分岔。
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

**备份的目标库必须看清**（2026-12-06 起，见 §16）：仓库版 [`backup.sh`](backup.sh) 的默认目标已改为宿主原生实例（`FT_BACKUP_TARGET=native`，走 unix socket + `/root/.my.cnf`，产出 `family_tree_native_<TS>.sql.gz`），要复核冻结锚点才显式 `FT_BACKUP_TARGET=container`。**实例上装的那份已于 2026-12-07 11:57:37 CST 换装为上述仓库版**（换装前的容器版留存在实例 `/root/backup.sh.pre-native-20261207`，hash `2205a02bf3ef00cf`）。在此之前的 8 天里，cron 每天 03:00 产出的其实是**锚点的旧副本**，`backups/` 目录看着「备份正常」但内容停在 2026-12-06 22:03（取证与换装过程见 §16.7，批次归属见 §17.0 批次 A）。~~⚠️ **换装的是当时尚未 commit 的工作树版**：实例 hash `48f20308ff9ce59b` 等于工作树而不等于 `HEAD`（`d03c77bd8ca9e5f3`），故在该文件提交之前，任何"照 `HEAD` 重装 `ecs-setup.sh`"的动作会把 cron 打回容器版而无人报错。~~ **该隐患已随 2026-12-07 本批提交消除**：`HEAD` 的 `backup.sh` 现为 `48f20308ff9ce59b`，与实例等值（提交前的 `HEAD` 是容器版 `d03c77bd8ca9e5f3`，两侧对照见 §16.7）。两级判据（弱→强）：

```bash
ls -l /opt/family-tree/backups/                      # 弱：文件名前缀 family_tree_native_ / family_tree_container_ / 裸 family_tree_
for f in /opt/family-tree/backups/family_tree_*.sql.gz; do printf '%s ' "$(basename "$f")"; zcat "$f" | grep -m1 '^-- Server version'; done
```

**文件名前缀可被手工改名伪造，`-- Server version` 是 mysqldump 自己写进头注释的**：锚点容器镜像 `mysql:8.0` 实际跑 **8.0.27**，宿主原生是 **8.0.46**，两者必然不同，故该值是判断"这份备份来自主库还是锚点"的唯一硬判据（现窗内 `20261204_030001`/`20261205_030002`/`20261206_030002`/手工 `20261206_204650` 四份全为 `8.0.27`，见 16.7）。

备份文件必须在实例上**验证可读**再往下走（gzip 截断是哑巴失败）：

```bash
gz=$(ls -t /opt/family-tree/backups/family_tree_native_*.sql.gz | head -1); gzip -t "$gz" && echo GZ_OK
zcat "$gz" | grep -c "CREATE TABLE"        # 期望 = 表数（现网 35：34 业务表 + flyway_schema_history，见 §16）
zcat "$gz" | grep -m1 "INSERT INTO \`family\`" | cut -c1-120   # 中文没乱码
```

## 3. 容器网络自检（2026-11-22 事故的固定前置步骤）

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

1. **它按形态自适应**。compose app 在任时 `nsenter` 进 app 容器 netns 量（在宿主上另起临时容器属于另一个网络，ARP 都不通，量出来是假阳性），地址按容器名现查；compose app 退役后走 k3s 分支——pod 是 `hostNetwork`，它的 netns 就是宿主，所以直接量宿主发布端口。**2026-12-06 数据面切宿主原生后默认量 mysql `127.0.0.1:3306` / redis `127.0.0.1:6379`**（现网真源，见 §16），compose 的 3308/6381 是冻结回滚锚——**量它必定「通」却证明不了应用连得上**，要复核锚点本身时显式 `MYSQL_HOST_PORT=3308 REDIS_HOST_PORT=6381`。应用端口从 nginx 反代现取，**不写死槽位**（蓝绿在任会随发版交替）。第一版输出会打印 `mode=compose|k3s base=...`，判读前先确认这行是不是当前拓扑。
2. **旧版有两个「假通过」**，已修：容器已停时 `docker inspect -f {{.State.Pid}}` 返回 **0**，`nsenter -t 0 -n` 等于在宿主跑探针，compose 网络被拦也照样报 OK（现在按 `State.Running` 判形态，compose 模式要求 PID 非 0）；连接被拒时 curl 立刻返回且 `http_code` 为空/000，旧脚本只量耗时，于是把「根本没连上」判成「0s 返回，OK」（现在必须同时拿到非 000 的 HTTP 码）。

> 反面教材：k3s 接管当天，这份旧哨兵在**健康的生产上**报 3 行 FAIL、`rc=1`——不是应用坏了，是闸门本身过时了。**闸门红先判闸门，别直接回滚**（用 `/opt/family-tree/ft-sentinel.sh.bak-20261124` 这类备份件对照，或手工 curl 复核）。旧版在 `/opt` 一直用到 2026-11-24，之后仓库 = 实例 = 同一份自适应脚本。

## 4. 本机构建 → 上传 → 导入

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


### 4c. 本机 Docker 起不来时：直接在实例侧换 jar 层（2026-11-25 发 v82 用的就是这条）

本机 Docker 守护进程没跑（这台 Mac 上 Docker Desktop 未启动，`docker info` 直接失败）时，第 4 节「build → save 177MB → upload → load」整条链断掉。实例上本来就有基座镜像（在任版本），只传 jar 反而更省：

```bash
# 本机：测试必须先跑过（Dockerfile 侧不跑测试），再打 fat jar
./mvnw -B test && ./mvnw -B -o -DskipTests package
mkdir -p /tmp/ft-build && cp family-tree-web/target/family-tree-web-*.jar /tmp/ft-build/app.jar
shasum -a 256 /tmp/ft-build/app.jar
workbench upload /tmp/ft-build/app.jar /root/ft-build/ --instance-id <i-xxx> --region cn-shanghai -f   # 131.5MB，比 tar.gz 少 45MB，约 1 分钟

# 实例：dash 单行；先确认 sha 与本机逐字相同再 build
workbench exec -i <i-xxx> -r cn-shanghai --timeout 600 -c 'cd /root/ft-build && sha256sum app.jar && printf "FROM family-tree:app-base\nCOPY app.jar /app/app.jar\n" > Dockerfile && docker build -t family-tree:vNNN-local . 2>&1 | tail -4'
```

§4b 的三条自检照旧（Config 逐字对照、`docker history` 层数 = 上一版 + 1、`docker create` + `docker cp` 把镜像里的 jar 掏出来比 sha），另加两条实例侧专属：

- **基座 = `family-tree:app-base`（2026-11-25 建成，发版不再链式继承）**。此前 §4c 只能 `FROM 上一版` 链式（v81→v82→v83，每版 +138MB 且互相依赖 prune）。现按 §4b 路线三从链底 `v81-local` 重做了无 jar 单层基座：`docker create + export + tar --delete app/app.jar + import --change`（ENTRYPOINT/ENV×5/WORKDIR/EXPOSE 逐字照抄 v81 Config），**192MB 单层**（`1b81a990d958`）。验证：基座导出清单 0 条 `app/app.jar`；`FROM app-base + COPY v83 jar` = `v83-basecheck` **330MB**、镜像内 jar sha 与在任 v83 逐字一致；该验证镜像 8099 旁路实跑全绿（health UP、config 三开关、`?v=20261125a`，阅后即焚）。**自 v84 起每版体积恒定 ~330MB**，且新镜像只依赖 app-base——v81~v83 链镜像不再被发版链绑定（prune 仍属破坏性操作需点名）。**实测基线（2026-11-25 v84/v85/v86 三轮连发，见 §9 末行）**：build 0~3s（同 jar 层复用）、`save|ctr import` 12~14s、rollout ~86s、切流+验收每轮 ~2 分钟。基座防误删：`docker save | gzip` 已落 `/opt/family-tree/backup/family-tree-app-base-20261125.tar.gz`（63MB，`gzip -t` 过，sha256 `7419cdca…`；⚠仍在同盘，异机副本挂 §11.4）。重建配方细节见 `/root/ft-build/ft-make-base.sh`（已随基座完成而使命结束，留档可参考）。
- 构建完**必须**补 `docker save family-tree:vNNN-local | k3s ctr -n k8s.io images import -`：k3s 不读 docker 的镜像库（`imagePullPolicy: Never`，漏导就 `ImageNeverPull`）。导完用 `k3s ctr -n k8s.io images list | grep family-tree` 复确认（会顺带打 CRI `v1alpha2` deprecation warning，无害）。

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

> 要复核**冻结锚点**里那份旧库（回滚对照用），显式走容器：`docker exec family-tree-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N --default-character-set=utf8mb4 -e "…"'`。两侧表数都应是 35（34 业务表 + `flyway_schema_history`），但锚点里的行数据自 22:03 起不再增长——**用表数判「连上了哪个库」是无效的，判据是 `SELECT @@datadir` = `/data/mysql-native/` 或 `information_schema.processlist` 里应用账号的来源**（取证口径见 §16）。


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

> 本节是 **compose 应用面**的回滚路线（2026-11-24 起应用面在 k3s，见 §11.3）。它仍然管用的是因为 `.env` + `ecs-setup.sh app` 这条链没拆——但要注意实例上当前发版链保留的 docker 镜像为 `app-base`（发版基座）、`v102-local`（蓝槽在任）、`v101-local`（上一版，containerd 侧仍可唤回作回滚锚）、`v100b-local`、`v99-local` 及更早的 `v98/v97/…/v88/v85/v86/v81-local`（仅因 Exited 容器 `family-tree-app` 的父镜像而保留）。被取代且缺 405 修复的 `v100-local` 已于 2026-12-01 经点名授权删除（docker 与 containerd 双侧，jar 归档见 [`RELEASE-LOG.md`](RELEASE-LOG.md)）。历史镜像不假定齐全，回滚前先按 [`RELEASE-LOG.md`](RELEASE-LOG.md) 与 §9 核对；回滚到 v81 之前得先用归档 jar（`backup/jars-pre-prune-20261124|20261126`、`jars-pre-retire-20261124`、`backup/jars-pre-prune-20261201`）走 §4c `FROM app-base` 重建镜像。

改回 `FT_IMAGE` 再 `./ecs-setup.sh app` 就行——**但第 5 步做过 `repair` 的话，旧镜像对不上被改写后的历史表，回滚同样是「起不来」**。所以：

- 回滚到 repair 之前的版本 = 再跑一次 `repair`，用的是**旧那份迁移目录**（`migrations/mysql` 得留一份旧版本的 tar，或从旧镜像里 `jar xf` 掏）。这也是第 4 步坚持「tar 与镜像同一份代码」的原因。
- 真正干净的回滚锚点是第 2 步的 dump：`restore.sh mysql <备份文件>` 会覆盖现有数据，属生产写入，需点名。
- 窗口期别 `docker rm -f` 正在启动的 app 容器：迁移中途 kill 会在 `flyway_schema_history` 留 `success=0`，下次启动报 `Detected failed migration to version N`，还得再 repair。

## 9. 发版记录

> **发布登记硬要求（2026-11-27 起）**：每次发版必须在独立台账 [`RELEASE-LOG.md`](RELEASE-LOG.md) 新增一条倒序记录，在首部明确写出 **发布时间（CST 与 UTC）** 和 **发布内容（用户可读的功能/修复摘要）**；时间以实际切流完成时刻为准，不能只写日期。代码 commit、镜像/jar 摘要、备份、验收结果、在任槽位与回滚锚也必须记录。本 §9 保留 2026-11-27 前的历史记录，v89 起以独立台账为准。

| 日期 | 镜像 | 代码 | repair | 备注 |
|---|---|---|---|---|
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
| 2026-11-25 | `v84/v85/v86-local`（基座路线三轮连发演练，同 jar=在任 v83 `7e4667b8…`，无新代码） | 用户口令"处理完成之后连续给我部署ecs 3次 验证基座的问题"。**§4c 新路线 `FROM family-tree:app-base` 首三次实战**：R1 v84→绿槽 8092（22:28 切流）、R2 v85→蓝槽 8091（22:30）、R3 v86→绿槽 8092（22:31 末切）。每轮实测：build 0~3s（COPY 层命中缓存，三 tag 同镜像 ID `2fb7760bc751`）、`docker save \| k3s ctr import` 12~14s、apply→rollout ~86s、旁路验收四项（health UP/config 三开关/`?v=20261125a`/读数 29-10-171-40）全绿、nginx 6 处 sed+reload 零中断（conf 备份 `.bak.pre-r1/r2/r3-<ts>` 三份）、切流后线程名逐轮易主（14:27→`http-nio-8092`、14:30→`8091`、14:31→`8092`）、哨兵每轮 4×OK rc=0、公网三轮持续 200。体积恒定实证：三镜像均 **330MB**（=基座 192 + jar 层 138，不再 +138/版递增）；同 jar 时层复用，docker/containerd 侧三 tag 零增量。演练窗口 error 日志无新增（14 时段仅 2 条 `favicon.ico` No-static=在任 v83 窗口 #203 噪音，早于 R1） | 否（同 jar，flyway 顶 40 不变） | 终态：**绿槽 8092 `v86-local` 在任 | 蓝槽 `v85-local` scale 0 休眠锚 | `v84-local` 次级**（三者同镜像同 sha，回滚任一切换皆等价）；链式旧镜像 v81/v82/v83 保留未动（prune 仍需点名）；磁盘 20G/53%（较演练前 +1G=基座备份 63MB+jar 上传件 131MB+containerd 清单等，镜像层复用未涨）；内存 avail ~2.0G；compose mysql/redis Up 3d 未受影响。仓库清单 `deploy/ecs/k8s/deployment-{blue,green}.yaml` image tag 已同步（blue=v85/green=v86） |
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
- `ft-sentinel.sh` 四行全 OK、`rc=0`（mysql/redis TCP 通、health 200、假凭据登录 2s 返回）；`http://8.153.176.50/` 200、`/login.html` 200、实例内 443 自测 200
- 日志文件里 15:55 之后 ERROR = 0；redis `dbsize=1`（只有哨兵留下的 `login:attempt:__sentinel__`，说明事故期间 + TTL 30m 后旧会话本就已过期，不是这次重启弄丢的）
- 应用日志时间戳是 **UTC**（`07:59:56` = CST 15:59:56），比对停机窗口时别按本地时间读
- **日志只在宿主文件里，两个面的「容器日志」都不能当验收**：profile 仍是 `mysql` → logback 只挂文件 appender（`ecs` profile 才挂 CONSOLE）。compose 形态 `docker logs family-tree-app` 是空的；**k3s 形态更坏——`k3s kubectl logs` 不是空而是有内容**（Spring 启动横幅 + 一条 logback 内部 WARN），看着像有日志，实则运行期一条业务日志都不在里面，`grep -c " ERROR "` 恒为 0 = 假绿。验收口径统一为读文件：`/opt/family-tree/logs/family-tree.log`（全级别）与 `family-tree-error.log`（仅 ERROR），按日切成 `*.YYYY-MM-DD.log`；蓝绿两槽共用同一 hostPath（清单 `volumeMounts: logs=/app/logs` ↔ `hostPath: /opt/family-tree/logs`），谁在任谁写，线程名 `http-nio-809x-exec-*` 可反查是哪个槽。

> 脏工作区构建出来的镜像**不可从任何 commit 复现**。要么发版前先 commit，要么在第 4 步把 `git status --porcelain` 一并存档；本表只记事实，不代表认可长期跳版本发布。

## 10. 实例上这些东西的来历

| 路径 | 作用 |
|---|---|
| `/opt/family-tree/ft-sentinel.sh` | 第 3/6/7 步的验收脚本 |
| `/opt/family-tree/ft-sidecar-accept.sh` | 空闲槽切流前的旁路验收电池（**22 项 OK 断言**，参数为槽口 8091/8092；2026-12-06 复测 `grep -cE '^ *check_'` = 19 个 `check_status` + 3 个 `check_method`），源头见下表 `ops/ft-sidecar-accept.sh` |
| `/usr/local/sbin/ft-firewall-guard.sh` | 网桥 → trusted 的幂等重绑 |
| `/etc/systemd/system/ft-firewall-guard.{service,timer}` | 开机 60s + 每 5min 兜底（面板重启 firewalld 会自己长回来） |
| `/etc/systemd/system/ft-boot-recover.service` | 开机自愈：补数据盘 bind → 清陈旧 trusted 绑定 → 拉起数据面 → 确认在任应用槽 health（见 §12、§13）。⚠️ **实例上装的那份仍是 compose 版**（拉 compose mysql/redis），仓库版已随数据面迁移改为「守原生 datadir → 起宿主 `mysqld`/`redis` → 尽力带锚点」的四级形态；换装需点名授权，台账见 §16.1/§16.7 |
| `/usr/local/sbin/ft-boot-recover.sh` | 上面那个 unit 的执行体，日志 `/opt/family-tree/logs/ft-boot-recover.log`，可手动重跑（幂等）——⚠️ 该 unit 是 `Type=oneshot`+`RemainAfterExit`，`systemctl start` 是静默 no-op，须用 `restart` 并读 `ExecMainStatus`（见 §12.3） |
| `/etc/firewalld/zones/trusted.xml` | `--permanent` 落盘的网桥名。**2026-11-28 实测它才是重启不自恢的根因**（陈旧名撞上同名新网桥 → ZONE_CONFLICT），现由 `ft-boot-recover.sh` 每次开机剪掉指向已死网络的条目 |
| `/opt/family-tree/RELEASE-SOP.md` | 本文件的实例侧副本（systemd unit 的 `Docs:` 指这儿）；仓库改了要重传 |
| `/opt/family-tree/RELEASE-LOG.md` | 2026-11-27 起的独立发版台账；每次发版追加记录并重传 |

脚本的**源头在仓库** [`ops/`](ops)（改完重传实例，别只在 `/tmp` 里留一份）：

| 仓库文件 | 实例落位 | 用途 |
|---|---|---|
| `ops/ft-preflight.sh` | `/tmp/`（一次性） | 第 1 步只读预检 |
| `ops/ft-release-check.sh` | `/tmp/` | 发版过程中的状态复查（容器/镜像、Flyway 读数、业务基线、`is_widowed`、80/443 健康、日志尾部） |
| `ops/ft-firewall-guard.sh` | `/usr/local/sbin/` | 网桥自愈 |
| `ops/ft-firewall-guard.{service,timer}` | `/etc/systemd/system/` | guard 的开机/定时触发 |
| `ops/ft-sentinel.sh` | `/opt/family-tree/` | 验收哨兵（2026-11-24 重写为形态自适应，入库 `681d974`；实例上旧 compose-only 版留 `/opt/family-tree/ft-sentinel.sh.bak-20261124`，`md5 10d5ab9a…`，重装后实例 md5 = 仓库 `e9d7c6f2…`） |
| `ops/ft-v7-checksum-fix.sh` | `/tmp/` | 第 5 节的 SQL 兜底（带旧值守卫，只对 V7 这一行） |
| `ops/ft-boot-recover.sh` | `/usr/local/sbin/`（755） | 开机/手动自愈执行体（见 §12、§13），2026-11-28 20:29 重传（加数据盘 bind 守卫 + 槽位自适应），sha256 前缀 `4a35c8d1744666a3`；上一版 `c841381a19d134c0` 留 `/usr/local/sbin/ft-boot-recover.sh.bak.pre-datadisk`。**实例仍是这一版**：仓库自 2026-12-06 起为守原生 datadir 的 `9322c600e9b2118b`，未换装（§16.7 / §17 批次 D） |
| `mysql/family-tree-native.cnf` | `/etc/my.cnf.d/zz-family-tree.cnf` | 宿主原生 `mysqld` 的 drop-in（datadir / 仅环回 / collation / `default-time-zone` / 认证插件 / `performance_schema`）。**副本与现网不同值**：副本 `default-time-zone='+08:00'` 是 §17 目标值，现网仍 `'+00:00'`（实测 sha256 前缀 `91b7fec1d5d03480`、19 行）——**apply 前必读 §17.4 窗口顺序**，现网全文见 §16.5 |
| `ops/ft-boot-recover.service` | `/etc/systemd/system/` + `enable`（进 `multi-user.target.wants`） | 上面脚本的开机触发，`Type=oneshot`+`RemainAfterExit`，`TimeoutStartSec=1800` |
| `ops/ft-sidecar-accept.sh` | `/opt/family-tree/ft-sidecar-accept.sh`（755） | 空闲槽切流前的旁路验收电池：health/公开开关/静态页与 `?v=` 资产/匿名 401/405/403/指标不泄露/登录失败语义/匿名写不进闸门，**22 项 OK 断言**，末行 `FT_SIDECAR_ACCEPTANCE_OK port=`。2026-11-30 发 v100 时由 `/tmp/ft-v100-sidecar.sh` 转正入库。**每次发版必须就地改两处**：静态资产的 `?v=` 缓存版本号与探针用户名（形如 `__vNNN_sidecar_missing__`），否则会把上一版的资产当成新版；HTTP 语义断言随本版错误映射变化同步调整（v100 起登录失败 = HTTP 400/429、`/actuator/prometheus` 匿名 = 403）。两处并非都要动——v101 是纯 Java 侧热修、静态资源未变，故只把探针用户名改成 `__v101_sidecar_missing__`，`?v=` 断言保持 `20261130a`。v102 补写锁自愈断言：portal/family-setup 不加载 `api.js`，靠 `core.js` 的 `FT.retryAfterLock`，故逐页 grep 各脚本 `?v=` 与 `retryAfterLock`，并断言匿名 `POST /api/auth/login` 既不 409 也不带 `X-Session-Lock-Remaining`；当前口径 `?v=20261201a`、探针 `__v102_sidecar_missing__`、仓库 SHA256 `0ca26693c46ff86d55d5dc53151a6883a30b6df57a6dc1f27983c3cad1b7ed67` |

> ⚠️ 本表的 hash / md5 记录取证于 2026-11-24 ~ 11-30，**2026-12-06 数据面迁移后已就地复测一遍**（三方对照：仓库工作树 / `HEAD` / 实例已装），结论是 `ft-boot-recover.sh` 与 `ft-sidecar-accept.sh` 两条记录准确、其余脚本因当日改动而两侧分叉——复测表与「换装需点名授权」的口径见 **§16.7**；换装任一脚本时**本表与 §16.7 两处都要改**。
> **2026-12-07 提交后复核**：本批 §16/§17 改动已 commit，故对 `backup.sh` / `ft-sentinel.sh` / `ft-boot-recover.sh` / `family-tree-native.cnf` 而言 **`HEAD` = 工作树**（哈希取 §16.7 的「仓库工作树」列）。**实例侧只有 `backup.sh` 跟上**（实测 `/opt/family-tree/backup.sh` = `48f20308ff9ce59b`），`ft-sentinel.sh` 仍 `e4d86775701b6e9f`、`/usr/local/sbin/ft-boot-recover.sh` 仍 `4a35c8d1744666a3`、`/etc/my.cnf.d/zz-family-tree.cnf` 仍 `91b7fec1d5d03480`——三条差异全部属**待换装**（批次 D 与时区批），不是文档漂移。

## 11. ECS 单机 k3s 蓝绿发版（2026-11-24 起新增部署面）

ECS 上另装了单机 k3s v1.30.14（cgroup v1 主机锁 1.30；严禁升 1.31+）。**数据面自 2026-12-06 22:03 CST 起是宿主原生 mysqld（`127.0.0.1:3306`）+ redis（`127.0.0.1:6379`）**（现网真源与迁移台账见 §16）；compose 栈的 MySQL(:3308)/Redis(:6381) 已降级为**冻结回滚锚**，不再承接应用写入（两者的数据目录自 2026-11-28 起已落数据盘，见 §13）；应用层在 k3s 蓝绿双槽（蓝 :8091 / 绿 :8092）间零停机互切。当前在任=**绿槽 8092（`family-tree:v103-local`）**：v103 于 2026-12-06 20:52:05 CST（12:52:05 UTC）发绿槽并切流（用户可读内容＝上传图片未填标题时按文件名主干派生标题、六类畸形请求由 500「系统内部错误」改判 400/415，另含 2026-12-05 规范整改批与 Checkstyle 红线门禁，均不改对外 wire）。**本版无迁移变更**（jar 内 MySQL 顶版仍 V47 == 历史表顶 47、35 表），故蓝绿同库重叠安全、无需 `repair`。回滚锚=**蓝槽 `family-tree-app-blue`（spec.replicas=0、镜像 `v102-local`**，docker `18071605e817` / containerd `sha256:13eb32046a11…`），回滚动作 = nginx 六处反向 sed 8092→8091（本次切流备份 `/root/family-tree.conf.bak.pre-v103-20261206_205205`）秒级生效，或蓝槽 `scale --replicas=1` 后切回（`type: Recreate`，冷启动 ≤3.5min）。上一轮：v102 于 2026-12-01 19:08:43 CST 首发绿槽 8092（`GET /api/auth/me` 不再占用会话写闸门且只纠偏失效会话，前端撞锁改为按锁剩余时长排队重发一次，并新增写锁四项指标），同日 21:10:38 CST（13:10:38 UTC）为给应用注入 `PROMETHEUS_SCRAPE_TOKEN`（§15）而重建 secret 并把蓝槽 `set image v102-local` + `scale 1`、nginx 六处上游 8092→8091 回切、绿槽缩 0；更早的 `v101-local`（containerd `sha256:bdce40013880…`）与 `v100b-local`（`0e0ecc9fa9f2`）镜像仍在实例，但已非首选回滚锚。v102 基于 v101 `bbc5f20`（+文档 `d868ed4`）之上的 `ac7ea88`，无新迁移，故蓝绿可同镜像重叠（与 §11.3 那条破坏性迁移禁令不冲突）。被取代且缺 405 修复的 `v100-local`（docker `40e2a52e3ebd` / containerd `a869a23b3e74`）已于 2026-12-01 20:44 CST（归档目录 mtime 20:43:58）经点名授权删除，jar 先归档到 `/opt/family-tree/backup/jars-pre-prune-20261201/v100.jar`（sha256 `1007fb89271dd4b5…`）。镜像摘要与验收见 [`RELEASE-LOG.md`](RELEASE-LOG.md)。**compose app 已于 2026-11-24 退役**（容器 Exited 保留、其父镜像 `v81-local` 暂保留）。

> ⚠️ 退役后的 compose app **不是版本回滚锚**：它的镜像已经是 `family-tree:v81-local`，`docker start family-tree-app` + nginx 切回 8090 只是把「应用跑在哪个面」换回去（拓扑回滚），代码版本仍是当前版。要回旧版本得按 [`RELEASE-LOG.md`](RELEASE-LOG.md) 的镜像/jar 记录重建（v79/v80 镜像已 prune，只有归档 jar）。

### 11.1 一次性环境（已就绪，重建实例才需要重跑）

- k3s 安装：本机下载二进制+sha256 校验→workbench upload→`INSTALL_K3S_SKIP_DOWNLOAD=true INSTALL_K3S_SKIP_SELINUX_RPM=true INSTALL_K3S_EXEC="--disable=traefik --disable=servicelb --write-kubeconfig-mode=644"`；系统镜像走 `/etc/rancher/k3s/registries.yaml` daocloud 镜像。
- namespace `prod`；secret：`k3s kubectl -n prod create secret generic ft-app-env --from-env-file=/opt/family-tree/k8s/green.env`（env 源自 `docker inspect family-tree-app`，**2026-12-06 22:03 起 `DB_URL` 指向宿主原生 `127.0.0.1:3306`、`SPRING_DATA_REDIS_HOST/PORT` 指向 `127.0.0.1:6379`**（该时刻之前是改写 DB→`127.0.0.1:3308`、Redis→`127.0.0.1:6381`，即 compose 锚点端口；现值与切换证据见 §16），**删掉裸 `-XX:` 行否则 key 名非法**；green.env chmod 600，严禁入库）。
- 清单入库：本目录 [`k8s/`](k8s)（`deployment-green.yaml`/`deployment-blue.yaml`/`app-env.keys.txt` 仅键名），实例落位 `/opt/family-tree/k8s/`。
- 网络约束（实测）：pod overlay 无 SNAT、pod→宿主 eth0 端口不通 → app pod 必须 `hostNetwork: true + dnsPolicy: Default`；镜像 `imagePullPolicy: Never`，每版需导入 containerd。

### 11.2 每次发版（蓝绿互切，零停机）

> **2026-11-27 授权规则**：用户已明确后续 ECS 常规发版按既有 SOP 自动执行，不再逐次确认切流/部署；`clean package`、备份、旁路验收、六处全量切换、旧槽缩容、哨兵/公网复验、SOP/manifest 登记、commit+push 仍是硬门槛；用户明确要求暂不提交的批次除外，并须在独立台账注明。破坏性迁移、清理生产资源、修改安全/网络配置等超范围动作仍按原有点名授权边界处理。

1. 第 1~4 步照旧（预检/备份/jar 按 §4c `FROM family-tree:app-base` 构建 `family-tree:vNN-local`，体积恒定 ~330MB）。
2. 导入 k3s：`docker save family-tree:vNN-local | k3s ctr -n k8s.io images import -`
3. 起**空闲槽**（当前在任的反面）：`sed 's/green/blue/g; s/8092/8091/g' deployment-green.yaml > deployment-blue.yaml`（反向同理），改 image tag 后 `k3s kubectl -n prod apply -f` + `rollout status --timeout=180s`（实测 ~87s）。
4. 旁路验收打空闲槽端口（8091/8092）：直接跑 `sh /opt/family-tree/ft-sidecar-accept.sh <槽口>`（先按 §10 说明把 `?v=` 与探针用户名改成本版），期望末行 `FT_SIDECAR_ACCEPTANCE_OK`、`rc=0`；任一项 FAIL 先判是断言口径过期还是应用缺陷，再决定改脚本还是重打镜像（v100 首轮两处 FAIL 是口径，一处 500 是真缺陷）。同时补读数。日志按 §9 的口径读**宿主文件**（`/opt/family-tree/logs/family-tree-error.log` 切启动时间戳之后的切片），**不要用 `k3s kubectl logs` 的 stdout 判 ERROR**——profile 是 `mysql`，stdout 里只有启动横幅，`grep " ERROR "` 恒 0 属假绿。
5. 切流：备份 conf → `sed -i 's|127.0.0.1:809X|127.0.0.1:809Y|g' /etc/nginx/conf.d/family-tree.conf`（6 处全量，sed 后要拿 `grep -c 127.0.0.1:809X` 复确认 =0、新端口 =6）→ `nginx -t && systemctl reload nginx` → 入口复验（root80/config/login.html/公网）。会话在 Redis，切流本身不销毁会话数据——**但「用户端不掉线」要能验才有意义**：`redis-cli -h 127.0.0.1 -p 6379 --scan --pattern "spring:session:sessions:*" | wc -l` 得 >0 才有活会话可对照（2026-12-06 22:03 起现网会话落在**宿主原生 redis**，命令此前写作 `docker exec family-tree-redis …`；锚点里那份是冻结副本，扫它恒 0 属假绿/假红，见 §16）；用户空闲（会话 TTL 30m）时键数本来就是 0，既不能当证据也不能当反证，那种窗口只能靠「流量确实落到新槽」间接判：`grep -oE "http-nio-809[12]" /opt/family-tree/logs/family-tree.log | tail -400 | sort | uniq -c` 看线程名（2026-11-25 20:48 那次切流即属此类：入口四项 200、末 400 行里 351 行是 `8092`，`spring:session` 0 键是因为最后一次真实 LOGIN 在 09:45 CST）。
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
6. 旧槽 `scale --replicas=0` 转休眠锚（内存即回 ~700MB）。数据面（2026-12-06 22:03 起为宿主原生 mysqld/redis，见 §16）与 compose 冻结锚点全程不动。
7. 登记 [`RELEASE-LOG.md`](RELEASE-LOG.md)：记录实际切流完成的 **CST/UTC 发布时间**、用户可读的 **发布内容**、commit、镜像/jar 摘要、备份、验收结果、在任槽位与回滚锚；台账与 SOP 同步上传实例后按 ECS 发版约定 commit+push。

### 11.3 回滚

- 秒级：nginx 反向 sed（或 `cp` 最近一份 `.bak.pre-*-<ts>`）+ reload 回旧槽。
- 旧槽已休眠：`scale --replicas=1`（冷启 ≤2min，实测 rollout OK 后探针 UP）再切回。
- 终极兜底：compose app :8090 已退役但可随时复活（`docker start family-tree-app` 等 ~50s health，再切回 `.bak.pre-k3s-*` conf + reload）。**注意这是拓扑回滚不是版本回滚**——它的镜像 tag 跟着最后一次 compose 发版走（现在是 `v81-local`），复活后跑的还是当前版本；真要退版本得改 `.env` 的 `FT_IMAGE` 指向旧镜像，而旧镜像可能已被 prune（见 §9 末行），此时只能取归档 jar 走路线三重建。
- 切流/回滚之后一律重跑 `/opt/family-tree/ft-sentinel.sh`（自适应形态，期望首行 `mode=k3s` + 四行 OK、`rc=0`）。它报 FAIL 时**先确认闸门本身是否与拓扑匹配**，再动生产（§3 的反面教材）。
- **含破坏性 Flyway 迁移的版本禁用蓝绿重叠**（新槽跑迁移时旧槽还在写），走 §6 停机换版路线。

### 11.4 已知挂起项

metrics-server 0/1（pod 网段打不到宿主 10250，不影响发布链）；overlay 无 SNAT 不修；~~`v74-baseexport` 单副本待 `docker save` 异备份~~（baseexport 已断链作废，**2026-11-25 由 `family-tree:app-base` 接替**，其实例本地 gzip 备份已落 `/opt/family-tree/backup/family-tree-app-base-20261125.tar.gz`——⚠仍与镜像库同盘同机，误删实例/整盘故障时无异地副本，异机落点待点名）；compose app 已于 2026-11-24 退役（容器仍在，见 §11.3 关于它不是版本锚的说明）。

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

`ops/ft-boot-recover.sh` + `ops/ft-boot-recover.service` 已上传实例并 `systemctl enable`（见 §10 落位表），每次开机 `multi-user.target` 后跑一遍，幂等可手摇重跑（`systemctl start ft-boot-recover.service`，日志 `/opt/family-tree/logs/ft-boot-recover.log`）。**⚠️ 实例上装的那份仍是 2026-12-06 切换前的 compose 版**——仓库里的脚本已随数据面迁移改写（现网真源是宿主原生单元，compose 栈降级为冻结回滚锚，台账见 §16），换装属生产写入、需点名授权；在换装之前，本节描述的是**仓库版**行为，实例版行为见 12.2/12.3 末尾那段 2026-11-28 留痕。

仓库版做四件事（等 docker daemon 就绪之后）：

1. **补数据盘 bind + 剪根因**：先查 `/proc/mounts` 有没有 `/data`（ fstab 的 `/dev/vdb1` 行没生效时只告警继续），再补挂 `/data/family-tree/{logs,data,backup,backups}` → `/opt/family-tree/…`；随后遍历 `firewall-cmd --permanent --zone=trusted --list-interfaces`，只挑 `br-*` 且对应 docker 网络已不存在的条目删掉（runtime 绑定同删），若网桥已无成员口则 `ip link delete` 收孤儿网桥；
2. **拉起宿主原生 mysqld / redis（失败即中止）**：先 `guard_native_datadir`——`/data/mysql-native/ibdata1` 不存在即判「数据盘没挂上」并**拒绝启动**原生 mysqld（否则它会对着空 datadir 初始化出一套新库）；通过后 `systemctl start mysqld redis`（⚠️ `RemainAfterExit` 的 oneshot 单元下 `start` 是静默 no-op，要看 `journalctl -u ft-boot-recover.service` 与 `ExecMainStatus`），再等 `mysql -N -e "SELECT 1"`（≤60s，就绪时日志带 `原生 mysqld 可查询（8.0.46//data/mysql-native/）`）与 `redis-cli -h 127.0.0.1 -p 6379 ping` = `PONG`（≤60s）；任一不就绪即 `exit 1` 并**跳过**应用槽检查——应用依赖的就是这一对原生实例；
3. **compose 数据栈四级兜底（现降级为回滚锚，起不来只告警）**：`/data/family-tree/data/ibdata1` 存在时才按 `compose up -d <svc>` → `docker start` → `network disconnect -f` + `connect` + `start` → `compose up -d --force-recreate`（正是 12.2 那套 ladder 的代码化）拉起 `family-tree-mysql` / `family-tree-redis`，日志前缀改为 `compose 锚点 …`；失败写「锚点容器 … 未拉起（不影响应用，回滚时需人工处理）」并**不计入返回码**——锚点里的库自 2026-12-06 22:03 起就不再增长，它的 `healthy` 早已不代表应用可用，绝不能拿来做就绪判据；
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

- **会话会不会丢，先查 TTL 再下结论**（2026-11-28 21:0x 复核，推翻本条原判「容器重启 = `dbsize` 归零，所有在线用户需重新登录」）：redis 以 `--appendonly yes` + `appendfsync everysec` 运行，AOF 重载**实测有效**——把 `appendonlydir` 副本挂进一次性 `redis:8.8.0` 容器，`DBSIZE` 与键名同线上一致；受控 `docker restart family-tree-redis`（1.022s）后，带 TTL 的探针键（`rate:limit:*` 剩 578/600s）与用户真实会话键（`spring:session:sessions:*` 剩 1792s）都原样存活。所以判断「重启是否踢掉在线用户」的正确动作是：先查重启时刻往前 **30m** 内有没有成功 `LOGIN`（`operation_log.operation_type LIKE '%LOGIN%'`，⚠️ 库时钟是 UTC，`@@system_time_zone=UTC`，要换算）。会话是 30m 滑动 TTL（`application-prod.yml`），窗口内无登录 = `dbsize` 掉的全是自然过期的限流探针键，**当时根本没有活会话可丢**，不是 AOF 失效。真正会丢的只有 `everysec` 之后那 ≤1s 的写。⚠️ **上述实测对象是 compose 容器 redis（AOF 在 `appendonlydir/`）；现网会话自 2026-12-06 22:03 起在宿主原生 redis（`dir /data/redis-native`，AOF 是单文件 `appendonly.aof` 而非目录，属 6.2 的旧布局），重启后是否保会话须按同一套「先数活会话再断言」的动作对原生实例重查，别把容器侧结论直接搬过来（见 §16）。**该「先数活会话再断言」口径的原始出处见 §11.2 第 5 步。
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

> ⚠️ 本行的 `4a35c8d1744666a3` 是**实例已装版**，2026-12-06 起仓库另有守原生 datadir 的 `9322c600e9b2118b`（新增 §16 数据面判据），**尚未换装**——换装属 §17 批次 D，两侧对照见 §16.7。

1. **槽位自适应**：不再写死 `8091` / `family-tree-app-blue`，改为探测 8091 与 8092，卡住时只对 `spec.replicas>0` 的 deployment `rollout restart`（休眠槽是回滚锚，绝不拉起）。
2. **数据盘守卫**：开机先 `ensure_datadisk_mounts`（`/data` 未挂即报警、四个 bind 缺失即补 `mount --bind`），再 `guard_mysql_datadir`——`/opt/family-tree/data/mysql/ibdata1` 不存在就**中止，拒绝启动数据面**，防止 mysqld 在空 datadir 上安静建出一套新库（README「已知限制」里那个最贵的事故）。

### 13.7 收尾（同日已完成，见 §14）

- 回收系统盘：`/opt/family-tree/{logs,data,backup,backups}.old-20261128_202100` 与两个不再引用的 named volume —— §14.4。
- scope ③：`/var/lib/docker`（4.6G）与 k3s image store（4.0G）的 data-root 迁到 `/data` —— §14.1~§14.3。
- ⚠️ 备份单点风险仍在：备份、数据库、照片如今同处 `vdb1` 一块盘，`df /` 变松不等于多副本；跨盘/异地副本仍是缺口（`release.yml` 的产物在 ghcr，数据没有）。**此项已由用户知情决定保持现状，见 §14.7**。同日在数据盘重建的镜像/配置回滚锚见 §14.4（只防误删误改，不防整盘故障）。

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

- 备份/数据库/照片同盘的单点风险（§13.7）**已由用户明确决定保持现状**（2026-11-28 指令「3 保持原状」）：不配云盘快照、不加 OSS 异地副本。今后再提这条时按「知情接受的风险」处理，别当成待办漏项；真要改，最小动作是 `backup.sh` 之后把 dump 传一份到桶里。
- AOF 已做一次性整理（同日 21:0x）：`BGREWRITEAOF` 把 7.2MB 的历史 incr 流压成 base 971B + incr 0B，`aof_last_bgrewrite_status:ok`、`dbsize` 不变、在线会话未被踢。原因是 `appendfsync everysec` 下 rewrite 由 `auto-aof-rewrite-min-size`（64MB）门控，会话键量级永远够不到阈值，**不主动 rewrite 就会一直让冷启动重放上万条历史写**。重启前若在意加载耗时，可人工 `redis-cli BGREWRITEAOF`。
- `/root/ft-migrate/` 的镜像 tar、`/opt/family-tree/*.bak.pre-datadisk-*` 文档副本留着未清，属主动保留。
- 数据根手术只在「整机停机窗口」做过一次；如果将来想不停机迁盘，得改用 `docker daemon` 迁移或 lvm/卷级快照，不要拿 `rsync`（实例上没装）+ 在线 `cp -a` 赌一致性。


## 15. 生产监控栈（Prometheus + Grafana，2026-12-01 上线）

与 §13 的数据面、§11 的应用面完全隔离：独立编排文件、独立容器名、独立数据目录，不参与数据面 compose 的 profile，`docker compose ps` 在 `docker-compose.yml` 里看不到它。

### 15.1 落点

| 内容 | 位置 |
|---|---|
| 编排文件 | `/opt/family-tree/docker-compose.monitoring.yml`（仓库 [`monitoring/docker-compose.monitoring.yml`](monitoring/docker-compose.monitoring.yml)） |
| 配置目录 | `/opt/family-tree/monitoring/`：`prometheus.ecs.yml`、`family-tree-alerts.yml`、`scrape-token`、`grafana-datasource.yml`、`grafana-dashboard-provider.yml`、`grafana-dashboard.json`。仓库真源：前两者与 `grafana-datasource` 在 [`monitoring/`](monitoring/)（后者实例落名去掉 `.ecs`，host 网络下只剩环回地址可用），`grafana-dashboard-provider.yml` / `grafana-dashboard.json` 复用 [`deploy/monitoring/`](../monitoring/) 的同名文件 |
| 口令/env | `/opt/family-tree/.monitoring.env`（0600，只放 `GRAFANA_ADMIN_PASSWORD` 等）；Grafana 口令副本另存 `/root/grafana-admin-password.txt`（0600，**口令值严禁进对话或仓库**） |
| 数据目录 | `/data/family-tree/monitoring/{prometheus,grafana}`（数据盘），属主分别 `65534:65534` / `472:472` |
| 镜像 | `prom/prometheus:v2.53.0`、`grafana/grafana:11.1.0`（实例侧 `docker pull`，detached 到 `/tmp/pullA.log` 等，前台 pull 会撞 workbench `--timeout`） |

启动：`cd /opt/family-tree && docker compose -f docker-compose.monitoring.yml --env-file .monitoring.env up -d`。

### 15.2 抓取链路（为什么必须带 Token）

`/actuator/prometheus` 由 `PrometheusController` 代理并被 `@RequireSystemAdmin(allowMetricsToken = true)` 保护：只认 **`Authorization: Bearer <PROMETHEUS_SCRAPE_TOKEN>`** 或平台管理员会话，匿名与错 Token 一律 403。因此：

- Token 三处必须同源：secret `ft-app-env` 里的 `PROMETHEUS_SCRAPE_TOKEN`（应用侧）、`/opt/family-tree/monitoring/scrape-token`（抓取侧）、`app-env.keys.txt`（清单）。改应用侧 Token 要重建 secret 并**重启在任槽**（`envFrom` 不热更），否则抓取侧拿旧值 → 403。
- `prometheus.ecs.yml` 用 `authorization.type: Bearer` + `credentials_file`（**不是 `credentials`**，后者是字面量，填路径等于把路径当 Token 发出去）。
- ⚠️ `scrape-token` 属主必须是 `nobody:nobody`（uid 65534）+ 0400。`root:root 0400` 时 Prometheus 日志与 `/api/v1/targets` 的 `lastError` 报 `open /etc/prometheus/scrape-token: permission denied`，两个 target 同时 down——这个形态在 2026-12-01 首启时真实发生过，别当成应用侧故障去查。

### 15.3 蓝绿切流与告警规则

- 两个槽（`127.0.0.1:8091` / `:8092`）**常驻抓取**，切流时不改本目录、不重载 Prometheus。休眠槽 `up=0` 属预期，所以 `FamilyTreeTargetDown` 必须用 `max by (job) (up{job="family-tree"}) == 0`（只有两槽同时抓不到才告警）。仓库与实例的 `family-tree-alerts.yml` 之前写的是 `min by (job)`，在蓝绿形态下任一休眠槽就必然误报——2026-12-01 已双侧改正（`af6d43bdc9bbe80c…`）。
- ⚠️ **改完规则文件 `/-/reload` 可能不生效**：单文件 bind mount 绑的是 inode，`sed -i` 或覆盖上传都会产生新 inode，容器里看到的仍是旧文件（`promtool check config` 在容器内跑也是 SUCCESS，容易误判成"已经生效"）。判据用 `/api/v1/rules` 里的 `query` 字段；确认没换就用 `up -d --force-recreate prometheus`。

### 15.4 验收口径（一次性，2026-12-01 13:16–13:18 UTC 全绿）

```bash
docker exec family-tree-prometheus promtool check config /etc/prometheus/prometheus.yml   # SUCCESS: 8 rules found
curl -s "http://127.0.0.1:9090/api/v1/targets" | tr "," "\n" | grep -E "instance|health|lastError"
curl -s "http://127.0.0.1:9090/api/v1/alerts"                       # 期望 {"alerts":[]}
curl -s 'http://127.0.0.1:9090/api/v1/query?query=ft_session_write_lock_keys' | head -c 400
curl -s "http://127.0.0.1:3000/api/datasources/1/health" -u "ftadmin:$(cat /root/grafana-admin-password.txt)"
curl -s "http://127.0.0.1:3000/api/dashboards/uid/family-tree-overview" -u "ftadmin:$(cat /root/grafana-admin-password.txt)" | head -c 200
ss -ltn | grep -E "9090|3000"      # 只允许 127.0.0.1
```

`curl` 里的 URL 含 `&` 时必须整体加引号，否则会被 shell 当命令分隔；JSON 用 `grep -o` 抓嵌套字段常落空，改 `tr "," "\n"` 线性化再判读。

### 15.5 对每次发版的影响

常规发版**不需要**动监控栈，只有一条硬要求：**发版后确认 `up{job="family-tree",slot="<新在任槽>"}==1`**（新槽起来后 Prometheus 15s 内自动抓到，无需 reload）。若改动 Token 或 `application-*.yml` 的 `family-tree.monitoring.*`，按 §15.2 同步三处并 `--force-recreate`。资源上限 `PROM_MEM_LIMIT:-384m` / `GRAFANA_MEM_LIMIT:-256m`、`cpus 0.5`；实测启动后 Prometheus 占 22.7MiB、宿主 `available` 仍 ~1935MB，对 8GB 单机无可感影响。

## 16. 宿主原生数据面迁移台账（2026-12-06）

> 本节是「数据面从 compose 容器换成宿主原生 `mysqld`/`redis`」这件事的**唯一真源台账**。§0 适用范围行、§2 备份目标、§3 哨兵默认端口、§6/§7b 查库口径、§10 落位表、§11/§11.1/§11.2 secret 与切流、§12.3/§12.4 开机自愈与会话、[`../DEPLOY.md`](../DEPLOY.md) 第 8 项端口条，全部指向这里；任一处与本节读数冲突，以本节的实测值为准并回改它。

### 16.1 做成了什么

ECS `i-uf62f6628at8ehgwonbg` 的数据面自 **2026-12-06 22:03 CST** 起由 compose 容器（`family-tree-mysql` :3308 / `family-tree-redis` :6381）换成宿主 RPM 原生实例：

| 对象 | 现网真源（2026-12-06 22:03 起） | 冻结回滚锚 |
|---|---|---|
| MySQL | `mysqld 8.0.46`，`127.0.0.1:3306`，`datadir=/data/mysql-native`，drop-in `/etc/my.cnf.d/zz-family-tree.cnf`（现网全文见 16.5；**仓库副本 [`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf) 已于 2026-12-06 入库**，但二者 `default-time-zone` 不同——副本取 §17 目标值 `+08:00`、现网仍 `+00:00`，属有意登记的待切换态而非漂移，见 16.8 末条） | `mysql:8.0` 镜像（实跑 **8.0.27**），宿主 `:3308`，数据目录 `/data/family-tree/data/mysql` |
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
docker exec family-tree-mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -N -e "SELECT @@datadir, (SELECT COUNT(*) FROM information_schema.processlist WHERE user=\"family_tree_app\")"'
```

### 16.4 验证链（V.1~V.7，切换当轮 + 2026-12-06 复盘复测）

| 项 | 断言 | 实测 |
|---|---|---|
| V.1 连接归属 | 原生侧有应用连接、锚点侧没有 | 原生 `family_tree_app`=**10**（`127.0.0.1:*`，`db=family_tree`）/ 锚点=**0**（复盘复测同值） |
| V.2 写读真的落到原生 | 一轮 curl 前后计数器增量 | `Questions` 2042→2051、`Com_select` 230→235；累计 `Com_insert`=72、`Com_commit`=5 |
| V.3 数据一致 | 两侧结构/关键读数等值 | 表数 35=35、Flyway 顶 47=47、历史 47 行/47 success、`family_node` 246、`account` 204、`family` 19、`operation_log` 1677 |
| V.4 反向证据 | 探针行只在原生 | 原生 `max(id)`=3629 / 锚点=3628（复盘：末三行为 3629 `LOGIN_FAIL` 14:05:58 UTC、3628 `NODE_VIEW` 13:20:30、3627 `NODE_VIEW` 13:20:27） |
| V.5 会话落到原生 redis | 假账号 `POST /api/auth/login` → 原生侧出现限流键 | 建出 `login:attempt:__ft_hostmig_probe__ = 1 ttl=599`，验后已删 |
| V.6 对外无回归 | 匿名入口四项 200 | `/api/auth/config`、`/api/auth/status`、`/index.html`、`/` 全 200 |
| V.7 无新错误 + 锚点仍在 | pod 日志、容器状态 | 切换后日志窗口 ERROR **0** 命中；`family-tree-mysql` / `family-tree-redis` 仍 `Up 8 days (healthy)` |

**复盘读数（同日晚些）**：`operation_log` 原生 `cnt=1678 / max=3629`，与 V.4 之后完全一致 ⇒ **自 22:03 切换起零真实用户写入**（末条真实用户行是 21:20:30 CST 的 `NODE_VIEW`，id=3628，切换前）。原生 redis `dbsize=0`、`spring:session:sessions:*` 0 个、`requirepass` 空（与容器一致，见 §7b 口径）。

### 16.5 引擎差异（含一处必须记住的**降级**）

| 项 | 锚点（旧） | 原生（现） | 性质 |
|---|---|---|---|
| MySQL 版本 | 8.0.27 | 8.0.46 | 升级（同 8.0 线，无 SQL 语义风险） |
| Redis 版本 | **8.8.0** | **6.2.24** | ⚠️ **跨两个大版本降级**——RDB/AOF 文件格式只向后兼容，**原生 6.2 无法加载容器 8.8 的持久化文件**，这正是 16.6「会话必然为空」的直接原因，不是「选择不清空」 |
| AOF 布局 | `appendonlydir/`（7.0+ 多文件） | 单文件 `appendonly.aof`（实测 `/data/redis-native/appendonly.aof`，835B，mtime Dec 6 22:16） | §12.4 那条「重启后是否保会话」的实测对象因此必须重做，不能沿用容器结论 |
| `max_connections` | 100 | **151**（RPM 默认） | 上调，单机无压力 |
| `performance_schema` | OFF | **OFF**（drop-in 显式钉；宿主可用内存仅 ~1.5G，开着多占数百 M） | 刻意对齐容器，非疏漏 |
| 时区 | UTC | **`default-time-zone='+00:00'`**（宿主 OS 是 CST） | 必须钉：不钉则 `NOW()` 跟随 `@@system_time_zone`（本机为 CST）而非容器口径。列普查实测（2026-12-06 夜间只读，明细见 §17.1）：全库 350 列中 `datetime` **58 个（32 张表）**、`timestamp` **4 个**、`date` **6 个**；`column_default LIKE '%CURRENT_TIMESTAMP%'` **58**、`extra LIKE '%CURRENT_TIMESTAMP%'`（即 `ON UPDATE`）**22**——§16.5 初版的「63 个列」是估数，已由该实测替换。**该值现列为 §17 待改项**（目标 `+08:00`，须与 JVM `TZ` 同窗口切） |
| collation | `utf8mb4_unicode_ci` | `character-set-server=utf8mb4` + `collation-server=utf8mb4_unicode_ci` | 必须钉：MySQL 8 默认 `0900_ai_ci`，不钉会让新建表与存量表混排 → `ERROR 1267` |
| 认证插件 | `caching_sha2_password` | 同（drop-in 覆盖回上游默认，RPM 自带文件强制 `native`） | 不钉则 Lettuce/Connector 侧行为改变 |
| redis 内存策略 | `maxmemory 67108864` + `volatile-lru` | 同名同值（两侧复核一致） | §7b 关于「限流键可能被淘汰」的口径不变 |
| `bind-address` | 容器 `127.0.0.1:3308/6381` 映射 | 原生 `127.0.0.1:3306` / `6379`（`mysqlx-bind-address` 同样钉环回） | 公网仍不可达，§2 防火墙与 [`../DEPLOY.md`](../DEPLOY.md) 第 8 项「仅开放 80/443」口径不变 |

`/etc/my.cnf.d/zz-family-tree.cnf` 全文（2026-12-06 从实例只读取得，注释即原作者写的理由；sha256 `91b7fec1d5d03480…`，1040 字节，无 CRLF）：

> **该文件已有仓库副本** [`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf)，但副本里 `default-time-zone` 写的是 §17 目标值 `+08:00`，**现网仍是下面这份 `+00:00`**——两者差异是有意登记的待切换态，不是漂移。apply 副本前必须先读 §17.4 的窗口顺序（57 列回填集与其不幂等性见 §17.3），否则会造出"历史行 UTC + 新行 CST"的混合语义。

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

宿主 `/etc/redis.conf` 未内嵌（本次只读了判据所需的四项：`dir=/data/redis-native`、`appendonly=yes`、`appendfsync=everysec`、`maxmemory=67108864`，`requirepass` 为空）。要重建原生 redis 时按 `docker inspect family-tree-redis` 的命令行参数与上面四项比对，别照抄发行版默认。

### 16.6 用户可见影响与回滚规则

- **全员需重新登录**（已实际发生）：宿主 redis 是全新空实例，且因 16.5 的格式不兼容**无法**把容器里的会话搬过来。切换时刻 `dbsize=0`，会话数据没有迁移、只有自然重建。
- **中断 ≈104s**：`scale 0` 到首次稳定 200 的窗口。这是本次唯一的对外不可用时段。
- **回滚动作**：把 secret `ft-app-env` 的两个 key 改回 `DB_URL=…127.0.0.1:3308…` 与 `SPRING_DATA_REDIS_HOST/PORT=127.0.0.1:6381`，再 `k3s kubectl -n prod scale` 起在任槽（冷启动 ≤3.5min，`type: Recreate`）。锚点容器全程 `Up (healthy)`，数据停在 22:03。
- **回滚代价随时间累积**：22:03 之后的任何写入**只存在于 `/data/mysql-native`**，锚点里没有。按 16.4 复盘读数，截至该次复测这类写入为**零**（唯一新增行 id=3629 是探针自身），所以**当下回滚仍是不丢数据的**；一旦有真实用户写入，回滚即等于丢那部分数据，须先做「原生 → 锚点」的反向 dump/restore。**每次真要回滚前必须重跑 16.3 判据第 5 条比对 `MAX(id)`，而不是引用本节的快照值。**
- **切换前那份 dump 是回滚的唯一完整副本**：`family_tree-pre-cutover-20261206-220310.sql.gz`（sha256 同目录）+ 演练份 `…rehearsal-20261206-220254.sql.gz`。

### 16.7 工具链漂移：脚本改了，实例上还是旧版

仓库侧四个脚本已随迁移改默认目标（`native` 优先），并已于 **2026-12-07 随本批提交进入 `HEAD`**。**实例侧的换装进度是分开的**：`backup.sh` 已于 **2026-12-07 11:57:37 CST** 换装并三分支实测通过（用户在 §17 批次表前选定「先只跑批次 A」后执行，实测记录见下）；另两个**常驻**脚本（`ft-sentinel.sh` / `ft-boot-recover.sh`）实例上仍是 compose 时代版，`ft-preflight.sh` / `ft-release-check.sh` 无常驻落位（每次从仓库取到 `/tmp` 跑），故无"版本漂移"但**运行前提变了**（见下表末两行）。换装属生产写入，**每批各需点名授权**。sha256 前 16 位实测对照（2026-12-07 双侧复测）：

| 文件 | 仓库工作树 | 仓库 `HEAD` | 实例安装位置 → 实测 | 结论 |
|---|---|---|---|---|
| `backup.sh` | `48f20308ff9ce59b` | 本批提交后 = 工作树（提交前 `d03c77bd8ca9e5f3`） | `/opt/family-tree/backup.sh` → **`48f20308ff9ce59b`** | ✅ **三方一致（2026-12-07 11:57:37 换装 + 本批提交）**。此前为 ⚠️ **三值互异**（实例那份连 `HEAD` 都不是，第 14 行硬编码 `docker exec family-tree-mysql`）；旧件留存 `/root/backup.sh.pre-native-20261207` → `2205a02bf3ef00cf`。**本批提交消除了"照 `HEAD` 重装即静默回退成容器版"这条隐患**——在提交之前，实例真源跑在未入库的脚本上 |
| `ops/ft-sentinel.sh` | `98636a046a95dffb` | 本批提交后 = 工作树（提交前 `e4d86775701b6e9f`） | `/opt/family-tree/ft-sentinel.sh` → `e4d86775701b6e9f`（2026-12-07 复测未变） | ⚠️ **实例仍是 compose 时代版**（探针默认打 3308/6381 即锚点，属"通但证明不了应用可用"的假绿）；换装属 §17 批次 D |
| `ops/ft-boot-recover.sh` | `9322c600e9b2118b` | 本批提交后 = 工作树（提交前 `4a35c8d1744666a3`） | `/usr/local/sbin/ft-boot-recover.sh` → `4a35c8d1744666a3`（2026-12-07 复测未变） | ⚠️ **实例版的"数据面是否就绪"判据仍指向锚点**：它 `ensure_up` 的是 compose `family-tree-mysql`/`-redis`，并以锚点 `healthy`/`PONG` 作为放行应用槽的条件，完全不碰原生 `mysqld`/`redis` 单元。现网原生单元已 `enabled`（§16.1）所以重启通常无事，但**真源起不来时这个脚本既不会拉起它、也不会判失败**——脚本报绿而应用连不上。仓库版把顺序倒过来（原生先、失败即中止，锚点降级为尽力恢复且只告警）。换装属 §17 批次 D，**须与 `ft-boot-recover.service` 同批**；§10 与 §13.6 的 `4a35c8d1744666a3` 记的是现装版，三处同步 |
| `ops/ft-sidecar-accept.sh` | `0ca26693c46ff86d` | 同 | `/opt/family-tree/ft-sidecar-accept.sh` → `0ca26693c46ff86d` | 三方一致，未受本次改动影响 |
| `ops/ft-firewall-guard.sh` | `09f07d7149a11e3d` | 同 | `/usr/local/sbin/ft-firewall-guard.sh` → `09f07d7149a11e3d` | 三方一致 |
| `ops/ft-preflight.sh` | `f433cdaccaa3e44b` | 本批提交后 = 工作树（提交前该文件在 `HEAD` 里是容器口径版） | 仅 `/tmp/` 一次性上传，无常驻 | 无版本漂移，但**运行前提变了**：库读数默认走宿主 `mysql -N`（靠 `/root/.my.cnf`，命令行不出口令），**必须以 root 跑**且只在原生实例在跑时有输出；要复核锚点用 `FT_DB_TARGET=container`。新增的第 1 节会打印 `native_server=` / 3306 / 6379 监听与两个 systemd 单元状态 |
| `ops/ft-release-check.sh` | `0aa753325da63b2f` | 同上 | 同上 | 同上：`Q()` 由 `docker exec` 改为宿主直连，并**删掉了从容器 env 抽 `MYSQL_ROOT_PASSWORD` 再 export 那两行**（原写法把口令放进进程 env）；首行改打印 `server=/datadir=/port=` 以自证读的是 `/data/mysql-native` 而非锚点 |

**换装前的实际后果（2026-12-06 取证）**（cron `0 3 * * * /opt/family-tree/backup.sh >> /var/log/family-tree-backup.log 2>&1`，实测在 `/var/spool/cron/root` 第 3 行）：每天 03:00 产出的是**冻结锚点的旧副本**。`/opt/family-tree/backups/` 在 `-mtime -3` 窗内的四份（cron 的 `20261204_030001` / `20261205_030002` / `20261206_030002`，加一份 20:46:50 的手工份）**头部全是 `Server version 8.0.27`**，且文件名是裸 `family_tree_` 前缀而非仓库版新命名的 `family_tree_native_` / `family_tree_container_`（更早的 `20261203_030002` 也在同目录，只是没进那次 `-mtime -3` 扫描）。⇒ **现网库当时没有任何自动化备份**，只有手工 dump；在换装完成之前，任何发版第 2 步都必须手工确认 dump 头部是 `8.0.46`。

**批次 A 闭环记录（2026-12-07 11:57 CST，全程实测非推断）**：

1. **换装前提先核**：宿主 `mysqldump` = `Ver 8.0.46 for Linux on x86_64`，与 `SELECT VERSION()`=`8.0.46` **同版本**（客户端版本低于服务端是本类切换最常见的静默截断源）；`/root/.my.cnf` 实测 `-rw------- root root`、键为 `user` / `password` / `socket`（内容严禁外传，故脚本不在命令行写口令）；`@@datadir`=`/data/mysql-native/`、`family_tree` 表数 **35**。
2. **先只读产出原生份**：`/opt/family-tree/backups/family_tree_native_20261207_115713.sql.gz`，sha256 `eebbc969726e8141158c4d241b4534530f46b4d7ac894b2885dc05b556d45149`，头部 `-- Server version	8.0.46`、`CREATE TABLE` **35**、含现网最新行 `operation_log` id=**3633**。**同窗反证**：cron 当天 03:00 的容器份 `family_tree_20261207_030001.sql.gz` 头部仍是 `8.0.27` 且**不含 3633**——两份大小只差 274 字节、文件名都在 `backups/` 里排着，光看目录根本判不出，这是"真空"的直接证据而不是推断。
3. **换装**：`install -m 755 /tmp/ft-backup-native.sh /opt/family-tree/backup.sh`，上传件与安装后 sha256 均 `48f20308ff9ce59b`（与工作树逐字节相等），`bash -n` 通过；旧件先 `cp -a` 留存 `/root/backup.sh.pre-native-20261207`（`2205a02bf3ef00cf`）。
4. **三分支各跑一次**：默认 → `family_tree_native_20261207_115737.sql.gz size=80K tables=35`；`FT_BACKUP_TARGET=container` → 头部 `8.0.27`、不含 3633（证明锚点分支仍可用，验证份已删）；`FT_BACKUP_TARGET=bogus` → 当场 `失败：… 既不是 native 也不是 container`、`rc=1`。
5. **cron 未改动**：`/var/spool/cron/root` 第 3 行仍是 `0 3 * * * /opt/family-tree/backup.sh >> /var/log/family-tree-backup.log 2>&1`（同一路径，换的是脚本内容），故 **2026-12-08 03:00 起自动份即为现网库**。交互式通过不等于 cron 通过——脚本依赖 `/root/.my.cnf`（靠 `HOME`）且 `command -v mysqldump`（靠 `PATH`），故另按 cron 等价环境复跑一次：`env -i HOME=/root PATH=/usr/bin:/bin SHELL=/bin/sh /opt/family-tree/backup.sh` → 12:01:16 输出 `备份成功 … size=80K tables=35`、`rc=0`，且该份 `gzip -t` 通过、头部 `8.0.46`、含 3633（验证份已删，保留 115737 那份作换装后首份）。
6. **换装后仍存的两点，别当成已全绿**：① 脚本第 59 行（工作树版行号，旧容器版是第 22 行）的 `find "${BACKUP_DIR}" -name "family_tree_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete` 会把 nightly 份删掉，**长期回滚副本必须另拷进 `/opt/family-tree/backup`（单数、无保留策略）**，发版 SOP 第 2 步仍是手工 dump；② 备份与数据库同盘（`/dev/vdb1`）的单点风险按用户 2026-11-28 的决定保持现状（见 §11.4 与 §14 末），本轮未改。③ 实例份与工作树等值（`48f20308ff9ce59b`）；**本批提交后 `HEAD` 亦等于该值**——提交前 `HEAD` 是容器版 `d03c77bd8ca9e5f3`，那段时间"照 `HEAD` 重装"会静默回退，隐患已随本批关闭。

### 16.8 残余（已知未做，勿当成已完成）

- **jar 内默认值仍指锚点端口**：[`docker-compose.yml`](docker-compose.yml) 的 3308/6381、[`application-mysql.yml`](../../family-tree-web/src/main/resources/application-mysql.yml) 的 `localhost:3308`、[`application.yml`](../../family-tree-web/src/main/resources/application.yml) 的 `REDIS_PORT: 6381`。现网靠 secret 显式覆盖，**不依赖这些默认**；但用 compose 起栈或漏配 env 时会连回锚点，属陷阱而非待修项（改默认值会让 compose 锚点失去「一键回滚」意义）。
- **`/etc/my.cnf.d/zz-family-tree.cnf` 的仓库副本已于 2026-12-06 补齐**：[`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf)（内容差异只有一处：`default-time-zone` 取 §17 目标值 `+08:00`，其余逐项与现网等值，见 16.5 上方注）。此前该条写的是「仓库里没有副本」（实测 `find . -name "*family-tree*.cnf"` 仅命中 `ft-boot-recover.sh` 里那句日志文案）。16.5 表里时区 / collation / 认证插件 / `performance_schema` 四项**全靠这个文件钉**，宿主重装或换机后若照 RPM 默认起 `mysqld`，会静默得到 CST 时钟 + `0900_ai_ci` 新表 + `native` 认证插件——**没有报错，只是数据慢慢错位**。副本入库只是消除「现网真源无对照」，**不代表已 apply**：真源仍是实例上那份，重传前必须先 `diff`，别拿副本盖住现网已漂移的值。
- **compose 数据栈继续跑着**（`Up 8 days (healthy)`，2026-12-07 10:25 CST 只读复核读数一致）：这是设计如此，它是冻结回滚锚，不是遗留进程。回收它属破坏性动作，需点名授权；回收的前置之一「16.7 的备份真空」**已于 2026-12-07 11:57 随批次 A 解除**（cron 现在 dump 的是原生库），其余前置（监控栈在 docker 上、发版链依赖 docker、脚本与 systemd 单元仍调 docker）**仍未满足**。**用户已于 2026-12-06 提出「切换之后直接删除 docker」**——四项拦路的实测与批次编排见 §17.7 与 §17.0（批次表），**B/C/D/E 当前仍未执行**，本节措辞在 §17 完成前仍是现状真源。
- **§10 落位表里的 hash 记录是 2026-11-28/11-30 取证**，与 16.7 的 2026-12-06 复测并存不冲突（本次复测恰好证实 `ft-boot-recover.sh` 与 `ft-sidecar-accept.sh` 两条记录准确）；后续任一处换装时**两处都要改**。
- **宿主 redis 会话保活尚未按原生实例重验**：§12.4 的「先数活会话再断言」动作需要一个真实登录窗口才能跑，目前原生侧 `dbsize=0` 属无活会话窗口，既非证据也非反证。

---

## 17. 时区统一（东八区）与 docker 退役批次（2026-12-06 立案）

> 用户 2026-12-06 提出两件事：**① JVM 与 MySQL 的默认时区设为东八区；② 数据面切换完成后直接删除 docker**。
> **本节的执行状态（2026-12-07 提交后更新）：只读取证 17.1~17.5 已完成；批次 0（仓库侧）改动已 commit 进入 `HEAD`（仍**未 apply 到现网**：manifest 未重跑、镜像未重建）；批次 A 已执行（现网文件系统写入 + 只读 dump，取证见 §16.7 末尾闭环记录）。B / C / D / E 与时区批次仍未动。** 引用本节任何一条为"已生效"之前，先看 17.0 的状态列。

### 17.0 状态一览

| 批次 | 动作 | 现网 delta | 状态（2026-12-07 本批提交后） |
|---|---|---|---|
| 0 | 仓库侧：drop-in 副本入库、`TZ` 注入 Dockerfile + 两个 manifest、16.5/16.8 订正、本节立案 | **零**（不发版就不进运行时；manifest 未 apply） | ✅ **已 commit（2026-12-07 本批）**，含 `deploy/ecs/mysql/family-tree-native.cnf` 首次入库；`TZ` 仍未进现网（见 §17.5 实测） |
| A | 换装 `/opt/family-tree/backup.sh` 为原生实例口径，并产出可验证的 8.0.46 dump | 写实例文件系统 + 一次只读 dump | ✅ **已于 2026-12-07 11:57:37 CST 完成**（16.7 备份真空随之解除；六步取证见 §16.7 批次 A 闭环记录） |
| B | Prometheus/Grafana 从 docker 迁到宿主原生 systemd | 新增 2 个 unit + 下载二进制 | ⏸ 待授权 |
| C | 发版链路 `docker build/save` → `nerdctl`+`buildkitd`（k3s containerd） | 新增 2 个二进制 + 迁移 `app-base` 镜像 | ⏸ 待授权，须先演练一次完整发版 |
| D | 剩余脚本换装：常驻两个（`/opt/family-tree/ft-sentinel.sh`、`/usr/local/sbin/ft-boot-recover.sh`）+ 无常驻三个（`ecs-setup.sh`、`ft-preflight.sh`、`ft-release-check.sh` 随取随用）+ 两个 unit 的 `After=/Wants=docker.service` 清理 | 替换 `/usr/local/sbin` 与 `/opt/family-tree` 下的脚本；`ft-boot-recover` 换装须 `systemctl restart` 空跑复测 | ⏸ 待授权（§10 落位表与 §16.7 hash 同步改）。**`backup.sh` 不在此批**——已随批次 A 于 2026-12-07 11:57 换装，其实例版仍留 2 处 docker 引用（`FT_BACKUP_TARGET=container` 的锚点分支，属有意保留） |
| E | 卸载 dockerd + 删 compose 锚点栈 + 回收 `/var/lib/docker`（7.7G） | **不可逆**（回滚锚随之消失） | ⏸ 待授权，且必须在 A/B/C/D 全绿之后 |
| 时区 | drop-in 改 `+08:00` + 重启 mysqld + 57 列回填 + JVM `TZ` 上线 | **写生产数据**（一次约 1.5~4min 停写窗口） | ⏸ 待授权，须先定夺 17.6 那个不默认替你选的点 |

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

| 步 | 动作 | 判据（写进当轮记录） |
|---|---|---|
| 1 | 手工 dump 原生库到 **`/opt/family-tree/backup/`（单数）**，确认头部 `Server version 8.0.46` | sha256 落纸；这是本次唯一回滚副本。**落点必须是单数目录**：`backup/` 不受 `backup.sh` 管辖，历次命名份与 `.sha256` 全在此处（实测含 `family_tree-pre-cutover-20261206-220310.sql{,.gz,.sha256}` / `family_tree-native-verify-20261206_220801.sql.gz` / `family_tree-pre-hostmig-…`）；而 `backups/`（复数）是 cron 落点、末段带 `find … -name 'family_tree_*.sql.gz' -mtime +7 -delete`，**下划线命名**的份满 8 天即被静默删（实测该目录里 `family_tree_native_20261207_11*` 两份就是这种命名，`family_tree_20261130_030001` 因恰好 7.0 天当轮未被删，次日即删） |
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

两处注入都已落在仓库批次 0：[`Dockerfile`](../../Dockerfile) 的 `ENV TZ=Asia/Shanghai`（**只对重建后的新镜像生效，v103 镜像里没有**——实测该进程 `TZ=[]` 即反证）+ [`deployment-blue.yaml`](k8s/deployment-blue.yaml) / [`deployment-green.yaml`](k8s/deployment-green.yaml) 的 `TZ` env（两份清单已用 YAML 解析复验：容器 `env` 键名依次为 `SERVER_PORT` / `TZ`，`envFrom` 仍是 `ft-app-env`，`strategy=Recreate`；蓝槽 image `v102-local`/replicas 0、绿槽 `v103-local`/replicas 1。**现网两个 deploy 的 `env` 实测只有 `SERVER_PORT`，即 `TZ` 尚未 apply**，且 `ft-app-env` 的键名清单里**没有 `TZ`**，故不存在同名覆盖冲突）。JVM 用 `Asia/Shanghai` 与 MySQL 用 `+08:00` 的不对称是**有意的**：中国大陆自 1991 年后无 DST，本库不存在 1986–1991 年的时间戳，两者等价；而库侧的具名区时区因 tz 表为空会**静默变 NULL**（见 17.2），没有第二条路可走。

### 17.6 一个不默认替你定的点

**57 个历史列到底回不回填。** 两个选项的真实差别：

- **回填（推荐）**：历史行与切换后的新行同口径，页面上"祖先 2025-03-05 14:00 录入"就是当时真实的 CST 时刻。代价：一次不幂等的生产数据 UPDATE（需先 dump），且切换前那份 dump 与旧镜像从此带混合语义（见 17.4 末段）。
- **只往前（不回填）**：零数据改写、随时可回滚。代价：**1678 条操作日志 + 246 个节点 + 211 个成员等全部历史时间戳在页面上永久比真值早 8 小时**，且"标记为我""提案过期"这类按时间比较的功能会带着 8h 偏差继续跑。

按"用户可见数据一致性优先"我默认按**回填**编排，但这属生产数据迁移，**要你在 17.0 批次表上点名才动**。

### 17.7 删除 docker：四项当场拦路（都实测过）

「mysql 和 redis 切换之后直接删除 docker」的前提是这四件事先有着落，否则删的是生产能力而不是残余：

| # | 拦路 | 实测证据 | 后果 |
|---|---|---|---|
| 1 | ~~**备份真空**~~ **已解除（2026-12-07 11:57，批次 A）** | 换装前：cron `0 3 * * * /opt/family-tree/backup.sh`（`/var/spool/cron/root` 第 3 行）指向的实例版第 14 行硬编码 `docker exec family-tree-mysql`；`-mtime -3` 窗内 4 份 dump 头部全是 `Server version 8.0.27`。换装后：实例版 sha256 `48f20308ff9ce59b` = 工作树版，默认走 `/root/.my.cnf` + unix socket 直连原生 3306，产出份头部 `8.0.46` 且含现网最新 `operation_log` id=3633（六步取证见 §16.7 末尾） | ~~删 docker 当天，"唯一在跑的自动备份"变成一条必然失败的命令~~ 删 dockerd 后 cron 不再受影响；**但 8.0.27 那批历史份仍是锚点副本，不可当作现网回滚件** |
| 2 | **监控栈本身就跑在 docker 上** | `family-tree-prometheus`（`prom/prometheus:v2.53.0`，host network，`--web.listen-address=127.0.0.1:9090`，`restart=unless-stopped`）与 `family-tree-grafana`（`grafana/grafana:11.1.0`，`GF_SERVER_HTTP_ADDR=127.0.0.1`，`:3000`）由 `/opt/family-tree/docker-compose.monitoring.yml` 管；`rpm -q grafana prometheus` = not installed、无 `prometheus.service`、无 `ft-monitoring-boot.service` | dockerd 一停，Prometheus/Grafana 一起没，§15.5 的发版后 `up{slot}==1` 断言同时失效。批次 B 迁原生时**沿用 §15 落点表同一对 tag**（复核结果：§15 第 731 行记录的 `v2.53.0` / `11.1.0` 与实例实测**完全一致**，无漂移；本批次早期口头提到的 `v2.55.1` / `11.4.0` 是我误记，非文档失真） |
| 3 | **发版链在 docker 里** | §4b/§4c 的 `docker build -t family-tree:vNNN-local .` 以 `FROM family-tree:app-base` 起，`app-base`（192MB）**只在 docker 镜像库**；k3s containerd 有 20 条 `docker.io/library/family-tree:*`（v85…v103）但**没有 app-base**，故 `docker save \| k3s ctr -n k8s.io images import -` 这一步不能省 | 直接删 = 下一次发版做不了。迁 `nerdctl`+`buildkitd` 时版本必须配 k3s 的 containerd **1.7.27**（用 nerdctl-full **1.7.x**，不是 2.x），并先把 `app-base` 导入 `k8s.io` 命名空间。`https://github.com` 实测 200 可达，二进制可现场下 |
| 4 | **脚本与 systemd 单元仍调 docker** | 工作树计数：`ecs-setup.sh` 35、`ops/ft-boot-recover.sh` 17、`ops/ft-firewall-guard.sh` 7（实例版 57）、`ops/ft-preflight.sh` 7、`ops/ft-release-check.sh` 6、`ops/ft-sentinel.sh` 4、`backup.sh` 2；常驻单元 `ft-boot-recover.service`、`ft-firewall-guard.service` | 删完这些脚本会在开机自愈链里静默失败——最坏情形是重启后 ZONE_CONFLICT 复发而 `ft-boot-recover` 已看不见数据面 |

**唯一的好消息（也已实测）**：`k3s.service` 对 docker **0 引用**（`After=` 只有 `network-online.target`），pod 走自己的 `/run/k3s/containerd/containerd.sock`（containerd `v1.7.27-k3s1`），nginx 反代的是 `hostNetwork` 的 `127.0.0.1:809x`。⇒ **删 dockerd 不动在跑的应用，也不动蓝绿回滚锚（v102/v103 镜像都在 containerd 里）**。另外 `/var/lib/docker` 是 **7.7G**，且经 fstab 第 20 行 `/data/docker /var/lib/docker none bind 0 0` 落在数据盘 —— 卸载后要一并回收这条 bind 与 `/data/docker`，否则 7.7G 白占。

批次顺序按影响面升序即 17.0 表的 A → B → C → D → E（时区批次可与 A~D 并行，但**必须早于 E 里对锚点的删除**，因为 dump 一旦要回滚，唯一完整副本只能落在原生库上）。
