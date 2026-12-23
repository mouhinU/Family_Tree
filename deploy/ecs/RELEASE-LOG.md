# Family Tree ECS 发版记录

本文件是 Family Tree ECS 生产环境的独立发版台账，按发布时间倒序登记。发版操作流程见 [RELEASE-SOP.md](RELEASE-SOP.md)。

## 登记要求

从 2026-11-27 起，每次发版必须登记以下信息：

- **发布时间**：实际切流完成的 CST 与 UTC 时间，精确到秒，不能只写日期。
- **发布内容**：用户可读的功能、修复或配置变更摘要。
- **版本与代码**：发布版本、commit、镜像及 jar 的 SHA256。
- **部署过程**：发版前数据库备份、部署槽位、切流时刻、回滚锚。
- **验收结果**：测试数量与结果、旁路验收、哨兵、公网检查、会话连续性及日志检查。
- **遗留事项**：未完成验收、已知问题或切流期预期异常；没有则填写“无”。

不得在台账中记录密码、AccessKey、会话 Cookie、完整个人信息或导出数据。

---

## v110 — V51 婚姻双历法批 + 生日提醒弹窗单行化上线，蓝绿零停机

| 项目 | 内容 |
|---|---|
| 授权与时刻 | 用户原话 **「之前的修改发布ecs 代码推仓库」**（同句含 ECS 发版与仓库 push 的点名授权）。切流完成＝nginx `systemctl reload` **2026-12-23 21:42:13 CST / 13:42:13 UTC**；发版前备份 **21:34:56**、`apply` **21:39:56**、pod ready **21:41:36**（**97s**、restarts=0、容器内 `Started WebApplication in 81.21 seconds`）、Flyway V51 落库 **21:40:54**。按 §11.2 蓝绿互切，**停机 0s**。 |
| 发布内容（用户可读） | ① **婚姻设置保留录入历法**：结婚／离异日期在填写时可选阳历或阴历，系统按所选口径换算另一侧展示，且只把「重复口径」落库（农历串仍一律由阳历真值派生）——新列 `family_relation.marriage_calendar` 与 `family_relation.divorce_calendar`；② 人物详情弹窗的配偶行回显 `marriageCalendar` / `divorceCalendar` 标记，DTO／VO／领域视图同批贯通；③ **生日提醒弹窗单行化**：每条成员一行展示完全（姓名／农历生日／下次生日／将满／倒计时五列 grid），≤560px 隐藏「将满」列，窄屏不再折行溢出；④ 前端资产 `modal-node.js`、`modal-birthday.js`、`css/style.css` 同批 bump 到 `?v=20261223a`。 |
| 版本与代码 | 代码分两批 commit：**`5ab120c81d5b16b86d76442e5d5cd3d20f84b5f2`**（V51 婚姻双历法批，18 文件 / **+275 / −29**，含双侧 `db/migration/{h2,mysql}/V51__add_relation_calendar.sql` 两支新增）与 **`d30f829f229cc611535348b7cef1a0745f2328b1`**（生日弹窗单行化批，3 文件 / **+91 / −14**＝`css/style.css` +71、`js/ft/modal-birthday.js` 30、`index.html` 4）。两批已 push，`git ls-remote` 复验 `origin/main` = `d30f829f229c…`、`git status -sb` 无 ahead（本轮走 HTTPS，与既记「HTTPS push 不可用」相左，属该通道已恢复）。**清单 #33 的同步点本轮已核**：`MysqlPersistenceIntegrationTest.LATEST_MIGRATION_VERSION` 由 `50` 上抬为 **51**，且由 V51 代码 commit `5ab120c` 同批携带（**非事后补改，也不存在 V50 批欠账**——`acb0485` 当时已把它上抬为 50）——全仓 `grep` 该常量的硬钉仅此一处，且该类受 `@EnabledIfEnvironmentVariable(MYSQL_IT_ENABLED)` 门控，H2 侧与 jar 不受影响。门禁与用例：全量 `./mvnw -B clean verify` **BUILD SUCCESS** ×1 / BUILD FAILURE 0、五模块全 SUCCESS（Total 03:03、Finished 2026-12-23T21:34:04+08:00，`/tmp/ft-e2e/verify-v110.log`），用例 **1221** ＝ common 38 / domain 159 / infrastructure 126 / application 598 / web 300（6 跳过为默认关闭的 MySQL IT），`You have 0 Checkstyle violations` ×6、`Rule violated` 命中 **0**、`All coverage checks have been met` ×5。打包同源：`find family-tree-*/src -newer app.jar`（java/js/html/sql/yml/xml）命中 **0**。jar = **140,630,052B** / sha256 `1ebca025f2375a811917589ee98a753a9c924d35c3dce55f6f5e8fe95318a31a`，相对在任 v109 的 `b50e0fa06520c4cf…`（140,625,814B）**+4,238B**，且 jar 内 `db/migration/mysql/` 与 `db/migration/h2/` 各 **51** 支（v109 为 50，`unzip -l` 实测 `BOOT-INF/classes/db/migration/mysql/V51__add_relation_calendar.sql` 2,061B 在场）⇒ **产物 delta 非零**，不触发「纯文档提交零 delta 即拒发」。 |
| 护栏非空跑自证 | 第 6 例的转红证据取**反向注入**，不以"整仓 verify 绿"充当：向 mysql 侧 V51 追加第三条 `ALTER TABLE family_relation ADD COLUMN bogus_calendar INT DEFAULT NULL`，`MigrationConventionTest` 由 6 例全绿变为 **`Tests run: 6, Failures: 1` / BUILD FAILURE**，失败点即 `relationCalendarColumnsAlignAcrossBothDialects`（[MigrationConventionTest.java:233](../../family-tree-web/src/test/java/com/mouhin/family/tree/web/integration/MigrationConventionTest.java#L233)），消息 `mysql 侧 V51 只应补这两条录入历法列 ==> expected: <[divorce_calendar, marriage_calendar]> but was: <[marriage_calendar, divorce_calendar, bogus_calendar]>`（`/tmp/ft-e2e/inject-v51b.log`，RC=1）。随后 `git checkout --` 复原并 `cmp` = BYTE_EQUAL（sha256 `7765e9f633178d25188f676ee0759b8d4199940ee1033977c59bda200592db4c`）、复跑回到 **6 例全绿 / RC=0**（`/tmp/ft-e2e/restore-v51.log`）。**首轮注入作废留档**：反引号写在 zsh 双引号内被命令替换，落盘的是无列名的 `ALTER TABLE  ADD COLUMN  INT …`，测试照常 6 例通过——该轮 RC=0 不是"护栏失效"而是"注入未落地"（AGENTS.md 红线与既有实验纪律同条），改 `'…'` 引号 heredoc 重做才有上述转红。两列的**真实落库**只取现网只读读数证明（V51 行 `success=1` + 两列 `int NULL`，见下行的预检/复验链）；`MYSQL_IT_ENABLED=true` 的门控类本轮**未跑**，故常量 `51` 那条断言在本轮无当次执行证据，只由同 commit 携带与 CI 的 `mysql-integration` job 兜底（该 job 另有偶发假红史）。**该兜底已于同批 push 后兑现**——见本段末「CI 复跑结论」行：job `158651480423` 于 2026-12-23 22:12:25 CST `success`，其末步断言 surefire `tests` 大于 0 且 `skipped` 为 0，即常量 `51` 的顶版断言在真实 MySQL 8 上实跑通过。 |
| §4c 四项自检 | ① 镜像挂载 `/mntA-v110`（snapshot `sha256:b37ff832…`）直读 `/app/app.jar` = `1ebca025…` == `/data/family-tree/buildctx/app.jar` == 本机产物（用后 `unmount` + `rmdir`；镜像仍是 distroless 形态无 `sh`）；② `k3s ctr -n k8s.io images ls` 中 `v110-local` 命中 **1** 条 / **306.0 MiB**；③ Config 与基座 `app-base`（manifest `sha256:44cfc6b8…`）对照——`Entrypoint`（五项 `java -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 -jar app.jar`）、`WorkingDir=/app`、`ExposedPorts={'8090/tcp': {}}`、`Env`（五项，含 `SPRING_PROFILES_ACTIVE=prod`、`JAVA_OPTS=-XX:+UseContainerSupport`）、`Cmd`、`Labels` **逐字相同**；唯一不等的是 `User` 键——基座为 `""`、本镜像**缺该键**，属两份 manifest 的序列化差异（`app-base` 是 `application/vnd.oci.image.manifest.v1+json`、`v110-local` 是 `application/vnd.docker.distribution.manifest.v2+json`），语义同为默认 root，**不是**本批新增 `USER` 指令；④ 层数 **base=1 → v110=2** ＝ 基座 + 1。镜像 `docker.io/library/family-tree:v110-local`、manifest **`sha256:8923392cd7429209daeb8fbf48b480b5b1a4fed081ace750517df608621200a7`**、config **`sha256:aae830c7c8265d235c170ae687b44d192f380bfd6cee27e9788d54f4482ab705`**。构建链（纯 buildkit，实例 dockerd 已随 §17 批次 E 卸载）：`workbench upload` jar 与 `Dockerfile.app`（配方未动，仍 **`5f00dcedd98b361b6e0d0c4e9bc56ce61f0750878927cd3ed8799db65a3e0f37`**）→ `mv -f Dockerfile.app Dockerfile` → `buildctl --addr unix:///run/buildkit/buildkitd.sock build --frontend dockerfile.v0 --local context=/data/family-tree/buildctx --local dockerfile=/data/family-tree/buildctx --opt filename=Dockerfile --output type=image,name=docker.io/library/family-tree:v110-local,unpack=true`（`#5 resolve …app-base@sha256:44cfc6b8…` 60.0s **CACHED**、`#6 COPY` 0.8s、export 10.4s、unpack 1.9s，产物直落 `k8s.io` 无导入步骤）。**⚠ 探针踩坑留档（不改 SOP 判据）**：本轮首版 ③④ 探针自行加了 `manifest["rootfs"]["diff_ids"]` 取法即报 `KeyError: 'rootfs'`——`app-base` 与 `v110-local` 两份 manifest **都没有 `rootfs` 键**；SOP §4c 记的「`content` 两跳」路线本身有效，判据改用 `len(manifest["layers"])` 判层数、`config` 子对象逐字段判 Config。 |
| 部署过程 | 预检（只读，21:39 CST）：**蓝槽 8091 在任** `v109-local` / `health=200`、**绿槽 8092 空闲** `v108-local` / `health=200`、两槽 `replicas=1 / ready=1`、`nginx_80=301`、`schema_top=**50** / tables=35`、`proxy_pass` 现值 `8091`=**3** / `8092`=**0**、`/dev/vda3` 17G/40G（**46%**）、`Mem available 1517MB`、mysqld 与 redis `active + enabled`（宿主原生 8.0.46 @`127.0.0.1:3306` / redis @`6379`）、`SPRING_PROFILES_ACTIVE=mysql`。备份（§2，21:34:56）：`/opt/family-tree/backups/family_tree_native_20261223_213456.sql.gz`（**87,123B** / sha256 **`3de0f6626caa5c42966eae26305cb05e4e64ebec15c30865d0092091e2c4db0a`** / `gzip -t` = **GZ_OK** / 首行 `-- Server version 8.0.46` 证取自宿主原生主库 / `CREATE TABLE` **35** / 中文家族名可读）＋ `config-20261223_213456.tar.gz`（**112,140B** / sha256 `aa97e5281bb4fbbbf366c3c9ae2e94f3f7a7d3b260bbd1659eade7c8b79118e8` / sources 20 / members 26）。该 dump 早于 V51（21:40:54）⇒ **第 3 级复原点＝V50 态**。空闲槽改写：`deploy/ecs/k8s/deployment-green.yaml` 的 image tag `v108-local`→`v110-local`（改前仓库与实例同为 `b1ca02eeef8c15fc…` / 1,750B，改后同为 **`0c44c74e1062d7d684ae4d52564798df951a4184503cf5fc234901f3cdf734eb`** / 1,750B；旧件留档 `/opt/family-tree/k8s/deployment-green.yaml.bak.pre-v110-20261223_213940`）→ `apply` 21:39:56 → `rollout status --timeout=180s` 收敛 21:41:36。 |
| 迁移执行（V51） | **由起槽（绿槽 8092）在启动时自动执行**，`installed_on=2026-12-23 21:40:54`：现算 `schema_top=51 / rows=51 / success=51`、V51 行 `success=1` / `description=add relation calendar`；列侧 `family_relation.marriage_calendar` 与 `family_relation.divorce_calendar` 均为 **`int NULL`**（`column_default=NULL`）、表数仍 **35**。V50 行（2026-12-22 20:58:31）与 V49 / V48 行未动、无需 `repair`。旧槽 `v109-local` 的 DO 与 SQL 不引用这两列 ⇒ §11.3「破坏性迁移禁用蓝绿重叠」条件不适用，走零停机正确；纯追加列亦**不产出反向件**（`DROP COLUMN` 即逆操作，现网无依赖该两列的历史写入路径）。**⚠ 取证口径新发现**：Flyway 自身的日志行**不落** `/opt/family-tree/logs/family-tree.log`（该文件 `grep -ci flyway` = **0**），起槽迁移的判据只能取 `flyway_schema_history` 行 + 启动时间窗（21:40:13 起、21:41:28 就绪）。 |
| 切流 | 备份 `/opt/family-tree/family-tree.conf.bak.pre-v110-20261223_214300`（8,356B / **`303b7cf8143720df72824528665abfa6f9ce2d293030da93c8a642ed65487ecb`**；改前 live 与 APP_DIR 副本 `cmp` 等值 = `LIVE_EQ_APPDIR_COPY=YES`）→ `sed` 只替换定式 `proxy_pass http://127.0.0.1:8091;` 的 **3 处**为 8092（复确认 `8091`=**0** / `8092`=**3**；⚠ 该 conf 第 13 行注释含「8091/8092」字样，sed 定式**必须带 `proxy_pass` 前缀**，否则把注释一并改掉）→ `nginx -t` 绿才 `systemctl reload nginx`（**21:42:13**）→ 同步 `/opt/family-tree/nginx-family-tree.conf`，两件同 sha **`1676f1668881636dd0d741c62cc2195f0dda24017458b5fec3d6fa45e5ee78d8`** / 8,356B（⚠ 与 v109 段登记的"改前"值逐字同 sha——两轮间只把端口字面量在 8091／8092 间来回改，故 sha 一致不等于 conf 未变，判据用 `grep -c`）。 |
| 验收结果 | 旁路电池按 §10 纪律就地扩三项：新增 `check_status /css/style.css?v=20261223a`、`/js/ft/modal-node.js?v=20261223a`、`/js/ft/modal-birthday.js?v=20261223a` 三条，并加 `.birthday-list`（`grep -qF`）、`buildDatePayload`、`birthday-row` 三条内容断言与页面侧 `?v=` grep；探针用户名 `__v109_sidecar_missing__`→`__v110_sidecar_missing__`。规模 **23 → 26 项**（机判口径 `grep -cE '^ *check_'` 现算＝**23 个 `check_status` ＋ 3 个 `check_method`**，其中各含 1 行函数定义；调用点实测 22 条 `check_status` + 2 条 `check_method`，加上 2 条直写 `echo "OK …"` 恰得运行期 **26 条 OK**，两种口径同值系本批巧合，v109 为 23 项＝20＋3 与运行期 23 条 OK（19+2+2）亦同值），源头见 SOP §10 该行。脚本 sha256 `1b96b3306489c7ba…` / 5,177B → **`1ced99116a944911cc89af0e00a1880039870e8cd0555417f875a87f31bda164`** / **5,830B**（`git diff --stat` = 13 insertions / 4 deletions），`sh -n` 通过。已装 `/opt/family-tree/ft-sidecar-accept.sh`（旧件 `.bak.pre-v110-20261223_214147`；装前实例值 == 仓库 `6c26207` 版逐字节等值＝**无既存漂移**，装后与旧件 `cmp` = DIFF 且新值与仓库等值）。**反证**：同脚本打仍为 v109 的 8091 → **rc=1**、`OK` 仅 **5** 条、精确停在 `OK /index.html 200` 之后的 `modal-node.js?v=20261223a` 断言，证明新断言真有射程。**正向**：`sh /tmp/ft-sidecar-accept.sh 8092` → **26 条 OK** ＋ `FT_SIDECAR_ACCEPTANCE_OK port=8092`、**rc=0**。哨兵（切流后现跑）：`mode=k3s base=http://127.0.0.1:8092` ＋ mysql/redis 建连 OK ＋ `health=200` ＋ 假凭据登录 0s 返回 400，四行 OK、**rc=0**。 |
| 公网复验 | 判据取自**本机外网**（非实例回环）：`https://msjzp.xyz/home.html` **200** / 16,381B / `http_version=2` / `remote_ip=8.153.176.50`、`/index.html` **200** / 13,546B、`/login.html` **200** / 7,260B；`http://msjzp.xyz/` → **301** 至 `https://msjzp.xyz/`。**入口与旁路同件**：经 443 取的 `/index.html` 与旁路 `127.0.0.1:8092/index.html` `cmp` **逐字节相同**（`same_via_entry_and_sidecar=YES`）＝流量确落在 v110。现网 `?v=` 实值：`modal-node.js` / `modal-birthday.js` / `style.css` 均 **`20261223a`**，`modal-family.js` 仍 `20261222a`（本批未动）。静态资产（经 443 入口）：`/js/ft/modal-node.js?v=20261223a` 200 / **80,858B**（`buildDatePayload` 等命中 **10**）、`/js/ft/modal-birthday.js?v=20261223a` 200 / **2,420B**（`birthday-row` 命中 **2**）、`/css/style.css?v=20261223a` 200 / **138,879B**（`.birthday-list` 命中 **10**）、`/js/ft/birth-calendar.js?v=20261222a` 200 / 13,133B（`getCalendarCode` 命中 **2**）。ICP `鄂ICP备2026074959号-1` 逐页实测命中 home **1** / login **1** / index **0**，`footer-icp` 命中 home **1** / index **0** / login **0**（**⚠ 订正 v109 段的「`footer-icp` 3」**：该值取自跨页累计，按逐页 `grep -o … \| wc -l` 真值是 footer 仅出现在 `/home.html` 一次）。`/api/auth/status` 200、`/api/menu/current` **401**、`/actuator/health` 经入口仍 403（§10 nginx 内网 allowlist 的既有设计，非本批回归）。 |
| 会话与落槽证据 | `session:write:*` **0 键**＝无残留写锁、无需逐键 `del`；`spring:session:*` **0 键**＝空闲窗，按 §11.2 第 5 步「既不能当证据也不能当反证」，落槽判据改用**线程名**：`family-tree.log` 内 `^2026-12-23 2[12]:.*http-nio-8092` = **35** 行、同前缀 `http-nio-8091` = **0** 行。redis db0 共 **5** 键且全属本轮探针产物（`login:attempt:__v110_sidecar_missing__`、`login:attempt:__sentinel__`、三条 `rate:limit:auth-ip*` / `auth-ip-slow*`）＝本轮无真实会话写入，属空闲窗而非会话丢失。Prometheus：`up{job="family-tree"}` 下 `127.0.0.1:8092`（slot=green，新在任）与 `127.0.0.1:8091`（slot=blue，回滚锚）**均 =1**＝两槽皆活、§11.3 第 1/2 级阶梯就绪。`/opt/family-tree/logs/family-tree-error.log` mtime 仍 **Dec 12 11:44**、`^2026-12-23 2[01]:` 前缀的 ` ERROR ` 命中 **0**＝起槽与切流窗口零新增 ERROR。本轮生产副作用仍只有旁路／哨兵假凭据写入 `operation_log` 的 `LOGIN_FAIL` 审计（21:35 后 **2** 行）。 |
| 实例侧文档副本 | 本批涉及五件：`RELEASE-SOP.md`、`RELEASE-LOG.md`（即本件）、`deploy/ecs/README.md`、`k8s/deployment-green.yaml`，另 `ops/ft-sidecar-accept.sh` 按 §10 落位表装到 `/opt/family-tree/`。manifest 在 `apply` 前（21:39 CST）即已落位并现算与仓库同值 **`0c44c74e1062d7d6…` / 1,750B**＝green `replicas=1 / ready=1 / v110-local`；blue 件本批未动，仓库＝实例同为 **`d1361fe3e9117416…` / 1,746B**＝`v109-local`＝live blue `replicas=1/1`（切流后 `k3s kubectl -n prod get deploy` 两行读数实测）⇒ **两份 manifest 与 live 逐槽等值，照件 `apply` 既不降级也不越级**；脚本 21:41 落位（见验收行）。三件文档的重传留档后缀、`cmp` 结果与现算 sha 记在本表末尾的「文档同步补写」行——**本段不钉 SOP／LOG 自身的 hash 与字节数**（本段正被编辑即失真，见 [RELEASE-SOP.md](RELEASE-SOP.md) §16.8 的自指规则）。**⚠ SOP §10 的「照 manifest `apply` 会重跑 Flyway」语境已再次翻新**：现网顶版与仓库同为 **V51**，照件 `apply` 不再产生迁移，`validate` 亦不再报「resolved migration not applied」。 |
| 回滚 | **第 1 级（秒级）**＝`cp -p /opt/family-tree/family-tree.conf.bak.pre-v110-20261223_214300 /etc/nginx/conf.d/family-tree.conf` + `nginx -t && systemctl reload nginx`；蓝槽 `v109-local` 现 `replicas=1 / ready=1`（未缩 0），该件指回 8091 即生效、**无需先 scale**。**第 2 级（分钟级）**＝蓝槽 pod 仍在跑，**不需数据层复原**——V51 只加两条列，v109 的 DO／SQL 不引用，起旧槽既不报未知列也不改变可见集；代价仅是失去婚姻历法口径与本批前端资产。green 清单旧件 `.bak.pre-v110-20261223_213940` 可 `apply` 回 `v108-local`（更旧锚）。**第 3 级（恢复 `family_tree_native_20261223_213456.sql.gz`，V50 态）仍未演练、需点名授权**（沿用 §11.3；反向件按用户既有裁决「V49 之后不需要到 V48」不产出）。 |
| 本次执行后仍剩余 | ① **蓝槽 `v109-local` 现 `replicas=1` 作秒级回滚锚**，缩 0 属生产写、**待点名授权**（上一轮同类缩容已被拒）。② §11.3 **第 3 级回滚演练**仍未实做。③ 本批改动的 `modal-node.js` 与 `modal-birthday.js` **未纳入 `ci.yml` 的 `node --check`**、也无 `.test.cjs`（台账 Part F）。④ **内置浏览器前端实测**（婚姻历法切换的真实交互、生日弹窗窄屏不溢出）未做，本轮只验到 wire 与静态资产字节。⑤ **现网登录态写入的 `creator` 真值**仍未取证。⑥ **同人双记录 5 组**（蒙亚东 20／367、蒙斌 21／298、蒙子羽 56／304、胡兰 54／296、罗梦桃 12／305）的处置 A／B／C 待裁决——重复触发提醒的根因在读侧不按 `family_node_link` 去重。⑦ **结婚／离异日期在前端清空是 no-op**：`applyEditableFields` 的「无口径则保留原值」使清空日期不回落 NULL，属已知偏差、待点名。⑧ HSTS 批 3、`SPRING_PROFILES_ACTIVE=mysql,prod` + `cookie.secure`、公安联网备案（窗口至 2027-01-08）、Grafana `secret_key` 轮换、子域名接线、nginx 主配置 `conflicting server name` 清理、CI `mysql-integration` 假红 Re-run（需用户在 UI 点）沿用既有条目。 |
| 文档同步补写（2026-12-23 22:04 CST） | 批次 ③（纯文档同步，零 jar / 零镜像 delta）落库后重传三件实例副本：留档后缀 `.bak.pre-v110-docsync-20261223_220420`（实例本地时钟 22:04:20，`BAK_COUNT=3` 现算），落位后 `chmod 644` + `chown root:root`，三件 `sha256sum` 现算与本机 `shasum -a 256` **逐值等值**（全文件判据，强于只读前缀比对，故未另跑 `cmp`）＝SOP `10aec3cb…` / 343,548B、LOG（即本件）`97c4cdec…` / 362,372B、**README `5bf36f1a36ef54b7…` / 30,883B**（取代 v109 轮的 `e6cfc60f8580f5bd…` / 29,753B；非自指件故可钉，同步登记在 [RELEASE-SOP.md](RELEASE-SOP.md) §10 的 `/opt/family-tree/README.md` 行末）。⚠ SOP／LOG 两件的值**不作终值**——本行与 SOP §10 那行每被补写一次，二件即需再重传一轮以维持三向等值（§16.8 自指规则；等值判据恒为上传后实例现算与本机同值）；中间态（本机 22:04 版）不在实例另留档——该版随批次 ③ 一并 commit 入库，仓库 commit 即其可复原真身（同 v109 段口径）。同轮只读复测：`k3s kubectl -n prod get deploy`＝blue `1/1 v109-local`（回滚锚）／green `1/1 v110-local`（在任）；两份 manifest 与 live 逐槽等值（blue `d1361fe3e9117416…` / 1,746B、green `0c44c74e1062d7d6…` / 1,750B）、`ft-sidecar-accept.sh` 实例现算 `1ced99116a944911…` / 5,830B＝仓库工作树同值。**本批文档改动清单**：根 [README.md](../../README.md)（三处迁移口径 V50 → V51）、[AGENTS.md](../../AGENTS.md)（§0.1 技术栈行与两段计数取证、C1 新增 V51 子弹、A11 复跑记录、§C 转换器段与机判表、附录 A 新增 V51 行、附录 B 迁出说明）、[docs/](../../docs) 七份分册（data-and-migration §一 §三 §四、known-version-pitfalls §2 §4、tech-stack、architecture-decisions 的历法列口径行与 ADR-009、code-review-checklist §迁移、testing-guideline §1 §7、agents-md-gap-remediation §2 §8 与新节「V51 婚姻双历法批复跑口径（2026-12-23）」）、本件 v110 段与 SOP 的 §9 发布登记表 v110 行、§10 落位表、§11.3 迁移条目。**同批订正的三处不实表述**：① SOP §11.3 的 V51 条原写「本轮已修 `LATEST_MIGRATION_VERSION` 50→51 的漏同步」——`git log -S 'LATEST_MIGRATION_VERSION = '` 实测 50 由 `acb0485`（V50 批）、51 由 `5ab120c`（V51 批）**同批携带**，不存在 V50 欠账，已改写；② 本段「护栏非空跑自证」原称两列真实落库「另由 MySQL IT 门控类…证明」——该类受 `MYSQL_IT_ENABLED` 门控、本机那一轮未跑，证据只留现网只读读数并明说本机无该断言的执行（该盲点随后由 CI 补证，见本段末「CI 复跑结论」行）；③ [testing-guideline.md](../../docs/testing-guideline.md) §7 新子弹初稿以 `grep -c marriageCalendar family-tree-common/target/site/jacoco/jacoco.csv` 输出 0 充当「只读 POJO 中性」证据——该 CSV 只有类级行、三模块该 grep 恒为 0，属假证据，已改用 `jacoco.xml` 的行级 `mi`／`ci` 做逐行归因，并把该陷阱写进分册。 |
| CI 复跑结论（2026-12-23 22:12 CST） | 批次 ③ push 的 `4c30816` 在 Actions run `51352199469` 与 `51352199363` 上复跑：**H2 全量测试与覆盖率 success**（22:09:33–22:10:52 CST）、**MySQL 8 集成测试 success**（22:11:00–22:12:25 CST，job `158651480423`）、**镜像 smoke success**（22:10:59–22:13:03）、**qodana success**（同 run 内另计的 `Qodana Community for JVM` 判 `neutral`）；**SonarCloud Code Analysis 仍 failure——非本批引入**：`47e74b0` 与 `d30f829` 的同一 check 亦为 failure（该 check 不在本仓硬门禁内，CI 的硬门禁是 Checkstyle 与 JaCoCo 阈值），且本批为纯 markdown、未触碰 `src/`。**最有价值的一条是 MySQL job 的 success**：该 job 末步「确认 MySQL 集成测试实际执行且未跳过」按 surefire XML 断言 `tests` 大于 0 且 `failures` / `errors` / `skipped` 均为 0，正是 [known-version-pitfalls.md](../../docs/known-version-pitfalls.md) §4 那条「整类跳过冒充通过」的对策，故 `MysqlPersistenceIntegrationTest.LATEST_MIGRATION_VERSION = "51"` 的顶版断言**已有当次执行证据**（本段「护栏非空跑自证」行原先只写"本轮无当次执行"，已随本行订正）。口径边界：CI 证明的是**全新 MySQL 8 库能跑通含 V51 的迁移集**，不替代生产落库证据——后者取现网只读 `schema_top=51 / rows=51 / success=51`（见上）。 |

---

## 运维变更 2026-12-23 — 生产数据批：生日/忌日录入历法标注（零 jar / 零镜像 / 零迁移 delta）

| 维度 | 内容与证据 |
|---|---|
| 触发与授权 | 用户 2026-12-23 提问「为什么家庭时间线和生日提醒两个功能不是阴历排序的」；我只读取证后列出 A（标注名单）／B（重复节点对齐）／C（忌日侧同法）三项待点名，用户裸答「ABC」＝三项全授权。写入时刻 **2026-12-23 11:34:26 CST**（实例时钟），非发版、不动镜像与槽位，在任槽仍蓝槽 8091 `v109-local` |
| 为何筛不出自动名单 | 现网 `family_node` 246 行中有 birth 或 death 的 **71** 行；已存 `lunar_birth_date` 的 21 行与阳历派生值比对**不符 0 处**、`lunar_death_date` **32 / 32 全空**。根因是 [FamilyNodeApplicationService](../../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyNodeApplicationService.java) 的 `applyDateFields`：提交阳历出生日期时农历一律重算——故库里的农历串是**派生值**而非"这家人按阴历记生日"的证据，`birth_calendar` 只能人工指认 |
| 判定规则 | 健在且有出生日的 **39** 行中，排除"日＝1 或年＜1900"的疑似仅知月份/年份占位（如 1964-01-01、1899-12-31），其余一律 `birth_calendar=2`；已故者的忌日按同规则标 `death_calendar=2`。**闰月行纳入而非排除**——[LunarSolarUtil.lunarToSolar](../../family-tree-common/src/main/java/com/mouhin/family/tree/common/util/LunarSolarUtil.java) 对"该农历年无对应闰月"是退到本体月（真码实测 id 58 壬辰年闰四月廿一落 2027-05-26、id 1 乙亥年闰八月初三落 2027-09-03），本段订正前一轮我在会话内口述的"标阴历后提醒会消失"错误结论 |
| 写入内容 | `birth_calendar` NULL→2 共 **26** 行（id 4,7,8,9,10,12,14,15,16,20,21,38,50,53,54,55,56,58,63,296,297,298,299,304,305,306）；`death_calendar` NULL→2 共 **11** 行（id 1,32,35,39,47,49,67,82,127,141,307）；同批 `gmt_modified=NOW()`、`version=version+1`，`modifier` 维持现值 `sys`（实测 246 行全为 sys）。执行脚本 `/tmp/ft-bc-mark.sh`（sha256 前缀 `0127cd2569e810c3`，`set -euo pipefail`、先备份后 UPDATE） |
| 备份与前镜像 | 行级前镜像 `/opt/family-tree/backup/family_node-calendar-pre-20261223_113426.sql`（23,572B、**37** 条 `INSERT INTO`、sha256 前缀 `7854d12ebc8373a6`，`mysqldump --defaults-extra-file` 置首＋`--skip-extended-insert --complete-insert --where`）。反向件 `/opt/family-tree/backup/family_node-calendar-reverse-20261223.sql`（650B、sha256 `34eaaf9c231bc599ce854f3ef63f6aa55d947349ba445dd57cbde4a168ccd673`，本机与实例逐字节等值）；反向件成立的前提已实测——这 37 行的 `birth_calendar` 与 `death_calendar` 改前值**均为 NULL**，故回退即置 NULL |
| 生效链自证 | 提醒为**读时计算**：生日/忌日链路的 `BirthdayReminderApplicationService` / `BirthdayReminderDomainService` / `BirthdayReminderController` 三处 grep `@Cacheable` 与 `redisTemplate` 命中 **0**，全仓 `@Scheduled` 仅 `CrossFamilyLinkProposalApplicationService` 一处（与提醒无关）⇒ 改口径即时生效，不需发版、不需重启、不动切流 |
| 复测（真码复算） | 复算方式＝`java -cp family-tree-common/target/classes:lunar-1.7.8.jar`（JDK 21.0.11）直接调 `LunarSolarUtil.nextOccurrence`，不用 JS 近似。分布：`birth_calendar` NULL 242→**216** / =2 3→**29** / =1 仍 **1**；`death_calendar` NULL 246→**235** / =2 0→**11**；总行仍 **246**。未来 30 天生日窗口 **12 → 11 条**，位次改变者：罗梦桃 id 12 由 2026-12-23（当天）退到 2027-12-01 出窗、蒙斌 id 21 与 298 由 2027-01-08 提前至 2026-12-31、蒙永华 id 8 由 2026-12-24 移至 2026-12-31；两口径落点不同的健在行 **25 / 26**。未来 30 天忌日窗口 **20 → 20 未变**，因窗口内 20 条忌日的死亡日全是 day=1 占位、按规则未标 |
| 已知偏差与回退口径 | ① 本批按"该家族整体按阴历过生"推定（依据：用户此前自标的 3 行 `birth_calendar` 全为 2，仅 1 行为 1），**若某位家人实际按阳历过**，须把该 id 回退为 NULL 或 1——最典型是 id 12 罗梦桃（1968-12-23＝戊申年冬月初四）今天起不再出现在提醒里；② 整批回退直接跑上面的反向件；③ 取证暴露的重复节点 **5 组**（蒙亚东 20／367、蒙斌 21／298、蒙子羽 56／304、胡兰 54／296、罗梦桃 12／305）中仅 20／367 已随本批口径对齐，其余同人双记录会**重复触发提醒**，合并属破坏性写、待点名 |
| 本次执行后仍剩余 | 登录态前端实测（需你在浏览器手登，我无凭据）；时间线"按农历月份分组"新视图（绝对日期列表按农历全序与按阳历同序，单调性所致，见 ADR-009）；31 行占位日期（生日侧 10／忌日侧 21）不纳入治理——用户 2026-12-23 口径「先不管，维护后自然有值，未维护前按给的值转换」；该口径现码已成立且零改动：`src/main` 对 `day=1`／年＜1900 的特殊分支命中 **0 文件**，且界面补日期不会冲掉本批口径（前端 `FT.birthCalendar.init` 以现存值预填、后端 [FamilyNodeApplicationService](../../family-tree-application/src/main/java/com/mouhin/family/tree/application/service/FamilyNodeApplicationService.java) 的 `applyDateFields` 在未提交历法字段时保留原值）；`anniversary_calendar` 侧仍 0 行（`family_anniversary` 表空）；§11.3 第 3 级回滚演练；绿槽缩 0 |

---

## v109 — V50 农历口径批上线（忌日/纪念日按录入历法重复、时间线与生日提醒按农历序），蓝绿零停机

| 项目 | 内容 |
|---|---|
| 授权与时刻 | 用户原话 **「部署ECS」**（承接同批的「先针对修改点全部验证」与「本次是否sql变动」两问）。切流完成＝nginx `systemctl reload` **2026-12-22 20:59:46 CST / 12:59:46 UTC**；发版前备份 **20:52:37**、`apply` **20:57:37**、pod ready **20:59:13**（**96s**、restarts=0）、Flyway V50 落库 **20:58:31**。按 §11.2 蓝绿互切，**停机 0s**。 |
| 发布内容（用户可读） | ① **忌日提醒按逝者的录入历法重复**并下发农历口径（新列 `family_node.death_calendar`）；② **纪念日按录入历法重复**（新列 `family_anniversary.anniversary_calendar`）；③ **时间线与生日提醒列表改按农历排序**；④ 前端录入表单新增阳历/农历切换组件 `js/ft/birth-calendar.js`（`?v=20261222a`，`modal-node/family/anniversary/birthday/tools` 五个 js 同批 bump），DTO/VO 新增 `birthCalendar` 与农历展示字段；⑤ 领域侧农历换算收敛到唯一工具类 `common.util.LunarSolarUtil`（删去与之职能重复、`src/main` 与 `src/test` 引用均为 **0** 的 `common.util.LunarDateUtils`）。不变式仍是「**阳历日期为唯一真值、农历一律派生**」——两列只存"重复口径"（1 阳历 / 2 阴历，NULL 视为未记录按阳历重复），不存农历日期本身。 |
| 版本与代码 | 代码批 commit **`acb0485`**（54 文件 / **+1298 / −509**，含 `db/migration/{h2,mysql}/V50__add_death_and_anniversary_calendar.sql` 两支新增、`DeathAnniversaryDomainServiceTest` 新增、`LunarDateUtils` 删除），提交后 `git status --porcelain \| grep -c family-tree-` = **0**；本批文档改动随后单独 commit+push（**其 hash 不在本行钉**，理由见 [RELEASE-SOP.md](RELEASE-SOP.md) §16.8 的自指规则）。测试与门禁：最后一次源改动 mtime **15:56:54** 早于全量 `./mvnw -B clean verify` 收尾 **15:59:11**（`/tmp/ft-e2e/verify-final.log`，**BUILD SUCCESS**、01:56），用例 **1215**＝common 38 / domain 159 / infrastructure 126 / application 593 / web 299（6 跳过为默认关闭的 MySQL IT），Failures 0 / Errors 0；五模块 `All coverage checks have been met`、Checkstyle 六段 `You have 0 Checkstyle violations`。打包 jar 与送检树同源：`find family-tree-*/src -newer app.jar`（java/js/html/sql/yml/xml）命中 **0**。jar = **140,625,814B** / sha256 `b50e0fa06520c4cfb81fddb63ae2f2b90fc0835c0f8a8b219a0247de237afe72`，相对在任 v108 的 `8bd214360170…`（140,617,474B）**+8,340B** 且 jar 内 `db/migration/mysql/` 由 **49 → 50** 支 ⇒ **产物 delta 非零**，不触发「纯文档提交零 delta 即拒发」的门槛。 |
| 护栏非空跑自证 | 本批的转红证据不取"整仓 verify 绿"，而取**反向注入**（见 [AGENTS.md](../../AGENTS.md) §0.1 与台账 §8）：首轮注入两例（A/C）转红其实来自 `validate` 阶段的 `UnusedImports` 门禁、根本没跑到测试，故第二轮改用不破坏 import 的语义反转——忌日判据 `BirthCalendarEnum.LUNAR.getCode()`→`SOLAR.getCode()`、平年 2/29 回退夹取 `Math.min`→`Math.max`、删闰月 tie-break，三例均在只打印 `You have 0 Checkstyle violations` 的轮次里由目标单测转红，注入后 `shasum -a 256` 复原与基线逐值等值（残留 0）。脚本与日志：`/tmp/ft-e2e/mutate2.sh` / `mutate2.log`。 |
| §4c 四项自检 | ① 镜像挂载 `/mntA-v109`（snapshot `sha256:c3b9a350…`）直读 `/app/app.jar` = `b50e0fa0…` == `/data/family-tree/buildctx/app.jar` == 本机产物（用后 `unmount` + `rmdir`；镜像是 distroless 形态**无 `sh`**，故 `kubectl exec` 抽 jar 不可行）；② `k3s ctr -n k8s.io images ls` 中 `v109-local` 命中 **1** 条、**306.0 MiB**；③ Config 与基座 `app-base`（manifest `sha256:44cfc6b8…` / config `sha256:1b81a990…`）**逐字相同**——`entrypoint` 五项、`workingdir=/app`、`exposed={'8090/tcp': {}}`、`env` 五项（含 `SPRING_PROFILES_ACTIVE=prod`、`JAVA_OPTS=-XX:+UseContainerSupport`）；④ 层数 **2** = 基座 + 1。镜像 `docker.io/library/family-tree:v109-local`、manifest **`sha256:6d2d714fb7acfa496ff680e3ff178cdf9c84e622f34f4a830dedfb3c62386da8`**、config **`sha256:400539fd8e9037b1e41691f376cc9355f1c9101ddbdf0b7cd5157cacf16838d8`**。构建链（纯 buildkit，实例 dockerd 已随 §17 批次 E 卸载）：`workbench upload` jar 与 `Dockerfile.app`（配方未动，仍 `5f00dcedd98b361b…` / 566B）→ `mv -f Dockerfile.app Dockerfile` → `buildctl --addr unix:///run/buildkit/buildkitd.sock build --frontend dockerfile.v0 --local context=/data/family-tree/buildctx --local dockerfile=/data/family-tree/buildctx --opt filename=Dockerfile --output type=image,name=docker.io/library/family-tree:v109-local,unpack=true`（context 140.65MB/5.1s、`#5 resolve …app-base@sha256:44cfc6b8…` 60.0s **CACHED**、COPY 0.9s、export 9.6s + unpack 1.7s，产物直落 `k8s.io` 无导入步骤）。 |
| 部署过程 | 预检（只读，20:5x）：绿槽 8092 在任 `health=200`、`nginx_80=301`、`schema_top=**49** / success=1 / description=enable logic delete on content tables`、`tables=35`、`family=19 / account=204 / has_phone=2`、中文家族名可读（蒙氏家族）、`/dev/vda3` 17G/40G（**46%**）、`Mem available 1508MB`、mysqld 与 redis `active + enabled`（宿主原生 8.0.46 @`127.0.0.1:3306` / redis @`6379`）、`SPRING_PROFILES_ACTIVE=mysql`、DB_URL 指 `127.0.0.1:3306`。备份（§2，20:52:37）：`/opt/family-tree/backups/family_tree_native_20261222_205237.sql.gz`（**86,810B** / gz sha **`c7a747a3f1a56fd4…`** / 内层 dump `de2e91e6…` / `tables=35` / `GZIP_OK`）＋ `config-20261222_205237.tar.gz`（112,132B / 20 sources / 26 members；目录是 `backup.sh:27` 的 `BACKUP_DIR`）。空闲槽：`deploy/ecs/k8s/deployment-blue.yaml` 的 image tag `v108-local`→`v109-local`（改前仓库与实例同为 `04eb8e89a62b826d…`，改后同为 **`d1361fe3e9117416dfae48c0d1364bc834d76292f0d82eb381998b7d781bd9d2`** / 1,746B；旧件留档 `/opt/family-tree/k8s/deployment-blue.yaml.bak.pre-v109-20261222_205727`，改后已 `workbench upload` 并在实例侧现算同值）→ `apply` 20:57:37 → `rollout status --timeout=180s` 收敛 20:59:13。 |
| 迁移执行（V50） | **由起槽（蓝槽 8091）在启动时自动执行**，`installed_on=2026-12-22 20:58:31`：现算 `schema_top=50 / rows=50 / success=50`、V50 行 `success=1` / `description=add death and anniversary calendar`；列侧 `family_node.death_calendar` 与 `family_anniversary.anniversary_calendar` 均为 **`int NULL`**。V48 行（15:39:27）与 V49 行（20:21:46）未动、无需 `repair`。旧槽 `v108-local` 的 DO 与 SQL 不引用这两列 ⇒ §11.3 的「破坏性迁移禁用蓝绿重叠」条件不适用，**与切流前的预判一致**（该预判见 [RELEASE-SOP.md](RELEASE-SOP.md) 的 V50 状态条与 [README.md](README.md) §17 相关条）。 |
| 切流 | 备份 `/opt/family-tree/family-tree.conf.bak.pre-v109-20261222_205941`（8,356B / `1676f1668881636d…`，即改前 live 与 APP_DIR 副本同值）→ `sed` 把 **3 处** `proxy_pass` 由 `8092` 改为 `8091`（复确认 `8091`=**3** / `8092`=**0**）→ `nginx -t` 绿才 `systemctl reload nginx`（**20:59:46**）→ 同步 `/opt/family-tree/nginx-family-tree.conf`，两件同 sha **`303b7cf8143720df72824528665abfa6f9ce2d293030da93c8a642ed65487ecb`** / 8,356B（⚠ 与 12-10「v108 切流后现值」逐字同 sha，两轮间只把端口字面量改回原态，故 sha 一致不等于 conf 未变，判据用 `grep -c`）。 |
| 验收结果 | 旁路电池按 §10 纪律**就地改两处**：新增 `birth-calendar.js?v=20261222a` 的 `check_status` 与 `?v=` grep（`modal-node/family/anniversary/birthday/tools` 五个 `?v=20261222a`）、`getCalendarCode` 与 `buildField` 内容断言，探针用户名 `__v102_sidecar_missing__`→`__v109_sidecar_missing__`；规模 **22 项（19 `check_status` + 3 `check_method`）→ 23 项（20 + 3）**；脚本 sha256 `0ca26693c46ff86d…` → **`1b96b3306489c7ba340adff386f8ad898319f835a5efc2ceccd73b2a396c481e`** / 5,177B（`git diff --stat` = 13 insertions / 1 deletion）。已装 `/opt/family-tree/ft-sidecar-accept.sh`（旧件 `.bak.pre-v109-20261222_210109`，装前实例值 == 仓库 `HEAD` 值＝无既存漂移，`cmp` = BYTE_EQUAL）。**反证**：同脚本打仍为 v108 的 8092 → **rc=1**、精确停在 `OK /index.html 200` 之后的新断言，证明断言真有射程。**正向**：`sh /tmp/ft-sidecar-accept.sh 8091` → **23 条 OK** + `FT_SIDECAR_ACCEPTANCE_OK port=8091`、**rc=0**。哨兵（切流后现跑）：`mode=k3s base=http://127.0.0.1:8091` ＋ mysql/redis TCP ＋ `health=200` ＋ 假凭据登录 0s 返回 400，四行 OK、**rc=0**。 |
| 公网复验 | `http://msjzp.xyz/…` → **301** 至 `https://msjzp.xyz/home.html`；443 `%{http_version}` = **2**；`/home.html` 200/16,381B、`/index.html` 200/13,546B、`/login.html` 200/7,260B、`/home` 200/16,381B。**入口与旁路同件**：经入口取的 `/index.html` 与旁路 `127.0.0.1:8091/index.html` `cmp` **逐字节相同**（`same_via_entry_and_sidecar=YES`），即流量确落在 v109。现网 `?v=` 实值：`modal-anniversary` / `modal-birthday` / `modal-family` / `modal-node` / `modal-tools` 均 **`20261222a`**（其余模块仍 `20260830a` / `20261129a` / `20261204a` 等，本批未动）；`/js/ft/birth-calendar.js?v=20261222a` 200 / 13,133B / `getCalendarCode` **2** / `buildField` **3**；`/js/ft/modal-node.js?v=20261222a` 200 / 79,194B / `calendar: node.birthCalendar` **1**。ICP `鄂ICP备2026074959号-1` 命中 home **1** / login **1**、`footer-icp` **3**；`/api/auth/status` 200 `loggedIn:false`、`/api/menu/current` 401。**⚠ `/actuator/health` 经入口 = 403 属既有设计**：conf 的 `/actuator/` 块是内网 CIDR allowlist（`allow 127.0.0.1; 10.0.0.0/8; 172.16.0.0/12; 192.168.0.0/16; deny all`），非本批引入的回归；健康判据改走旁路槽口（`8091` → `{"groups":["liveness","readiness"],"status":"UP"}`）与哨兵，同 §10 nginx 行的新登记口径。 |
| 会话与落槽证据 | `session:write:*` **0 键**（无残留写锁，无需逐键 `del`）；`spring:session:*` **0 键**＝空闲窗，按 §11.2 第 5 步「既不能当证据也不能当反证」，落槽判据改用**线程名**：`^2026-12-22 21:.*http-nio-8091` = **14** 行、同前缀 `8092` = **0** 行，末条 `8092` 停在 **20:57:20**（reload 前）、首条 `8091` 起 **20:59:33**（旁路验收）。redis db0 仅 **3** 键且全属本轮探针产物（`login:attempt:__v109_sidecar_missing__`、两条 `rate:limit:auth-ip*`）——本轮无真实会话写入，属空闲窗而非会话丢失。Prometheus：`job=family-tree` 下 `127.0.0.1:8091` 与 `:8092` **均 `up=1`**（该 job 逐实例列出两槽，**无** `family-tree-blue/green` 两个 job 名，§15.1 的 `max by (job)` 判读据此），即两槽皆活、§11.3 第 1/2 级阶梯就绪。**`/opt/family-tree/logs/family-tree-error.log` mtime 仍为 Dec 12 11:44、`^2026-12-22 2[01]:` 前缀的 ` ERROR ` 命中 0**＝蓝槽启动与切流窗口零新增 ERROR。本轮生产数据副作用仍只有旁路/哨兵假凭据探针写入 `operation_log` 的 `LOGIN_FAIL` 审计（每次发版同此）。 |
| 实例侧文档副本 | 本批涉及四件文档 + 一只脚本：`RELEASE-SOP.md`、`RELEASE-LOG.md`（即本件）、`deploy/ecs/README.md`、`k8s/deployment-blue.yaml`，另 `ops/ft-sidecar-accept.sh` 按 §10 落位表装到 `/opt/family-tree/`。manifest 在切流前 **20:57** 即已落位并现算与仓库同值（`d1361fe3e9117416…` / 1,746B＝blue `replicas=1 / ready=1 / v109-local`）；green 件本批未动，仓库＝实例同为 **`b1ca02eeef8c15fc…` / 1,750B**＝`v108-local`＝live green `replicas=1`（该 tag 由 12-11 的 env 注入批改写，旧值 `58d64ebc…` / `v107-local` 只在 SOP §10 那几行的**当轮快照**里成立）⇒ **两份 manifest 与 live 逐槽等值，照件 `apply` 既不降级也不越级**；脚本 21:01 落位（见上行）。三件文档重传的实测时刻 **21:14:43 CST**、留档后缀 `.bak.pre-v109-docsync-20261222_211443`（`BAK_COUNT=3` 现算），SOP 与 README 两件自此未再改动、本件因该段的补写随后再重传一次（故本件的实例现算值以 `sha256sum /opt/family-tree/RELEASE-LOG.md` 为真源，不在本行钉）。三件文档随本批重传实例，旧件留档 `.bak.pre-v109-docsync-<实例本地时刻>`（按 §10 的「用途＋完整时刻」后缀纪律，不用「代数」后缀），逐件 `cmp` = BYTE_EQUAL，权限 `root:root 644`。**本段不钉 SOP / LOG 自身的 hash 与字节数**——本段正被编辑即失真（同 §16.8 与本表 v108 段口径）；非自指件的可钉值登记在 [RELEASE-SOP.md](RELEASE-SOP.md) §10 表末行。**⚠ SOP §10 的「照 manifest `apply` 会重跑 Flyway」警示对本批已翻新语境**：现网顶版与仓库同为 V50，故照件 `apply` 不再产生迁移，`validate` 亦不再报「resolved migration not applied」。 |
| 回滚 | **第 1 级（秒级）**＝`cp -p /opt/family-tree/family-tree.conf.bak.pre-v109-20261222_205941 /etc/nginx/conf.d/family-tree.conf` + `nginx -t && systemctl reload nginx`；因绿槽现 `replicas=1`（未缩 0），该件指回 8092 即可直接生效，**无需先 scale**。**第 2 级（分钟级）**＝绿槽 `v108-local` pod 仍在跑，**不需要数据层复原**——V50 只加两条列，v108 的 DO/SQL 不引用，起旧槽既不报未知列也不改变可见集；代价仅是失去本批的农历口径逻辑与本批前端资产。蓝槽清单旧件留档 `.bak.pre-v109-20261222_205727` 可 `apply` 回 `v108-local`。**第 3 级（恢复 `family_tree_native_20261222_205237.sql.gz`）仍未演练、需点名授权**（沿用 §11.3 与 v108 段登记；反向件按用户既有裁决「V49 之后不需要到 V48」不产出）。 |
| 本次执行后仍剩余 | ① **绿槽 `v108-local` 现 `replicas=1` 作秒级回滚锚**，缩 0 属生产写、**待点名授权**（上一轮同类缩容已被拒）。② §11.3 **第 3 级回滚演练**仍未实做。③ 本批 5 个 `modal-*.js` 与新 `birth-calendar.js` **未纳入 `ci.yml` 的 `node --check`**、也无 `.test.cjs`（台账 Part F）。④ **内置浏览器前端实测**（历法切换的真实交互）未做，本轮只验到 wire 与静态资产。⑤ **现网登录态写入的 `creator` 真值**仍未取证（可用 `/tmp/ft-build/audit-evidence.sql` 口径）。⑥ HSTS 批 3、`SPRING_PROFILES_ACTIVE=mysql,prod` + `cookie.secure`、公安联网备案（窗口至 2027-01-08）、Grafana `secret_key` 轮换、子域名接线、nginx 主配置 `conflicting server name` 清理、CI `mysql-integration` 的 #127 假红 Re-run（需用户在 UI 点）沿用既有条目。 |

---

## 运维变更 2026-12-11 — 应用侧 DB 连接池 10→30 与 Tomcat 线程指标注入（非发版，零 jar / 零镜像 delta）＋同配置复测电池

| 项目 | 内容 |
|---|---|
| 授权与时刻 | 用户原话 **「1设置30，开server.tomcat.mbeanregistry.enabled 处理之后再测试一遍」**（承接同日早间容量压测给出的两个可动项）。`green.env` 改于 **07:02:59 CST**，绿槽 pod `startTime=2026-12-10T23:03:10Z`＝**07:03:10 CST**，nginx `reload` 切流 **07:05:43 CST / 23:05:43 UTC**（切流窗口 **33s**），复测电池跑至 **07:24:54 CST**。 |
| 用户可读变化 | **无**。零 jar、零镜像、零 schema、零 wire 变更——两槽同为 `family-tree:v108-local`（manifest `sha256:b2aefff0…` 未动），本批改的只有 pod 环境变量与 nginx 上游端口。 |
| 注入内容 | `green.env` 追加 **`SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=30`** 与 **`SERVER_TOMCAT_MBEANREGISTRY_ENABLED=true`**，**19→21 键**。现算 `945B / 22 行 / root:root 600 / sha256 cc72bea3d54ea1c8a103350757a625f4fb7a2bca988ec751c7a2cf35d7f21b95`；改前件留 `/root/green.env.bak.pre-pool30-20261211_070259`（858B / 前缀 `b9cdfa98e43cab7a`）。**SOP §11.1 上一批钉的「改后 `b9cdfa98e43cab7a`」自本刻作废**，新钉值即上述 `cc72bea3…`。 |
| secret 与数据面判据 | 按 §11.1 逐键对照法重建（`--from-env-file` 产 `--dry-run=client -o yaml` 再交 `kubectl apply -f -`）：secret **21 键 / 磁盘件 21 键 / diff=0**，且 `DB_URL` 仍含 `127.0.0.1:3306`、`SPRING_DATA_REDIS_PORT` 仍 `6379` ⇒ **§11.1 的 `--from-env-file` 数据面陷阱未触发**（判据是这两键的现算比对，不是"看过一遍"）。仓库 [`k8s/app-env.keys.txt`](k8s/app-env.keys.txt) 同步扩为 21 键，与实例上从 secret 现算的 sorted 键名清单 **sha256 逐字相同**（`943ecfc32c7e3af3…`）——键名清单自此可比对而非抄写。 |
| `envFrom` 不热更 ⇒ 必须重启槽（兼作反证） | 只有绿槽经同 tag `set image` 重启，**蓝槽因此成为"改前配置"的天然活体对照**：同刻绿槽 `hikaricp_connections{pool="HikariPool-1"}=30.0`（`idle=30 / active=0 / pending=0`）且 `tomcat_threads_config_max_threads=200.0` 成行；蓝槽该指标仍 `10.0`、`grep -c "^tomcat_threads_busy" /actuator/prometheus` = **0**。两槽对照即"注入确实生效"的正证，无需另建探针文件。 |
| ⚠️ 顺带证伪的配置口径 | 现网 `SPRING_PROFILES_ACTIVE=mysql`（**非** `mysql,ecs`、**非** `prod`），故 [application-ecs.yml](../../family-tree-web/src/main/resources/application-ecs.yml) 的 `${DB_POOL_SIZE:8}`、`minimum-idle: 2` 与 tomcat `threads.max: 50 / max-connections: 200` **一行都没有加载**，实际取 Spring Boot 默认（池 **10**、线程 **200**、max-connections **8192**）。⇒ **`DB_POOL_SIZE` 在当前形态下是死变量**，调池只能走 relaxed binding 的 `SPRING_DATASOURCE_HIKARI_*` / `SERVER_TOMCAT_*`。另该文件 :43 注释写"MySQL `--max-connections=100`"，实测现网 `max_connections` = **151**（SOP §16 早已登记 151）⇒ 注释为错；**改该件会引入 jar 产物 delta 而无发版必要，本批不动、列入遗留 ②**。 |
| 切流 | 备份 `/opt/family-tree/family-tree.conf.bak.pre-pool30-20261211_070535`（8,356B / `303b7cf8143720df…`，即 v108 在任件）→ 三处 `proxy_pass` 由 `8091` 改 `8092` → `nginx -t` 绿才 `systemctl reload nginx`（07:05:43）→ 同步 `/opt/family-tree/nginx-family-tree.conf`。改后 live 与 APP_DIR 源头件 **同 sha `1676f1668881636d…` / 8,356B**、`grep -c "127.0.0.1:8092"` = **3** / `8091` = **0**——**该 sha 正是 v108 切流前那份现件的值**，端口字面量在两轮之间归一回原态；§10 该行登记的"v108 切流后现值＝8091"自本刻起改指 **8092**。 |
| 复测对照（同镜像同机，两批均先 30s 混合热身；基线＝蓝槽池 10 → 本批＝绿槽池 30，单位 rps） | **RUN1 纯 DB 混合**（`/api/auth/config`）：c=1 `132.8→135.2`、c=4 `170.0→176.0`、c=8 `184.6→189.6`、**c=16 `181.7→202.6`（峰值 +11.5%，峰值点右移一档）**、c=32 `181.6→181.0`、c=64 `169.3→171.8`、c=128 `157.1→155.4`、c=256 基线未测→`170.0`。**本批真正的收益在尾延迟而非峰值**：c=32 p95 `400.4→320.6ms` / p99 `587.4→501.0ms`，c=64 p95 `1111.6→817.7ms`（**−26%**）/ p99 `1680.8→1125.0ms`（**−33%**）。**RUN2 静态混合**（5 路径）：c=1 `262.1→261.2`、c=8 `329.2→305.2`、c=32 `340.4→336.9`、c=64 `314.1→336.7`、c=128 `318.5→311.6`、c=256 `304.8→312.4`＝**持平**（差值正负皆有，落在噪声带）。**RUN3 整页混合**（1 页 + 资源 + 2 API）：c=4 `327.8→287.9`、c=16 `340.7→310.0`、c=32 `344.0→349.4`、c=64 `345.4→340.7`、c=128 `318.7→319.3`，峰值等值；空载复测另得 c=64 **370.3** / c=96 **353.5**。**RUN4 挂起连接**：256 / 1024 / 4096 / 8192 两批均 `opened=target、failed=0`（8192 用时 22.50s）＝**与基线完全等值**。 |
| 结论（真瓶颈） | ① **池 10 不是串行点**：整页混合负载全程 `db_pending=0`、`db_active` 峰值仅 **18**，混合流量根本走不满池；只有纯 DB 端点在 c≥32 时才出现 `active=30 / pending 最高 169`。② 天花板是 **pod 的 1 vCPU cgroup 配额**——30s c=96 窗口 `cpu.stat` 增量 `nr_periods +306 / nr_throttled +244`＝**79.7% 周期被限流**（`cfs_quota_us=100000 / period=100000`），且**宿主只有 2 核**（`nproc` = **2**；压测期 `load1` 峰值 31）。③ 故本批**不抬站点容量**（内网混合仍 ~345–370 rps），只削纯 DB 类的排队尾巴；公网侧仍由 **~3Mbps 带宽**封顶。④ 静态吞吐由 CPU 配额而非 Tomcat 决定（基线批 30s 静态窗口限流比 ≈90%）。⚠ `throttled_time` 在该内核（Anolis 带 SLI）上的累计值口径异常，只按 `nr_throttled / nr_periods` 占比解读。 |
| 代价 | **30 条 MySQL 连接常驻**：`minimum-idle` 随 ecs.yml 一起未加载 ⇒ 取 Hikari 默认 = `maximumPoolSize`，空闲实测 `idle=30`。现网 `family_tree_app` processlist **40**（绿 30 + 蓝 10）/ `max_connections=151`，余量仍大但**不再是按需占用**。绿槽 RSS 压测中 399→**468MB**（`limits.memory=768Mi`）；Tomcat 线程压后回落（`current=98`、`busy=1`）。宿主 `free -m` avail **1090MB**（两槽同时 `replicas=1`，见遗留 ①）。 |
| 测试副作用（如实登记） | `/opt/family-tree/logs/family-tree-error.log` 本批新增 **231** 条 `GlobalExceptionHandler - Unexpected error: java.io.IOException`（栈内 `ClientAbortException`），与基线批 **213** 条合计 **444**＝压测客户端 8s 超时主动断开所致，**非业务缺陷、不影响真实用户**（响应已在写出时被截断）。绿槽 `tomcat_global_error_total` = **631**。**顺带暴露一条真实代码缺口**：`ClientAbortException` / 写响应阶段的 `IOException` 无独立 `@ExceptionHandler`，落兜底 `Exception` 分支＝**ERROR 级 + 全栈 + 计入系统故障率**，与 D6「一型一条」及台账 G32 口径相悖（用户笔误/断连被记成系统故障）。修它属 `src/main` 改动，须 `clean verify` 与发版，**列入遗留 ③**。 |
| 验收（复测后现算） | 公网 `https://msjzp.xyz` 四项 **200**（`/api/auth/status` 0.222s、`/login.html` 0.237s、`/home.html` 0.228s、`/api/auth/config` 0.027s）；本机公网混压（30 条持久 HTTPS 连接 + gzip）**324.3 rps / p50 61.7ms / p95 286.6ms / 592KB/s，全部 200、零错误**。Prometheus `up{slot="green"}=1`、`up{slot="blue"}=1`（蓝槽未缩容故双活，非本批引入）、`/api/v1/alerts` **0 条**。会话侧 `spring:session:*` **0 键**（空闲窗，按 §11.2 既非证据也非反证）、`session:write:*` **0 键**（无残留写锁）。`operation_log` 1694→**1710**（含探针与压测写入）。两槽 `restartCount=0`。 |
| 回滚 | **第 1 级（秒级，无需重启）**＝`cp -p /opt/family-tree/family-tree.conf.bak.pre-pool30-20261211_070535 /etc/nginx/conf.d/family-tree.conf && nginx -t && systemctl reload nginx`，流量回蓝槽（同镜像 `v108-local`、池 10）。**第 2 级（分钟级）**＝`k3s kubectl -n prod set env deploy/family-tree-app-green SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE- SERVER_TOMCAT_MBEANREGISTRY_ENABLED-` 触发滚动重启，或恢复 `/root/green.env.bak.pre-pool30-20261211_070259` 后按 §11.1 重建 secret。**本批零 schema 变更**，故 §11.3 的破坏性迁移禁令不涉及；数据侧回滚仍只有「恢复发版前备份 `family_tree_native_20261209_201834.sql.gz`」一条（沿用 v108 段与用户裁决「V49 之后不需要再回到 V48」）。 |
| 实例侧文档副本 | 本批仓库改动四件：`RELEASE-SOP.md`、`RELEASE-LOG.md`（本件）、`k8s/app-env.keys.txt`（19→21 键，sha `943ecfc3…` 与实例现算等值）、`k8s/deployment-green.yaml`（`v107-local`→`v108-local`，现算 **`b1ca02eeef8c15fc5fec90bdb89bd81fa5ee4c4ad76627acd7c348defee0cc7e` / 1,750B**）。green 件于 **07:27:30** 留档 `/opt/family-tree/k8s/deployment-green.yaml.bak.pre-pool30-20261211_072730`（1,750B，旧内容 `v107-local`）后 `workbench upload`，实例现算与本机 **逐字同值**、权限 `root:root 644`；blue 件未动（`04eb8e89a62b826d…` / `v108-local`）⇒ **两份 manifest 与 `kubectl -n prod get deploy` 逐槽等值（两槽均 `replicas=1` / `v108-local`），照件 `apply` 既不降级也不越级**。`README.md` 本批未触及（仍 `ed3340d2…` / 28,788B）。SOP 与 LOG 自身的 hash 不在本行钉（§16.8 自指规则），等值证据为上传后现算与 `cmp` 对 `git show HEAD:<path>`。 **重装留痕（2026-12-11 07:30:22 CST，实例本地时钟）**：SOP / LOG 旧件留档 `.bak.pre-pool30-doc-20261211_073022`（实测 329,524B / 310,149B）后重传，两件 `sha256sum` 与本机**逐字同值**（SOP `7278cb1271fa1d9b…` / 334,117B、LOG 上传时 `3dbd86680ff9a3eb…` / 321,258B，均 `root:root 644`）。⚠ 两值上传当刻对应**未提交的工作树**（故当时未写 `git show HEAD:` 对照）；该四件随后经用户点名授权提交——`a23f4e7`（2026-12-11 15:08:53 CST：`RELEASE-SOP.md` / `RELEASE-LOG.md` / `k8s/app-env.keys.txt` / `k8s/deployment-green.yaml`）与 `5325ffc`（同日 15:09:24：`docs/ecs/SUBDOMAIN-PROPOSAL.md`），并经 SSH push 令远端 `refs/heads/main` 由 `c1944a5` 前移至 `5325ffc`（`git ls-remote` 复验等值、本地 `git rev-list --count origin/main..HEAD`=`0`）。提交后 `git show a23f4e7:deploy/ecs/RELEASE-SOP.md` 与 `git show 5325ffc:deploy/ecs/RELEASE-SOP.md` 的 sha256 均为 `7278cb1271fa1d9b54aa56c68ee1181901bf62c76ef752318a42f38107fd2dde`，与实例副本及本机工作树**逐字等值**（2026-12-11 实测），故 SOP 自此可作 `cmp` 真源且不再改动；LOG 自身则因本句写就又前移一轮，**故本句写就后随即再传一次并复验实例 `sha256sum` 与本机同值**（末轮时刻以 `ls -l` 的 mtime 为真源，不钉值，同上面的自指规则）。另实测 **`/opt/family-tree/k8s/app-env.keys.txt` 此前并不存在**：§11.1 那句「清单入库：本目录 `k8s/`（… `app-env.keys.txt` 仅键名），实例落位 `/opt/family-tree/k8s/`」对两份 manifest 成立、对该键名清单不成立（属登记早于落位），本批按同目录补齐（现算 `943ecfc3…` / 423B）后该句自此为真。 |
| 遗留事项 | ① **蓝槽仍 `replicas=1`**（持 ~680MB RSS 与 10 条 DB 连接），与 SOP 稳态"旧槽缩 0 作休眠锚"不符；但它是本批唯一持"改前配置"的活体，且缩容属生产写 ⇒ **待点名授权**：`k3s kubectl -n prod scale deploy/family-tree-app-blue --replicas=0`。② `application-ecs.yml` 的 `max-connections=100` 注释订正为 151（连带动 jar，随下批发版）。③ 给 `ClientAbortException` / 响应阶段 `IOException` 建独立 handler（见"测试副作用"行），属代码批。④ 压测件留实例 `/tmp/perf/`（`perf_ramp.py`、`runs.sh`、`runs2.sh`、`out.log`、`out2.log`、`warm2.log`、`out5.log`、`out6.log`）与本机 `/tmp/pub_rps.py`，删除需确认。⑤ `docs/ecs/SUBDOMAIN-PROPOSAL.md` **已 commit（`5325ffc`）并随本批 push 入库**；仍**未接线**——把它挂进 `deploy/ecs/README.md` 的待办段会连带重钉 README hash，属单独一笔。⑥ 沿用 v108 段 ①–⑦：HSTS 批 3 与 nginx `conflicting server name "_"`（累计 92 次）、`SPRING_PROFILES_ACTIVE=mysql,prod` + `cookie.secure`、公安联网备案（窗口至 2027-01-08）、现网登录态 `creator` 真值未取证、证书 2027-02-19 到期、§11.3 第 3 级回滚演练、Grafana `secret_key` 轮换、台账 G16 / G17 残余、EX-20261205-001 复审（2027-06-30）、`ft-sidecar-accept.sh` 的 `home.css?v=` 断言。 |

---

## v108 — 页脚与登录页悬挂 ICP 备案号（纯前端 delta，零迁移 / 零 wire 变更，蓝绿零停机）

| 项目 | 内容 |
|---|---|
| 发布时间 | **2026-12-10 13:39:39 CST / 05:39:39 UTC**（nginx `reload` 完成时刻，journal 原话 `Dec 10 13:39:39 … Reloaded The nginx HTTP and reverse proxy server`；备份件名尾 TS 为 `20261210_133930`）。**零停机蓝绿发版**（§11.2 全流程），停机 **0s**：jar 不携带任何 Flyway 迁移（两侧各 **49** 支、顶版 V49 == 切流前现网 `schema_top=49`），故 §6 停机路线与 §11.3「含破坏性 Flyway 迁移的版本禁用蓝绿重叠」条件均不适用。 |
| 发布内容（用户可读） | 网站首页页脚与登录页下方**悬挂 ICP 备案号 `鄂ICP备2026074959号-1`**，链向工信部 `https://beian.miit.gov.cn/`（新窗口 + `rel="noopener noreferrer"`，对比度 4.56:1 / 4.95:1 达 WCAG AA）。同时把 `home.html` 的 `home.css?v=` 由 `20261128a` bump 到 `20261210a`，让新样式穿透浏览器与 Service Worker 缓存。**无新增端点、无 wire 键变更、无 schema 变更**；`.footer-icp` 样式落点与取舍见上一节「ICP 备案号悬挂」行。 |
| 版本与代码 | commit [`d05de0b`]（nginx 入口配置件对齐现网）与 [`0e23238`]（前端悬挂，3 个 static 文件），已 SSH push（`git ls-remote` 现算 `refs/heads/main = 0e232389eeed8699bc2839aac8148f52acbbbc3e`）。jar `family-tree-web-1.0.0-SNAPSHOT.jar` = **140,617,474B**（v107 为 140,617,174B，**+300B**）/ sha256 `8bd214360170fc3c03bd65791dd6c4afefe4396ee1e85147341df3570df82f5f`；镜像 `docker.io/library/family-tree:v108-local`、manifest `sha256:b2aefff0f10759131da1304e87e788ed9f7216bf22a60ee4e667d11a2a01aa28`、config `sha256:76dcbfa0a5169a881fc3f5f95eea3e8deab137a13410b212d4e6e5781c29078d`、**306.0 MiB / 2 层**。构建链：`./mvnw -B -DskipTests clean package` = **BUILD SUCCESS**（`Total time 02:24`，jar mtime 13:32 现算）→ `workbench upload` → `mv` 成 `app.jar`（实例侧 sha 与本机逐字相同）→ `buildctl --output type=image,name=docker.io/library/family-tree:v108-local,unpack=true`（export 9.2s + unpack 1.7s）。**jar 内容已直接验包**：`unzip -p … BOOT-INF/classes/static/home.html` 的 `ICP` = 1、`login.html` = 1、`css/home.css` 的 `footer-icp` = 3、`home.css?v=20261210a` = 1、`db/migration/mysql/V` 计数 = **49**。 |
| §4c 四项自检 | ① 镜像内 `/app/app.jar` sha256 `8bd21436…` == `/data/family-tree/buildctx/app.jar` == 本机产物（挂载直读，挂载点 `/mntA-v108` 用后 `unmount` + `rmdir`）；② `k3s ctr -n k8s.io images ls -q` 命中 **1** 条、体积 **306.0 MiB**；③ Config 与基座 `app-base` **逐字对照**：`entrypoint` 五项、`workingdir=/app`、`exposed={'8090/tcp': {}}`、`env` 五项（含 `SPRING_PROFILES_ACTIVE=prod`、`JAVA_OPTS=-XX:+UseContainerSupport`）；④ 层数 **2** = 基座 + 1。 |
| 部署过程 | 预检（只读，13:28:34）：green `1/1 v107-local`、blue `replicas=0 v106-local`、`/` 剩 **21G**、mem avail **1937MB**、live conf `127.0.0.1:8092` **3** 处 / `8091` **0** 处、`k8s.io` 侧 family-tree 镜像 25 条。备份（13:29:40）：`/opt/family-tree/backups/family_tree_native_20261210_132940.sql.gz`（**86,451B** / `tables=35`）与 `config-20261210_132940.tar.gz`（备份目录是 `/opt/family-tree/backups`，`backup.sh:27` 的 `BACKUP_DIR` 默认值，非 `/root/dbbackup`）。空闲槽：`deployment-blue.yaml` 的 image tag `v106-local`→`v108-local`（改前仓库 HEAD 与实例副本同为 `16d86b45…`，改后同为 **`04eb8e89a62b826d36261a4473cd967ef15466a1d2de8c974afa5831a2079351`**；旧件留档 `/opt/family-tree/k8s/deployment-blue.yaml.bak.pre-v108-20261210_133712`）→ `apply` → `rollout status --timeout=180s` 收敛（pod `startTime=2026-12-10T05:37:22Z` = 13:37:22 CST，ready 用时 **96s**）。切流：备份 `/opt/family-tree/family-tree.conf.bak.pre-v108-20261210_133930`（8,356B / `1676f1668881636d…`，即改前现件）→ `sed -i` 就地把三处上游端口由 `8092` 改为 `8091`（命令口径同 §11.2 步骤 5）（复确认 8092=**0**、8091=**3**）→ `nginx -t` 通过才 `systemctl reload nginx`（13:39:39）→ 同步 `/opt/family-tree/nginx-family-tree.conf` 为新 live（两者 sha256 同为 `303b7cf8143720df72824528665abfa6f9ce2d293030da93c8a642ed65487ecb`）。旧槽 green 于 13:41 `scale --replicas=0` 转休眠锚（avail 回到 **2010MB**）。 |
| 验收结果 | 旁路 `sh /opt/family-tree/ft-sidecar-accept.sh 8091` = **`FT_SIDECAR_ACCEPTANCE_OK port=8091`、rc=0**（22 项全 OK：health UP、`/api/auth/config` 三开关、四个 `?v=20261201a` 前端资产与其内容断言、`/api/menu/current` 401、`PUT /api/auth/my-node` 403、ungated-anonymous-write 400）；该脚本本轮**无需预改**——它只断言 js 的 `?v=20261201a`（未动）与 js 内容，不含 css 版本串。**备案号直探新槽**：`/home.html` 的 `ICP` = **1**、`/css/home.css` 的 `footer-icp` = **3**、`/login.html` 的 `ICP` = **1**、`home.css?v=20261210a` = **1**。**切流后公网复验**（本机现算）：`http://msjzp.xyz/` → **301** 至 `https://msjzp.xyz/`；`https://msjzp.xyz/home.html` / `/login.html` / `/admin.html` / `/api/auth/config` 全 **200**；`鄂ICP备2026074959号-1` 命中 home **1** / login **1**、`beian.miit.gov.cn` **1**、`footer-icp` **3**；`%{http_version}` = **2**。哨兵 `ft-sentinel.sh` = 首行 `mode=k3s base=http://127.0.0.1:8091` + 四行 OK、**rc=0**。 |
| 会话与落槽证据 | 切流后立刻扫锁：`session:write:*` **0 键**（无残留写锁，无需逐键 `del`）；`spring:session:sessions:*` **0 键**＝空闲窗，按 §11.2 第 5 步「既不能当证据也不能当反证」，故落槽判据改用**线程名**：应用日志末 200 行 `http-nio-8091` **37** / `http-nio-8092` **2**（后两条属 reload 前的在途请求），首条 `8091` 落 13:39:53。Prometheus 交叉判读：`up{slot="blue"}` = **1**、`up{slot="green"}` = **0**（scale 0 即预期）、`/api/v1/alerts` **0 条**。 |
| 日志与数据检查 | `/opt/family-tree/logs/family-tree-error.log` mtime 仍为 **07:55**、`2026-12-10 13:3` 前缀命中 **0**，即蓝槽启动与切流窗口**零新增 ERROR**（判据按 §9 读宿主文件切片，不用 `kubectl logs` 的 stdout）。Flyway 现算 `MAX(CAST(version AS UNSIGNED))=49` / `COUNT(*)=49` / `SUM(success)=49`——**未执行任何迁移**，与 jar 侧 49 支互证。本轮唯一的生产数据副作用仍是旁路验收与哨兵的假凭据探针写入 `operation_log` 的 `LOGIN_FAIL` 审计（每次发版同此，见 §11.2 与 v107 段口径）。 |
| 实例侧文档副本 | 本批文档改动四件（SOP / LOG / README / `k8s/deployment-blue.yaml`）。README 与 LOG 于 **13:47:57** 先留档 `.bak.pre-v108-docsync-20261210_134757`（旧件 28,703B / 298,811B）再 `workbench upload`，SOP 于 **13:48:56** 留档同名后缀（旧件 320,813B）后上传；上传后现算三件与本机 `shasum -a 256` **逐字同值**：`/opt/family-tree/README.md` = **`ed3340d25c077cb6…` / 28,788B**（该件本批未再改动，故值可钉）；SOP 的本轮现算与 `root:root 644` 权限复测结果不写入本行——它仍在同批被编辑，钉值即失真。**本行不钉 LOG 自身字节数，也不钉 SOP 的 hash**——本批 LOG 与 SOP 互相为对方登记，任一行被编辑即让对方的登记值当场失真，属 §10 表首三行与 §16.8 同一自指陷阱；现行口径是两件互不钉值，等值证据只有两条：① 上传后实例 `sha256sum` 与本机 `shasum -a 256` 现算同值（本行登记的 README / SOP 两值即该现算结果，SOP 值随其自身后续编辑失效，故只作本轮取证而非钉值），② 提交后 `cmp` 对 `git show HEAD:<path>` 逐字节等值。两份 manifest 与 live 逐槽等值（`/opt/family-tree/k8s/deployment-blue.yaml` `04eb8e89a62b826d…` / 1,746B＝`v108-local`＝blue `replicas=1`；`deployment-green.yaml` `58d64ebcde1a4ea3…` / 1,750B＝`v107-local`＝green `replicas=0`）。提交后须以 `cmp` 对照 `git show HEAD:<path>` 复验三向等值（SOP 与 LOG 的本行/该行自身 hash 变化属预期，不视为漂移）。 |
| 已知无害告警（本批不修） | `nginx -t` 与 reload 各打印 `conflicting server name "_" on 0.0.0.0:80, ignored`：来源是发行版自带的 `/etc/nginx/nginx.conf` :37-40 默认 server 块（`listen 80; server_name _; root /usr/share/nginx/html`）与本件 80 块同名，`journalctl -u nginx` 自 2026-11-21 起累计 **92 次**命中、每次 reload 2 行，属既有现象而非本批引入（本批只在 12:16 改过 conf，13:39:39 是改后**首次** reload 故首次被读到）。实际路由正确：80 全量 301、443 三项 200 已现算。**改主配置属 nginx 变更，待点名授权**，登记为遗留事项。 |
| 回滚 | **第 1 级（秒级）**＝`cp -p /opt/family-tree/family-tree.conf.bak.pre-v108-20261210_133930 /etc/nginx/conf.d/family-tree.conf` + `nginx -t && systemctl reload nginx`；但该件仍指 8092 而 green 已休眠，须与第 2 级连用。**第 2 级（分钟级）**＝`k3s kubectl -n prod scale deploy/family-tree-app-green --replicas=1`（`v107-local`，冷启 ≤2min）再切回——**v108 与 v107 共享同一 schema（两侧顶版同为 V49、本批零迁移）**，故 §11.3 的「破坏性迁移版阶梯失效」限制不适用；回滚后 `creator` / `modifier` 退回 v107 的填充行为（两列自 V48 起存在，值不丢）。蓝槽清单旧件留档可 `apply` 回 `v106-local`。**第 3 级仍未演练**（沿用 v107 段的登记，本批未变）。 |
| 本次执行后仍剩余 | ① **HSTS（批 3）**：观察窗后可单独一批，`add_header Strict-Transport-Security "max-age=2592000" always;`，不带 `includeSubDomains` / `preload`；同批评估清理 nginx 与 `SecurityHeadersFilter` 双发的三条安全头（上一节复验补充 ②）与该 `conflicting server name` 主配置块。② **切 `prod` profile**（`SPRING_PROFILES_ACTIVE=mysql,prod` + `cookie.secure` / SameSite）待点名授权。③ **公安联网备案**窗口至 2027-01-08。④ **现网登录态写入的 `creator` 真值**仍未取证（需一次真实用户写操作后复核）。⑤ **证书 2027-02-19 到期**的续期方案未定。⑥ §11.3 第 3 级回滚演练、Grafana `secret_key` 轮换、台账 G16 / G17 残余、EX-20261205-001 复审（2027-06-30）沿用既有条目。⑦ **旁路电池的版本断言口径未随本版扩**：`ft-sidecar-accept.sh` 只 grep 四个 js 的 `?v=20261201a`，**不含**本版 bump 的 `home.css?v=20261210a`，探针用户名也仍是 `__v102_sidecar_missing__`（§10 要求"每次发版就地改两处"，本轮 js 未动故 `?v=` 未过期，探针名按同类前例 v101 未 bump）。本版以切流前后各一次 ICP / `footer-icp` 直探补齐（见上两行），**补该断言属脚本改动，下轮发版一并处理**。 |

---

## 运维变更 2026-12-10 — 公网入口切到域名 HTTPS：443 开 HTTP/2、80 改 301 跳转（零 jar / 零镜像 delta，非发版）

| 项目 | 内容 |
|---|---|
| 变更时刻 | 批 1（HTTP/2）**12:13:09 CST / 04:13:09 UTC**（备份名尾 TS）；批 2（80→443）**12:16:17 CST / 04:16:17 UTC** 完成 `reload`。两轮均为「备份 → 就地改 → 预检断言 → `nginx -t` 绿才 `systemctl reload nginx`」（reload 而非 restart，零断连）。 |
| 前置事实 | ICP 备案接入 2026-12-09 通过（订单 2037888797703），阿里云网关不再拦带 SNI 的 443、域名 80 不再返回 403 `Server: Beaver`；DNS 解析 2026-12-10 由用户在控制台重新启用（A 记录 TTL 600）。⇒ SOP §10 登记的「下号前只能按 IP 访问」前提解除，本批改的就是那条前提留下的两处配置债。 |
| 变更内容（用户可读） | 家人从手机/浏览器输入 `msjzp.xyz` 或旧书签 `http://8.153.176.50` 都会被带到 `https://msjzp.xyz`，页面走 HTTP/2 加载（静态资源多路复用）；`www` 归一到裸域。**应用侧零改动**：无新镜像、无 pod 重启、无 schema 变更、无 wire 变更。 |
| 落点与取证 | ① 批 1：443 块两行 `listen` 补 `ssl http2`，并把 4 行 `listen` 的 1 空格缩进归一为 4 空格——顺带把 SOP §10 登记的**仓库↔现网 24B 漂移归零**（改前现网 9,137B / `9a64a2f5161696bf…` / `http2=0`，改后 9,161B / `http2=2`）。② 批 2：80 块（原 64 行、三条 `proxy_pass` ＋ `/actuator/` ＋ `/h2-console` ＋ 静态 location）整块替换为最小跳转块；**刻意不用 `$host`**（80 是 `default_server`，`$host` 会把请求方 Host 头反射进 301）。现网件终态 **8,356B / sha256 `1676f1668881636dd0d741c62cc2195f0dda24017458b5fec3d6fa45e5ee78d8`** / `grep -c "127.0.0.1:8092"` = **3** / `grep -c "^    listen.*ssl http2"` = **2**。 |
| 备份与回滚 | `/opt/family-tree/family-tree.conf.bak.pre-h2-20261210_121309`（9,137B / `9a64a2f5161696bf…`，即 v107 切流后的现件）、`/opt/family-tree/family-tree.conf.bak.pre-redirect-20261210_121617`（9,161B / `441261335f12a185…`，即批 1 产物）、`/opt/family-tree/nginx-family-tree.conf.bak.pre-redirect-20261210_121617`（2,052B / `2437a91c40211ece…`，compose 时代最小版）。回滚＝`cp -a` 对应 `.bak` 回 live 再 `nginx -t && reload`，秒级、不涉及应用与数据。 |
| 依赖复核（动手前） | **`ft-sentinel.sh` 从 nginx conf 取在任槽**（:76 `grep -oE "127\.0\.0\.1:809[0-9]" … uniq -c … awk '{print $2}'`）：删掉 80 块的 3 处后剩 443 块的 3 处，复跑该管道仍得 **3 个 8092** ⇒ 哨兵 `mode=k3s base=http://127.0.0.1:8092` 不变。`ecs-setup.sh` 里两处 `curl http://127.0.0.1/`（:217 `stage_nginx` 尾、:337 verify）只 `%{http_code}` 打印、**不断言 200**，改动后打印 301 属预期。Prometheus 抓的是 `127.0.0.1:8091/8092` 直连（`/etc/prometheus/prometheus.yml` :22/:26），不经 nginx。 |
| 验收结果（外部现算） | `http://msjzp.xyz/home.html`、`http://www.msjzp.xyz/home.html`、`http://8.153.176.50/home.html` → 均 **301**，`Location: https://msjzp.xyz/home.html`（保留原路径）；`curl -L http://msjzp.xyz/` → **200** / `url_effective=https://msjzp.xyz/` / 首页「家族记忆」×3；`https://msjzp.xyz/api/auth/status` → **200**；`curl -sI --http2 https://8.153.176.50/` → **`HTTP/2 200`**；`/actuator/metrics` 从公网 → **403**。`systemctl is-active nginx` = active，`nginx -t` 通过（仅历史既有的 `conflicting server name "_" on 0.0.0.0:80, ignored` warning，属主配置 stock server 块，与本批无关）。 |
| 监控 | `/api/v1/query?query=up{job="family-tree"}` 现算：`slot=green`（8092）**1**、`slot=blue`（8091）**0**——蓝槽 `replicas=0` 休眠即 v107 发版后的既定形态，非本批引入；告警用 `max by (job)` 故休眠槽不报。 |
| 顺带闭合 | SOP §10 的 `/etc/nginx/conf.d/family-tree.conf` 行原登记三条漂移（24B 差 / APP_DIR 源头件 2,052B 陈旧 / 现网无 `http2`），本批把三者一并消除：现网件与仓库件 [`nginx-family-tree.conf`](nginx-family-tree.conf) 达到**端口归一后逐字节等值**（仓库件 `b8444a1acc859646…` / 8,356B，8090 模板口径），且 `/opt/family-tree/nginx-family-tree.conf` 已与 live 等值 ⇒ `./ecs-setup.sh nginx` 由「重跑即把 443 块弄没、入口指回 8090 的入口级事故」变为幂等。⚠ 幂等只对**当前在任槽**成立：该件钉死端口字面量，每轮 §11.2 切流后须把它同步成新的 live（纪律已写进 SOP §10 与 §11.2 步骤 5）。 |
| 实例侧文档副本 | README 于 **12:19:34 CST** 重传（旧件留档 `.bak.pre-nginx-entry-20261210_121934`，`cmp` = `README_BYTE_EQUAL`），现算 `1f609df029502ad3…` / 28,497B，该值同时回填 SOP §10 的 README 行（取代 v107 批登记的 `defeecc46c49e05c…` / 26,827B）；SOP / LOG 两件在本行写完后于同轮重传，**二者的 hash 不在本批登记**（§16.8 自指规则：登记动作即令自身失效），等值证据用 `cmp` 现算。 |
| 复验补充（12:33 CST 现算，均在改后） | ① **WebSocket 经新 443 入口可达且匿名被拒**：`curl --http1.1` 带 `Upgrade: websocket` 打 `https://msjzp.xyz/ws/family` 返回 **200 空体、无 `Sec-WebSocket-Accept`**，即 `FamilyWebSocketHandshakeInterceptor` 无会话时不放行（Spring 该分支回空 200 而非 401，属既有行为、非本批引入）；前端 `websocket.js`:73-74 按 `location.protocol` 选 `wss:`，页面 CSP 已含 `connect-src 'self' ws: wss:`，故 301 后无混合内容问题。**登录态下的 101 升级未验证**（需真实账号写操作＝未授权）。② **重复安全头**：`/home.html` 的 `X-Frame-Options` / `X-Content-Type-Options` / `Referrer-Policy` 各 **2 次**（合计 6 行），来源是 nginx `add_header` 与 Spring `SecurityHeadersFilter` 双发；语义不破坏（浏览器取首值），列为批 3 的同批清理候选而非本批夹带。③ **站内无绝对 URL 依赖明文 80**：仓库 `*.java` / `*.js` / `*.html` / `*.yml` 中 `http://msjzp.xyz` 与 `http://8.153.176.50` 命中 **0**，前端 `api.js` 一律相对路径 fetch；`InviteController.originOf()` 取 `X-Forwarded-Proto`（443 块恒 `https`）⇒ 邀请二维码与复制链接自此自动产出 `https://msjzp.xyz/s/<码>`，属本批的顺带改善；`https://msjzp.xyz/s/ZZINVALID` → **404** 证明短链路由未被跳转规则吞掉。④ **遗留事项 ③ 的前置缺失**（**该前置已于同日 12:44 后闭合，见下一行**）：当时全仓 `ICP备` / `公安备案` 命中 **0**，即备案号文本尚未记录在任何仓库文件，页脚悬挂改动须先由用户给出下号文本，非"待写代码"。 |
| ICP 备案号悬挂（前端改动，取证 13:02 CST 现算；已 commit `d05de0b` + `0e23238` 并随 **v108** 发版，见上一节） | 用户提供下号文本 **`鄂ICP备2026074959号-1`** 后落地两处，均链向 `https://beian.miit.gov.cn/`、带 `target="_blank"` 与 `rel="noopener noreferrer"`：① [home.html](../../family-tree-web/src/main/resources/static/home.html) 的 `.footer-bottom`（:301-305，原为单行版权文本）；② [login.html](../../family-tree-web/src/main/resources/static/login.html) 登录卡下方（:121-123，**不带 class**、用内联样式）。样式侧 [home.css](../../family-tree-web/src/main/resources/static/css/home.css):839-850 新增 `.footer-icp` 与 `:hover` / `:focus-visible` 下划线，并把 `color` 由 `inherit` 改为 `var(--ink-light)`——继承色在该页脚底色 `#e9dfc5` 上只有 **2.97:1**（低于 WCAG AA 的 4.5:1，备案号须可辨识），改后 **4.56:1**；登录页实测 **4.95:1**。cache-busting：`home.html` 的 `home.css?v=` 由 `20261128a` bump 到 `20261210a`（全仓**仅** home.html 引用该样式文件，`grep` 取证），`style.css` 一字未改故其余五页的 `style.css?v=` 不动。**悬挂范围取舍**：`/` 经 `HomeController` 转发到 `home.html`，即备案核验口径的"网站首页"，`login.html` 是匿名可直接命中的第二入口；`index/portal/admin/family-setup` 均为登录后应用屏，不悬挂。**验证方式**：不起 JVM，`python3 -m http.server 8911` 服务 `static/` 目录 + Chrome DevTools `evaluate_script` 做 DOM/样式断言（href、target、rel、`offsetParent` 可见性、计算色与对比度）；`HomeControllerTest` 只断 `forwardedUrl("/home.html")`，页脚 markup 不破该用例。**零回归已实测**：`./mvnw -B clean verify` = **BUILD SUCCESS**（`Total time 06:43`、五处 `All coverage checks have been met`、六处 `You have 0 Checkstyle violations`、用例 **1,189** 全绿＝common 31 / domain 153 / infrastructure 124 / application 583 / web 298（含 6 跳过），与 v107 发版当刻的 1,189 等值）；前端侧 CI 同口径本地复跑＝4 件 `node --check` 全 OK ＋ `export.test.cjs` **10/10**。**现网对照**：`https://msjzp.xyz/home.html` 的 `ICP` 命中 **0**、`/css/home.css` 的 `footer-icp` 命中 **0**（线上仍为 v107 jar 内资产），故该改动属**有产物 delta 的前端变更**，须发版才对用户可见——**该发版已于同日 13:39:39 CST 完成（v108，§11.2 蓝绿零停机）**，公网现算 `ICP` 命中 home 1 / login 1、`footer-icp` 命中 3。 |
| 遗留事项 | ① **HSTS 未下发**（批 3）：留 1~3 天观察窗后单独一批，取 `add_header Strict-Transport-Security "max-age=2592000" always;`，**不带** `includeSubDomains` / `preload`（模板的 63072000+preload 不采用）。② **切 `prod` profile**（`cookie.secure=true`）依赖本批的 443 主入口形态，现前提已成立，属生产配置变更**待点名授权**。③ 页脚悬挂 ICP 备案号 **已改并已随 v108 上线**（见上一行与 v108 段）；**30 日内**公安联网备案（beian.mps.gov.cn）仍未做，窗口至 2027-01-08。④ 证书 2027-02-19 到期，手动重传或改用 `acme.sh` DNS-01 自动续签未定。⑤ 本轮的**两个非文档提交已完成并 push**（`d05de0b` nginx 入口配置件对齐 / `0e23238` 前端悬挂三个文件，远端 `refs/heads/main` 以 `git ls-remote` 现算），SOP / README / todo 与 `deployment-blue.yaml` 的**文档批随 v108 登记同轮提交**；发版链纪律仍按「迁移+代码」与「文档」分开提交、提交需点名授权。 |

---

## v107 — 审计列操作人真源批（G34 / ADR-008）随蓝绿零停机上线，零迁移、零 wire 变更，登录态写入的 `creator` / `modifier` 改取当前账号 ID

| 项目 | 内容 |
|---|---|
| 发布时间 | **2026-12-10 08:05:56 CST / 00:05:56 UTC**（nginx 六处上游 `8091`→`8092` 切流 + `reload` 完成时刻，即备份件名尾的 TS）。**本版是零停机蓝绿发版**（§11.2 全流程），无停机窗口——它**不携带任何 Flyway 迁移**（jar 内 h2 49 + mysql 49、顶版 V49 == 切流前现网 `schema_top=49`），故 §6 停机路线与 §11.3「含破坏性 Flyway 迁移的版本禁用蓝绿重叠」条件均不适用。 |
| 发布内容（用户可读） | 台账 **G34 / [ADR-008](../../docs/architecture-decisions.md)**：**新写入的 `creator`（插入时）与 `modifier`（更新时）不再是出厂 `sys`，而是当前登录用户的账号 ID**。机制三件＋一处标注：`web.filter.OperatorAuditContextFilter`（order 4，在 Spring Session 包装与会话写闸门之后、MVC 拦截器之前读 `SESSION_USER_ID`）→ `common.util.OperatorContextHolder`（`ThreadLocal`，`finally` 中 `clear()`）→ `infrastructure.config.AuditFieldMetaObjectHandler`（全局唯一 `MetaObjectHandler`，由 `MybatisPlusAutoConfiguration` 的 `getBeanThen` 装配）＋ 34 个 DO 的 68 处 `@TableField(fill = FieldFill.INSERT / INSERT_UPDATE)`。**对外不变**：无新增端点、无 wire 键变更、无 schema 变更（两列自 V48 起就在）。**仍落 `sys` 的三类**：无登录态的写（定时任务、巡检、WebSocket、登录请求自身）、V48 之前的历史行（不回填）、`update(null, wrapper)` 的 17 处 / 9 个仓储实现（不经过填充）。 |
| 版本与代码 | 发版基线 = HEAD `f2c18a1`（G34 文档批 8 文件），镜像产物取自代码批 `f1659d1`（G34 审计填充器批 **44 文件**＝3 个新主源类 + 34 个 DO + `WebMvcConfig` 注册 + 4 个新测试类 + `WebMvcConfigTest` 断言），前置 `4ab697c`。push 走 SSH，`origin/main` = `f2c18a1`（`git ls-remote` 实测 2026-12-10 07:53）。 |
| 镜像与 jar | jar **140,617,174B / sha256 `ea68206f60a1d35b260a08f5cbc9542a74b9d8ec604d25776a6dee09d21eb9be`**（mtime 2026-12-10 07:58 CST，本机 `./mvnw -B -DskipTests clean package` 产出；**先 `clean` 再测 mtime**，否则会把上一版 jar 当本轮产物）。镜像 `docker.io/library/family-tree:v107-local`：manifest `sha256:4212ac4066e3546d209b3a273b0085cb83b513b1e684b3649680f178857cd7a5` / **306.0 MiB** / **层数 2**（基座 1 + jar 层 1）、config `sha256:a5667bde1c12ebc561dc3eb9791ccc30dc8adcb85bf0c00df72f687fa6515db0`、`created` = **2026-12-10 08:02:27 CST**。§4c 四项自检全过（现算而非回忆）：① 镜像内 `/app/app.jar` 的 sha256 与本机 jar **逐字等值**（`k3s ctr -n k8s.io images mount`，挂载目录须先 `mkdir -p`）；② `images ls -q \| grep -c 'family-tree:v107-local'` = **1**；③ 内层 `config` 对象与 v106 **逐字节等值**（各 408B / 4 键，`cmp` = `CFG_BYTE_EQUAL`，2026-12-10 08:13 CST 复算；注意外层 `created` 必然不同，比对对象是 `config` 子对象一层）；④ 层数与基座等值。buildctl 构建耗时 **11.2s**（`--output type=image,…,unpack=true` 直写 `k8s.io`）。 |
| 迁移与 `repair` | **零迁移 delta**：本批改动的文件里无一支迁移脚本，jar 内两侧各 **49** 支、顶版 V49 与现网历史表顶版等值 ⇒ **不需要 `repair`**，也不触发 §11.3 破坏性迁移禁令。切流后现网 `flyway_schema_history` 复测仍 `schema_top=49 / rows=49 / success=49`（未新增行）。 |
| 数据保护 | 切流前 **07:57:33 CST** 现跑 `/opt/family-tree/backup.sh` 产出 `backups/family_tree_native_20261210_075733.sql.gz`（**86,376B** / sha256 `50f731533fc637715c7116fd5f507eded81740b00bf45f9073928950928cf7ab` / `gzip -t` 过）。本版零 schema 变更，该备份属**预防性副本而非回滚必需件**（回滚走第 1/2 级切槽，见「在任与回滚」）。 |
| 部署过程 | 只读预检 07:55（蓝槽 1/1 `v106-local` 在任、绿槽 0/0 `v105-local`、现网顶版 49、35 表）→ 本机 `clean package`（07:58 出 jar）→ jar 与 Dockerfile/配方上传 `/data/family-tree/buildctx/` → buildctl 建像直写 `k8s.io`（`created` 08:02:27）→ 四项自检 → 绿槽 `set image v107-local` + `scale 1`（**08:03:11 起 pod**，rollout 收敛后探针 UP）→ `sh /opt/family-tree/ft-sidecar-accept.sh 8092` **22 项全 OK、`FT_SIDECAR_ACCEPTANCE_OK rc=0`**（验收未过即不切流，该中止分支未触发）→ 备份 nginx 配置为 `/root/family-tree.conf.bak.pre-v107-20261210_080556`（**9,137B** / sha256 `dfa670c6da19392b32f37351b33a2f7e811000a55477409e7594a887cd146e6f`，与切流前现件等值）→ `sed` 六处 `8091`→`8092` 全量替换 + `grep -c` 复确认（旧端口 **0** 处、新端口 **6** 处）→ `nginx -t` 通过才 `reload`（**08:05:56**）→ 入口复验（`/api/auth/status` 200、首页 200）→ 落槽判据取**线程名**：切流后应用日志切片 **18 行全为 `http-nio-8092`**、`8091` 无新行 → 扫 `session:write:*` **0 键**（无残留锁，未做任何删除）→ 蓝槽 `scale --replicas=0`。 |
| 验收结果（仓库侧） | `./mvnw -B clean verify`（该 shell **未 `source .env`**）**BUILD SUCCESS / 1189 用例 / 0 失败**（common 31、domain 153、infrastructure 124、application 583、web 298，含 6 条按 `MYSQL_IT_ENABLED` 门控跳过的 MySQL IT；测试文件 127、`src/main` Java 544、`@author` 544/544）；五处 `All coverage checks have been met`、六处 `You have 0 Checkstyle violations`。GitHub Actions run **121** 对完整 40 位 SHA 复核：`build-and-test` / `mysql-integration` / `image-smoke` 三门槛全绿，仅 SonarCloud 红（非硬门禁）；该 run 首轮 MySQL 红经复核属瞬时基础设施失败，非代码回归。 |
| 验收结果（现网） | 切流后 `/opt/family-tree/ft-sentinel.sh` 首行 **`mode=k3s base=http://127.0.0.1:8092`**、四行 OK、**`rc=0`**；`http://127.0.0.1/api/auth/status` 200、首页 200（2026-12-10 08:12 CST 复算）。`ss -ltnp` 现算：`:8091` 监听 **0**、`:8092` 监听 **1**（java 单进程），`k3s kubectl get pods` 仅 `family-tree-app-green-6d8cbf78d5-n92gz 1/1 Running`。`MemAvailable` 缩容后复算 **1,984MB**、`/` 可用 **21G**。 |
| 监控 | Prometheus（仅宿主环回 :9090）现算 8092 `up`、8091 `down`；`/api/v1/alerts` **active_alerts=0**。**⚠️ 本轮踩到并登记一条读法陷阱**：08:06 首读时 `up{…8091}` 仍显示 **1**——`up` 是「上次抓取结果」的**残留序列**，槽位缩容后必须与 `/api/v1/targets` 的 `health` / `lastScrape`（实测 8091 `down`、lastScrape 08:07:30）以及 `ss -ltnp`、`curl :8091/actuator/health`（`000`）交叉判定，**不得单看 `up` 值宣称在任/停服**（§15.1 落表）。告警规则用 `max by (job)`，故休眠槽 `down` 不告警，与实测一致。 |
| 会话连续性 | 切流后 Redis 仍有 `spring:session:sessions:*` **1 个**存活键（v107 与 v106 共用同一宿主 redis 与序列化形态）⇒ 蓝绿切流不掉线自 v71 起持续成立；`session:write:*` 0 键，**未删任何键**（该前缀之外的 `spring:session:` 严禁触碰）。 |
| 行为侧证据与**未取证项** | **登录态写入的 `creator` 现网真值本轮未取得**，如实登记而非推断：切流后 `operation_log` 末行 **id=3654**（08:06:54 CST，哨兵自身的 `LOGIN_FAIL`，无 HTTP 登录会话）`creator` / `modifier` 均为 `sys`；该读数**既非正证也非反证**——handler 缺席时 DB 默认同为 `sys`，两者不可区分。只读枚举 5 张内容表：`notification` **121 行**、`family_message` **16 行**，二者的 `creator<>'sys'` 与 `modifier<>'sys'` 命中均 **0**；`family_photo` / `family_event` / `family_anniversary` 均 **0 行**（V49 后无新增写入）。⇒ 正证只能在真实登录用户产生一次写操作后复核，列入遗留①。仓库侧机制证据为 **22 例**：`OperatorContextHolderTest` 4、`AuditFieldMetaObjectHandlerTest` 7、`OperatorAuditContextFilterTest` 5、`AuditFieldFillPersistenceTest` 5（真实 h2 落库断言列值）＋ `WebMvcConfigTest` 1 条注册顺序断言。取证入口已固化为可复用脚本 `/tmp/ft-build/audit-evidence.sql`（`sh` 执行，查 `operation_log` 末 8 行与 5 张表的非 `sys` 计数）。 |
| 日志检查 | 切流窗口绿槽（v107）**无 ERROR**。切流前蓝槽 **07:55:28** 有 4 条 `Broken pipe`（线程 `http-nio-8091-exec-2/7/10/9`），归因真实登录用户（`operation_log` id 3651 LOGIN 07:55:18、3652 NODE_VIEW 07:55:32，蒙斌）中断请求，**早于绿槽 08:03:11 启动**，与本版无关。 |
| 在任与回滚 | 在任=**绿槽 8092 `family-tree:v107-local`**（`family-tree-app-green` 1/1，pod `family-tree-app-green-6d8cbf78d5-n92gz`）；休眠锚=**蓝槽 `family-tree-app-blue`（`v106-local`、`spec.replicas=0`）**。**本版使 §11.3 的第 1/2 级阶梯复原**：v107 与 v106 同持 V49 schema、v106 的 DO 已含 9 个 `deleted` 字段，故 ① 秒级 nginx 反向 `sed`（备份件即上表那份）与 ② 分钟级 `scale …blue --replicas=1`（冷启 ≤2min）均重新可用——连续两版 v105（V48）/ v106（V49）因携带破坏性迁移对该两级不适用。回滚代价已核：v107 期间写入的 `creator` / `modifier` 账号 ID 在 v106 上仍照常读写（列自 V48 存在、DO 无改名），只是新写入退回 `sys`，**不丢既有值**。镜像仍在 `k8s.io`（tag 由 24 增至 **25**）。**第 3 级（tar 导入／buildkit 重建后 pod 能否起）自批次 E 后仍未演练**。 |
| 仓库文件清单 | 代码批 `f1659d1`（44 文件）：3 个新主源类 + `WebMvcConfig` + 34 个 DO 的 `fill` + 4 个新测试类 + `WebMvcConfigTest`。文档批 `f2c18a1`（8 文件）：[AGENTS.md](../../AGENTS.md)、[architecture-decisions.md](../../docs/architecture-decisions.md)（新增 ADR-008）、[agents-md-gap-remediation.md](../../docs/agents-md-gap-remediation.md)（G34）、[known-version-pitfalls.md](../../docs/known-version-pitfalls.md)（第 8 节两条静默陷阱）、[data-and-migration-guideline.md](../../docs/data-and-migration-guideline.md)、[coding-guideline.md](../../docs/coding-guideline.md) 等。**本登记批**：`deploy/ecs/RELEASE-SOP.md`（§9 新行 / §10 重装留痕 / §11 首段在任槽 / §11.3 阶梯复原条）、`deploy/ecs/RELEASE-LOG.md`（本段）、`docs/agents-md-gap-remediation.md`（§2 :72 与 §4 / §8 的三处「未发版」口径）、`AGENTS.md`（附录 A 的 G34 行追记生产侧已上线）、[deploy/ecs/k8s/deployment-green.yaml](k8s/deployment-green.yaml)（`v105-local`→`v107-local`）。**排除项**：`.idea/dbnavigator.xml` 与 `.gitignore` 两处遗留改动不入本批。 |
| 实例侧文档副本（本批） | 本批五件中 **SOP / LOG / `k8s/deployment-green.yaml`** 三件有改动。green 件**已于 08:00 先行等值上传**（现算 `58d64ebcde1a4ea3b5f1ae8165cd35ea919d3417e6eb0afce7f6051e79ca1877` / 与本机 `shasum -a 256` 同值，`grep -n image:` 为 `v107-local`），blue 件实测仍为 `v106-local` 且与 §10 登记值等值（现算前缀 `16d86b45a98eca10` / 1,746B），**照 manifest `apply` 与 live 一致、不再降级**。SOP / LOG 两件随本段文字定稿后重装实例，旧件留档名为 `.bak.pre-v107-docsync-<实例本地时刻>`（**时刻与留档清单不在本行钉死**——登记动作自身推进该两件 blob，属 §16.8 同一自指陷阱，一律以实例现列 `ls /opt/family-tree/*.bak.pre-v107-docsync-*` 与 `cmp` 为真源）；`README.md` 本批未触及（现算 `defeecc46c49e05ceab4cfceef357406df253d11db2b44bc41d280c6fde5dc1e` / 26,827B，实测等值）。**SOP / LOG 自身 hash 不在两侧表格登记**（自指规则，见 §10 表末两行与 §16.8）。 |
| 遗留事项 | ① **现网登录态写入的 `creator` 真值未取证**（5 张内容表 `<>sys` 命中 0、`operation_log` 末行属无登录态哨兵）——待真实用户写操作后用 `/tmp/ft-build/audit-evidence.sql` 复核，属**验收缺口而非缺陷**。② **§11.3 第 3 级回滚仍从未演练**（tar 导入／buildkit 重建后 pod 能否起），执行需点名授权。③ `update(null, wrapper)` 的 **17 处 / 9 个仓储实现**不经填充、V48 之前的历史行仍为 `sys`，故两列**不构成完整审计真源**，行级操作人真源仍是 `operation_log`（缺口与未采用方案见 ADR-008）。④ `family_private_message.markRead` 的 C4 时间列缺口未修（台账 G16）。⑤ Grafana `secret_key` 仍是出厂默认，轮换需 PUT 并点名。⑥ **ICP 备案**（订单 2037888797703，用户告知、未核验）待审核；下号后须处理 `cookie.secure` / SameSite 与 80→443 跳转。⑦ 历史镜像 prune 按 §11.4 阈值判定**仍不执行**（tag 24 → **25**、`/` 可用 21G 无空间压力）。⑧ 两份反向件（V48 `7166d33e…` / V49 `11ad6b14…`）已按用户裁决（原话「V49之后不需要再回到V48」）转为**留档、不作为回滚路径**。 |

---

## v106 — 逻辑删除启用批（G16 残余 V49）随停机换版上线，对外 wire 不变、9 张内容表删除语义由物理变逻辑

| 项目 | 内容 |
|---|---|
| 发布时间 | **2026-12-09 20:22:41 CST / 12:22:41 UTC**（nginx 六处上游 `8092`→`8091` 切流 + `reload` 完成时刻，即备份件名尾的 TS）。**本版是停机发版**：停机窗口 **20:20:53–20:22:41 CST，实测 1m48s（108s）**，因 V49 改变该 9 张表的写路径语义（`deleteById` / `delete(wrapper)` 由 DELETE 转 UPDATE），按 [RELEASE-SOP.md](RELEASE-SOP.md) §11.3「含破坏性 Flyway 迁移的版本禁用蓝绿重叠」走 §6 停机路线＝**该禁令的第二次实际触发**（首次为携带 V48 的 v105） |
| 发布内容（用户可读） | 台账 **G16 的逻辑删除半边**（AGENTS.md §0.3 / C1）：双侧 `V49__enable_logic_delete_on_content_tables.sql` 给 **9 张白名单内容表**（`family_photo` / `family_photo_tag` / `family_forum_topic` / `family_forum_reply` / `family_message` / `notification` / `family_anniversary` / `family_event` / `family_memorial_message`）补 `is_deleted TINYINT UNSIGNED NOT NULL DEFAULT 0`，DO 侧 9 处 `@TableField("is_deleted") private Integer deleted;`，**不加 `@TableLogic`**——由全局 `logic-delete-field: deleted` 统一生效。`PlatformInspectionMapper.listAttachedOrphan` 两条 `@Select` 分支补显式 `is_deleted = 0`（MyBatis-Plus 不改写裸 SQL），故 RQ-04「有附件的孤儿照片」不再把软删行判成孤儿。**对外 wire 与读接口形态不变**（无 VO / JSON 键变更）；**行为变更点是删除语义本身**：该 9 张表的删除自此可复原、且同键重建仍受唯一约束（这正是逐表判定把 12 张「含唯一索引 + 有删除路径」表排除的原因） |
| 版本与代码 | 发版基线 = HEAD `4a63201`（V49 反向件 + SOP/LOG 登记批，零 `src/main` 改动），镜像产物取自代码批 `358a4df`（双侧 V49 + 9 个 DO + `PlatformInspectionMapper` + `LogicDeletePersistenceTest` 4 例与 `LegacyLogicDeleteGuardTest` 第 4 例）；前置 `1cb194b`（V49 文档同步批）。本批文档与 `deploy/ecs/k8s/deployment-blue.yaml` 的 tag 订正在发版后另成一批（提交前 `HEAD` 落后于在任产物属预期形态，同 v105 遗留①） |
| 镜像与 jar | jar **140,608,585B / sha256 `4d7eba2ff3b1ccad4f56bb7f8a5e424611d849fb8e5418fce201123a235a760b`**（mtime 20:17，本机 `./mvnw -B -DskipTests clean package` 产出），**三点一致**（本机 `target` ＝ 实例 `/data/family-tree/buildctx/app.jar` ＝ 镜像内 `/app/app.jar`，经 `k3s ctr images mount` 从 `k8s.io` 命名空间掏出比对）。jar 内 h2 与 mysql 迁移各 **49** 支、**V49 在列**（`unzip -l` 实测，主源 19:57 重新生成）。镜像按 §4c buildkit 直写 `k8s.io`（150.7s / 305.9 MiB）：manifest `sha256:7d7c255f3cde93311e164c8aa251223fc54852794c79e3cb1114175e1860225a`、config `sha256:2a7fcea5d3930213d54be6fb1504d5dfbcba241063cee615d230c6dcc689d1d1`，config 四项（entrypoint / workingdir / exposedports / env 五项）与 v105 **逐字相同**、基座层数 1、本版层数 2（＝基座 + 1），配方 `Dockerfile` sha256 `5f00dcedd98b361b…` 与 v105 登记值等值＝**本轮对 §4c 链零 delta**；四项自检（jar 字节等值 / CRI 侧计数 1 / config 等值 / 层数）全过 |
| 迁移与执行方式 | **本版含破坏性 Flyway 迁移 V49**（写路径语义变更）。执行方式＝绿槽（在任）`scale 0` 后，把蓝槽 `set image v106-local` + `scale 1`，**由蓝槽首次启动自动迁移**：现网 `flyway_schema_history` 新行 `version=49 / success=1 / description='enable logic delete on content tables' / installed_on=2026-12-09 20:21:46`（库时钟 CST），首装即成功**不需 `repair`** |
| 数据保护 | 停写前 **20:18:34** 现跑 `/opt/family-tree/backup.sh` 产出 `backups/family_tree_native_20261209_201834.sql.gz`（**86,019B** / sha256 `d828bdba2bfe6d09…` / `gzip -t` 过 / 含 35 条 `CREATE TABLE`、V49 字样 0＝备份取自变更前）与 `config-20261209_201834.tar.gz`（111,787B）。⚠️ `backup.sh` 只 dump 数据库与配置，**不含 containerd 镜像副本** |
| 部署过程 | 只读预检 20:15（绿槽 1/1 `v105-local` 在任、蓝槽 0/0 `v104-local`、顶版 48、35 表、`is_deleted` 命中 0，磁盘 avail 1,786MB）→ 本机 `clean package`（20:17）→ jar 与 Dockerfile 上传 `/data/family-tree/buildctx/` → buildctl 建像（20:19）→ **停机 T0 20:20:53** 绿槽 `scale 0`（20:20:56 pods=0）→ 蓝槽 `set image` + `scale 1`（rollout rc=0，pod `family-tree-app-blue-6845844594-8qz6l` 20:22:27 `Ready`）→ 蓝槽侧 Flyway 落 V49（20:21:46）→ 旁路验收 8091 `FT_SIDECAR_ACCEPTANCE_OK` rc=0 → 备份 conf `/root/family-tree.conf.bak.pre-v106-20261209_202241`（9,137B）→ **六处 sed `8092`→`8091`（`old_left=0` / `new_cnt=6`）→ `nginx -t` 通过 + `reload` 于 20:22:41（rc=0）** → 绿槽保持 `scale 0` 作回滚锚 |
| 现网复测（2026-12-09 20:23 CST，宿主原生 mysqld 只读枚举） | `flyway_schema_history`：**`MAX(CAST(version AS UNSIGNED))=49 / COUNT(*)=49 / SUM(success=1)=49`**、V49 行 `success=1` / `installed_on=2026-12-09 20:21:46`。列侧：`is_deleted` 命中 **9** 张、`information_schema` 表数 **35**。行数：`family`=19、`account`=204、`operation_log` 1694→**1699**（窗口内业务与验收写入）。**软删行盘点**：该 9 张里 `notification` / `family_photo` / `family_message` 的 `is_deleted=1` 合计 **0**（其余 6 张本轮未逐表查询），故 V49 至今无历史行被该过滤吞掉，也意味着**当前回滚不会造成内容复现**（但窗口内一旦有删除即成立，回滚前仍须重跑该盘点） |
| 行为侧证据（删除语义真的改变） | ① 蓝槽启动日志含 V49 迁移成功行；② 该 9 张表的删除经全局 `logic-delete-field` 走 UPDATE 一事由 `LogicDeletePersistenceTest` 4 例在 H2 上锁定、`MysqlPersistenceIntegrationTest` 的顶版常量已抬到 49（受 `MYSQL_IT_ENABLED` 门控，CI `mysql-integration` job 跑真 MySQL）；③ 切流强证据＝切流后请求线程名全为 `http-nio-8091-exec-*`（error.log 的 `WARN` 假凭据行即该线程切片） |
| 验收结果 | 本机 `./mvnw -B test` **BUILD SUCCESS / 1167 用例 / 0 失败**（common 27、domain 153、infrastructure 117、application 583、web 287 含 6 条门控跳过的 MySQL IT；测试文件 123、`src/main` Java 541），四模块覆盖率全过阈（common `0.1612`／阈 `0.15`、domain `0.5710`／`0.55`、infrastructure `0.4720`／`0.45`、application `0.8187`／`0.7574`），Checkstyle 18 检查 × 6 模块 `0 violations`（绑 `validate`，`test` 与 `package` 各跑一遍）。旁路 `sh /opt/family-tree/ft-sidecar-accept.sh 8091` → `FT_SIDECAR_ACCEPTANCE_OK`（rc=0）；亲族哨兵 `mode=k3s base=http://127.0.0.1:8091` 四行 OK（rc=0）；本机 `:80` 的 `/`（首页含"家族记忆"×3）、`/login.html`、`/api/auth/config`、`/api/auth/status` 全 200 |
| 监控与会话 | `up{job="family-tree",slot="blue"}=1`、`{slot="green"}=0`（绿槽休眠属预期，规则 `max by (job)` 故不误报）；`/api/v1/alerts` 空。会话连续性：Redis 仍有 **1** 个 `spring:session:sessions:*` 键（TTL 956s）＝**切流未强制登出**，`session:write:*` **0 键**。日志：`error.log` 无真实 `ERROR` 级命中——`grep -c ERROR` 报 2 系 `WARN … Business exception: code=BIZ_ERROR message=用户名或密码错误`（20:22:35 / 20:22:55），属旁路验收与哨兵的假凭据探测，非系统错误 |
| 在任与回滚 | 在任=**蓝槽 8091 `family-tree:v106-local`**（1/1，pod `family-tree-app-blue-6845844594-8qz6l`，imageID = config `sha256:2a7fcea5d393…`）；休眠=绿槽 `family-tree-app-green`（`replicas=0`、`v105-local`）。**本版回滚锚＝休眠绿槽 + 数据层复原**：v105 的 DO 无 `deleted` 字段、全局 `logic-delete-field` 触发面对它不存在，故 V49 窗口内软删的行会在 v105 **重新可见**（＝已删内容复现），**未先跑 V49 反向件或恢复 20:18 备份前不得 `scale --replicas=1`**；且本次盘点为软删行 **0**，复原成本目前最低——**窗口一拉长该结论即失效，回滚前须重跑件内 9 条盘点**。回滚顺序：① `mysql --defaults-extra-file=/root/.my.cnf family_tree < /opt/family-tree/backup/V49-reverse-logic-delete-columns.sql`（或恢复 `family_tree_native_20261209_201834.sql.gz`，恢复后须按 §5 清 `flyway_schema_history` 的 49 行）；② 绿槽 `scale 1` → 旁路验收 8092 → nginx 六处 sed `8091`→`8092` + `nginx -t` + reload。**§11.3 的第 1/2 级"秒级/分钟级"阶梯对 v105 与 v106 连续两版均不适用** |
| 反向件 | [sql/V49-reverse-logic-delete-columns.sql](sql/V49-reverse-logic-delete-columns.sql)（9 条 `DROP COLUMN is_deleted`，顺序与 V49 的 ADD 逐条等集、三方断言 mysql 9 = h2 9 = `LOGIC_DELETE_ALLOWLIST` 9，sha256 `11ad6b144db659fb7813dfb6069f36d7b2a38b06676e51595266ee70a0335253` / 3,679B / 44 行，随 `4a63201` 入库）**已于 20:23 上传实例 `/opt/family-tree/backup/` 并逐字节等值复验**；V48 那份 `7166d33e3313dfdd…`（4,814B）自 15:17 起亦在实例同目录。**两份反向件均未经现网演练**，且本条登记的 mysql `DROP COLUMN` 为 INPLACE + 表重建（**非 INSTANT**、该表级锁风险件内已写、现网 8.0.46 未实测）。该演练已于 2026-12-09 经用户裁决**取消**（原话「V49之后不需要再回到V48」）：两份件继续入库并保留实例副本作留档，但**不再演练、不作为回滚路径**——本版的库侧回滚收敛为一条：恢复发版前备份 `/opt/family-tree/backups/family_tree_native_20261209_201834.sql.gz`（否则 V49 窗口内的软删行会重新可见）；口径与代价见 [RELEASE-SOP.md](RELEASE-SOP.md) §11.3 的「回滚口径订正」条 |
| 仓库文件清单 | 代码批 `358a4df`：迁移 2 文件（h2 28 行 / mysql 29 行）＋ DO 9 个 ＋ `PlatformInspectionMapper` ＋ 测试 2 类（`LegacyLogicDeleteGuardTest` 4 例、`LogicDeletePersistenceTest` 4 例）＝17 文件；文档批 `1cb194b`：AGENTS.md ＋ 6 份分册 ＋ 3 条 exceptions ＋ SOP / LOG / README ＋ `deployment-green.yaml` tag ＝ 12 文件；`4a63201`：V49 反向件 ＋ SOP §11.3 ＋ LOG 登记；本批（v106 文档同步）：AGENTS.md ＋ 5 份 `docs/` 分册 ＋ SOP（§9 行／§11.3 两条／§16 在任条）＋ 本文件 ＋ README ＋ [`k8s/deployment-blue.yaml`](k8s/deployment-blue.yaml)（`v104-local` → **`v106-local`**，防照旧 `apply` 即把在任槽降级，＝§11 清单纪律第 3 次兑现） |
| 实例侧文档副本（本批） | 本批提交后按 §10 重装实例**五件**（SOP / LOG / README / `k8s/deployment-blue.yaml` / `k8s/deployment-green.yaml`；末件内容未变，同轮覆盖只为消除「未比对」状态），逐件先把旧件留档为 `.bak.pre-docsync5-<重装时刻>`（模式名，实际时刻与现算值只登记在 SOP §10 的 `/opt/family-tree/README.md` 行末——本行若重复登记，会因本行自身入库而再次失效）再 `cmp` 逐字节等值复验。⚠️ **本行不内嵌 SOP / LOG 自身的 sha256**——§10 原口径要求"提交后取 hash 再写进被 hash 的文件"属自指，物理上不可满足（本轮即实测 HEAD 内三处 pin 全部失配，见 [RELEASE-SOP.md](RELEASE-SOP.md) §10 的订正条）；自本批起 SOP / LOG 以 `cmp` 字节等值取证，README 与两份 manifest 仍以 sha256 钉 |
| 遗留事项 | ① ~~**两份反向件（V48 `7166d33e…` / V49 `11ad6b14…`）均未经现网演练**——入库＋上传都不等于演练，需在隔离副本上各实跑一次（需单独点名授权，且 V49 那份会销毁软删历史，演练库须自带样本）~~ **本待办已于同日经用户裁决取消**（原话「V49之后不需要再回到V48」）：两份件入库＋实例副本继续保留作留档，但不再演练、不作为回滚路径；v106 之后的库侧回滚只有一条＝恢复发版前备份 `family_tree_native_20261209_201834.sql.gz`（代价＝该备份之后落库的业务数据全部丢失，且该恢复属 §11.3 第 3 级、仍未演练），见 SOP §11.3 订正条。② `creator` / `modifier` 现值**仍不代表真实操作人**（本批发版当刻全仓 0 个 `MetaObjectHandler` / `FieldFill`，出厂值 `sys`）；操作人审计真源仍是 `operation_log`。**同日更新（台账 G34 / [ADR-008](../../docs/architecture-decisions.md)）**：该机制已在**仓库侧**落地（1 个全局 handler + 34 个 DO 的 68 处 `fill` + 会话侧 `OperatorAuditContextFilter`），**但本批未发版**，故现网写入此刻仍恒为 `sys`；发版后新插入行写当前登录账号 ID、有登录态的更新覆盖 `modifier`，历史行、无登录态的写与 `update(null, wrapper)` 的 17 处不变，两列仍不构成完整审计真源。③ **第 3 级回滚（tar 导入 / buildkit 重建起 pod）仍未演练**（沿用 v104 遗留③）。④ **公网入口链路仍不可用**（非本次发版造成）：`ft-k8s-proxy` 与 `cloudflared` 双双 `inactive`、`:8090` 无监听，对外仅 `:80/:443` 经 nginx 到在任槽可用；本机四项 + `:80` 根路径全 200 只证**槽内链路**健康。⑤ **历史镜像可删候选已达 21 个，但按 §11.4 口径仍不触发**：20:46 CST 以 §11.4 的取证命令复测，containerd `k8s.io` 内 `family-tree:*` tag 共 **24** 条（`app-base` 基座 + **23 个 `vN-local`**，序列 v85–v106、缺 `v100`），镜像库总目 **66** 条；扣除永久保留的 `app-base`／在任 `v106-local`／回滚锚 `v105-local`，可删候选 **21** 个，与 §11.4 在 2026-12-08 登记的 21 条 tag 自洽（该枚列举无 `v104`，+v104/v105/v106 = 24）。⚠️ **本行原写「本轮实测 11 个（镜像总目 24 条），已超 §11.2 步骤 7 的『>2』阈值」三处失实，已于同日订正**：11 取自当次一条未留档命令、复跑无法复现；24 是 `family-tree` 的 tag 数而非镜像总目；§11.2 亦无「>2」阈值——真判据是 §11.4 的**空间压力触发线**（`/` 使用率 ≥80% 或可用 <6G），当前可用 **21G** 未触发。prune 属破坏性操作，本轮**不执行**；若要执行须先按 §11.4 的执行顺序逐 tag 抽 jar 归档并校验，**需另行点名授权**。⑥ 登录态真机点击流复核仍未做（沿用 v103 遗留①）。⑦ `family_private_message.markRead` 的 C4 时间列缺口（纯追加表中唯一有 UPDATE 者）本批未纳入，属独立提案。⑧ 本批文档与 `deployment-blue.yaml` 的 tag 订正**在发版之后提交**，故仓库 manifest 与发版产物存在预期的时刻差（同 v105 遗留①）|

---

## v105 — 存量审计列对齐批（G16 存量半边 V48）随停机换版上线，对外 wire 与业务行为不变

| 项目 | 内容 |
|---|---|
| 发布时间 | **2026-12-09 15:40:22 CST / 07:40:22 UTC**（nginx 六处上游 `8091`→`8092` 切流 + `reload` 完成时刻，即备份件名尾的 TS）。**本版是停机发版**：停机窗口 **15:38:21–15:40:22 CST，实测 2m01s** |
| 发布内容（用户可读） | 台账 **G16 的存量半边**（AGENTS.md C1「存量表口径」）：34 张存量业务表的 `create_time` → `gmt_create`、23 张的 `update_time` → `gmt_modified`（纯追加的 11 张改为补 `gmt_modified` 并收紧 `NOT NULL DEFAULT CURRENT_TIMESTAMP`）、34 张补 `creator` / `modifier`（`VARCHAR(64) NOT NULL DEFAULT 'sys'`），其中 `family` / `family_snapshot` 由既有领域列 `creator_id` 回填。**对外行为不变**：DO 的 Java 属性名保留 `createTime` / `updateTime`，列名由 57 处 `@TableField` 映射，唯一一处 SQL 字面列名 [RoleMapper](../../family-tree-infrastructure/src/main/java/com/mouhin/family/tree/infrastructure/persistence/mapper/RoleMapper.java):25 改为 `gmt_create AS create_time` 保自动映射，故 wire 键名、查询语义、删除语义全部未动。`is_deleted` **刻意不在本批**（唯一键复活流未解，启用需按表白名单另行点名） |
| 版本与代码 | 发版基线 = HEAD `c514bcc`（文档批）／代码 `c5d04da`（G16 存量审计列对齐批：双侧 V48 + 34 个 DO 共 57 处 `@TableField` + `MigrationConventionTest` 第 4 例 + `MysqlPersistenceIntegrationTest` 第 6 例）；前置 `2664046`（G16 评估批与 `LegacyLogicDeleteGuardTest` 护栏）、`10d5e77`（覆盖率阈值上抬 + PMD 决策）。发版后本批登记与分叉闭合改动另成一批（见「遗留事项」⑤：提交前 `HEAD` 落后属预期形态） |
| 镜像与 jar | jar **140,604,433B / sha256 `babcf373f7c0daf1342183b9acdf0b149642f020e56b2a82040acbc83aac323a`**，**三点一致（2026-12-09 15:51 CST 现算复验，非发版当时的回忆值）**：本机 [family-tree-web/target/family-tree-web-1.0.0-SNAPSHOT.jar](../../family-tree-web/target/family-tree-web-1.0.0-SNAPSHOT.jar)（mtime 14:34）＝ 实例 `/data/family-tree/buildctx/app.jar`（mtime 15:13）＝ 镜像内 `/app/app.jar`——末者由 §4c 的 content 两跳取末层 blob（`tar` 127,414,649B、2 层）后 `tar -xOf … app/app.jar \| sha256sum` 抽出，临时件已删（复验 `ls` 命中 0）。镜像 **manifest `sha256:08f1e42312657cb38e09599c790e8a4f947afc18556052cb38302d442baf4ff9`**、**config `sha256:9e35602a085ef0efd2419af06d9d5acdb7077108187b841a3cbe0a3cc3d11e2d`**、**层数 2 = 基座 + `COPY` jar**、config `created=2026-12-09T15:15:48.617580405+08:00`。配方 `deploy/ecs/Dockerfile.app` sha256 `5f00dcedd98b361b…` 与实例 `/data/family-tree/buildctx/Dockerfile` **逐字相同且与 v104 行登记值等值**（基座与配方未动，故本版对 §4c 链零 delta） |
| 迁移与 `repair` | **本版含破坏性 Flyway 迁移**：双侧 [V48__legacy_audit_field_alignment.sql](../../family-tree-web/src/main/resources/db/migration/mysql/V48__legacy_audit_field_alignment.sql)（mysql **160** 条 / h2 **171** 条语句，h2 因无 `MODIFY COLUMN` 拆两条而多 11 条、语义集合等值）；jar 内 `BOOT-INF/classes/db/migration/` 为 h2 **48** + mysql **48**、顶版 **V48**。`V48` 在绿槽独占窗口内执行，`flyway_schema_history` 行 `version=48` / `success=1` / `description=legacy audit field alignment` / **`installed_on=2026-12-09 15:39:27`**，**首装即成功故不需 `repair`**。因该批改名会击穿仍在写的 v104，按 §11.3「含破坏性 Flyway 迁移的版本禁用蓝绿重叠」走 **§6 停机换版**（停机 → 确认 pod 全散 → 绿槽 v105 起 → 迁移落库 → 验收 → 切流） |
| 数据保护 | 停写前 **15:09:29** 现跑 `/opt/family-tree/backup.sh` 产出 `backups/family_tree_native_20261209_150929.sql.gz`（**79,313B**）与 `config-20261209_150929.tar.gz`（111,782B）；当日 03:00 cron 件（79,315B / 111,778B）同存。**数据面本身未重启**：宿主原生 mysqld（8.0.46，`127.0.0.1:3306`）与 redis（6379）进程连续、secret 未改、`.env` 未碰。反向件 [deploy/ecs/sql/V48-reverse-audit-column-renames.sql](sql/V48-reverse-audit-column-renames.sql)（63 行 / 4,814B / sha256 `7166d33e3313dfddab4f6d997c08b8974e74169a8715db2d5afae0559c1e6db7`，由 V48 的 RENAME 语句集程序化派生并断言为其精确逆，**刻意不删 `creator` / `modifier` 与 11 张新补的 `gmt_modified`**——对 v104 惰性）**未经演练** |
| 部署过程 | 只读预检 → 本机 `./mvnw -B clean verify` 全绿（14:34 出 jar）→ jar 与配方上传 `/data/family-tree/buildctx/`（15:13）→ buildctl 建像（config `created` 15:15:48）→ §4c 四项自检 → **15:09:29 备份** → **15:38:21 蓝槽 `scale --replicas=0`** 并确认 pod 全散（停机开始）→ **15:38:28** 绿槽 pod `startTime`（`family-tree-app-green-955c8c599-jbn95`）→ **15:39:27 V48 落库** → **15:40:04** pod `Ready` → 旁路验收 8092 → **15:40:22** 切流（备份 `/root/family-tree.conf.bak.pre-v105-20261209_154022`，9,137B；sed 6 处 `127.0.0.1:8091`→`8092`，复确认 `8091=0 / 8092=6`；`nginx -t` 通过才 `reload`）→ 复验 → 蓝槽保持 `replicas=0` |
| 现网复测（2026-12-09 15:41 首测、15:55 复算，宿主原生 mysqld 只读枚举） | `flyway_schema_history`：**`MAX(CAST(version AS UNSIGNED))=48` / `COUNT(*)=48` / `SUM(success=1)=48`**；表数 **35**（34 业务表 + 该历史表）；列侧命中（`information_schema.columns` 去重表数）**`create_time=0` / `update_time=0` / `gmt_create=34` / `gmt_modified=34` / `creator=34` / `modifier=34` / `is_deleted=0`**；**四列齐备表 = 34 / 34**；`creator` 为 `NOT NULL DEFAULT 'sys'` 的表 **34 / 34**。与 AGENTS.md §0.1 / C1、[docs/agents-md-gap-remediation.md](../agents-md-gap-remediation.md) §4 G16 生产执行条、[docs/data-and-migration-guideline.md](../data-and-migration-guideline.md) §三/§四、[docs/architecture-decisions.md](../architecture-decisions.md) ADR-006 的同日推翻条逐值等值，仓库与生产两侧的顶版与列名自该刻起重新一致 |
| 行为侧证据（改名不改变读写路径的正证） | ① 切流后 `operation_log` **1694 → 1697**、最新行 `gmt_create=2026-12-09 15:40:28`（切流后 6 秒）——写入落进**改名后的列**，非旧列别名；② `RoleMapper` 的 `gmt_create AS create_time` 别名形态在现网可执行且返回 `creator=sys`（`map-underscore-to-camel-case` 生效）；③ `role_menu` 列集含 `creator` / `gmt_create` / `gmt_modified` / `modifier`（该表属每次保存必删必重灌的 11 张唯一键表之一，故 `is_deleted` 不纳入的判据仍然成立）；④ `family.creator` 由 `creator_id` 回填（id 1/2/3 → creator 1/2/3）；⑤ 业务读值未变：`family=19` / `account=204` / 顶名 `周氏家族` |
| 验收结果 | `./mvnw -B clean verify`（未 `source .env`）**1162 用例 / 0 失败**（common 27、domain 153、infrastructure 117、application 583、web 282 含 6 条按门控跳过的 MySQL IT），`BUILD SUCCESS` / `Total time 03:11`；四模块覆盖率过**上调后**的阈值：common `119/738 = 0.1612`（阈 `0.15`）、domain `1098/1923 = 0.5710`（`0.55`）、infrastructure `1154/2445 = 0.4720`（`0.45`）、application `4476/5467 = 0.8187`（`0.7574`），web `1139/1847 = 0.6167` 只报告——**五处 `All coverage checks have been met`**；**Checkstyle 18 检查 × 6 反应堆输出全 0 违规**；`MigrationConventionTest` **4/0/0**（第 4 例把 V48 的双侧覆盖集合钉成等集断言）、`LegacyLogicDeleteGuardTest` **3/0/0**（护栏未改即绿 ⇒ 本批确实未启用逻辑删除）。旁路 `sh /opt/family-tree/ft-sidecar-accept.sh 8092` → **22 项全 OK**、`rc=0`；哨兵四探针 `rc=0`；入口本机经 nginx 的 `/`、`/login.html`、`/api/auth/config`、`/api/auth/status` 与 `:80` 根路径 **2026-12-09 15:50 CST 复测全 200**；`family-tree-error.log` mtime 仍 **`2026-12-06 12:31`**（发版当日零新增 ERROR）；切流后 `session:write:*` **0 键**、`spring:session:sessions:*` 1 键（属空闲窗口读数，按 §11.2 第 5 步不作会话连续性证据也不作反证） |
| 监控 | `up{job="family-tree",slot="green"}=1`（instance `127.0.0.1:8092`）、`{slot="blue"}=0`（蓝槽 `spec.replicas=0` 属预期，规则为 `max by (job)` 故不误报）；`/api/v1/alerts` → **`{"alerts":[]}`**（2026-12-09 15:50 CST 现读，判据读 `data.alerts`，见 v104 行自纠 ③） |
| 在任与回滚 | 在任=**绿槽 8092 `family-tree:v105-local`**（1/1，pod `family-tree-app-green-955c8c599-jbn95`，imageID = config `sha256:9e35602a085e…`，`kubectl get deploy` 的 `.spec…image` 实测为 v105）。**本版回滚锚不是休眠槽，而是"数据层复原"**：蓝槽 `family-tree-app-blue` 仍持 `v104-local`（manifest `sha256:61fa431443bb…`）且 `spec.replicas=0`，**与 V48 后的 schema 不兼容**（v104 的 DO 无 `@TableField` 映射，会按 `create_time` / `update_time` 生成列清单而报未知列）——**未先执行反向件或恢复 15:09 备份前不得 `scale --replicas=1`**。回滚顺序：① `mysql --defaults-extra-file=/root/.my.cnf family_tree < V48-reverse-audit-column-renames.sql`（本行登记时该文件只在仓库，**同日 15:17 已按 §10 上传至实例 `/opt/family-tree/backup/` 并逐字节等值复验**）或恢复 `family_tree_native_20261209_150929.sql.gz`；② 蓝槽 `scale 1` → 旁路验收 8091 → nginx 六处 sed `8092`→`8091` + `nginx -t` + reload。**故 §11.3 的第 1/2 级"秒级/分钟级"回滚阶梯在本版不适用**（其前提是两版共享兼容 schema），本版是该前提的首个反例，已把例外写实进 §11.3 与 §11 首段。更早的 `v103-local` / `v102-local` 镜像仍在 containerd `k8s.io`，同样属"需先跑反向件"一侧 |
| 本批自纠 | ① **发版仓库 manifest 未随发版同步**（本轮只读复核新发现）：实例 `/opt/family-tree/k8s/deployment-green.yaml` 与仓库副本**逐字节等值**（sha256 前缀 `10c3de69abf164d2`）但 tag 仍停在 **`v103-local`**，而 live green 对象已是 `v105-local`——照旧 `apply -f` 该文件会把绿槽**降级**到 v103，而 v103 在 V48 后同样读不到 `create_time`，属"文件比回滚锚还危险"的陷阱。已把仓库 `deploy/ecs/k8s/deployment-green.yaml` 的 tag 改为 `v105-local` 并在 §10/§11 登记；实例副本待与本批文档同轮重传（见遗留 ③）。② **`k3s ctr images ls` 的列是空格填充对齐**：`cut -d" " -f3` 取到**空串**（连续空格被切成空字段），必须用 `awk "{print \$3}"`——首轮 `content get ""` 直接报 `ctr: invalid checksum digest format` 并把后续 JSON 解析全带崩（三个 traceback 全由该空值派生，非镜像异常），复跑改用 `awk` 即拿到 manifest/config/末层三个摘要。③ **`printf` 在 dash 下不认 `\x27`**：批量列计数首轮把 `'\''$c'\''` 写成 `\x27$c\x27`，MySQL 报 `Unknown column '27gmt_create27'`（**7 个计数全错但形状正常**，若只扫输出行首极易当成"库里没这些列"），改用本地 `'\''` 转义后复算即得 0/0/34/34/34/34/0。④ **文档内嵌数字也会说谎**：AGENTS.md C1 偏差清单原记存量 `update_time` **可空 10 / 23**，本轮按 V48 前整库 dump 复算为 **13 / 23**（23 列 = 10 个 `NOT NULL` + 13 个可空，把 `NOT NULL` 计数误写成了可空计数），且现网 `gmt_modified` 可空 13/34 全部落在 23 张更名集内（`nullable_subset_of_renamed=True`）⇒ 本批新补的 11 张全为 `NOT NULL DEFAULT CURRENT_TIMESTAMP`，属文档笔误而非 V48 缺陷；订正已同步 AGENTS.md C1、台账 §4 类型偏差行与新 §4 生产执行条 |
| 实例侧文档副本（V49 批，2026-12-09 上传） | v105 遗留③ 的四件已于本轮全部回传实例，按 §10 三向等值现算复验：`/opt/family-tree/RELEASE-SOP.md` = `55769dc81a1d87bd…` / 297,764B / 1,294 行；`/opt/family-tree/README.md` = `bba7402d959076a9…` / 26,705B / 193 行；`/opt/family-tree/k8s/deployment-green.yaml` = `54c67e0c09d6142c…` / 1,750B / 70 行（tag `v105-local`，与在任槽一致）；本件（LOG）＝与 `git show HEAD:deploy/ecs/RELEASE-LOG.md` 逐字节等值，**自身 hash 不在本行登记**（同 §16.8 自指规则，SOP 亦不钉自身值）。仓库侧文档四件本轮为纯文本、**不进 jar**（迁移只在 `family-tree-web/src/main/resources/db/migration/`），故产物零 delta、不发版。`AGENTS.md` = `e87c813a9f040a89` / 191,373B / 872 行；六份分册现算 pitfalls `efd40c2565d71d14` / 数据 `9cdb86adb6b8e9a5` / 台账 `f3fc8ec169134b63` / ADR `8d80c10bd1e79a5a` / 技术栈 `a8aa4961f42aa647` / 测试 `171e48d50b50877c` / 评审单 `92c12d127143d658`（均非 §10 落点，登记为提交前旧值复核）。⚠️ **本行的 SOP / LOG 等值随本行入库即失效**（20:36 实测）：`4a63201` 把「SOP §11.3 的 V49 已执行条」与「本行自身」写进仓库，令提交后的 `HEAD` blob（SOP `5588239839d47923…` / 298,315B、LOG `80a5568216bff934…` / 258,107B）**不再等于** 20:23 上传的实例副本（`55769dc81a1d87bd…` / 297,764B、`4bd8e18195e142d2…` / 257,640B）——这是 §10 弃用自指 hash 之后剩下的第二种失效形态：**登记动作本身使登记内容为假**。README / 两份 manifest 无此问题（本批不再改动它们的内容口径，blue 的 tag 订正除外，见 SOP §10 该行）。闭合由 v106 文档批的同轮重装完成，等值证据现算登记在 [RELEASE-SOP.md](RELEASE-SOP.md) §10 的 `/opt/family-tree/README.md` 行（SOP 不钉自身 hash） |
| 反向件（已入库，未经演练且演练已取消） | [sql/V48-reverse-audit-column-renames.sql](sql/V48-reverse-audit-column-renames.sql)（57 条 `RENAME COLUMN`，sha256 `7166d33e3313dfdd…` / 4,814B / 63 行）随 V48 代码批同轮入库；[sql/V49-reverse-logic-delete-columns.sql](sql/V49-reverse-logic-delete-columns.sql)（9 条 `DROP COLUMN is_deleted`，sha256 前缀 `11ad6b144db659fb` / 3679B / 44 行）随本批入库，由 V49 的 ADD 语句集程序化派生并三方断言等值（mysql 9 = h2 9 = `LOGIC_DELETE_ALLOWLIST` 9），非手抄。**两份反向件共同点是"未经演练"，差别在回滚语义**：V48 那份改回列名即可让旧槽重新可读；V49 这份 DROP 列会把该批窗口内落下的软删行（`is_deleted = 1`）**重新放回旧槽可见集**，故件内先附 9 条只读盘点语句（`SELECT ... WHERE is_deleted = 1`），非 0 须先确认这些删除是否保留再 DROP，且件内刻意不含任何 `DELETE`。两份反向件其**后均已按 §10 上传至实例 `/opt/family-tree/backup/` 并逐字节等值复验**（V48 那份 2026-12-09 15:17、V49 那份同日 20:23，见 v106 段「实例侧文档副本」行）。**同日经用户裁决取消演练**（原话「V49之后不需要再回到V48」）：两份件转为留档、**不作为回滚路径**（v105 段的回滚口径同受该裁决约束，见本段遗留 ① 与 SOP §11.3 订正条） |
| 遗留事项 | ① **两份反向件均未经演练**（V48 那份 `7166d33e…` 与 V49 那份 `11ad6b14…`，均已入库并于同日上传实例 `/opt/family-tree/backup/` 等值复验，但**入库与上传都不等于演练**——未在隔离副本上实跑过）、**第 3 级回滚（tar 导入 / buildkit 重建起 pod）仍未演练**（沿用 v104 遗留③）：本版把"回滚"从切槽升格为改库，未演练窗口的代价比往轮更高，~~需单独点名授权 + 停机窗口在隔离副本上做一次反向件实跑~~——**该实跑待办已于 2026-12-09 经用户裁决取消**（原话「V49之后不需要再回到V48」），两份件转为留档、不作为回滚路径。取消后本版要回到 V47 schema 只剩一条路径：恢复发版前备份 `family_tree_native_20261209_150929.sql.gz`（v106 之后则为 `/opt/family-tree/backups/family_tree_native_20261209_201834.sql.gz`），且属 §11.3 第 3 级、同样未经演练。② `creator` / `modifier` 现值**不代表真实操作人**（本批发版当刻全仓仍 0 个 `MetaObjectHandler` / `FieldFill`），出厂值 `sys`；操作人审计真源仍是 `operation_log`（AGENTS.md C1 已写明）。**同日台账 G34 / ADR-008 已在仓库侧引入全局审计填充器**（现值 1 个 handler / 68 处 `fill` / 1 个自定义 `ThreadLocal`），但该批**未随 v105 或 v106 发版**，故本条对现网的判定在下一版发版之前继续成立（详见本台账 v106 段遗留 ②）。③ 本批文档与 `deploy/ecs/k8s/deployment-green.yaml` 的 tag 订正**已 commit/push、已回传实例并按 §10 现算复验等值**（三向等值链见本表「实例侧文档副本（V49 批）」行；AGENTS.md 与六份分册属仓库文档，非 §10 落点，不重装实例）。④ **公网入口链路仍不可用**（非本次发版造成，沿用既有登记）：`systemctl is-active ft-k8s-proxy cloudflared` 双双 `inactive`、`:8090` 无监听、`ss -ltnp` 现窗只有 `*:8092`，故对外仅 `:80/:443` 经 nginx 到在任槽可用，外部 ICP 侧此前报 403/RST；本机四项 + `:80` 根路径全 200 只证**槽内链路**健康。⑤ `is_deleted` 与本批四列**分属两次授权**，本条登记时仍未启用；后续任何存量表改造（含补 `update_time` 的独立 C4 缺口 `family_private_message.markRead`）一律单独提案。**（2026-12-09 同日两次更新：① `is_deleted` 的第二份授权已下达（原话「删除标识开始处理，默认值 0」），双侧 V49 按逐表判定范围落地于仓库侧的 9 张白名单内容表；② 该批已随 **v106** 走 §6 停机路线在生产执行（`installed_on=2026-12-09 20:21:46`），生产侧顶版同为 49、`is_deleted` 命中 **9** 张，本条的「仍未启用」自该刻起对两侧均不再成立。执行记录与回滚口径见本台账 v106 段、[RELEASE-SOP.md](RELEASE-SOP.md) §11.3 的 V49 条、AGENTS.md C1 与 [docs/agents-md-gap-remediation.md](../../docs/agents-md-gap-remediation.md) 的 G16 启用批）** ⑥ 登录态真机点击流复核仍未做（沿用 v103 遗留①） |

---

## v104 — 后端分层收口版（web 越层引用归零、转换下沉 app 层），对外行为不变

| 项目 | 内容 |
|---|---|
| 发布时间 | **2026-12-08 21:17:44 CST / 13:17:44 UTC**（nginx 六处上游切流 + `reload` 完成时刻；蓝槽 `apply` 21:15:41、`rollout status` 收敛 21:17:19 CST，pod `family-tree-app-blue-5dcb4985b-kmxgq` 冷启 97s） |
| 发布内容（用户可读） | 本版是规范整改批的落地版，**对外 wire 与业务行为不变**：① 台账 **G11 残余收口**——照片上传端点改收新契约 `common.dto.PhotoCreateDTO`、时间线「类型 / 年份」组合取数与 `TimelineEvent → TimelineEventVO` 转换自 `TimelineController` 下沉到 `TimelineApplicationService.listEventVOs`，实体组装落在 `PhotoApplicationService.savePhoto`，`family-tree-web/src/main` 自此不再 import `domain.entity` / `domain.repository`（越层引用归零）；② [Dockerfile](../../Dockerfile) 补 `ENV TZ=Asia/Shanghai` 两行（**对本次 k8s 产物无效**，见遗留 ①）；③ `application.yml` 两处**纯注释**订正（Lettuce `timeout` 的同时封顶握手语义、`lettuce.pool` 块因无 `commons-pool2` 而惰性）；④ `src/main` 七处无用 import 删净（`AffinityFamilyApplicationService` / `GedcomGeneratorDomainService` / `GenerationRepairDomainService` / `PhotoStorage`，零行为变更）。用户可感知的「自动补标题」「畸形请求 400/415」随 v103 已上线，本版未改动其行为。 |
| 版本与代码 | 发版基线 = HEAD `1c4db6f`，**四个含代码的提交**：`ce5aefa`（`src/main` 七处无用 import 删净 + `UnusedImports` 入表为第 18 个检查）、`bc5870b`（`application.yml` 的 Lettuce 超时口径按黑洞探针实测订正）、`bcefffa`（`Dockerfile` 补 `ENV TZ` 与 yml 注释、运维脚本去 docker 依赖）、`be6696b`（台账 G11 残余批）；其后 `c2c1301` / `c714f23` / `fb7888b` / `1c4db6f` 为纯文档批。`d9a4fa3..HEAD` 的 delta 分段实测：**`src/main` 10 文件 / +95 / −61**（Java 9 ＋ `application.yml`）、**`src/test` 5 文件 / +199 / −53**、`Dockerfile` +2、`config/checkstyle/checkstyle.xml` ±10、其余为 `deploy/` 与 `docs/`（合计 42 文件）。构建自当次工作树，脏项仅 `.idea/dbnavigator.xml`、本批登记文档与未跟踪 `.workbuddy/`，均不参与编译 |
| 镜像与 jar | jar **140,597,942B / sha256 `86eeadba059bdb7aee4bb3793ad86214fd538bf9cb146ecf769a9551fefe75ef`**，三点一致（本机 `/tmp/ft-build/app.jar` ＝ 实例 `/data/family-tree/buildctx/app.jar` ＝ 镜像内 `/app/app.jar`，末者由 `k3s ctr -n k8s.io images mount --rw` 挂载读出）。另验 fat jar 内嵌的四个模块 jar 与 `family-tree-*/target/*.jar` sha256 逐字 MATCH（common `7c4b56c1…`、domain `5f7381bc…`、infrastructure `c730d501…`、application `6a87a476…`），`javap` 复核 `TimelineApplicationService.listEventVOs` 与 `common.dto.PhotoCreateDTO` 在产物内。**§4c buildkit 链**：21:12:32 起、21:14:15 完成（103s），manifest `sha256:61fa431443bbc9cefcf02063c5e3bba3e2c6dc1f95ebf7cd063a48097143d322`、config `sha256:45ba66301eaea7c18bab8fcae5eb34291a2e9fe166926013602c949e101bd541`、**305.9 MiB / 层数 2 = 基座 + 1**；`Entrypoint` / `Env` / `WorkingDir` / `ExposedPorts` / `Cmd` / `User` 与在任 `v103-local` **逐字相同**（配方 `deploy/ecs/Dockerfile.app` sha256 `5f00dced…`，与基座 `44cfc6b8…` 未动） |
| 迁移与 `repair` | **无迁移变更**：`git diff --name-only d9a4fa3..HEAD -- '*/db/migration/*'` 命中 **0 文件**；jar 内 `BOOT-INF/classes/db/migration/` 为 h2 **47** + mysql **47**、顶版 **V47**，与 `flyway_schema_history` 顶 47 一致 → 不需 `repair`，蓝绿同库重叠安全（不触发 §11.3 破坏性迁移禁令） |
| 数据保护 | 发版前 **21:12:21** 现跑 `/opt/family-tree/backup.sh`（脚本现算 sha256 前缀 `a9e42910e329f8a4` ＝ §16.7 登记值，`rc=0`）产出 `backups/family_tree_native_20261208_211221.sql.gz`（**79,282B / tables=35**）与 `config-20261208_211221.tar.gz`（112K / sources=20 / members=26）。当日 03:00 cron 件与 20:20 演练件同在（保留 21 份 / 7 天）。**数据面全程未动**：宿主原生 mysqld/redis 未重启、secret 未改、`.env` 未碰 |
| 部署过程 | 预检（21:00 只读）→ 本机 `./mvnw -B clean verify` 全绿 → jar 与配方上传 `/data/family-tree/buildctx/` → buildctl 建像 → §4c 四项自检 → manifest 备份 → 上传仓库版 `/opt/family-tree/k8s/deployment-blue.yaml`（`v102-local`→`v104-local`，旧件 `/root/deployment-blue.yaml.bak.pre-v104-20261208_211500`，其 sha256 前缀 `666a33f00a9ed9b4` 与 §10 登记的改前值等值）→ 21:15:41 apply、21:17:19 rollout OK → 旁路验收 → 21:17:44 切流 → 复验 → 21:18:19 绿槽 `scale --replicas=0` |
| 切流细节 | 备份 `/root/family-tree.conf.bak.pre-v104-20261208_211744`（9,137B / sha256 前缀 `9a64a2f5161696bf`）→ sed 6 处 `127.0.0.1:8092`→`8091`（复确认 `8092=0 / 8091=6`）→ `nginx -t` 通过 → `systemctl reload nginx` rc=0，**零中断**。**该备份件名尾的 TS 是切流当刻实测值**：首轮拼的是预先想好的 `211800`，与真实 21:17:44 差 16 秒，按 §11.2 的「TS 不得跨步骤沿用产生时刻」纪律当场改名（20:2x 演练批同族坑，本次未留错登记） |
| 验收结果 | `./mvnw -B clean verify`（未 `source .env`）**1157 用例 / 0 失败**（common 27、domain 153、infrastructure 117、application 583、web 277 含 5 条 MySQL IT 按门控跳过）；四模块覆盖率过阈：common `119/738 = 0.1612`（阈 `0.0612`）、domain `1098/1923 = 0.5710`（`0.4406`）、infrastructure `1154/2445 = 0.4720`（`0.1167`）、application `4476/5467 = 0.8187`（`0.7574`），web `1139/1847 = 0.6167` 只报告；**Checkstyle 18 检查 × 6 模块全 0 违规**；`MigrationConventionTest` 3/0/0。旁路 `sh /opt/family-tree/ft-sidecar-accept.sh 8091` → **22 项全 OK**、`FT_SIDECAR_ACCEPTANCE_OK`、`rc=0`（`?v=20261201a` 口径无需改）。入口本机四项（`/`、`/api/auth/config`、`/login.html`、`/api/auth/status`）与公网两项（`https://msjzp.xyz/api/auth/status`、`/home`）全 200。哨兵首行 `mode=k3s base=http://127.0.0.1:8091` + 四行 OK、`rc=0`。**切流强证据用线程名**：`>=21:17:45` 切片 **18/18 = `http-nio-8091`**、`8092` **0 条**。`family-tree-error.log` mtime 仍 `2026-12-06 12:31:54`（当日零新增 ERROR）；切流后 `session:write:*` **0 键**、`spring:session:sessions:*` 1 键 |
| 数据一致性 | **35 表**未变；`flyway_schema_history` 蓝槽起版后复测仍 `MAX(CAST(version AS UNSIGNED))=47 / COUNT(*)=47 / SUM(success=1)=47`（未前滚、未回退）；`operation_log` 自 21:12 起 **+2 条 `LOGIN_FAIL`**（21:17:26 旁路 `__v102_sidecar_missing__` 探针与 21:18:09 哨兵 `__sentinel__`，属每次发版同有的审计副作用，不清理） |
| 监控 | `up{job="family-tree",slot="blue"}=1`、`{slot="green"}=0`（绿槽休眠属预期，规则为 `max by (job)` 故不误报）；`/api/v1/alerts` → **`{"alerts":[]}`** |
| 在任与回滚 | 在任=**蓝槽 8091 `family-tree:v104-local`**（1/1，imageID = config `sha256:45ba6630…`）。回滚锚=**绿槽 `family-tree-app-green`（`spec.replicas=0`、镜像 `v103-local`，manifest `sha256:b027e8022469f166…`）**。第 1 级秒级=反向 sed 8091→8092 或 `cp` 上述 conf 备份 + reload；第 2 级分钟级=绿槽 `scale --replicas=1`（冷启 ≤3.5min）后切回。**两级已于同日 20:22–20:23 按现链路实做过**，本次发版即该链路的第二次真实走通（方向相反）；第 3 级仍未演练。更早的 `v102-local` / `v101-local` 镜像仍在 containerd `k8s.io` |
| 本批自纠 | ① **`workbench upload` 的远端目标写成具体文件名会失败**：`… /data/family-tree/buildctx/Dockerfile --force` 报 `FileTransfer.PathNoWritePermission`（CLI 把远端一律当目录、其后补 `/`），SOP §4c 原样抄的该行命令不可用——已改为上传到目录再实例侧 `mv Dockerfile.app Dockerfile`，SOP 同批订正。② **`k3s ctr images mount --rw <ref> <dir>` 要求目录预先存在**，否则先打印 snapshot key 再 `ctr: no such file or directory`，四项自检 ① 首跑因此假失败（`mkdir -p` 后复跑即等值）。③ `/api/v1/alerts` 计数首跑用 `len(d["data"])` **恒得 1**（那是 `{"alerts": […]}` 的键数），真值须读 `data.alerts`，实测 **0**。④ **镜像 Config 探针首读全 `None`**：docker schema2 的 config blob 把 `Env` / `Entrypoint` / `WorkingDir` / `ExposedPorts` 嵌在 **`config` 子对象**下（顶层只有 `architecture`/`config`/`created`/`history`/`os`/`rootfs`），§4c 的 content 两跳之后还要再取一层 |
| 实例侧文档副本 | SOP 与 LOG 于 **2026-12-08 21:24:38 CST** 同轮重装（`workbench upload` 落 `/tmp` 暂存 → `cp -a` 留 `{RELEASE-SOP,RELEASE-LOG}.md.bak.pre-docsync9-20261208_212438` → `install -m 644 -o root -g root`），两条 `cmp` 分别输出 `SOP_BYTE_EQUAL` / `LOG_BYTE_EQUAL`，暂存件随执行自删（`/tmp/RELEASE-*.md` 命中 **0**）。**SOP 现行值登记位自本轮起为本行的 `12fc44c878199eb7` / 288,161B / 1,290 行**（前值 `0d7e9ce82acc49df` / 285,746B / 1,284 行降为历史层次，实体仍在该 `.bak` 与 git 中）；本轮 SOP 改写共六处——§4c 上传块（upload 目标只能给目录 + 实例侧 `mv -f`）、四项自检 ①（补 `mkdir -p /mntA`，比对路径由 `/opt/staging-c/buildctx/app.jar` 订正为 `/data/family-tree/buildctx/app.jar`）、四项自检 ②（docker 侧半句按批次 E 标注为「无对象可查」，只留 CRI 计数）、§9 发版表新增 v104 行、§11 在任叙述改为蓝槽 v104 / 绿槽 v103、以及新增的「2026-12-08 v104 首跑该链的三条实测补充」bullet。**LOG 自身不钉 hash**（§16.8 自指限制），只以 `cmp` 对 `git show HEAD:deploy/ecs/RELEASE-LOG.md` 复验；本行回填使 LOG 需二次重传，旧件按顺延命名留 `.bak.pre-docsync10-<ts>`。`deploy/ecs/README.md` 本轮未涉及（现算复测仍 `bd25c00c2cb9b2d3` / 25,756B / 193 行）。逐份备份清单与复核命令沿用 15:39／20:04 两轮的同行口径（SOP §10 首段），本轮不重复内嵌。
| 遗留事项 | ① **`Dockerfile` 的 `ENV TZ=Asia/Shanghai` 对本次产物无效**——§4c 配方是 `FROM family-tree:app-base` + `COPY app.jar`，基座里没有该 ENV；现网时区正确是靠两个 deployment 清单的 `TZ` 环境变量（§17.5），与本 ENV 无关。要让镜像自带 TZ 须改 `Dockerfile.app` 或重做基座，属发版链变更（且会破坏配方与旧 `printf` 形态的逐字等价性），需评审而非顺手改。② 登录态真机点击流复核仍未做（沿用 v103 遗留①）。③ 第 3 组剩余：Alertmanager 外发通道（缺外发 webhook）、第 3 级回滚演练（需点名 + 停机窗口）。④ `spring:session` 仅 1 键属晚间空闲窗口的正常读数，不作会话连续性证据也不作反证（§11.2 第 5 步口径） |

---

## 运维变更 2026-12-08 — 第 3 组项 5：第 1/2 级回滚演练实做（蓝槽 v102 在任 66 秒后原路复原）

**写生产批（用户点名"回滚演练本体"授权）**：本批动的是流量与副本数（`kubectl scale` + nginx 切流/reload），**不含任何库数据写入、不含镜像构建、不含 `src/main` 变更**；第 3 级（tar 导入／buildkit 重建后起 pod）仍未演练，不在本批范围。

| 项目 | 内容 |
|---|---|
| 触发原因 | 第 3 组项 5。项 3/4 批已把第 1/2 级的**前提**量完（两版 jar 的迁移集等集、内存余量、蓝槽 blob 齐备、会话在 redis），但前提不等于能力——§11.3 此前只有"可下探到 `v87-local`"这类静态判据，切流到休眠槽这条路径自批次 E（2026-12-07 卸 docker）之后从未按新链路走过，属"有件可试"而非"已验证可回滚" |
| 变更内容 | 动作序列（CST）：**20:19:34 只读预检**（绿槽 1/1 `v103-local` 在任、蓝槽 0/0 `v102-local`、nginx 6 处 `127.0.0.1:8092`、`nginx -t` ok、可用 2025MB、`/` 余 21G、`/opt/family-tree/backups` 余 37G、`k3s ctr` 20 个 tag）→ **20:20:23 现跑 `bash /opt/family-tree/backup.sh`**（该件现算 hash `a9e42910e329f8a4` = §16.7 登记值；产出 `family_tree_native_20261208_202023.sql.gz` 79,237B `tables=35` 与 `config-20261208_202023.tar.gz` 111,773B，保留策略按 `-mtime +7` 而非份数，新增一份不会淘汰既有件）→ **20:20 起蓝槽** `scale --replicas=1`，`rollout status` 96s 完成，pod `family-tree-app-blue-78f56d85cd-7hcxh` 1/1 Running、`/actuator/health` UP，可用内存降至 1652MB（增量落在 §11.3 预估的 768Mi 上限内）→ **20:22:17 旁路验收** `sh /opt/family-tree/ft-sidecar-accept.sh 8091`（脚本无执行位，`-rw-r--r--`，按 §11.2 用 `sh` 调用）→ **20:22:24 切流**：`cp -p` 旧 conf 为 `family-tree.conf.bak.pre-rollback-drill-20261208_202224`（9,137B，2026-12-06 20:52 件）后 `sed -i "s\|127.0.0.1:8092\|127.0.0.1:8091\|g"`，复确认 `8092=0 / 8091=6`，**`nginx -t` 通过才 reload**（脚本内置"测试不过即 `cp` 还原并 `exit 1`"分支未触发）→ **20:23:30 回切** `sed 8091→8092` 并 reload → **20:23:5x `scale --replicas=0`** 恢复休眠锚。**未改**任何 deployment spec、secret、configmap、cron、镜像 |
| 验收结果 | ① 旁路验收 **22 项全 OK**、末行 `FT_SIDECAR_ACCEPTANCE_OK port=8091`、`rc=0`（`api.js?v=20261201a` 等断言在 v102 产物上仍成立，无需按 §10 改脚本口径）。② **落到旧槽的判据 = 线程名，不用会话键数**：该窗口 `spring:session:sessions:*` 为 0 键（用户空闲，TTL 30m），按 §11.2 第 5 步属"既不能当证据也不能当反证"；实测切流后应用日志切片 **44 行全为 `http-nio-8091`**，而最后一条 `8092` 停在 **19:59:16（切流前 23 分钟）**，回切后 `8091` 止于 20:23:30.954、`8092` 自 20:23:40.658 恢复——**双向都有明确的线程名断点，判据成立**。③ 入口复验：切流后 `/`、`/login.html`、`/index.html`、`/api/auth/status`、`/api/auth/config` 全 200，公网 `http://msjzp.xyz/` 与 `/api/auth/status` 200；`/api/auth/config` 返回**真实库值**（`smsLoginEnabled/registerEnabled/registerSmsVerify` 均 true）而非默认值，证明 v102 读到的是同一现网 MySQL。④ 哨兵自适应正确：切流后首行 `mode=k3s base=http://127.0.0.1:8091` + 四行 OK + `rc=0`，回切后自动变 `base=http://127.0.0.1:8092` 同样四行 OK——该脚本从 nginx conf 取端口，无需为本批改动。⑤ **写锁**：`session:write:*` 双向切流后均为 0 键（无残留锁，符合 v102 起只读放行的口径）。⑥ **切流后 HTTP 状态分布**：8 条请求**全部 200，零 4xx/5xx**（含公网入口）。⑦ 复原复验：`diff` 现 conf 与 `.bak.pre-rollback-drill-20261208_202224` **无差异**（`CONF_BYTE_EQUAL_TO_PRE_DRILL`）、nginx 6 处 8092、绿槽 1/1 `v103-local`、蓝槽 0/0、可用 1994MB、`up{slot="green"}=1` / `up{slot="blue"}=0`、`/api/v1/alerts` 为空数组 |
| 现网影响与风险 | 蓝槽在任 **66 秒**，全程零停机（两槽同时就绪后才切、回切前无空窗）。**数据一致性取证**：`flyway_schema_history` 在蓝槽启动并服务后仍为 `MAX(CAST(version AS UNSIGNED))=47 / COUNT(*)=47 / SUM(success=1)=47`，与项 3/4 批抽 jar 得出的"两版迁移集等集、顶版 V47"互证——**回滚不触发前向迁移，也不会出现"库里已 47 而旧代码不认识"**；`operation_log` 窗口内新增 3 行（id 3641 `__v102_sidecar_missing__`、3642/3643 `__sentinel__`，全为 `LOGIN_FAIL` / `ip_address=127.0.0.1`），即旁路与哨兵的假凭据探针审计，与每次发版同副作用，**无业务数据变更**；探针在 redis 留下的 4 个键（`rate:limit:auth-ip*` / `login:attempt:*`）TTL 实测 49–504s，**均有界、无泄漏**；`ip_address=127.0.0.1` 只属直连探针，nginx 侧 `proxy_set_header X-Real-IP $remote_addr` 与 `X-Forwarded-For` 在 80/443 两个 server 块均配置，故真人的限流桶独立于该键，演练不会把线上用户锁在门外。`family-tree-error.log` mtime 仍为 2026-12-06 12:31:54（当日**零新增 ERROR**，文件内唯一一条 ERROR 属 12-06 的 broken pipe）。风险登记：**本演练验证的是"旧槽能否接流量"，未验证"旧槽跑一个更新的库"这一破坏性迁移场景**——后者仍按 §11.3 :524 走停机路线 |
| 本批自纠 | ① **首轮的 nginx 时间切片用错偏移**：我用 `substr($2,14,8)` 取 `$time_local`，正撞本台账 §11.2 :498 记录过的坑（`08/Dec/2026:20:22:41` 的小时从第 **13** 位起，取 14 位会切成 `0:22:41`），字符串比较把全天日志都算进"切流后"，得出一组假数（`39×200 / 21×404 / 20×400 / 7×499`）。**该组数当场作废、未进任何结论**，改用 `substr($2,13,8)` 后真值为 8 条全 200。教训与红线一致：**自己写的"实测"也可能是假，尤其是切片类命令**——本条留在台账里作为 §11.2 :498 的又一现行实例。② 回切后的 `diff` 用**当刻重算的 TS** 拼旧件文件名（`20261208_202330`），而备份件是切流当刻的 `_202224`，首跑报 `No such file`；按实际文件名复跑才拿到 `CONF_BYTE_EQUAL_TO_PRE_DRILL`——**跨步骤引用旧件名必须沿用产生它那一刻的 TS，不能在复验命令里重新 `date`**。③ 试图 `k3s kubectl exec deploy/family-tree-app-blue -- sh -c "ls /app"` 取证镜像内布局失败（`OCI runtime exec … "sh": executable file not found`），属 distroless 基座的既定形态而非回归，Flyway 证据改用库侧只读 SQL 取得 |
| 版本与代码 | 零 `src/main`、零配置、零镜像改动。生产在任仍 `family-tree:v103-local`（绿槽 1/1，pod `…-7b4f5b9c45-hg7x4`），回滚锚仍 `family-tree:v102-local`（蓝槽 0/0，spec 未动；其 `last-applied` 注解停留在 `v101-local` 而生效 `.spec…image` 为 `v102-local`——**注解陈旧、生效值正确**，本批据此把"以 live object 为准"写实了一次）；nginx conf 与演练前逐字节等值，旧件留 `/etc/nginx/conf.d/family-tree.conf.bak.pre-rollback-drill-20261208_202224` |
| 遗留事项 | ① 第 3 组项 5 的**第 1/2 级已闭环**，第 3 级（`ctr images import` / buildkit 重建后 pod 能否起、数据盘不可用时从 SQL 副本回灌）仍未演练，属已知未验证兜底，需单独点名授权与停机窗口。② 第 3 组剩余项：Alertmanager 外发通道（现网无 `alertmanager.service` 与 `/etc/alertmanager`，属新增件且缺外发 webhook）。③ 本批的 SOP/LOG 改动需按 §10 口径重装实例并现算复验，commit 与 push 待点名。**推送状态复核（2026-12-08 20:43 CST）**：本批之前的 4 个提交 `c2c1301`/`c714f23`/`fb7888b`/`1c4db6f` 已经用户点名授权走 SSH 推送，远端 `main` = 本地 `HEAD` = `1c4db6f`、`ahead=0`（须先 `git fetch <ssh-url> main:refs/remotes/origin/main` 才可见，缓存的远程跟踪引用不随显式 URL 推送刷新）。**但本批改动仍未提交**，故 `git show HEAD:` 两值仍是演练前的 SOP `a0389fceec49fc02` / LOG `1bf6ddf05bfb5536`，而工作树与实例为演练后的 SOP `0d7e9ce82acc49df`（285,746B）与 LOG 本批终值（不在本行登记自身 hash，属 §16.8 自指限制）——该分叉属「未提交批次期间 HEAD 落后」的预期形态，本批 commit 后三向归一并现算复验。④ 演练新增的两份备份件（db 79,237B / config 111,773B）与旧 conf 副本均**仍与镜像库同盘同机**，异地容灾已按用户决定关闭，此处只作风险留痕不再列待办 |

---

## 运维变更 2026-12-08 — 第 3 组项 3/4：文档副本正式纳入 §10 托管表，历史镜像 prune 改判为"带阈值的策略"

**只读 + 纯文档批**：对现网仅执行只读枚举与一次 **`/tmp` 内的镜像抽 jar 正证**（不写库、不写 redis、不动 manifest、不删任何镜像、不重启服务）；仓库侧改两个文档。**未执行 prune**——实测结论是"现在删不划算且证据不足"，理由与替代策略见「验收结果」⑤与 [RELEASE-SOP.md](RELEASE-SOP.md) §11.4。

| 项目 | 内容 |
|---|---|
| 触发原因 | 第 3 组（运维加固）项 3 与项 4。项 3 的成因：实例侧 `/opt/family-tree/{RELEASE-SOP,RELEASE-LOG,README}.md` 三份副本此前只在 LOG 里留痕、**不在 §10 落位表**，而 §10 尾注要求"路径必须真实存在且被路由"；且 `README.md` 曾静默分叉到 2026-11-28 快照才被发现。项 4 的成因：§17 批次 E 之后 containerd 里仍堆着 v85~v103 全序列，12-08 早批我只按版本号粗对归档目录就写下"8 个版本有 jar"，该说法未核对镜像 tag 与 jar 是否同一构建 |
| 变更内容 | ① **SOP §10 第一张表补 README 行、并改写既有两行**：三行都写明真源路径、"仓库改动即重传 + 现算 hash 复验、无自动同步"的托管方式、上次重装时刻（2026-12-08 11:07:22 CST）与当时的等值实测（SOP `a40795419be08d82` / 274,878B / 1,271 行，README `bd25c00c2cb9b2d3` / 25,756B / 193 行，LOG 198,211B / 1,111 行）；`RELEASE-LOG.md` 行按 §16.8 自指限制**不登记 hash**。表下新增一段共同复核口径（两侧现算命令 + 旧件命名 `.bak.pre-docsync-<ts>`）并点明 `deploy/DEPLOY.md`／根 README／`AGENTS.md` **实例侧无副本、不构成漂移**，防止把"实例上没看到"当成待办。**该次对齐后，同日 15:39:51 随本批提交后的重传又刷新一轮**（SOP `aa2ae2eff853a5c8` / 281,744B / 1,283 行、LOG 214,302B / 1,142 行；README 未变），本批与 §10 表行均已按现值回填，11:07 那轮只作历史层次保留——**该"按现值回填"随即被下一段「§10 去自指补正」条推翻**：§10 自 20:09 起不再内嵌任何自身现值，SOP 的 hash 改由本台账登记。② 上一批「遗留事项」里"8 个版本有 jar 归档"就地订正（保留原说法作为被推翻对象）。③ **SOP §11.4 追加 prune 策略条**（保留清单、抽 jar 前置、阈值触发），本批不改 `backup.sh`、不改 cron。④ 第 3 组原列的"`/etc/grafana/grafana.ini` 与原生单元日志纳入 `backup.sh`"**只对一半**：`grafana.ini`（69,902B，2024-06-24 出厂件）与 `provisioning/`、`/var/lib/grafana/dashboards` 已随上一批的配置快照入档；**单元与 journald 日志明确不纳入**——日志属可再生的运行痕迹、不是不可再生状态，`journalctl --disk-usage` 实测 304.0M 且无显式 `Storage=` / `MaxRetentionSec=`（默认按磁盘水位自管），每晚再打包一份只会让同盘副本翻倍而非提高可恢复性。 |
| 验收结果 | ① **镜像 tag 枚举**（14:00 CST）：`k3s ctr -n k8s.io images ls -q \| grep family-tree` = **21 个**＝`app-base` + `v85`~`v99` 全序列 + `v96b` + `v100b`/`v101`/`v102`/`v103`（**无 `v100`**）。② **归档 jar 枚举**（`find … -name "*.jar"`）= **11 份**：`jars-pre-prune-20261124/`（v75/v76/v77/v78/v79）、`jars-pre-retire-20261124/`（v80）、`jars-pre-prune-20261126/`（v81/v82/v83）、`jars-pre-prune-20261201/`（v100）、`backups/rollback-20261128/app-v95.jar`。**与现役 21 tag 的交集只有 `v95` 一个**（`v100.jar` 对应 v100 构建，现役是 `v100b-local`，非同一产物）——故"先抽 jar 再删"对 v85~v103 逐条都还欠着，12-08 早批那条按版本号对表的结论作废。③ **blob 完整性审计**（对 21 个 tag 逐个 `content get` 清单里的 digest 比对 `content ls`）：`v85-local`、`v86-local` 各缺 **1 个 blob**，缺的正是 jar 层（`2689b8be…`，manifest 声明 137,891,328B），`content get` 直接 `not found`。**这两版镜像的 jar 已经不可恢复**，删除它们也回收不到空间（悬空元数据）——这是对"当年 prune 会永久失去重建能力"最硬的一次实证。其余 19 个 tag 的 config/层 blob 齐备。④ **抽 jar 可行性正证**（v87）：顶层 `f19481ca…` → `k3s ctr -n k8s.io content get` 得 137,891,840B 未压缩 tar → `tar -xOf … app/app.jar` 得 **137,889,736B**（sha256 前缀 `49b2dddff897cd56`），`zipfile` 校验 549 entries / 423 个 `BOOT-INF/` / `testzip()` 返回 None / `META-INF/maven/com.mouhin.family/family-tree-web/pom.properties` 存在。**该链只在 `/tmp` 落文件，读完即删**，未触碰镜像与快照。⑤ **回收量与空间压力**：`/dev/vda3` 40G 用 18G（余 20G，47%）、`/dev/vdb1` 49G 用 9.6G（余 37G）、`/var/lib/rancher/k3s/agent/containerd` **7.2G**；可删候选 18 个（保留 `app-base` 与在任/锚点 `v103`/`v102`），其中 16 个各带一条 ~131.5MiB 私有 jar 层、2 个（v85/v86）为 0 回收，**上限约 2.0GiB**——在无空间压力的前提下用"不可逆 + 需逐版抽 jar 归档（约 2.1G 新文件，落在同一块盘）"去换 2G，净收益为负。故本批判定**不执行**，改为 §11.4 的策略登记＋空间阈值触发 |
| 现网影响与风险 | 零写现网。唯一副作用是 `/tmp` 内临时文件（含 137MB jar 副本），已随本批 `rm` 并复验目录为空；同时清掉本会话早前的探针残留（`/tmp/probe-bk{,2,3,4}`、`/tmp/backup.sh.g3`、`/tmp/backup.probe-miss.sh`、12-06 的 `/tmp/ft-backup-probe.sh`）。风险登记一条：**`content ls` 共 90 个 blob 与 21 个 tag 的关系无任何监控**，v85/v86 的层是何时、被谁回收的已无从考证——若将来再发生，症状会是"镜像在列表里但起不来"，判据即本批的 blob 审计命令 |
| 版本与代码 | 本批只改 `deploy/ecs/RELEASE-SOP.md`（§10 三行 + 一段注 + §11.4 一条）与 `deploy/ecs/RELEASE-LOG.md`（本条批 + 上一批一处订正），**零 `src/main`、零配置、零镜像改动**；生产在任仍 `family-tree:v103-local`（绿槽 1/1），蓝槽 `v102-local` 休眠 0/0 作回滚锚（14:00 CST 实测） |
| 回滚演练前提核实 | 项 5 的只读前提已量完，**演练本身待点名授权**（切流写生产）。① **两版镜像的 Flyway 内容对读**（14:04 CST，抽 jar 后比对）：`v102-local` 与 `v103-local` 的 `app.jar`（140,533,299B / 140,597,091B，sha 未录）内 `BOOT-INF/classes/db/migration/` 均为 **h2 47 个 + mysql 47 个、顶版同为 V47**，`\|差集\| = 0`（两侧文件名集合等集）。**故回滚不会遇到"库里已有 V47 而旧版代码不认识"**——v103 相对 v102 未带迁移，仓库侧 `git log -1 -- db/migration` 停在 `c4c1a33`，同证。② **内存余量**：`free -m` = 总 3563 / 可用 2002（`buff/cache` 2120 可回收），现役绿槽 java pid 7080 RSS **427MB**，deployment 侧 `resources.limits.memory=768Mi`、`requests=512Mi`（蓝绿同值），故把蓝槽 `scale 1` 的峰值增量 ≤768Mi，落在可用量内；swap 4G 已用 147M。③ **蓝槽镜像完好性**：本批 blob 审计显示 `v102-local` 的 config/层 digest 齐备（`missing_blobs=0`），不存在 v85/v86 那种"tag 在、层没了"的悬空态。④ 会话连续性前提成立（Spring Session 在 redis，v71 起切流不掉线已实证，见 §16.9/§16.10）。**尚缺的只有动作本身**：蓝槽 `scale 1` → `ft-sidecar-accept.sh 8091` 全 22 项 → nginx `sed` 双向切流 → 会话与业务复验 → 回切并休眠。**前四项均为生产写入或流量切换，需用户点名授权后执行——该动作已于同日 20:22:24–20:23:30 CST 经用户点名"回滚演练本体"实做并闭环，见本文件首条「第 3 组项 5」批**；抽取用的 `/tmp` 两份 jar（共 271MB）已删，`df` 复测回 47% |
| §10 去自指补正（同日 20:05–20:10 CST） | 本批入表的 SOP 行**自身就是 §16.8 那个陷阱的现行实例**：15:39:51 那轮把 SOP 自己的 hash（`aa2ae2eff853a5c8` / 281,744B / 1,283 行）钉进了 §10，而该行的写入本身又改动了 SOP ⇒ 提交后现算即得 `93c86c5007e69e8c`，**登记值在写下的那一刻就已过期**（上一轮 11:07 的 `a40795419be08d82` 同病）。故 §10 三行改为**不内嵌任何本文件当前的 hash／字节数／`.bak` 时刻**，只写托管方式与"现算 + `cmp` 对 `git show HEAD:<path>`"的复验判据，SOP 的现值改由**本台账**登记（LOG 亦不登记自身 hash，两侧互不自我引用）。随之连装数轮（SOP 末次 **20:09:49 CST**，另有一次同内容冗余覆盖；全部旧件名、hash 与字节数见下条批「实例侧文档副本」行的实测枚举；均为 `install -m 644 -o root -g root`，每轮 `cmp` 输出 `INSTALL_BYTE_EQUAL`），现行 SOP 为 **`bcbb93e512256053` / 282,929B / 1,283 行**；`README.md` 三轮均未涉及，现算仍 `bd25c00c2cb9b2d3` / 25,756B / 193 行。**登记口径教训**：自指件之间只能单向交叉登记（SOP 的 hash 记在 LOG、LOG 的记在别处或不记），且**必须在被登记文件冻结之后再测并重传**——本批因此多跑了两轮 |
| 遗留事项 | ① 第 3 组余下：~~§11.3 回滚演练~~**已于同日 20:22–20:23 实做并闭环（第 1/2 级，蓝槽在任 66 秒后原路复原，见本文件首条批）；第 3 级仍未演练**、Alertmanager 外发通道（**缺外发目标 webhook，属新增件**）。**异地备份容灾已于同日经用户点名"不处理"，从待办中移除**（2026-12-08 指令原话"异地备份容灾仍缺外部输入 不处理"）——它与 2026-11-28 那条「3 保持原状」是同一决定，SOP §14.7 已按"知情接受的风险"登记，本批不再列项，也不再索要 OSS bucket 与凭据。② 实例侧三份文档仍无自动同步机制，本批只是把口径与判据写进 §10，**下一次改动仍需人工重传**。③ prune 策略若被触发，执行顺序必须是"逐 tag 抽 jar → 落 `backup/jars-pre-prune-<ts>/` 并记 SHA256 → `images rm` → `content prune` → 复跑本批 blob 审计"，不得跳步 |

---

## 运维变更 2026-12-08 — 第 3 组项 1/2：备份脚本加配置快照，`buildkitd` 自愈链前提证伪

**运维变更批**：改一个脚本 + 换装实例 + 三条反证，**无代码变更、无迁移、无镜像构建、无切流、无服务重启**；对 mysqld/redis/k3s 零写入（脚本只读源文件并往 `backups/` 落两件）。

| 项目 | 内容 |
|---|---|
| 触发原因 | 第 3 组（运维加固）首项。`backup.sh` 只 dump MySQL，而恢复一台机器还要 `grafana.db`、告警与抓取规则、`green.env`、k8s 清单、自建 unit 与 root crontab——这些此前**只存在于本盘、无任何副本**（唯一的先例是手工留的 `/opt/family-tree/backups/rollback-20261128/config-snapshot-20261128.tar.gz`，82,765B，11-28 那次回滚时手搓，无机制保证会再产）。 |
| 变更内容 | ① [`deploy/ecs/backup.sh`](backup.sh) 在同一次运行末尾增加配置快照段：20 个候选路径按存在性过滤后打成 `config-<TS>.tar.gz`（mode 600），并把 `crontab -l -u root` 经暂存目录一并入档；三条断言——配置锚点必须齐（`grafana.db` / `green.env` / `family-tree-alerts.yml`）、成员数须大于源条目数、`gzip -t` 通过，任一失败即 `exit 1`；`FT_BACKUP_CONFIG=off` 显式跳过，非法值报错。② SOP §4 与该文件在 §16.7 落位表的行同步（含把两条"现为 `HEAD`"改成过去式，避免被本批提交自身判假）。③ **未做**：`buildkitd` 纳入 `ft-boot-recover`——见下条前提证伪。 |
| buildkitd 前提证伪 | 立项理由是"重启后 §4c 重建链起不来"，实测**不成立**：`systemctl show buildkitd` → `UnitFileState=enabled` / `ActiveState=active` / `ActiveEnterTimestamp=Mon 2026-12-07 17:44:44`，而那次整机重启的 `uptime -s` = `2026-12-07 17:44:04`，即**开机 40 秒后由 systemd 自行拉起**（`multi-user.target.wants` 内 29 个单元含它）；`ft-boot-recover.service` 自身 `ExecMainStatus=0`、`ActiveEnterTimestamp=17:46:35`。再往自愈链里塞一条"确认 buildkitd 在跑"属重复劳动且给恢复链添新失败点，故**不改脚本**，只在此登记取证命令。 |
| 现网影响与风险 | cron 行未动（`0 3 * * * /opt/family-tree/backup.sh >> /var/log/family-tree-backup.log 2>&1`），只是每晚多写一个 112K 的 tar；**该 tar 含明文凭据**（`scrape-token` 与 `.env`/`.sms.env`/`green.env`/`.monitoring.env`），与库备份同盘同域，未新增暴露面；但**任何异地同步（OSS / 跨区快照）必须先加密或排除本件**，否则等于把密钥搬到第二处——此约束已写进脚本注释与 §4。 |
| 验收结果 | 换装前 `/opt/family-tree/backup.sh` = `48f20308ff9ce59b`（与 `HEAD` 等值，即 §16.7 记录的 12-07 版）→ 上传件与安装件同为 **`a9e42910e329f8a4`**（`sha256sum \| cut -c1-16` 现算，13:56:14 CST），旧件留 `/opt/family-tree/backup.sh.bak.pre-g3cfg-20261208_135614`，权限由 `755 root:root` 保持不变。四条实测：**正例** `sources=20 members=26 size=112K`、`gzip -t` 通过、`tar tzvf` 可见 `var/lib/grafana/grafana.db`（1,019,904B，属主 `grafana:grafana`）、`etc/prometheus/scrape-token`（64B）、`var/lib/grafana/dashboards/family-tree.json`（6,044B）、`root.crontab`；**反例一** 把锚点 `grafana.db` 改名 → `rc=1` 且输出"配置锚点缺失 /var/lib/grafana/NOPE.db"（证明断言非恒真）；**反例二** `FT_BACKUP_CONFIG=maybe` → `rc=1`；**对照** `FT_BACKUP_CONFIG=off` → 只出库、无快照、`rc=0`。探针全部在 `/tmp/probe-bk*` 内跑，验毕删除；真跑一次落 `/opt/family-tree/backups/config-20261208_135614.tar.gz`。 |
| 顺带发现 | 脚本尾行"当前保留 N 份"由 `ls -1 backups \| wc -l` 得出，会把 `rollback-20261128/` 目录计入（实测 18 = 17 份库备份 + 该目录），且新引入的 `config-*.tar.gz` 也计入同一数——**该口径自本批起更不准**，但改它属命令输出语义变更、需连带改 §16 对该数字的引用，故未随本批动，已登记为待办。另 `backups/` 总量 449M 里 331M 是 `rollback-20261128/family-tree-v95-local.tar`（docker 时代镜像 tar，随批次 E 已无 `docker load` 可用），属第 4 项 prune 的同批候选。 |
| 版本与代码 | 本批改动 = `deploy/ecs/backup.sh` + `deploy/ecs/RELEASE-SOP.md` 两个文件，无 `src/main` 触碰，故不触发覆盖率与 Checkstyle 门禁（未跑 `./mvnw verify`，本批零 Java 改动）；生产在任仍 `family-tree:v103-local`，与仓库 HEAD 的代码差沿袭 12-08 文档批那条。 |
| 遗留事项 | ① 第 3 组剩余四项待处理（**其中"异地备份容灾"已于同日经用户点名不处理并移除，见下条批「遗留事项」——本行四项的后处置为：prune 已改判为带阈值策略（不执行）、文档副本已入 §10 托管表、回滚演练的第 1/2 级已于同日 20:22–20:23 实做闭环（第 3 级仍待点名）、Alertmanager 仍缺外发目标**）：历史镜像 prune（**须先抽 jar**；本行此前写的"21 个 tag 里 8 个版本有 jar 归档"系按版本号粗对，**已订正**：11 份归档 jar 与现役 21 个 tag 的交集只有 `v95`，详见下一条批的「验收结果」②）、Alertmanager 外发通道（**现网无 `alertmanager.service`、无 `/etc/alertmanager`**，属新增件而非改配置，且需要外发目标）、§11.3 第 3 级回滚演练；~~异地备份容灾（需 OSS bucket 与凭据，且须先解决"配置快照含明文"的加密问题）~~**已于 2026-12-08 经用户点名不处理，作废**。② 实例换装已执行（写实例属第 3 组授权范围，13:56:14）；commit/push 随本批提交 `7541f55` 落地——本条与 §10/§11.4 的文档改动、[`backup.sh`](backup.sh) 同在一个提交，`backup.sh` 的三方等值自提交起为「工作树 = 实例 = `HEAD`」（`a9e42910e329f8a4`），此前「实例 = 工作树 ≠ `HEAD`」的状态即随之关闭。 |

## 运维变更 2026-12-08 — 文档口径对齐（批次 E 之后的回滚阶梯与 profile 实测）

**纯文档批次**：无代码变更、无迁移、无镜像构建、无切流、无服务重启，对现网**只读**（三条 `workbench exec` 枚举命令，见「验收结果」）。起因是当日把「当前项目所有问题」整合成六组时暴露出 SOP/README 仍按 docker 时代描述回滚路径。

| 项目 | 内容 |
|---|---|
| 触发原因 | §17 批次 E（2026-12-07 15:14 删除 dockerd 与五个容器、17:51 回收锚点 datadir）之后，SOP 与 README 多处仍把 compose 栈写成"可随时复活的终极兜底"；照它操作会在事故窗口里直接失败（本机已无 `docker`）。另现网 profile 实测为 `mysql`，而 README 通篇按 `mysql,ecs` 叙述 |
| 变更内容 | **SOP**：§0 适用范围横幅（compose 锚点已删）、§10 锚点库容器读法加不可执行标注、§11 首段（锚点回收 + 回滚锚 docker 摘要失效 + compose app 容器已删）、§11.2 第 6 步、**§11.3 回滚改写为三级阶梯**（秒级 nginx 反向 sed / 分钟级 旧槽 `scale 1` / 十分钟级 k3s 重建 + buildkit 或归档 tar 导入 containerd）、§11.4、§16 表格「冻结回滚锚」列标题、§16 回滚动作条、§16.7 批次 D 第 5 项的"分支保留可用"、§16.8 第 1 项的过期回滚锚句（含两处失真订正：§17.5 锚错、datadir 已删）、§8 回滚节顶部加"批次 E 后整体作废"横幅。**§11.3 的两条裸 bullet 与阶梯 1/2 去重**（判据并入编号项，避免同一动作两处漂移）、**§5 哨兵第 1 条**里"3308/6381 是冻结回滚锚，复核锚点时显式覆口"整句作废（批次 E 后覆口只会得到连不上，不再具备复核意义）。收尾订正三处：README 的 profile 锚点由"§16.10 末条"改为该节实名条目「**30m 滑窗得证**」（末条实为「观测留痕」，原指针悬空）、"compose 时代的默认"补为"默认值"、本条「变更内容」补 DEPLOY.md。**README**：顶部横幅的订正范围由三处扩为四处、profile 条两处（现网实测 `mysql`，锚点指向 SOP §16.10 的「30m 滑窗得证」条）、HTTPS 待办条、数据库形态表、迁移计数 **40 → 47**（两处）。**DEPLOY.md**：ECS 例外第 8 项里「compose 冻结锚点的 3308/6381 仍在同一回环口径内」已订正为随批次 E 删除，并指向 §11.3 回滚阶梯 |
| 现网影响与风险 | 零。未改配置、未重启、未写 redis/mysql/secret/manifest，唯一动作是只读枚举与本机文件编辑 |
| 验收结果 | ① **镜像枚举**（10:18 CST）：`k3s ctr -n k8s.io images ls -q \| grep family-tree \| sort` = **21 个 tag**（`app-base` + `v85`~`v99` 全序列 + `v96b` + `v100b`/`v101`/`v102`/`v103`，缺 `v100`）——推翻我最初按 12-01 记录写下的"只剩近三次"，也确认 **历史镜像 prune 仍未做**。② **归档件**（10:18–10:19 CST）：`/opt/family-tree/backups/rollback-20261128/` = `family-tree-v95-local.tar` + `app-v95.jar` + `config-snapshot-20261128.tar.gz` + `RESTORE.md` + `SHA256SUMS` + `ft-make-base.sh`；`/opt/family-tree/backup/` 有 `family-tree-app-base-20261125.tar.gz`（63,323,878B）与 **`family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，批次 E 当日断链副本）**。③ **归档可读性**：三份 tar 均同时含 `index.json` 与 `manifest.json`（OCI + docker-archive 双元数据），`k3s ctr` 版本 = `github.com/k3s-io/containerd v1.7.27-k3s1`；**该判据只到"元数据齐备"，不含导入后能起 pod**，故第 3 级仍标未演练。④ **备份链现状**：`backups/family_tree_native_*.sql.gz` 最新为 **`20261208_030001`**（批次 A 换装后 cron 产出的原生库副本，二次印证 12-07 换装生效）。⑤ **迁移计数**：`ls .../db/migration/{h2,mysql} \| wc -l` = **47 / 47**，顶版 V47（与 AGENTS.md 机判表同源）。⑥ 编辑后用 `python3` 断言逐条命中锚点句（未出现吞邻句），并复扫 `随时复活\|docker start family-tree-app\|冻结回滚锚\|容器仍在` 等旧表述，残留均为带删除线/订正语气的历史留档 |
| 顺带发现 | 实例侧 `/opt/family-tree/README.md` 的真源是 `deploy/ecs/README.md`（非仓库根同名件）；该副本曾为 **2026-11-28 21:08 快照**（185 行 / 19,207B，无顶部横幅）与仓库分叉，**已于 11:07:22 随本批重装对齐**（见「实例侧文档副本」行）。但它**没有同步机制**，下次该文件改动仍会漂移——要么纳入同步要么改名退役，属待决策项（第 3 组）。**该决策已于同日落地**：三份副本正式写入 §10 落位表，口径取"重传 + 现算 hash 复验"而非新建同步机制（见"第 3 组项 3/4"批） |
| 版本与代码 | 本批三个 commit 已落地并推送：`65b0d37`（作废 compose 回滚锚叙述 + 三级回滚阶梯）、`bc5870b`（Lettuce 黑洞按探针实测订正）、`be6696b`（台账 G11 残余批，web `src/main` 越层 import 归零）；推送后本地与远端等值，但该等值须先 fetch 才可见（见下）；**具体 HEAD 值不在本行登记**——含本行的提交本身就会让 HEAD 再前移一位，属 §16.8 同类自指，复核现算 `git ls-remote git@github.com:mouhinU/Family_Tree.git main`（**不用 `git rev-parse origin/main`**：本仓经显式 SSH URL 推送不会刷新缓存的远程跟踪引用，`git status -sb` 会持续显示「领先」，须先 `git fetch <ssh-url> main:refs/remotes/origin/main`）。生产在任仍 `family-tree:v103-local`（绿槽 1/1、java pid 7080、`restartCount=1`），蓝槽 `v102-local` 休眠作回滚锚；该镜像的代码基线**早于本批三个 commit**，其中 `be6696b` 含真实 `src/main` 改动、`bc5870b` 含 `application.yml` 的注释改动（值未动）——**两者均未发版**（发版需点名授权） |
| 实例侧文档副本 | **2026-12-08 15:39:51 CST 曾达到 `origin/main` = 工作树 = 实例三向等值**（提交 `7541f55`），但**该等值随本会话后续的 §10/§11.3/§11.4 编辑当场失效**——实例侧停在 SOP `aa2ae2eff853a5c8`（281,744B）、LOG `fd57e733d2ffb85b`（214,302B），而仓库工作树已前移，正是本行末句"任一份文档再次改动后须重传"所要拦截的情形。**20:04:12 CST 第二次重装**（覆盖提交 `7541f55` + `c01c659` 之后的工作树）：旧件留 `{RELEASE-SOP,RELEASE-LOG}.md.bak.pre-docsync2-20261208_200412`（281,744 / 214,302 字节，`cp -a` 保 mtime 故显示 15:39，非落位时刻），`install -m 644 -o root -g root` 后就位，两侧 `cmp` 输出 `SOP_BYTE_EQUAL` / `LOG_BYTE_EQUAL`，README 本轮未涉及（现算复测仍 `bd25c00c2cb9b2d3`）。**该轮之后 SOP 又被 §10 去自指批连续改写，同日 20:2x 因"异地备份容灾不处理"的关闭批再次改写**（现行 SOP 见本行末句的登记位；`bcbb93e512256053` / 282,929B 是 20:09:49 落位的那一版，随后被覆盖，只作备份链中的一环留存）。**hash 登记口径（本批起）**：SOP 与 LOG **都不钉自身 hash**——写那一行本身就是对同一文件的改动，属 §16.8 自指陷阱（本行此前钉的 `aa2ae2eff853a5c8`、SOP §10 此前钉的 `a40795419be08d82` 两度"等值"都随后续编辑当场失真，即反面教材）。改为**交叉登记 + 逐字节复验**：**本行登记 SOP 的 hash（SOP §10 对该件既不登记 hash 也不登记字节数）**，取 `git show HEAD:deploy/ecs/RELEASE-SOP.md` 与实例 `/opt/family-tree/RELEASE-SOP.md` 现算同值为准；LOG 自身只以 `cmp` 对 HEAD blob 复验、不登记 hash。`deploy/ecs/README.md` = `bd25c00c2cb9b2d3`（25,756B / 193 行，本日 SOP 各轮重装均未涉及；前身是 11-28 快照 185 行 / 19,207B）；`deploy/DEPLOY.md` 工作树 `fc15953996fd4a12`（实例侧无托管副本，不构成漂移）。当日旧件留档实测（`sha256sum \| cut -c1-16` + 字节数，20:12 CST 现算）——SOP 六份：`pre-docsync-20261208_110722` = `6d2e400beb17de3f` / 269,123B、`-153951` = `a40795419be08d82` / 274,878B、`.bak.pre-docsync2-20261208_200412` = `aa2ae2eff853a5c8` / 281,744B、`-3-20261208_200857` = `93c86c5007e69e8c` / 282,119B、`-4-20261208_200949` = `c83364b41ab90387` / 282,666B、`-5-20261208_201044` = `bcbb93e512256053` / 282,929B。**`-153951` 与 `pre-docsync2-200412` 两份正是 §10 曾先后钉为"三向等值"的那两个值**，它们作为备份名而非现值留存，即自指登记的反面教材。末轮 `-5-` 与 20:09:49 装的**同一份**（`bcbb93e5`），属"改一次装一次"链条上的冗余覆盖，登记在此以免误读为两个版本。LOG 四份：`pre-docsync-20261208_110722` = `ad374e0a6bc961f3` / 191,513B、`-153951` = `d4a47cac5012165c` / 200,435B、`.bak.pre-docsync2-20261208_200412` = `fd57e733d2ffb85b` / 214,302B、`-4-20261208_201059` = `665b716220e4dad1` / 214,693B（即 15:39 批登记"214,302B / 1,142 行"之后、20:04 装上的那份）、`-5-20261208_201224` = `e141b84105a21170` / 217,363B。**本枚举止于 20:12:24 CST 那一轮**：此后每次重传只会按 `.bak.pre-docsync<N>-<ts>` 顺延一份同族备份，不再逐份登记——登记的目的是留"可回退到哪几版"的清单，而清单本身若每轮重写，就又造出一个自指件（见 SOP §10 同一行的教训）。现行件恒为 `root:root 0644` 且与 `git show HEAD:<path>` 逐字节等值，这一条比逐份备份名更有判定力。README 仅 `pre-docsync-20261208_110722` = `370df10472b5a80e` / 19,207B（11-28 快照）。现行件均为 `root:root 0644`。复核命令——实例侧只读枚举：`workbench exec -i i-uf62f6628at8ehgwonbg -r cn-shanghai --command 'cd /opt/family-tree && sha256sum RELEASE-SOP.md RELEASE-LOG.md README.md'`（取每行前 16 位）；本地同口径：`for f in deploy/ecs/RELEASE-SOP.md deploy/ecs/RELEASE-LOG.md deploy/ecs/README.md; do shasum -a 256 "$f"; done`。**任一份文档再次改动后须重传并现算复验，分叉即在本行回填，不得留旧值。****SOP 现行值登记位（该登记位随每轮 SOP 冻结后移，2026-12-08 21:24 起已迁至本台账「v104」节的「实例侧文档副本」行；以下为迁移前的末值，只作历史层次）**：`0d7e9ce82acc49df` / 285,746B / **1,284 行**（§11.3 新增「第 1/2 级回滚演练已执行并通过」条、并把上一行的待演练范围收窄为"仅剩第 3 级"之后的版本；前值 `a0389fceec49fc02` / 283,329B / 1,283 行（§13.7/§14.7 异地副本复确认批）随之降为历史层次）。本轮重装时刻与旧件名按上文"枚举止于 20:12:24、此后顺延不逐份登记"的口径处理，只登记落位后的现算三值与 `cmp` 结果。**本轮实测落位（20:27:09 CST）**：旧件 `cp -a` 为 `{RELEASE-SOP,RELEASE-LOG}.md.bak.pre-docsync6-20261208_202709`（实测 283,329B / 219,982B，即上一登记轮 `a0389fceec49fc02` 与 `1bf6ddf05bfb5536` 的实体留存；承 15:39 起的顺延序列，另有一份同族 `RELEASE-LOG.md.bak.pre-docsync6-20261208_201332` = 218,208B 落在枚举冻结线之后，不逐份登记）（承 15:39 起的顺延序列，不再逐份登记），`install -m 644 -o root -g root` 后就位；实例侧现算 SOP `0d7e9ce82acc49df` / 285,746B、LOG `ffa000bd0ae1698f` / 228,843B、README `bd25c00c2cb9b2d3`（本轮未涉及），两条 `cmp` 均输出 `*_BYTE_EQUAL`，`/tmp` 暂存件计数 0。**LOG 因回填本句而二次重传**（属本行教训里"被登记文件冻结之后再测"的正常代价：SOP 已冻结不再动，故二次只装 LOG；LOG 现值仍以 `cmp` 对 `git show HEAD:deploy/ecs/RELEASE-LOG.md` 判定，不在本行登记 hash） |
| 本次执行后仍剩余 | 第 2 组（代码）：Redis 黑洞形态无超时（需 `client-type: pool` + `ClientOptions/TimeoutOptions`，可能牵动 `commons-pool2` 依赖 → 走 Part F）、web 越层 import 2 行、`MysqlPersistenceIntegrationTest` 本地门控说明。第 3 组（运维加固）：~~按新回滚阶梯做一次演练~~**第 1/2 级已于 12-08 20:22–20:23 实做闭环（见本文件首条「第 3 组项 5」批），第 3 级仍待点名授权**、~~`buildkitd` 纳入 `ft-boot-recover` 自愈链~~（已撤销并证伪，见上条批）、Alertmanager 外发通道、`/etc/grafana/grafana.ini` 与原生单元日志纳入 `backup.sh`、历史镜像 prune（21 tag，**12-08 已改判为带阈值的策略，见 §11.4**）、实例侧 README 快照处置（**已正式入 §10 托管表**）；~~异地备份容灾~~**已按用户 12-08 点名"不处理"关闭**（同 11-28「3 保持原状」，见 SOP §14.7）。第 4 组（安全/密钥，均需点名）：Grafana `secret_key` 仍出厂默认、WS 允许源通配（`WebSocketConfig.java:35`）、HTTPS/备案联动的 profile 切档。第 5 组：G16 存量表 ALTER（先出逐表判定表）。第 6 组（需定方向）：MapStruct 引入、PMD、覆盖率阈值上调、跨族亲族生产开关 |
| 遗留事项 | ① §11.3 回滚演练：**第 1/2 级已于 2026-12-08 20:22–20:23 实做闭环**（见本文件首条「第 3 组项 5」批）；第 3 级仍未演练，只是"有件可试"而非"已验证可回滚"；② 本批 commit/push 与实例侧三份文档重装**均已执行**（首批三项推送 `e2a40ed..be6696b` 走 SSH，本行回填所在的后续提交同批推送；重装 11:07:22，旧件留 `.bak.pre-docsync-20261208_110722`）；③ `be6696b` 的 `src/main` delta 尚未发版到 ECS，下次发版须走 `clean package` 全链并以 jar/字节码核对，不得沿用旧产物；④ 第 4 组 Grafana `secret_key` （仍出厂默认）与 `WebSocketConfig` 的 `*` 源策略待签字；⑤ 第 5 组 G16 存量表 ALTER 需先出逐表"是否在用"判定表 |

---

## 运维变更 2026-12-08 — 活会话样本取证（关闭 §16.9 唯余项，会话侧问题链全闭）

无代码变更、无迁移、无镜像构建、无切流、**无服务重启**；对生产 redis **零写入**（与 12-07 复验批不同，那批留了一条 60s 探针键）。操作对象是用户 08:09 真实登录后产生的**活会话**，判据明细见 [RELEASE-SOP.md](RELEASE-SOP.md) **§16.10**。

| 项目 | 内容 |
|---|---|
| 触发原因 | 用户以「2」点名选定 §16.9 唯余的「活会话样本」：30m 滑窗刷新与 `spring:session:sessions/<uuid>` 哈希形态此前在原生实例上只有历史 AOF 侧写（12-07 那轮 `dbsize=0`，无可测活键）。该残留自 2026-12-06 数据面迁原生起一直未闭 |
| 关键时刻 | 08:09:05 登录产生会话（AOF 解码值）→ **08:14:50** 首探命中活会话（`DBSIZE=3`）→ 08:15:32 采样 A（`ttl=1422`）→ **08:16 解码 + AOF 重放** → **08:17–08:18 冷拷重载实证** → 08:20:29 实例 SOP 副本落定 |
| 变更内容 | 对现网**唯一**的副作用是启动一台一次性 redis（端口 **6399**、`dir /tmp/redis-reload-sess` 0700、`save ""`、`appendonly yes`、只绑环回），用后 `SHUTDOWN NOSAVE` + `rm -rf`。会话 ID 经 0600 临时文件传给 `grep -f`（不进 argv），脚本与临时件全部删除。**未打印任何会话 ID 明文与属性值**：ID 以 sha256 前 8 位指代，属性只记字节数与 sha8 |
| 现网影响与风险 | 零。冷拷副本含用户名与 CSRF，故目录 0700 / 文件 0600 且用后即删、严禁入仓库；生产 redis 在取证期间读写计数未受扰（`DBSIZE` 前后均 **3**、该键 TTL 连续递减、`8092` 与 nginx `80` 均 **200**） |
| 验收结果 | ① **哈希形态**：`spring:session:sessions:<uuid>`（UUID 36 位）、`TYPE=hash`、`HLEN=7` = `creationTime` / `lastAccessedTime` / `maxInactiveInterval` + `sessionAttr:{SESSION_USER_ID, SESSION_FAMILY_ID, SESSION_USERNAME, CSRF_TOKEN}`。② **时间字段是 JDK 序列化**（`…sr java.lang.Long…xp` + 8 字节大端），首轮直接进 shell 算术即报错，改为解析 `xp` 后定宽字段：`creationTime`=08:09:05、`lastAccessedTime`=08:09:15、`maxInactiveInterval`=**1800s**。③ **滑窗得证**：同刻 `ttl_s=1378` 与「距 `lastAccessedTime` 422s」相加 **= 1800 精确**，证明 TTL 锚在 `lastAccessedTime` 而非创建时刻。④ **刷新轨迹**：AOF 内该键 **34** 条命令 = `HMSET` 17 + `PEXPIREAT` 17，到期值整体前移（首 08:39:05、末 08:39:15），**非严格单调**（相邻 -63ms，属并发请求各自计时）——故判据取"次数与整体前移"而非逐条递增。⑤ **写闸门生命周期**：08:14:50 有 `session:write:*` **1** 个，08:16 该会话对应键 `exists=0`，AOF 为 `SET` 1 + `DEL` 1 ⇒ 租约成对、无残留锁。⑥ **持久性实证（不做破坏性重启）**：把**当前** AOF 冷拷进一次性实例 → `DB loaded from append only file` 命中 1、`dbsize=3`（`spring`/`family`/`rate` 各 1）、会话键 **sid 与现网同一**（两侧 sha8 `47d2ec74`）、`type=hash`、`hlen=7`、`ttl=1343` vs 现网同刻 **1345**；复核端口监听 **0**、目录已删。⑦ **顺带核正一条前提**：现网 JVM 进程环境 `/proc/7080/environ` 实测 `SPRING_PROFILES_ACTIVE=**mysql**`（非 README compose 时代的 `mysql,ecs`；pod spec `env` 只有 `SERVER_PORT` / `TZ`，唯一 `envFrom` 是 `ft-app-env`，secret 该键亦为 `mysql`），故 `application-ecs.yml` **未加载**、`application-mysql.yml` 无 `servlet.session` 覆写，30m 生效自 [application.yml](../../family-tree-web/src/main/resources/application.yml)；同读还确认 `TZ=Asia/Shanghai` 已进入 JVM 环境（时区批的 manifest 显式 `TZ` 生效） |
| 结论 | §16.9 的唯余「活会话样本」**就此关闭**：活会话的形态、30m 滑窗语义、刷新轨迹与 AOF 可复原性全部在原生实例上实测到位。**会话侧自 2026-12-06 数据面迁原生起的问题链（写在哪 → 会不会重载 → 活样本能否复原）至此闭合**，后续重启无需再以"会话必丢"为假设；仍成立的前提是 `appendfsync=everysec` 最多丢 1s 内的写 |
| 版本与代码 | 未构建镜像、未动 jar、未改仓库源码、未改 `redis.conf` / secret / manifest；生产在任版本仍是 `family-tree:v103-local`（green 槽 1/1、java pid 7080 自 12-07 17:45 重启后未再重启、`restartCount=1`），蓝槽 `v102-local` 休眠作回滚锚 |
| 修改的仓库文件 | 仅文档：本条；[`RELEASE-SOP.md`](RELEASE-SOP.md)（**1254→1268 行**、**264,177→269,123B**）新增 **§16.10**（十条取证），并把三处「唯一残留是活会话样本」改为已补齐——**§12.4** 首条、**§16.8** 末条（改为"§16.8 至此无会话侧残留"）、**§16.9** 结论行加指针，另 §16.5 的 AOF 布局行补记 08:16 的 **181,049B** 读数 |
| 实例侧文档副本 | `/opt/family-tree/RELEASE-SOP.md` 于 **2026-12-08 08:20:29 CST**（`stat` 实测 `08:20:29.642 +0800`）覆盖为现行副本：sha256 `6d2e400beb17de3fb0a038d94327a49d96d66d93617e51602b601fdf22022dd9`、269,123B/**1268 行**、`root:root` 0644，与仓库工作树 `cmp` 输出 `BYTE_EQUAL`；替下的 `a73cfebb…`（264,177B/1254 行，即本日 `green.env` 对齐批那版）留 `/root/RELEASE-SOP.md.bak.pre-s17sid-20261208_082029`。**该中间态从未入库**（本批一次性提交只落最终 blob，git 里不存在 `a73cfebb…` 这一版），复原只能靠那份实例备份——这点如实登记，不写成"可由 git 复原"。上一跳 `be68fbb2…` 的 git 复原可用性已实测（见「`green.env` 对齐」条同行）。**本台账自身的实例副本另在 SOP 落位之后覆盖**；复核用 `sha256sum /opt/family-tree/RELEASE-LOG.md` 与工作树比对，备份名以 `ls /root/RELEASE-LOG.md.bak.pre-s17sid*` 现查。本批三个探测脚本（`/tmp/sid_probe.sh`、`sid_probe2.sh`、`sid_reload.sh`）与文档脚本执行完即删，实例 `/tmp` 不残留 |
| 回滚锚 | 本批无破坏性动作：文档副本备份见上行；一次性 redis 已 `SHUTDOWN NOSAVE`、`/tmp/redis-reload-sess` 已 `rm -rf`；未触碰 secret / manifest / redis 配置，故无需 k8s 或 redis 侧回滚。应用回滚锚仍是蓝槽 `v102-local`（休眠） |
| 遗留事项 | ① 本批**顺带发现**的档案口径分歧（现网 profile = `mysql` 而 `deploy/ecs/README.md` 通篇按 compose 时代写 `mysql,ecs`）：影响面是 `application-ecs.yml` 那三条 Cookie 属性（`http-only` / `secure:false` / `same-site:lax`）**并未随 k3s 部署下发**，其类注释里"这三行都会透传…是真生效的"对该 pod 不成立。是否切档属 §0 表内已标「暂缓」的决定，且需核对 Cookie 默认值差异，**未在本批处置**；仅在此登记现象。② §16.8 / §11.1 其余待点名授权项状态未变：Grafana `secret_key`、镜像 `ENV TZ` 烘焙、G16 存量表 ALTER、覆盖率阈值上调、PMD。③ 本条「实例侧文档副本」登记受 §16.8 自指限制：此后任何台账改动都会使实例份滞后，复验一律现算 |

---

## 运维变更 2026-12-08 — `green.env` 磁盘副本与 secret 对齐（解除 §11.1 的 `--from-env-file` 数据面陷阱）

无代码变更、无迁移、无镜像构建、无切流、**无服务重启、未动 secret / manifest / 数据库**。现网的唯一写入是磁盘文件 `/opt/family-tree/k8s/green.env` 的 **2 行取值**，闭合的是 12-07 会话持久性复验批「遗留事项 ①」那条潜在故障。判据与命令要点见 [RELEASE-SOP.md](RELEASE-SOP.md) **§11.1 陷阱子条**与 **§16.9** 末条。

| 项目 | 内容 |
|---|---|
| 触发原因 | 12-07 的 §16.9 复验顺带发现：绿槽 pod 只 `envFrom` secret `ft-app-env`，而 SOP §11.1 的 `k3s kubectl -n prod create secret generic ft-app-env --from-env-file=/opt/family-tree/k8s/green.env` 读的是**磁盘副本**；12-06 22:0x 那次数据面切换只改了 secret（6379/3306）没回写文件，副本仍是 compose 口径（mtime 停在 2026-12-01 21:08）。任何一次照 §11.1 原样重跑的 secret 重建都会把应用同时指回 3308 与 6381——而批次 E 后这两个端口**连容器都不存在**（§16.9 实测 6381 `Connection refused`）⇒ 全员登录失效、页面 500 |
| 授权与关键时刻 | 用户以「1」点名选定该待办项后执行；写入时刻 **2026-12-08 08:09:37 CST**（先只读探测取现值与 secret 全量比对，再改，再复验，均为同一次远程会话内实测） |
| 变更内容 | `SPRING_DATA_REDIS_PORT` `6381`→**`6379`**（第 9 行）、`DB_URL` 的 `jdbc:mysql://127.0.0.1:3308/family_tree?...`→**`:3306`**（第 13 行，其余参数含 `serverTimezone=Asia/Shanghai` 原样保留）。其余 **17 个键一字未动**；`diff` 输出恰好 **4 行**（2 删 2 增，即 `9c9` + `13c13`），无任何行序/新增变化。**口令等值未改写、未打印**：比对与替换都只按键名与端口字面，命令行里不含任何凭据值。权限全程 `root:root 600`——GNU `sed -i` 是临时文件 + 重命名，会把 0600 洗成 umask 默认，故显式 `chown root:root` + `chmod 600` 并以 `stat -c '%U:%G %a'` 复验（改前改后同为 `root:root 600`） |
| 现网影响与风险 | 零运行时影响：该文件不是任何 systemd 单元或运维脚本的 `EnvironmentFile`（实测扫遍 `/etc/systemd/system`、`/usr/local/sbin`、`/opt/family-tree` 脚本，引用者只有本 SOP 与台账），pod 也不读它，故改动不触发任何进程行为变化。风险在"改错文件"一侧，由备份 + 逐键比对 + 反向对照三重锁住 |
| 验收结果 | ① **逐键全量比对（闭合判据，不是"看了那两行"）**：以 python 把磁盘 19 键与 `kubectl get secret ft-app-env -o json` base64 解码后的 19 键**逐名等值**比对，输出只报键名与 MATCH/DIFF，**值不进日志** → `file_keys=19 secret_keys=19 same=19 diff=0`。② **反向对照证判据非恒真**：同一比对器跑改前那份备份当场 `keys=19 diff=2 / diffkeys=DB_URL,SPRING_DATA_REDIS_PORT`——正是被修的这两键。③ **现网未扰动**：`k3s kubectl -n prod get pod` 的 `family-tree-app-green` 仍 **1/1 Running 且未重启**；`curl 127.0.0.1:8092/api/auth/status` = **200**、经 nginx 的 `http://127.0.0.1/api/auth/status` = **200**；蓝槽继续休眠。④ 文件哈希链：改前 sha256 `23c4ac16bb4014b2b1084fb320b0445c6bdff077452d71566bdb859bc38407e8` → 改后 `b9cdfa98e43cab7a3c521f9ee4e606892e4867737c1079a518f49fe4c3d4357e`（20 行 / 19 键的形态未变） |
| 结论 | §11.1 的 `--from-env-file` 陷阱就此**解除**：现在照该命令重建所得 secret 与现网生效值等价。**但该子条要求的前置对照不得因此省略**——文件与 secret 是两个对象，任一侧单独改动即重新分叉；12-06 的教训正是"改生效侧、忘源侧" |
| 版本与代码 | 生产在任版本未变：`family-tree:v103-local`（green 槽 1/1、8092），蓝槽 `v102-local` 休眠作回滚锚；未构建镜像、未动 jar、未改仓库源码 |
| 修改的仓库文件 | 仅文档：本条 + 上条（12-07 复验批）「遗留事项 ①」由「未处置／待点名授权」改为「已处置」并指向本条；[`RELEASE-SOP.md`](RELEASE-SOP.md)（行数仍 **1254**，内容 **262,565→264,177B**）改两处——**§11.1** 陷阱子条尾部把「待点名授权」替换为执行时刻 + 改动明细 + 权限保持 + 19/19 等值与反向对照 + 零扰动佐证；**§16.9** 末条由「本轮新发现、尚未处置」改写为「本轮新发现 → 已于 2026-12-08 08:09:37 处置完毕」并给出备份名与判据 |
| 实例侧文档副本 | `/opt/family-tree/RELEASE-SOP.md` 于 **2026-12-08 08:13:03 CST**（`stat` 实测 `08:13:03.586 +0800`）覆盖为现行副本：sha256 `a73cfebb7dd8becf08e9bfed2636b5665d5042525093685c0b5bf107fdbf5015`、264,177B/**1254 行**、`root:root` 0644，与仓库工作树 `cmp` 输出 `BYTE_EQUAL`；替下的 `be68fbb2…`（262,565B/1254 行）留 `/root/RELEASE-SOP.md.bak.pre-s17env-20261208_081303`（`cp -p`，0644）。**该旧件的 git 复原可用性已按本仓教训实测**：`git show 056d216:deploy/ecs/RELEASE-SOP.md \| sha256sum` = `be68fbb2…`（也与 `HEAD` 的 blob 同值，因 `7aeda77` 只改本台账），不是推断。完整 hop 链见「§17 时区批」条的同行。**本台账自身的实例副本另在 SOP 落位之后覆盖**（先落条目、后落副本，故实例份含本条）；因登记自身 sha 会自指失效，复核用 `sha256sum /opt/family-tree/RELEASE-LOG.md` 与工作树比对，备份名以 `ls /root/RELEASE-LOG.md.bak.pre-s17env*` 现查。本批暂存的 `/tmp/greenenv_probe.sh`、`/tmp/greenenv_fix.sh`、`/tmp/sop_env.sh` 执行完即删，实例 `/tmp` 不残留 |
| 回滚锚 | 改前件 `/root/green.env.bak.pre-s17env-20261208_080937`（0600，sha256 `23c4ac16bb4014b2…`）——`cp -p` 原件，非 `sed` 副产物。回滚即把它复制回目标路径并保持 600；secret 侧从未改动，故无需任何 k8s 动作。应用回滚锚仍是蓝槽 `v102-local`（休眠） |
| 遗留事项 | ① §16.9 的**活会话样本**——**已于 2026-12-08 08:14–08:18 CST 补齐**（用户 08:09 真实登录后只读取证 + AOF 冷拷重载复原），判据见最上面「运维变更 2026-12-08 — 活会话样本取证」条与 SOP **§16.10**。② SOP §11.1 / §16.9 的其余待点名授权项状态未变：Grafana `secret_key` 显式设置、镜像 `ENV TZ` 烘焙、G16 存量表 ALTER、覆盖率阈值上调、PMD。③ 本条与上两条的「实例侧文档副本」登记受 §16.8 自指限制：此后任何台账改动都会使实例份滞后，复验一律现算。本条登记的 SOP 落位快照（08:13:03 / `a73cfebb…`）已在 08:20:29 被活会话取证批的 `6d2e400b…` 取代 |

---

## 运维变更 2026-12-07 — 宿主原生 redis 会话持久性复验（关闭 §16.8 末条残留）

无代码变更、无迁移、无镜像构建、无切流、**无服务重启**。操作对象是数据面切换（12-06 22:03）后跑在宿主的原生 redis 6.2.24；生产在任版本仍是 `family-tree:v103-local`（green 槽 1/1）。判据、命令与读数明细见 [RELEASE-SOP.md](RELEASE-SOP.md) **§16.9**，本条只记台账要点。

| 项目 | 内容 |
|---|---|
| 触发原因 | 用户指定在 §17 剩余项之前先做「Redis 会话持久性复验」。原因具体：SOP §12.4 那条「重启未必丢会话」的实测对象是 **compose 容器 redis**（AOF 在 `appendonlydir/`），而现网会话自 2026-12-06 22:03 起落在宿主原生实例（`dir /data/redis-native`，6.2 的**单文件** `appendonly.aof` 布局），§16.8 因此留了「尚未按原生实例重验」的残留；批次 E 又已把容器侧锚点删除，"沿用容器读数"从此无从复现 |
| 关键时刻 | 21:29 CST 开跑（首测 AOF 99,874B / mtime 17:53）→ **21:32:43 判定读数齐备** → 21:33 起文档改写 → **21:36:35 实例 SOP 副本落定** |
| 变更内容 | 对现网的**唯一写入**是一条 redis 探针键：`SET ft:reload-probe:<ts> … EX 60`，验完立即 `DEL`（收尾 `exists=0`、`dbsize` 复为 **0**）。另启动两台**一次性** redis 实例（`127.0.0.1:6399` 冷副本重载 / `6398` 空白对照，均 `save ""`、独立 `/tmp` 目录），完事 `shutdown nosave` + `rm -rf`。未动 `redis.conf`、未动 secret/manifest、未动 mysqld、未动应用进程 |
| 现网影响与风险 | 零。探针键 60s 自然到期且被显式删除；两台临时实例只绑环回、用后即焚。唯一需留意的是本批**新发现的漂移**（见「遗留事项」①），它是潜在故障而非本批制造的状态变化 |
| 验收结果 | ① **写路径归属**：绿槽 pod 只有 `envFrom: secretRef: ft-app-env`，secret 实测 `SPRING_DATA_REDIS_HOST=127.0.0.1` / `PORT=6379`；`ss -tnp` 上 java pid **7080** 对 6379 有 **2** 条 established；`ss -ltnp` 只有 redis pid 793 听 `127.0.0.1:6379` 与 `[::1]:6379`；旧锚点端口 **6381 `Connection refused`**。② **重载主证据**：`redis.log` 新进程 17:44:13.303 **`DB loaded from append only file: 0.008 seconds`**；AOF 按 RESP 解析、以 `aof_base_size=99,687` 为重启边界，得重启前 **200** 条命令（`PEXPIREAT` 85 / `HMSET` 69 / `INCR` 21 / `DEL` 17 / `SET` 3 / `HSET` 1 / `MULTI`+`EXEC` 各 1 / `SELECT` 2），按**绝对到期时刻**筛出重启瞬间仍存活的键 **3 个**（两条 `rate:limit:*` + `login:attempt:__sentinel__`），**会话键 0 个**；同刻服务端自计 **`expired_keys:3`**、**`evicted_keys:0`**。三事同时成立：AOF 重载把活键如实放回（3 进 3 出）、17:44 那次重启**本就没有活会话可丢**、当前 `dbsize=0` 是 TTL 到点而非持久化失效。③ **前向路径**：探针 `SET` → 2s 内进 AOF 文本（命中 1）→ 冷副本重载后 `dbsize=1`、值与 TTL 均恢复（`ttl=57`）；**空白对照实例（同参数、空目录）`dbsize=0`**，反证恢复来自 AOF 而非脚本常量 |
| 结论 | 宿主原生 redis 6.2.24 的 AOF 路径对「重启保会话」**成立**，代价是 `appendfsync=everysec` 最多丢 1s 内的写。**§16.8 末条残留就此关闭**，唯一剩余项改为「活会话样本」（见「遗留事项」②） |
| 取证订正（本批自踩） | ① phase-2 脚本在 `k3s kubectl exec … sh -c` 处被 `set -e` + **distroless 无 `sh`** 当场中断，C/D/E 三段**根本没跑**——没有写探针也没起临时实例。先举证「无残留需清理」再重跑，而不是"脚本写了"当"脚本跑了"（与本仓库门禁「0 命中可能根本没跑」同族）。② `keys_alive_at_reload` 首轮报 0：键名过滤写成 `spring:session:sessions/`（斜杠），而 Spring Session 用**冒号** `sessions:<uuid>`；同一循环里 `echo "$fam_hits=$(…)"` 因键名含 `:` 把标签洗成空（输出 `=139`）。二者在 phase-5 修正，读数以修正后为准。③ **整份 AOF 解析会把开机后的写也算进「重启前」**，故切点取 `aof_base_size` 并显式声明它是**近似**边界，再以独立的 `expired_keys` 互证——单靠自己的解析不足为凭。④ **本批登记的"备份件可由 git 复原"有一句是假的，提交后 `git show` 复核才发现**：时区批条写 `6494046109f4…` 那份"可由本次提交复原"，实测 `ceb907e` 的 SOP blob 是 `448ff3fb…`、`bed1529` 是 `9438d9a6…`，**`6494046109f4…` 从未入库**，唯一出处是实例上那份 `.bak`——已就地订正。**教训：凡写"某旧件可由某提交复原"，须先跑一次 `git show <commit>:<path> \| sha256sum` 比对，而不是凭"改动只有那一行"推断**（推断的是内容差，登记的是可用性，两者不是一回事）。本批自身那条"替下的 `9438d9a6…` 可由 git 复原"则经该命令实测成立 |
| 复验方法（可复用） | 会话侧按三问依次判：**(a) 写在哪** = secret env + `ss -tnp` 归属 + 旧端口拒连；**(b) 重启会不会重载** = `redis.log` 的 `DB loaded from append only file` + AOF 切点解析 + `expired_keys` / `evicted_keys` 交叉；**(c) 前向是否仍成立** = 冷副本重载 + **空白对照**（不加载任何文件的实例必须 `dbsize=0`）。判据设计要点是给"恢复了但立刻过期"与"没键可恢复"留出可区分读数，否则恒真 |
| 版本与代码 | 未构建镜像、未动 jar、未改仓库源码、未改 `redis.conf`、未动 secret 与 manifest |
| 修改的仓库文件 | 仅文档：本条；[`RELEASE-SOP.md`](RELEASE-SOP.md)（**1242→1254 行**：新增 **§16.9** 六条判据、§16.4 标题与 V.5 行补「只证写路径落原生、不证会话持久性」口径、§16.5 AOF 布局行改为首测 99,874B / mtime 17:53 且「自实例建立起未 rewrite、无 RDB 前导」、§16.8 末条由「尚未重验」改写为已重验＋残留缩为活会话样本、§12.4 首条补原生侧结论指针、**§11.1 新增 `--from-env-file` 数据面陷阱 ⚠️**） |
| 实例侧文档副本 | `/opt/family-tree/RELEASE-SOP.md` 于 **21:36:35 CST** 覆盖为现行副本：sha256 `be68fbb24ff5ecd71cd48e65f3aac1440289b23519c227d42a4a03f2c475e6b1`、262,565B/**1254 行**、`root:root` 0644，与仓库工作树 `cmp` 输出 `BYTE_EQUAL`；替下的 `9438d9a6…`（256,084B/1242 行，即 `bed1529` 后的工作树）留 `/root/RELEASE-SOP.md.bak.pre-s17e-doc6-20261207_213635`，可由 git 复原。完整 hop 链见「§17 时区批」条的同行。**本台账自身的实例副本另在 SOP 落位之后覆盖**（先落条目、后落副本，故实例份含本条）；因登记自身 sha 会自指失效，此处只给复核命令：`sha256sum /opt/family-tree/RELEASE-LOG.md` 与工作树比对，备份名以 `ls /root/RELEASE-LOG.md.bak.pre-s17e-doc*` 现查（本批首跳为 `…doc6-20261207_213855`，其后的自指订正跳按同命名递增）。本批暂存 `/tmp/RELEASE-SOP.md.new`、`/tmp/sop_doc6.sh` 均随执行自删（`staged_src_removed=yes`、`script_removed=yes`、`tmp_left_ok`） |
| 回滚锚 | 本批无破坏性动作，无需回滚：SOP 副本备份见上行；探针键已 `DEL`（`exists=0`）；两台临时 redis 的 `/tmp/redis-reload`、`/tmp/redis-blank` 目录已 `rm -rf`（`throwaway_left=0`） |
| 遗留事项 | ① **`/opt/family-tree/k8s/green.env` 与 secret 分叉（本批新发现）——已于 2026-12-08 08:09:37 CST 处置完毕**，改动与闭合判据见下条「运维变更 2026-12-08 — `green.env` 磁盘副本对齐」；登记本条时的现状是：磁盘副本仍是 compose 口径 `SPRING_DATA_REDIS_PORT=6381` + `DB_URL=jdbc:mysql://127.0.0.1:3308/…`（mtime 2026-12-01 21:08），而 12-06 22:0x 那次切换只改了 **secret**（6379/3306）没回写文件。照 SOP §11.1 的 `create secret --from-env-file` 原样重跑会把应用同时指回两个**连容器都不存在**的端口 ⇒ 全员登录失效、页面 500。陷阱已写进 §11.1 与 §16.9；修磁盘副本属现网写，已于次日单独求授权后执行。② **活会话样本仍缺**（登记本条时的状态）：30m 滑动 TTL 刷新与 `sessions:<uuid>` 哈希形态在原生实例上只拿到历史 AOF 侧写（当前 `dbsize=0`），须等一次真实登录后再取——`AuthController:207` 的 `getSession(true)` 是全站唯一会话创建点，`CsrfFilter:84` 用 `getSession(false)`，故匿名 GET 造不出会话，脚本无法代登。**该项已于 2026-12-08 08:14–08:18 CST 闭合**（用户 08:09 真实登录后取证，判据见 SOP **§16.10** 与最上面「活会话样本取证」条）：30m 滑窗经 `ttl + age(lastAccessedTime) = 1800` 精确得证、AOF 内 17 次 `HMSET`+`PEXPIREAT` 刷新、活会话经冷拷一次性 redis 实例原样重载复原。③ 本条的「实例侧文档副本」登记同样受 §16.8 的自指限制：此后任何台账改动都会使实例份滞后，复验一律现算 |

---

## 运维变更 2026-12-07 — Grafana admin 口令轮换（凭据暴露处置）

| 项目 | 内容 |
|---|---|
| 触发原因 | 本会话更早的一条 `workbench exec` 命令行把 **Grafana admin 口令值原样回显进了对话**，违反"口令值不进对话、不进台账"（本文件「登记要求」末条）。复扫后确认仓库文件、实例日志、`journalctl`、`/root/.bash_history` **均无该值**，唯一暴露面是对话记录本身且**不可回收**，故只能轮换使其作废。该失误由助手在收尾报告中点名并请求处置，用户随后授权轮换，**19:51:54 CST 开跑**（时刻取自脚本首行实测） |
| 关键时刻 | 19:51:54 起 → 窗口内 `PUT /api/user/password` 返回 **200** `{"message":"User password changed"}` → 改两份 0600 文件 + `systemctl restart grafana-server` → **19:53:00 脚本结束**（含旧值残留复扫）→ **19:54:38 / 19:54:51 CST** 两轮独立复验 |
| 变更内容 | ① 在实例上生成新口令（`tr -dc 'A-Za-z0-9' </dev/urandom` 取 24 位，**不进对话、不进台账、不进 `ps`**：请求 body 写进 `mktemp` + 0600 临时文件，用 `--data-binary @文件` 提交，脚本内变量结尾 `unset`）；② 以 `PUT /api/user/password`（basic auth 用旧值，旧值由 `tr -d '\n' < /root/grafana-admin-password.txt` 在实例侧读取）改 `grafana.db` 内的哈希；③ 同步 `/root/grafana-admin-password.txt` 与 `/opt/family-tree/.monitoring.env`（两份均 `root:root` 0600，实测 `files_synced=yes`）；④ `systemctl restart grafana-server` 让进程 env 与文件同源。**未动应用容器/镜像/jar、nginx、Prometheus、MySQL** |
| 现网影响与风险 | 零切流、零 pod 重启、零应用改动。Grafana 仍仅环回监听（`ss -ltn` 只有 `127.0.0.1:3000`），重启期间监控 UI 约 1–2 分钟不可用，Prometheus 抓取与告警不受影响（见验收 ③）。副作用是任何仍持旧值的脚本/书签当场 401——本仓库的 SOP 命令走 `$(cat /root/grafana-admin-password.txt)`，无需改 |
| 验收结果 | ① **双向验证**：新口令 `/api/org` = **200**、**旧口令 = 401**、伪造口令 = **401**（后两条是防"判据恒真"的注入反证）；② `/api/health` 200、`/login` 200、`is-active=active`、`is-enabled=enabled`；③ 监控链未受影响：`up{job="family-tree"}` green=**1** / blue=**0**（蓝槽休眠属预期）、数据源 `Prometheus`（uid `PBFA97CFB590B2093`）经 Grafana 代理查询 **200**、`/api/search?type=dash-db` **200**、Prometheus 规则 **1 组 / 8 条**、Grafana ruler 为空 `{}`（告警真源在 Prometheus 侧，与批次 B 口径一致）；④ **旧值残留复扫 0 命中**：`/root`、`/opt/family-tree`、`/etc`、`/var/lib/grafana`、`/var/log`、`/data/family-tree`、`/backup` 七处 `grep -rlF`、`journalctl --since 2026-12-01`、`/root/.bash_history` 全 0（轮换前那两份文件是唯一命中）；新值同样只落那两份 0600 文件；⑤ 实例 `/tmp` 的本批脚本与临时文件已清理（`/tmp/.grot.*` 与 `/tmp/grafana_rot*` 命中 0），本地 `/tmp` 副本一并删除 |
| 取证订正（本批自踩） | ① 脚本内 `systemctl restart` 之后立刻测到的 `health=000`、`new_http=000`、`old_http=000` **不是回归**——127.0.0.1:3000 尚未 bind，属时序假失败；等待后的 19:54:38 复验为 200/401。教训：`is-active=active` 只代表 systemd fork 成功，HTTP 判据须独立重试而非紧随其后。② 首轮复验里两条探针命令是**我自己写坏的**：把 `\"` 逃进外层单引号的 `--command` 里，PromQL 实际收到反斜杠 → `parse error: unexpected character inside braces`；另一条凭记忆写数据源 UID（`P3F2D7162CB6F0B3A`）→ **404**，而真 uid 是 `PBFA97CFB590B2093`。二者改用"脚本上机 + `curl -G --data-urlencode` + 先 `GET /api/datasources` 取真 uid"重做，即验收 ③。**在诊断服务故障前先证探针本身可信**（与本仓库门禁"0 命中可能根本没跑"同族）。③ 本条按「登记要求」末条**不含任何口令值**；新值取用方式：在实例上以 root `cat /root/grafana-admin-password.txt` |
| 复验方法 | 判据一律"新旧都测"：只测新口令能过，无法排除 `curl` 恒返 200、或该端点被匿名放行。残留扫描用 `grep -rlF`（**`-F` 固定串**——口令含正则元字符时 `grep -l` 会把命中洗成 0，制造假阴性），且被匹配值取自实例侧文件变量，不写进命令行。凭据类文件的权限复验看 `ls -l` 的实际输出而非命令意图（`sed -i` 会经临时文件重命名，把 0600 洗成 umask 默认值，本批显式补 `chown`/`chmod`） |
| 版本与代码 | 未构建镜像、未动 jar、未改仓库源码、未改 `grafana.ini`（`secret_key` 现状见「遗留事项」①） |
| 修改的仓库文件 | 仅文档：本条；[`RELEASE-SOP.md`](RELEASE-SOP.md) §15.1 落位表「口令/env」行重写（补入轮换事实、**"改 env 换不掉登录口令"**这条坑与判据、残留复扫口径、以及 `secret_key` 待处置） |
| 实例侧文档副本 | 本批改写 §15.1 一行后，实例 `/opt/family-tree/RELEASE-SOP.md` 于 **19:56:29 CST** 覆盖为当时的现行副本：sha256 `6494046109f4…`、255,963B/1242 行。**该份又于 21:05:08 CST 被同 §15.1 的一次措辞订正取代**（撤下 `secret_key` 的出厂默认值字面值，改为"字面值不入库"），现行副本为 sha256 `9438d9a6443ff6aa2e185accbdf321eb3eb9db714f05179a1739a3c3f1a58064`、256,084B/**1242 行**，与仓库工作树 `cmp` 输出 `BYTE_EQUAL`、`root:root` 0644——完整链路（`d6d3e9ca…` → `86c700f1…` → `6494046109f4…` → 本份）见同日「§17 时区批」条的「实例侧文档副本」行。**该份又于同日 21:36:35 CST 被 §16.9 的会话持久性复验批取代**（现行 `be68fbb2…`、262,565B/1254 行），见同日「宿主原生 redis 会话持久性复验」条 |
| 回滚锚 | **口令不可回滚**（旧值已作废且不再存在于任何文件，这正是处置目的）。需再轮换时按本条「变更内容」①–④ 重跑。`grafana.db` 在 `/data/family-tree/monitoring/grafana/grafana.db`（`/var/lib/grafana` 符号链接指向它），本批未备份——轮换不含 schema 变更，面板与数据源设置照常；整体回退可用批次 B 留痕里的归档件 |
| 遗留事项 | ① **Grafana `secret_key` 仍是发行版公开默认值**：`grafana.ini` 未显式设置、env 亦无 `GF_SECURITY_SECRET_KEY`（实测两处 0 命中），生效的即 `grafana.ini` 注释里那条例示密钥。该键用于会话 cookie 签名与数据源凭据加密；本机仅环回、数据源无加密字段（`basicAuth:false`、`jsonData:{}`）故风险有限，但显式设置会使既有加密字段失效并需重启，属独立变更**待点名授权**。② 口令同时存在于 `grafana-server` 进程 env（实测键名 `GF_SECURITY_ADMIN_PASSWORD`），对该进程属主 `grafana` 用户可读——env 型配置的固有形态，要消除得改走文件/密管形态。③ **对话记录里的旧值无法删除**，只能作废（已作废）；此后凡远程执行，先自检命令行是否含凭据值，值一律由实例侧文件 `$(cat …)` 读取。④ 若再次发生同类暴露，应在 SOP 独立成节而非继续扩写表格单元格 |

---

## 运维变更 2026-12-07 — §17 时区批（+8h 回填）＋锚点冷副本回收＋整机重启演练（docker 退役收尾）

无代码变更、无迁移、无镜像构建、无切流。生产在任版本仍是 `family-tree:v103-local`（green 槽 1/1）。本条同时关闭批次 E「遗留事项」的 ①（时区批未动）②（锚点冷副本待删）③（未做整机重启演练）④（实例侧 SOP 副本未回传）四项；操作全过程、逐步读数与方法教训在 [RELEASE-SOP.md](RELEASE-SOP.md) **§17.9**，本条只记台账要点。

| 项目 | 内容 |
|---|---|
| 关键时刻 | 17:38:55 停写（green `scale --replicas=0`）→ 17:39:1x drop-in `+00:00`→`+08:00` + `systemctl restart mysqld` → 17:39–17:40 回填 → 17:41:10 写恢复（**对外停写 2min15s**，预测 1.5~4min；SOP §16.6 同形态冷启动先例 104s）→ 17:41–17:43 `TZ=Asia/Shanghai` 随 manifest apply → **17:43:45 下达整机 `reboot`**、17:45:55 回线、17:46:31 `8092` 首次 200 → 17:51 删除锚点冷副本 → 17:53:01 drop-in 与仓库副本首次按字节对齐 → **18:07:50 二次对齐**（仅头注占位 `17:5x` 改为实测 `17:53:01`，非注释 10 行 md5 未变、未重启，`@@global.time_zone` 仍 `+08:00`）。窗口内三次中止（17:38:53 / 17:39:2x / 17:40:5x）**全部是脚本自身缺陷的假阳性，零条是现网判据不过**，逐条见 §17.9.1。文档侧收口：**19:45:35 CST 本批四文件随 `ceb907e` 入库** → 19:47:22 实例现行副本随之落定（该提交使 §10 两句"尚未 commit"断言当场失真，就地订正后重传） |
| 变更内容 | ① MySQL `default-time-zone='+08:00'`（改 `/etc/my.cnf.d/zz-family-tree.cnf` + 重启 `mysqld`，**不用 `SET GLOBAL`**——后者重启即回退）；② **一次性**历史回填：32 条 `UPDATE … + INTERVAL 8 HOUR` / **57 个 `datetime` 列 / 3416 行 / 32 张表**，`family_event.event_time` 按脚本硬守卫排除，4 个 `timestamp` 列**故意不动**（翻 `time_zone` 后显示自动 +8h，实测未见双重平移），6 个 `date` 列逐字不变；③ JVM 时钟：`family-tree-deployment-green.yaml` 的 `TZ` env 上线，休眠蓝槽用 `kubectl patch` 加同一 env 并**保持 `replicas=0`**（回滚锚未动）；④ 回收 `data/mysql`(204M) + `data/redis`(2.3M) 两份锚点冷目录与 `family_tree-pre-s17e-anchor-*.sql.gz{,.sha256}`，`/data` 用量 9.8G→9.6G；⑤ 整机重启演练（无新产物，纯验证） |
| 现网影响与风险 | 停写 2min15s 内 nginx 零请求（最后一条业务请求 17:37 在缩容前）。**回填是单向门且不幂等**：重跑即二次平移成 +16h，而现网**已无锚点冷副本可退**（17:51 回收，且批次 E 起已无 compose 栈），出问题只能按 §17.4 末段向前修。**风险实际落点**：镜像层 `TZ` 仍缺（v103 镜像无 `/usr/share/zoneinfo`、`TZ=[]`），闭合靠 manifest env；绕过 manifest 手工起容器会重新引入 −8h |
| 验收结果 | ① `@@global.time_zone=+08:00`、`NOW()` 与宿主同秒、`UNIX_TIMESTAMP(NOW())-UNIX_TIMESTAMP(UTC_TIMESTAMP())=28800`；② 逐表 `COUNT(*)` 回填前后全等、"未来时间行" `bad_rows=0`；③ **切换后第一条真实写库** `operation_log` id=3638 `create_time=2026-12-07 17:42:21`＝落库字面值即 CST（从 `/proc/<java pid>/environ` 实证 `TZ=Asia/Shanghai`，distroless 无 `sh` 故 `kubectl exec` 路径不可用）；④ 哨兵 `rc=0`、`up{slot="green"}=1` / `blue=0`；⑤ **重启演练**：九个宿主单元（`mysqld redis k3s nginx buildkitd prometheus grafana-server firewalld`）全 `active`、`ft-boot-recover.service` `ExecMainStatus=0`（17:44:44→17:46:35，日志末两行 `应用槽 8092 health=200` / `返回码 0`）、pod `1/1 Running` 且 `RESTARTS 1`、时区仍 `+08:00`（**证 drop-in 持久而非 `SET GLOBAL`**）、六项数据读数（oplog 1687 行 / MAX(id)=3638 / MAX(create_time)=17:42:21 / `family_node` 246 / Flyway 顶版 47 success=1）一字未动、nginx 80/443 均 200、`photos` 仍挂 `/dev/vdb1`——**批次 D 遗留 ①「`HAVE_DOCKER=0` 分支待首跑演练」就此关闭** |
| 取证订正（本批推翻的自身结论） | ① §16.7 批次 E 第 3 项曾把 `/opt/family-tree/data` 整目录判成"非现网数据"——实测该目录下**`photos/` 在用**（两份 manifest 的 hostPath 指它），照原句 `rm -rf` 会连照片一起删；待删集合当场缩为 `data/mysql` + `data/redis`，先就地改名 `.retired-s17tz-20261207_174303` 隔离再删。② 批次 E 叙述里"切流 = `kubectl patch svc` 改 selector"是错的模型：`prod` ns **一个 Service 都没有**，两个 deploy 均 `hostNetwork: true`，入口是 nginx 的**字面端口号**，故 §11.2 第 5 步才是本机唯一切流路径。③ 退役 datadir 里 46 个 `.ibd` vs DD 的 35 张表，多出 11 个经查全是 InnoDB **全文索引辅助表**（`fts_*`），无隐藏用户数据。④ `information_schema.table_rows` 是估算值（21 vs 16 非空表），复验一律改用逐表 `COUNT(*)`。⑤ 单元名是 **`buildkitd.service`**，照 `buildkit` 查会得 `inactive` 的假警报 。⑥ **本批台账时刻未受时钟跳变污染（19:46:54 CST 复核）**：`chronyc tracking` 与 `100.100.61.88`（内网 NTP）同步、`System time` 仅快 0.000166s、`Last offset` −0.000023s；`uptime -p` = 2h02m 反推 boot ≈ 17:44:5x，与重启回线记录 17:45:55 同源吻合。踩坑留痕：首次比对时"实例 18:09 → 本机 19:46"看似 96 分钟跳变，实为两次命令之间的自然间隔；另注意备份文件名内嵌时刻是 `date` 当次实测，而其 `stat` mtime 因 `cp -p` 继承被复制件的旧值——**两者语义不同，不可互证** |
| 复验方法（不可逆删除的前置） | 全程**不碰生产实例**：`cp -a` 退役 datadir 到 `/tmp/s17b-dd`，以 `mysqld --no-defaults --skip-networking --skip-grant-tables --user=root` 起一次性临时实例（`--no-defaults` 防继承生产 drop-in；副本内 root 仍需 compose 时代口令，**口令不进命令行也不落日志**故走 skip-grant），把锚点 dump 导入 `anchor_reload` 逐表对照。七项复验 + **注入反证**（删 3 行使比对器立刻变红 `MISMATCH:account datadir=204 dump=201`，证"mismatch=0"非恒真）详见 §17.9.4；退役 redis 目录不逐字节等于既有备份，先归档 `backup/s17b-verify/redis-retired-s17tz-20261207.tar.gz`（112,598B，sha256 `031e87909b568945eaed00f8200d574b3b78f3bcd95108c594b761535bfda56e`）再删 |
| 修改的仓库文件 | 仅文档：[`RELEASE-SOP.md`](RELEASE-SOP.md)（1149→**1242 行**：§17 状态段与 §17.0 表头改到 17:53 CST、17.0 批次 0 与时区两行 ⏸→✅、§17.4 加"已按序执行完毕"注、§17.5/17.6 现网时点与定夺结果收口、§16.5 组件表时区行与 drop-in 快照注改现值、§16.7 批次 E 第 3 项与 §17.7 #1 的冷副本口径订正、§10 落位表 `family-tree-native.cnf` 行重写 + 新增 17:53 复测注、§16.8 实例副本口径改为"正文不内嵌自身 sha 与行数"（并修掉一次编辑留下的重复片段）、**新增 §17.9 六小节**）；[`mysql/family-tree-native.cnf`](mysql/family-tree-native.cnf)（头部"待切换登记"三行改为已生效取证；**现网值两次对齐**——17:53:01 为 `2d4ee642d55a7fdc…`/1994 字节，18:07:50 把头注占位 `17:5x` 改成实测 `17:53:01` 后二次覆盖，现网 = 副本 = `24ae8244dd6241c3…`/1997 字节，非注释 10 行 md5 全程 `c9a644dd…` 未变故未重启）；[`README.md`](README.md)（"数据与备份"节：native datadir 与 `photos` 在用口径、时区口径新增一条、`RequiresMountsFor` 实测只剩 `k3s.service`、`backup.sh` 产物名 `family_tree_native_*`、首屏"最小订正"范围声明）；本条 |
| 实例侧文档副本 | `/opt/family-tree/RELEASE-SOP.md`（`ft-boot-recover.service` 的 `Documentation=file:` 指它）。批次 D/E 两轮改动此前均未回传，**17:33:28 CST 首次回传**（替下的原件留 `.bak.pre-s17e-doc-20261207_173328`，122,051B/747 行，sha256 `aefaefc9…`，即 §16/§17 批之前的现网件；上传份 `d6d3e9ca…`、232,746B/1149 行 = 当时的 `f3b1e72` 版）。时区批定稿后 17:59–18:09 连续覆盖多跳（`23941d08…` / `04093691…` / `3d9fcd55…` 三跳在同一分钟内失效；`8670e0c3…` 252,174B/1240 行 18:00:57 就位；`2fd62f76…` 252,616B/1240 行 18:06:09 就位；`ebbc8e51…` 254,175B/1242 行 曾上传为 `RELEASE-SOP.md.new` 但**从未就位**，随本批清理删除），**18:09:53 CST 落定为现行副本**：sha256 `448ff3fb73b5311f5f19fad94843272aa7f95a59736993a6911221a8e493dc22`、254,053B/**1242 行**、`root:root` 0644，与仓库工作树 `cmp` 输出 `BYTE_EQUAL`（两侧 sha 同值）。可辨识旧副本留 `.bak.pre-s17tz-doc2-20261207_175949`（232,746B = `d6d3e9ca…`）、`.bak.pre-s17tz-doc3-20261207_180609`（252,174B = `8670e0c3…`）、`.bak.pre-s17tz-doc4-20261207_180953`（252,616B = `2fd62f76…`）；分钟内其余中间跳未留档。**现行 sha 只登记在本行**——SOP 正文刻意不内嵌自身副本的 sha 与行数，否则改 SOP 会让该记录当场自指失效（口径见 SOP §16.8），实例侧 `/tmp` 的本批上传暂存已于 18:10 清理（`/tmp/RELEASE-SOP*` 命中 0） 。**19:45:35 CST 提交 `ceb907e` 后**，§10 里"`HEAD` 仍是 `c0d64018…`／副本尚未 commit"两句被该提交当场判为失真，就地订正（行数不变）并于 **19:47:22 CST 覆盖为现行副本**：sha256 `86c700f10f251185e39a0638d2d58292ac100480a83bf9b8011ceb6e98c9b975`、254,135B/**1242 行**，与仓库工作树同值。替下的 `448ff3fb…` 那份**内容就是 `ceb907e`**，已由 git 保存故不再另留 `.bak`（前四跳留档是因为它们从未入库、别无出处）。**19:56:29 CST 因 §15.1「口令/env」行改写（Grafana 轮换登记）再次覆盖为现行副本**：sha256 `6494046109f4e5d9560d2d74ce0a6bb0651244151cfbbdce24620e85ceb02c55`、255,963B/**1242 行**，与工作树同值；替下的 `86c700f1…` 属未入库中间态、未另留 `.bak`——它与 `ceb907e` 只差 §10 那两句，文本可由该提交复原。**21:05:08 CST 因 §15.1「口令/env」行改写（把 `secret_key` 的出厂默认值字面值撤下，改为"字面值不入库＋实例侧复核命令"）再次覆盖为现行副本**：凭据字面值入档本身即泄露面，且该值在 `grafana.ini` 注释里公开可见、无需抄进 SOP。sha256 `9438d9a6443ff6aa2e185accbdf321eb3eb9db714f05179a1739a3c3f1a58064`、256,084B/**1242 行**、`root:root` 0644，与仓库工作树 `cmp` 输出 `BYTE_EQUAL`；替下的 `6494046109f4…` 留 `/root/RELEASE-SOP.md.bak.pre-s17e-doc5-20261207_210508`（255,963B；`cp -a` 保 mtime 故显示 19:56，非落位时刻），两份只差那一行措辞。**"可由本次提交复原"原为误记（2026-12-08 复核订正）**：`git show` 实测 `ceb907e` 的该件是 `448ff3fb…`、`bed1529` 是 `9438d9a6…`，**`6494046109f4…` 从未入库**，唯一出处就是那份 `.bak`（或把 `bed1529` 版那一行措辞还原）。暂存 `/tmp/RELEASE-SOP.md.redact` 与安装脚本随该次执行自删（`tmp_left=0`、`script_removed=yes`），实例侧 grep 该字面值为 **0**。**21:36:35 CST 因新增 §16.9（原生 redis 会话持久性复验）与 §11.1 的 `--from-env-file` 陷阱注，第三次覆盖为现行副本**：sha256 `be68fbb24ff5ecd71cd48e65f3aac1440289b23519c227d42a4a03f2c475e6b1`、262,565B/**1254 行**，与仓库工作树 `cmp` 输出 `BYTE_EQUAL`；替下的 `9438d9a6…` 留 `/root/RELEASE-SOP.md.bak.pre-s17e-doc6-20261207_213635`。链路终点与判据见同日「宿主原生 redis 会话持久性复验」条 |
| 回滚锚 | ① **窗口内 dump**（带**翻转前** UTC 字面值，只在"确认回填本身错了"时使用）：`backup/s17tz-window-20261207_1739/family_tree-pre-s17tz-20261207_173913.sql.gz`，79,240B，sha256 `cf661c965fdd6b372c38603bcd7782d0f17e95ac415ca35258a8734de90af6f8`；② 改动前 drop-in：同目录 `zz-family-tree.cnf.bak-pre-s17tz`（sha256 前缀 `91b7fec1d5d03480`，1040B）——把值改回 `+00:00` + 重启即回到旧语义，但**已回填的 3416 行不会跟着回去**，回滚 = ① restore 或反向 −8h 回填；③ 现役库冷基线 `family_tree-pre-s17e-native-20261207_151155.sql.gz{,.sha256}`（保留，sha 校验 OK）；④ 基座镜像离线份 `family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，`k3s ctr -n k8s.io images import` 可回灌）；⑤ manifest 回退＝去掉 `TZ` env（蓝槽 `replicas=0` 即休眠槽回滚锚，本批未动）；⑥ 取证目录 `s17tz-window-20261207_{1738,1739}/`、`s17tz-reboot-baseline.txt`、`s17b-verify/`（含 `VERDICT.md`、`n_vs.txt`） |
| 遗留事项 | ① **镜像层 `TZ` 未闭合**：`Dockerfile` 的 `ENV TZ=Asia/Shanghai` 已入库但要等下一次 `clean package` + 重建镜像才进产物，在那之前手工起容器仍须自带 `-e TZ`（§16.8 末条）。② 原生 redis 的会话保活**已于同日 21:29–21:33 按原生实例复验完毕**（AOF 重载对"重启保会话"成立，判据见 SOP §16.9）——本条原判"仍无验证"就此关闭，**剩余仅"活会话样本"一项**（须等一次真实登录，见同日「宿主原生 redis 会话持久性复验」条「遗留事项」②）。③ **本条「实例侧文档副本」行的 sha256 只是当次上传的快照**：此后任何 SOP 改动都会使它失效，须重传并复算（口径见 §16.8）。④ 实例侧临时脚本 `/tmp/s17b_verify.sh`、`/tmp/s17b_cmp.sh` 与 `/tmp/s17b-dd`（已 stop 清理）属本批工作件，`/tmp` 重启即空，无需专门回收。⑤ **§17 六阶（A 备份换装 / B 监控迁宿主 / C 发版转 buildkit / D 脚本与单元换装 / E 卸 docker / 时区批）至此全部落地**；剩余待办全部属需另行点名授权的独立议题：G16 存量表 ALTER、覆盖率阈值上抬、PMD、`docs/` 分册重写成本较高的那份 compose 手册 |

---

## 运维变更 2026-12-07 — §17 批次 E：卸载 dockerd、回收 compose 锚点栈与 7.0G 磁盘（docker 退役终阶）

无代码变更、无迁移、无镜像构建、无切流。操作对象是实例上的 **docker 全家（dockerd + 5 容器 + 6 包 + 规则/网桥/目录残留）与 compose 锚点栈**；生产在任版本仍是 `family-tree:v103-local`（green 槽 1/1）。**这是 §17 五阶里唯一不可逆的一阶**：执行后"一键回退 compose 数据栈"这条退路在本机消失。**→ 该"唯一"自同日 17:39 CST 起不再成立**：时区批的 +8h 回填同为单向门（重跑即 +16h），且 17:51 CST 锚点 datadir 与锚点 dump 一并回收，本行"回滚锚 ④"随之失效——见上面「§17 时区批」条。批次 A~D 取证见 [RELEASE-SOP.md](RELEASE-SOP.md) §16.7 与下面四条。

| 项目 | 内容 |
|---|---|
| 关键时刻 | 15:10:44 pre-state 归档（10 件：两侧 `iptables-save`、`ip link`、`fstab`、`dnf list installed`、`docker ps/images/inspect/du`、redis AOF+RDB）→ 15:11:55 原生份与锚点份双 dump + sha256 → 15:12:35 **可逆演练**（把 `/usr/bin/docker` 临时改名跑 `ft-boot-recover` 后还原）→ **15:14:36 不可逆点**：`dnf remove` 六包、删 fstab docker bind 行、`rm -rf /data/docker`、compose 两文件与 `ft-firewall-guard` 三件改名退役 → 15:18:48 真·`restart ft-boot-recover` `ExecMainStatus=0` → 15:19:12 无 docker 环境下 `backup.sh` 仍产出 35 表原生份 → 15:18:48 `/usr/libexec/docker` 改名 → 15:21:37 陈旧 drop-in 改名 → 15:22 终验读数落档 |
| 变更内容 | ① `docker rm` 五个容器（锚点 `family-tree-mysql` / `family-tree-redis` + 批次 B 停用后的 `prometheus` / `grafana` 两个 `Exited (0)` 回滚件 + 遗留 network 关联容器）；② `dnf remove docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin docker-ce-rootless-extras`，连带移除 6 个自动依赖；③ 删 fstab 的 `/data/docker → /var/lib/docker` bind 行并 `rm -rf /data/docker`，**回收 7.0G**；④ 清 iptables **两后端**的 docker 链与跳转（只删含 docker 的行，逐条 `-D`）、删三个 DOWN/NO-CARRIER 网桥、`umount` 掉 `/run/docker/netns/default` 后删 `/run/docker` 与陈旧 `/var/run/docker.sock`；⑤ 改名退役（不删除）：`/etc/docker`、`/usr/libexec/docker`、`/opt/family-tree/docker-compose.yml`、`docker-compose.monitoring.yml`、`/usr/local/sbin/ft-firewall-guard.sh` 与 `ft-firewall-guard.{service,timer}`、`/etc/systemd/system/docker.service.d/`（11-28 数据盘迁移遗留 drop-in）；⑥ `docker` 组 gid 992 **保留**（其组内文件已 0 个，删组无收益）；⑦ 批次工作目录 `/opt/staging-{c,d,e}` 一并清理 |
| 版本与代码 | 未构建镜像、未动 jar、未改任何仓库源码。**现网 `v103-local` 镜像与 `app-base` 均在 k3s 内嵌 containerd 的 `k8s.io` 命名空间，与所卸的 `containerd.io`（socket `/run/containerd`，namespace 只有 `moby`）是两个不同 daemon**——这是本批可以安全执行的根本原因，取证见下一行。仓库侧文档改动见"修改的仓库文件"列，**已随 `f3b1e72` 入库并推送**（`origin/main` 同值，2026-12-07 17:53 CST 复核）|
| 现网影响与风险 | **零切流、零 pod 重启**：终验 nginx `/api/auth/status=200`、`8092/actuator/health=200`、`8091=000`（蓝槽休眠未被动过）、green pod `family-tree-app-green-857bd5549d-5rg55 1/1 Running 17h`、`up{job="family-tree"}=1` 与 `up{job="prometheus"}=1`、prometheus `/-/ready` 200、grafana `/api/health` 200、原生库 `family_node=246` / `MAX(operation_log.id)=3637`。**风险实际落点**：锚点容器与 `/data/family-tree/data` 那套 datadir 从此是"死的冷数据"（208M，原样保留未删——**→ 17:51 CST 已复验后删除，见本条「遗留事项」末的闭环注**），回滚 compose 栈需重装 docker + 重新灌数据，**分钟级退化为十分钟级**。另注：现网 MySQL 仍 `default-time-zone='+00:00'`（时区批未动），本行 SQL 时间读数以 UTC 落库、CST 记录 |
| 验收结果 | ① **§16.7 批次 D 遗留 ② 的未演练分支闭环**：卸载后真跑 `systemctl restart ft-boot-recover.service` → `Result=success`、`ExecMainStatus=0`，末次运行窗口内 `docker 不在 PATH：按已卸载处理` + `跳过 compose 锚点：本机无 docker` 两行判据计数 = **2**；② `ft-sentinel.sh` `rc=0`（`mode=k3s base=http://127.0.0.1:8092`，mysql/redis 探 3306/6379 OK、`health=200`、假凭据 `login 0s HTTP 400`）；③ **备份链在无 docker 下仍产出原生份**：`backup.sh` → `family_tree_native_20261207_151912.sql.gz`，`gzip -t` 过、`tables=35`、`server=8.0.46`（批次 A 的换装由此得到"不依赖 docker"的实证）；④ 工作树版 `ft-preflight.sh` / `ft-release-check.sh` 各 `rc=0`，preflight 打印 `本机无 docker（§17 批次 E 之后属预期）`、`native_server=8.0.46 datadir=/data/mysql-native/ port=3306`，release-check 从 `k8s.io` 正常列出 app-base 与 v85~v103 六个 tag；⑤ 磁盘 `/dev/vdb1` 49G 用量 17G→**9.8G（21%）**、`/dev/vda3` 40G 用量 18G（47%）不变；⑥ cron 三行未动（`0 3 * * * backup.sh` 仍在位）；⑦ 残留归零：`command -v docker` 在干净 shell 下 `absent`、`systemctl list-unit-files 'docker*' 'containerd*'` **0 条**、四个 netfilter 后端 docker 行 **0**、`grep -c docker /proc/mounts` **0**、`/var/lib/docker` 与 `/run/docker` 不存在 |
| 取证订正（本批踩到的自身错误） | ① **`command -v docker` 报"仍存在"是 bash 命令 hash 表的假阳性**（同一 shell 早前执行过 `docker`），`ls -l` 与 `env -i PATH=… /bin/sh -c 'command -v docker'` 双双证 absent——凡"删干净没有"的判定都要换干净 shell 复验。② **首轮判据计数得 3（期望 2）**：`tail -12` 窗口跨了 15:12 演练与 15:18 真跑两次运行；改用「末个 `=== ft-boot-recover 开始 ===` 到文件末尾」锚定后得 **2**。③ **`iptables -S` 前后文本 diff 会把 `KUBE-POD-FW-<hash>` 显示成"删了又加"**——kube-proxy 对同一 pod/IP 会重生成链名，稳定判据改用 **k3s 侧规则条数**（filter 96→96、nat 50→50 未动；总行 filter 163→127、nat 74→58，差集逐条含 `docker`/`br-*`）。④ `rm -rf /run/docker` 报 `Device or resource busy`：`/run/docker/netns/default` 是一条 `nsfs` 挂载（`nsfs[net:[4026531994]]`），须先 `umount`。⑤ 我第一版记录把 boot-recover 日志写成 `/opt/family-tree/ft-boot-recover.log`（真路径 **`/opt/family-tree/logs/`**），脚本无 `set -e` 只吐 `awk: fatal` 就继续，差点把"读不到"当成"没打印"。⑥ **写文档时臆断两处，被只读复核当场推翻**：我先把回收量写成 7.2G 并声称 `rm -rf /data/family-tree/data`，实测被删的是 `/data/docker`（**7.0G**，与 pre-state `docker_du.txt` 等值），而 `/opt/family-tree/data` 与 `/data/family-tree/data` 是**同一目录**（fstab 第 17 行 bind，`stat -c "%d:%i"` 同为 `64785:2490372`）——"两个路径"不是"两份副本"，SOP 相应三处措辞已订正 |
| 修改的仓库文件 | 仅文档：[`RELEASE-SOP.md`](RELEASE-SOP.md)（§3/§4/§4b 三处加"批次 E 后不可执行"横幅、§4c 构建上下文 `/opt/staging-c/buildctx` → `/data/family-tree/buildctx` 与基座离线副本改指 containerd 归档、§10 落位表 `ft-firewall-guard` 两行 + `ops/` 两行标注已停装、§12.3 compose 四级兜底标注不再执行、§15.1 监控回滚形态作废、§16.3 锚点 `docker exec` 判据作废、§16.4 V.7 半条判据作废、§16.7 新增「批次 E 闭环记录」八条、§16.8 三条残余改判、§17 状态段/17.0 表头与 B/E/时区三行/17.4 连字符命名注/17.7 #1~#4 与末行顺序偏离订正）；[`monitoring/docker-compose.monitoring.yml`](monitoring/docker-compose.monitoring.yml)（批次 B 遗留的在途改动，随本批一并提交）；本条。**`docker-compose.yml` 与 `ecs-setup.sh` 在仓库侧不改**——前者是"重装实例参考形态"，后者按批次 D 判定保持 compose 时代形态 |
| 回滚锚 | ① **原生库可回滚份**：`/opt/family-tree/backup/family_tree-pre-s17e-native-20261207_151155.sql.gz` + `.sha256`（restore 到临时库后逐表行数复算，6 表全等值含 `family_node=246`）；② 锚点库份 `family_tree-pre-s17e-anchor-…sql.gz`（该份同时**反证锚点已陈旧**：`(3636,` 在其内命中 0）——两者均用**连字符**命名，避开 `backups/` 第 59 行 `-mtime +7` 的下划线 glob（§17.4 单复数规则）；③ 基座离线份 `family-tree-app-base-k8sio-20261207_151044.tar.gz`（63,323,111B，`gzip -t` 过，`k3s ctr -n k8s.io images import` 可回灌）；④ 锚点 datadir 原样保留（`/data/family-tree/data`，mysql 204M + redis 2.3M）——**本项与 ② 的锚点 dump 已于同日 17:51 CST 经临时实例逐表复验后删除（`family_tree-pre-s17e-anchor-*.sql.gz{,.sha256}` 一并回收），复验与注入反差见上面「§17 时区批」条的「复验方法」行及 SOP §17.9.4；自该时刻起本条不再有"退到锚点库"这层回滚**；⑤ pre-state 全量归档 `/opt/family-tree/backup/s17e-pre-state-20261207_151044/`（含卸载前的 iptables 两表、fstab、包清单、容器 inspect、redis AOF/RDB）；⑥ 改名而非删除的退役件（`.retired-s17e-20261207_151436` 等一批）可原位改回。**真正的 docker 重装路径**：`dnf install` + 重放 §4/§4b 历史链，或用 ④⑤ 重建锚点栈——均需点名授权且属新批次而非本批回滚 |
| 遗留事项 | ① **时区批仍未动**（§17.6 那个不默认替你选的点：57 个 `datetime` 列 / 32 张表，实测现网 `tz=+00:00`），且**本批先于它执行**，属对 §17.7 末行原顺序约束的有意偏离，代价与理由已登记（该批的回滚副本此后只能在原生库现 dump 现校验，无"退到锚点库"可退）；② `/data/family-tree/data`（208M 锚点 datadir）与 `/opt/family-tree/backup/family_tree-pre-s17e-anchor-*.sql.gz` 均属死数据，**删除需点名授权**，当前按保守偏好保留；③ **未做全量 `reboot` 演练**：批次 D 已空跑 + 本批真跑覆盖自愈链的脚本路径，但"冷启动整机"仍未验证（`ft-boot-recover.service` 的 `HAVE_DOCKER=0` 分支已两次成功，残余风险在 k3s/nginx/单元 enable 链，需一次真实重启窗口）；④ 实例侧 `/opt/family-tree/RELEASE-SOP.md` 副本**仍未回传**（批次 D 遗留 ⑥ 未闭合，本批文档改动更多），提交后须重传并复算 sha 写回 §10；⑤ 导出份与归档**只在实例侧**，本机与仓库均无副本（PII 不入仓库口径），异地容灾属另一议题；⑥ §17.7 原四项拦路全部闭环，§17 除时区批外无待办；`deploy/ecs/README.md` 首屏"实例已装 Docker + Compose v2"随本批改为原生栈口径。**→ 本行 ①②③④ 与"除时区批外"的口径已于同日 17:38–17:53 CST 随上面「§17 时区批」条目全部闭环**（时区批已执行、锚点冷副本已复验后删除、整机重启演练已做、实例侧 SOP 副本已回传）；本条正文保留 15:25 当时的读数与判断，其中"现网 `tz=+00:00`、读数以 UTC 落库"自 17:39 CST 起不再成立 |

---

## 运维变更 2026-12-07 — §17 批次 D：常驻脚本与 systemd 单元换装（docker 退役第四阶）

无代码变更、无迁移、无镜像构建、无切流。操作对象是实例上的**两个常驻运维脚本 + 两个 systemd 单元 + 两个随取随用脚本**；生产在任版本仍是 `family-tree:v103-local`（green 槽 1/1）。批次 A 取证在 [RELEASE-SOP.md](RELEASE-SOP.md) §16.7、B/C 见下两条。

| 项目 | 内容 |
|---|---|
| 关键时刻 | 14:11:36 CST 四个现装件备份落位（`.bak.pre-s17d-20261207-141136`）→ 14:12:19 首次 `systemctl restart ft-boot-recover.service` → **14:13:21 `ExecMainStatus=1` / `Result=exit-code`（原生 mysqld 探针 60s 超时）** → 三条定位探针（交互式 / `env -i` / `systemd-run`）→ 修复与 `systemd-run` 反证 → 14:41:10 二次 restart → **14:41:12 `ExecMainStatus=0` / `Result=success`** → 14:41:48 哨兵默认跑 `rc=0` → **14:42:04 死值反证 `rc=1`** → 14:42 锚点口径跑 `rc=0` |
| 变更内容 | ① `/usr/local/sbin/ft-boot-recover.sh` 换装为原生判据版：数据面顺序倒置为「宿主原生 `mysqld`/`redis` 先、compose 锚点降级为 best-effort」，**去掉 docker 缺席即整体中止的硬前提**（新增 `HAVE_DOCKER` 分流），原生探针改走 `--defaults-extra-file=/root/.my.cnf`；② `/opt/family-tree/ft-sentinel.sh` 换装：k3s 形态的 TCP 探针默认目标由锚点 3308/6381 改为原生 **3306/6379**（旧实例版探针打锚点，属"通但证明不了应用可用"的假绿）；③ `ft-boot-recover.service` 删 `Wants=docker.service`（`After=` 只剩 network-online/firewalld/k3s）并把 `Description` 改成原生数据面口径；④ `ft-firewall-guard.service` 删 `After=docker.service` + `Wants=docker.service`（脚本第 18 行本就因 docker 缺席 `exit 0`，借 Wants 拉一个批次 E 之后不存在的单元只会制造开机失败项）；⑤ `ft-preflight.sh` §1/§9 与 `ft-release-check.sh` 镜像段改为「有 docker 才查」+ `k3s ctr -n k8s.io images ls` 作镜像真源 |
| 版本与代码 | 未构建镜像、未动 jar。sha256 前 16 位（实例 = 工作树，`HEAD` 待本批提交对齐）：`ft-boot-recover.sh` **`c2744d9d09237b5a`**（`HEAD` `9322c600e9b2118b`，中间态 `0d8c16bd39340a69`）、`ft-boot-recover.service` **`162cefde5934136a`**（`HEAD` `2db871c943bc24b1`）、`ft-firewall-guard.service` **`6b874e2237e24073`**（`HEAD` `7ef6d4e99bf06ef8`）、`ft-sentinel.sh` `98636a046a95dffb`（三方一致，本批只换装不改动）、`ft-preflight.sh` **`c3b5c87a8d2260aa`**（`HEAD` `f433cdaccaa3e44b`）、`ft-release-check.sh` **`b91072ef9c6d5cb6`**（`HEAD` `0aa753325da63b2f`）。改动前均 `sh -n` 通过；上传件先与工作树复算等值才安装 |
| 现网影响与风险 | **零切流、零数据面动作**：nginx 全程 6×`127.0.0.1:8092`、`via-nginx-80 /api/auth/status=200`、green 仍 `1/1 v103-local`、blue 仍 `0` + `v102-local`（14:16:18 CST 于首轮失败期间复测，证明 unit 的 `failed` 态纯属自愈链，未外溢到服务面）。`ft-boot-recover` 空跑全程幂等：日志出现两次"已在运行"且**无 `执行 rollout restart` 行**，即没有误拉起作为回滚锚的休眠槽；`prune_stale_zone_bindings` 当次为 no-op（`--permanent --zone=trusted --list-interfaces` 实测为空，活网桥 5 条 `br-4983c7b08226`/`br-4e9267793297`/`br-5fd9f66afd4f`/`br-98737a40d76d`/`docker0` 均仍被 docker 使用），**不得把"没报错"读成"清理生效"** |
| 验收结果 | ① `systemctl restart` 空跑 `rc=0`、`ExecMainStatus=0`、`ActiveState=active SubState=exited`，日志自证判据顺序已倒置：`原生 mysqld 可查询（8.0.46//data/mysql-native//3306）` → `原生 redis 返回 PONG` → `compose 锚点 family-tree-mysql 已 healthy` → `应用槽 8092 health=200` → `返回码 0`；② 哨兵默认跑 `mode=k3s base=http://127.0.0.1:8092`，mysql/redis 探 3306/6379 均 OK、`health=200`、`login 0s HTTP 400`、`rc=0`；③ **非恒绿反证**：`MYSQL_HOST_PORT=3399 REDIS_HOST_PORT=6399` → `FAIL mysql` + `FAIL redis`、`rc=1`；④ 锚点口径 `3308/6381` 另跑亦全绿，证明换装没删掉复核锚点的能力；⑤ `ft-preflight.sh` / `ft-release-check.sh` 各跑一次，原生段（`native_server=8.0.46`、3306/6379 监听、两单元 `active`+`enabled`）与 docker 段（锚点容器仍在）双出 |
| 取证订正（本批踩到的自身错误） | ① **首轮换装后 `restart` 直接失败**，起因是我按"交互式能查 = 单元里能查"的假设安装脚本：systemd 单元内 **`$HOME` 为空**（`systemd-run` 探针打印 `HOME=`），`mysql` 因此不读 `/root/.my.cnf`，报 `ERROR 1045 … (using password: NO)` 并被脚本判成"mysqld 不可查询"。**该坑本会话已在批次 C 踩过两次**（§4c 订正 ③），第三次才把它写成机器属性：这台实例上任何 systemd 内调 `mysql` 的脚本必须显式 `--defaults-extra-file=/root/.my.cnf`。② 修复前先用**故意写坏的查询**在同样环境下反证得到 `ERROR 1054`，确认凭证阶段已过，避免"改完仍失败但失败原因换成网络"。③ 我自己写的第一版日志文案里把 `` `docker info` `` 放进双引号内，会被当命令替换执行——上传前发现并改写。④ 一次 `sed "s/\$$//"`（dash 下 `Invalid back reference`）与 `grep -c $"\r"`（locale 引用产生垃圾计数 `9`）导致首轮"行尾 CR"判定不可信，改用 `od -c \| grep -c '\\r'` 复测得 **0**（文件确为 LF）。⑤ 首版记录曾把 §13.6 的两条守卫写成"新日志仍打印补挂/守卫行"——实测**不打印**（两守卫只在失败时输出），措辞已按实际日志订正 |
| 修改的仓库文件 | [`ops/ft-boot-recover.sh`](ops/ft-boot-recover.sh)、[`ops/ft-boot-recover.service`](ops/ft-boot-recover.service)、[`ops/ft-firewall-guard.service`](ops/ft-firewall-guard.service)、[`ops/ft-preflight.sh`](ops/ft-preflight.sh)、[`ops/ft-release-check.sh`](ops/ft-release-check.sh)（`ops/ft-sentinel.sh` 本批零改动，仅换装到实例）；[`RELEASE-SOP.md`](RELEASE-SOP.md)（§10 落位表三行改写 + 表后复核段新增批次 D 结论、§13.6 换装状态由"尚未换装"转绿、§16.7 表四行与引言改判 + 新增「批次 D 闭环记录」七条、§16.8 拦路三项解除、§17.0 状态段/D 行/E 行、§17.7 拦路 #4 解除）；本条。另顺手修一处**预存在**的表格断行（§11 发版记录表 v84/v85/v86 行的备注格里有 2 个未转义 `\|`，会把该渲染成多列——与 `HEAD` 同样失真，非本批引入，修后全文件表格列数校验通过） |
| 回滚锚 | ① 实例侧四个现装件全文留存：`/usr/local/sbin/ft-boot-recover.sh.bak.pre-s17d-20261207-141136`、`/opt/family-tree/ft-sentinel.sh.bak.pre-s17d-20261207-141136`、`/etc/systemd/system/ft-boot-recover.service.bak.pre-s17d-20261207-141136`、`/etc/systemd/system/ft-firewall-guard.service.bak.pre-s17d-20261207-141136`——回滚即 `cp` 回去 + `daemon-reload` + `restart`，**回滚会把首轮那个 1045 陷阱一并带回**（旧版探针走锚点，不受影响）；② 中转副本 `/opt/staging-d` 保留六件原样（属批次 E 回收）；③ 仓库改动尚未 commit，`git checkout` 即可整批撤销——但实例已装新版，撤销文档会造成"文档 = 旧版、实例 = 新版"的反向漂移，故**须与本批文档同批提交**（**→ 该同批提交已于 17:32 CST 以 `f3b1e72` 完成并推送，本行 ③ 的漂移前提已消除**）|
| 遗留事项 | ① **`HEAD` 落后实例两版**（详见"版本与代码"列），须随本批提交关闭，未提交前禁止照 `HEAD` 重装；② **`HAVE_DOCKER=0` 分支未演练**（dockerd 在装时不可达），批次 E 卸完后首跑须看到 `docker 不在 PATH：按已卸载处理` 与 `跳过 compose 锚点：本机无 docker` 且 `ExecMainStatus=0`；③ `ecs-setup.sh` 按判定保持 compose 时代形态，E 之后不得再用于装机（README 首屏那句"实例已装 Docker + Compose v2"随之需改）；④ `/etc/my.cnf.d/zz-family-tree.cnf` 仍 `91b7fec1d5d03480`（现网 `default-time-zone='+00:00'`），属时区批而非本批，apply 前必读 §17.4 窗口顺序；⑤ 原生 redis 的会话保活**已于同日 21:29–21:33 按原生实例重验完毕**（原判"尚未重验"关闭：AOF 重载对"重启保会话"成立，判据见 SOP §16.9），唯余"活会话样本"一项需真实登录窗口；⑥ **实例侧 `/opt/family-tree/RELEASE-SOP.md` 副本尚未回传**（本批改的是仓库那份；`ft-boot-recover.service` 的 `Documentation=file:` 指向实例副本，运维在机上翻文档会读到旧口径），随本批提交后重传并复算 sha。**→ 本行 ①②⑥ 已闭环**：① 随 `f3b1e72` 提交并推送、② 随批次 E 卸完后真跑（`ExecMainStatus=0` + 两条判据各命中，见上「批次 E」验收 ①）并在 17:43 整机重启演练中再次通过、⑥ 随本批 17:33:28 首次回传、18:09:53 落定现行副本（链路与 sha 见最上面「§17 时区批」条的「实例侧文档副本」行）；③ 仍开放、⑤ 自 21:33 CST 起只剩活会话样本待一次真实登录（持久性判据已闭合，见最上面「宿主原生 redis 会话持久性复验」条）——**该末项亦已于 2026-12-08 08:14–08:18 CST 补齐，⑤ 自此全闭**（判据见 SOP §16.10），④ 的"仍 `+00:00`"自 17:39 CST 起不再成立 |

---

## 运维变更 2026-12-07 — §17 批次 C：发版链改 buildkit 直写 containerd（docker 退役第三阶）

无代码变更、无迁移、无生产镜像构建、无切流。操作对象是实例上的**发版构建器**与发版流程文档；生产在任版本仍是 `family-tree:v103-local`（green 槽 1/1）。批次 A 取证在 §16.7，批次 B 见下一条。

| 项目 | 内容 |
|---|---|
| 关键时刻 | 13:32:50 CST 从 daocloud 拉 `moby/buildkit:v0.13.2` 完成（`k3s ctr images pull` 自报 `elapsed: 85.7s total: 87.1 M (1.0 MiB/s)`、`rc=0`，日志 `/opt/staging-c/pull.log`）→ **13:35:23 `buildkitd.service` Started**（C-1）→ 演练三轮：`ft-c2` 13:41:44 起（13:41:50 撞 `exporter "containerd" could not be found`，脚本自带 fallback 改 `type=image,unpack=true` 于 13:44:07 构建成功 140s，随后 step 6 死于 python）、`ft-c2b` 13:42:43 起（同样死于 step 6 的 python 3.6 无 `capture_output`）——**两跑时间重叠、并发操作同一蓝槽**，均在 13:44:12 发出回退、13:44:14 以 `status=1` 结束；**`ft-c2c` 13:48:31 起 → 13:52:33 `C2_DONE` / `Succeeded`**（蓝槽 pod 13:50:42 CST 启动、13:52:28 `ready=true`、13:52:32 复原 `replicas=0` + `v102-local`、13:52:33 演练镜像回收） |
| 变更内容 | ① 发版构建器由 `docker build` 换成 buildkit **containerd worker**：二进制 `/usr/local/bin/buildkitd`(57,545,823B) / `buildctl`(30,025,107B) 由镜像经 `k3s ctr -n k8s.io images mount` 掏出（非下载）；② 新增单元 `/etc/systemd/system/buildkitd.service`（`After=/Wants=k3s.service`、挂 `/run/k3s/containerd/containerd.sock`、`MemoryMax=1G`、`CPUQuota=200%`）+ `/etc/buildkit/buildkitd.toml`（oci 关、containerd 命名空间 `k8s.io`）；③ `app-base` 导入 `k8s.io`——**这是 `docker save \| k3s ctr -n k8s.io images import -` 的最后一次使用**；④ 构建配方从散落的内联 `printf` 收为入库件 [`Dockerfile.app`](Dockerfile.app)；⑤ 两份构建器配置入库 [`buildkit/`](buildkit) |
| 版本与代码 | 未构建生产镜像（在任 jar 未动）。构建器版本 `github.com/moby/buildkit v0.13.2 2e18d709fefdcc2db20853ee241c75b058189d39`；sha256 前缀：`buildkitd` `6127ae1566ccd0c5`、`buildctl` `d2bfe2fde20c24e6`、`buildkitd.service` `58d976686bcb8b1b`、`buildkitd.toml` `a3d961b0417a0373`（后两者经 base64 回取本地复算，与实例逐字节等值）。演练件（已回收）：jar sha256 `f65928bcbf37f4a66bc8c9a672e691912f8d548a9d9046f159c2ee5fa1880810`（140,597,091B，自在任 `v103-local` 挂载掏出）、manifest `sha256:bc93e2d5dd657226a4e334c84aadf5897f03eff221acf5743c3fad719565d054`、config `sha256:3ee1508cead540628ddd8e7da0d281fdc3bb10ef0bcf2ca317a02813ef82518e`、305.9 MiB |
| 现网影响与风险 | 零切流：nginx 全程 6×`127.0.0.1:8092` 未动、`via-nginx-80 /api/auth/status` 演练中仍 200、green 仍 `1/1 v103-local`。双槽并存约 110s（蓝槽 `hostNetwork` 只监听 8091，不经反代，无用户流量）。双跑安全性取证：`family-tree-*/src/main` 内 `@Scheduled` 仅 `CrossFamilyLinkProposalApplicationService.maintainProposals()` 一处，幂等且跨族开关在生产为关 |
| 验收结果 | **四项自检全绿**：① 镜像内 `/app/app.jar` 与 context 逐字节同 sha；② 反证 `k8s.io` 命中 1 条而 docker 侧 0 条（阳性对照 `v103-local` = 1 条，证 dockerd 可用故该 0 有意义）；③ Config 与在任版逐字一致（`entrypoint` 四 token、`workingdir=/app`、`exposed={'8090/tcp':{}}`、`env` 五项含 `SPRING_PROFILES_ACTIVE=prod`）；④ 层数 `base=1 → bcitest=2` 即基座+1。**就地验收（8091 直连）**：`/actuator/health` 200 `{"status":"UP"}`、`/api/auth/status` 200 `loggedIn:false`、首页 200 且含"家族记忆" 3 处、`redis-cli -p 6379 ping` PONG、`pod ready=true restarts=0`。**复原复核**：`blue 0 docker.io/library/family-tree:v102-local`、`k8s.io` 内 `bcitest` 命中 0、镜像集回到 app-base + v85…v103、`buildkitd` `active`+`enabled`+`NRestarts=0`、`debug workers` 1 个 worker |
| 取证订正（本批踩到的自身错误） | ① **buildkit v0.13.2 无 `containerd` exporter**，正确形态是 `--output type=image,name=…,unpack=true`；该报错非致命——`ft-c2` 的 fallback 分支当场以正确形态于 13:44:07 构建成功，故两轮中止的真因是 ②；另**并发纪律失守**：`ft-c2b` 是在 `ft-c2` 仍在跑时另起的，两跑重叠并操作同一蓝槽与同一镜像名（各自的回退步骤互相可见），后续演练必须串行；② **实例 `python3` 是 3.6.8**，`subprocess.run(capture_output=True)` 抛 `TypeError`（下游 `JSONDecodeError` 是表象），须用 `check_output(...).decode()`；③ **`systemd-run` 单元内 `mysql` 读不到 `/root/.my.cnf`**（不导 `HOME`），演练两次报 `ERROR 1045 … (using password: NO)`——脚本须显式 `--defaults-extra-file=/root/.my.cnf`；真值由交互式复测得顶版 **47/47**、表数 **35**，另 `MAX(version)` 在 varchar 列上按字典序返回 `9`，须 `MAX(CAST(version AS UNSIGNED))`；④ 首轮 `k3s ctr images mount` 失败被 `>/dev/null 2>&1` 掩掉，`mnt()` 已改为恒打印 containerd 原话——**探针失败必须显形**；⑤ 演练脚本里 `profiles / TZ from log` 的 grep **无输出**，该项**未取证**，不得读成"已验时区"（时区批次仍未动）；⑥ **`nerdctl` 不需要**（`command -v nerdctl` = absent），原 17.0/17.7「nerdctl-full 须配 containerd 1.7.27」的设想作废；⑦ 「实例出网 ~18KB/s」是按域名的观测，daocloud 实测 **1.0 MiB/s**，§15.1/§17.8 已订正；⑧ `/var/lib/docker` 实测 **7.0G**（非 12-06 记的 7.7G） |
| 修改的仓库文件 | 新增 [`deploy/ecs/Dockerfile.app`](Dockerfile.app)、[`deploy/ecs/buildkit/buildkitd.service`](buildkit/buildkitd.service)、[`deploy/ecs/buildkit/buildkitd.toml`](buildkit/buildkitd.toml)；[`RELEASE-SOP.md`](RELEASE-SOP.md)（§4c 重写为 buildkit 链 + 四项自检 + 演练留痕、§11.1 镜像约束行、§11.2 步骤 1–2 导入步退役、§15.1 出网口径补注、§17.0 状态段与 C 行转绿 / E 行容量订正、§17.7 拦路 #3 解除、§17.8 增 daocloud 行与按域名订正）；本条 |
| 回滚锚 | 三层，均实测可用：① 构建器是可卸增量（unit + 2 二进制 + `/etc/buildkit` + `/data/family-tree/buildkit`），`systemctl disable --now buildkitd` 即回到旧形态；② **docker 发版链整体仍在**（未卸 dockerd，属批次 E），旧 `docker build → save → import` 随时可用，已在 §4c 标为「旧形态」留档；③ 蓝槽 deployment 已复原（`replicas=0`、image `v102-local`），回滚锚版本未变 |
| 遗留事项 | ① **该链尚未发过生产版本**——下一次真实发版的首个产物须重跑 §4c 四项自检并留存原始输出，不能只引本条演练数；② `/opt/staging-c`（context jar 副本 140MB、演练脚本、pull.log 1.1MB）与 `/opt/staging-b`（~466MB）未清理，属批次 E 回收；③ `buildkitd.service` 未纳入 `ft-boot-recover` 自愈链，`enabled` 已确认但**未做重启演练**验证与 k3s 的启动顺序；④ E 批动手前必须先复确认 `k8s.io` 里有 `app-base`（基座的 docker 归档 `family-tree-app-base-20261125.tar.gz` 卸掉 dockerd 后取不出） |

---

## 运维变更 2026-12-07 — §17 批次 B：生产监控栈迁宿主原生 systemd（docker 退役第二阶）

无代码变更、无迁移、无镜像构建、无切流。操作对象是实例上的 Prometheus/Grafana 运行形态与配置文件落点。批次 A（`backup.sh` 换装，11:57:37 CST）的取证在 [RELEASE-SOP.md](RELEASE-SOP.md) §16.7，未单列本条。

| 项目 | 内容 |
|---|---|
| 关键时刻 | 13:17:47 CST 原生 Prometheus 二进制/配置/token/unit 落位 → **13:17:49 容器 `family-tree-prometheus` 停止 / 13:17:51 `prometheus.service` 首次 Started**（监控中断 **2 秒**）→ 13:19:45 原生 Grafana 首次 Started 后进入崩溃循环（11 次 `Scheduled restart`，13:19:50–13:20:43）→ 13:20:47 脚本 `rollback()` 停用单元并把容器 `docker start` 回生产（Grafana 侧由容器继续服务）→ **13:21:42 容器第二次停止 / 13:21:45 修正后的单元 Started 成功** → 13:22:28–13:22:37 收尾批（compose 挂载源改指 `/etc`、旧目录改名、冷启动演练） |
| 变更内容 | ① Prometheus 2.53.0 与 Grafana 11.1.0 改为宿主原生 systemd 单元（`prometheus.service` 以 `User=nobody`、`grafana-server.service` 以新建的 `grafana:grafana` uid/gid 472），资源上限逐字继承容器 `HostConfig`（`MemoryMax` 384M/256M、`CPUQuota=50%`）；② 配置真源从 `/opt/family-tree/monitoring/` 迁到 `/etc/prometheus/` + `/etc/grafana/`；③ `docker-compose.monitoring.yml` 的 volumes 源改指上述 `/etc` 路径，降级为**与原生共用一份配置的回滚锚**；④ 制品改由 `docker cp` 自同版本镜像取出（实例出网实测 ~18KB/s，官方 tarball 直下需约 90 分钟，见 SOP §17.8） |
| 版本与代码 | 未构建镜像。安装物 sha256 前缀：`/usr/local/prometheus/prometheus` `533a4f5c61fd5716`、`promtool` `1df47f178f242b00`、`/usr/share/grafana/bin/grafana` `6740295ef3d9233b`、`/etc/grafana/grafana.ini` `2dfccb6d26bbca96`。运行时版本自证：`prometheus, version 2.53.0 (revision 4c35b925…)`、`grafana version 11.1.0`——与容器所用 tag 一致。配置六件 sha256 前缀：`prometheus.yml` `d6dc7f41dcfd88aa`、`family-tree-alerts.yml` `af6d43bdc9bbe80c`（即 §15.3 的 `max by (job)` 修正版）、`scrape-token` `e2a57c3f18889860`、datasource `b0676c1910796a4b`、provider `01879bd92b16cc64`、dashboard `104dd6578e88c674` |
| 部署过程与回滚锚 | 顺序为「先装原生再停容器」，且 Grafana 首修后在停容器**之前**先用 `-v` 探针证明单元可用（避免二次无谓停服）。回滚件三层：① 两个监控容器 `Stopped`（`Exited (0)`）但**保留未删**，`docker start family-tree-prometheus family-tree-grafana` 即回旧形态；② 实例 compose 原件备份 `/opt/family-tree/docker-compose.monitoring.yml.bak-pre-native-20261207_132228`（sha256 `7ab56996…`，与仓库 HEAD 版逐字相同，故换装前并无实例侧漂移）；③ 旧配置目录改名保留 `/opt/family-tree/monitoring.retired-20261207_132228`（6 个文件，**未删除**） |
| 修改的仓库文件 | [`monitoring/docker-compose.monitoring.yml`](monitoring/docker-compose.monitoring.yml)（volumes 源 + 头部改为回滚锚口径）、`deploy/ecs/RELEASE-SOP.md`（§15.1 落点表重写、§15.2 token 落点、§15.3 inode 坑限定为容器形态、§15.4 验收命令与 2026-12-07 复验、§15.5 内存口径订正、§17.0 B 行转绿、§17.7 拦路 #2 解除与 #3 的"可现场下"被推翻、新增 §17.8 制品取件）、本条 |
| 数据连续性 | Prometheus 复用旧 TSDB 而非新建：`query_range up` 近 3 天得 3 条序列 / 145 个点。Grafana 复用同一 `/data/family-tree/monitoring/grafana` 经符号链接挂载，`grafana.db`（1,019,904 字节）未重建，属主改 `grafana:grafana`；面板 `uid=family-tree-overview` 随 provider 重新预配可见 |
| 验收结果 | 冷启动演练（13:22:29 CST `systemctl restart prometheus grafana-server`）后 8s 内 `/-/ready` **200**、`/api/health` **`database: ok`**。`promtool check config /etc/prometheus/prometheus.yml` → `SUCCESS: 8 rules found`。`/api/v1/targets` `active=3`：green `127.0.0.1:8092` **up**、blue `:8091` down（休眠槽，属预期）、`127.0.0.1:9090` up；`/api/v1/alerts` → `{"alerts":[]}`。**端到端**经 Grafana 代理（真实 datasource uid `PBFA97CFB590B2093`）取到 `up{job="family-tree"}` 2 条序列与 `http_server_requests_seconds_count` 33 条序列。监听面 `ss -ltn` 仅 `127.0.0.1:9090` / `127.0.0.1:3000`，未动安全组。`MemoryCurrent`：Prometheus ~58–61MB、Grafana ~56–57MB，`NRestarts=0`，两单元 `active`+`enabled`。`docker compose … config` 语法校验 OK |
| 遗留事项 | ① **看板 human check 未做**：验收走 API 层（代理查询与 dashboard uid），未在浏览器里真看渲染，面板 JSON 无 `datasource` 字段而依赖默认数据源，若将来出现第二个数据源须显式绑定；② `/opt/staging-b` 留有约 466MB 换装中转件（`*.bin` 解出物与脚本），随批次 E 一并回收；③ 告警仍无外发通道（无 Alertmanager），与本批无关；④ 原生单元的日志与 `grafana.ini` 未纳入 `backup.sh` 范围，配置真源目前只有实例上一份 + 仓库一份，`/etc/grafana/grafana.ini` 属镜像默认配置未入库 |

---

## v103 — 图片上传自动补标题、畸形请求不再伪装成系统故障

| 项目 | 内容 |
|---|---|
| 发布时间 | **2026-12-06 20:52:05 CST / 12:52:05 UTC**（nginx 六处上游切流完成时刻；绿槽 Pod 创建 20:49:49、容器起 20:49:51、`Ready` 20:51:26 CST） |
| 发布内容（用户可读） | ① **上传照片没有填标题时，系统按文件名自动取标题**：取去掉最后一个扩展名的主干，控制字符剔除、按 Unicode 码点夹到 100 字符（`photo.final.v2.jpeg` → `photo.final.v2`），原先空标题被直接拒绝；② **六类畸形请求不再返回 500「系统内部错误」**——截断/非法 JSON、非数字路径与查询参数、以 JSON 打上传端点、multipart 缺部件、缺必需参数、不支持的内容类型分别落 400（内容类型类落 **415**），用户笔误不再计入系统故障；③ 仓库侧规范整改批（Controller 返回类型具名化、日志形态统一 `@Slf4j`、测试装配改构造器注入、Checkstyle 红线机判门禁）**不改变对外 wire 与业务行为**。 |
| 版本与代码 | commit `d9a4fa3`（功能 `e437ec3`＝G32/G33；门禁 `102feac`＝G17；整改批 `bff25b3` / `1027ca3` / `074ae3c`；文档订正 `d9a4fa3`）。构建树与 HEAD 一致，工作区脏项仅 `.idea/dbnavigator.xml` 与未跟踪 `.workbuddy/`，均不参与编译 |
| 镜像与 jar | jar 140,597,091B / sha256 `f65928bcbf37f4a66bc8c9a672e691912f8d548a9d9046f159c2ee5fa1880810`，**三点一致**（本机 target ＝ 实例 `/root/ft-build/app.jar` ＝ 镜像内 `/app/app.jar` 经 `docker create`+`cp` 掏检）；`javap` 复核 `PhotoController.resolveTitle` 与 `GlobalExceptionHandler` 的 **14 条** `@ExceptionHandler`（新增六条：`handleTypeMismatch` / `handleNotReadable` / `handleRequestBinding` / `handleMissingPart` / `handleMultipart` / `handleMediaTypeNotSupported`）在字节码内。§4c `FROM family-tree:app-base` → docker `sha256:c199d42ddefb…`（332MB、层数 2、Entrypoint/Env/WorkDir/ExposedPorts 与在任 v102 **逐字相同**）、containerd `sha256:b027e8022469f1665a147b3426d8937c641562925ff9d97c34bdbba743a0dfd5` |
| 迁移与 `repair` | **无迁移变更**：`git diff ac7ea88..HEAD -- db/migration` 为空，jar 内 MySQL 顶版 V47 == `flyway_schema_history` 顶 47（47 行、`success=1`）→ 不需 `repair`，蓝绿可同库重叠（不触发 §11.3 破坏性迁移禁令） |
| 数据保护 | 发版前手工快照 `backups/family_tree_20261206_204650.sql.gz`（78,847B / sha256 `4efbf60aead9943d61f20dc5d4d3864cf59ef0a2857b622948cb42645f345af6` / `gzip -t` 通过 / **35 条 `CREATE TABLE`** / `INSERT INTO \`family\`` 中文「蒙氏家族」无乱码）。当日 03:00 cron 自动备份 `family_tree_20261206_030002.sql.gz` 亦在。**数据面全程未动**：compose 的 `family-tree-mysql` / `family-tree-redis` 未重启、未改 `.env`、未碰 `./data/*` bind 目录 |
| 部署过程 | 预检（只读）→ 备份 → 本机 `clean package` → 上传 jar → 实例建镜像 → 导入 containerd → **绿槽** apply（`v102-local`→`v103-local`；上传 `/opt/family-tree/k8s/deployment-green.yaml`，旧 manifest 留 `/opt/family-tree/k8s/deployment-green.yaml.bak.pre-v103-20261206_204948`）→ 20:49:48 apply、20:51:26 `Ready`（97s）→ 旁路验收 → 20:52:05 切流 → 入口复验 → 蓝槽 `scale 0` |
| 切流细节 | 备份 `/root/family-tree.conf.bak.pre-v103-20261206_205205` → sed 6 处 `127.0.0.1:8091`→`8092`（`old_left=0` / `new_cnt=6`）→ `nginx -t` 通过 → `systemctl reload nginx` rc=0，**零中断** |
| 验收结果 | `./mvnw clean verify` **1151 用例 / 0 失败**（common 27、domain 153、infrastructure 117、application 577、web 277 含 5 条 MySQL IT 按门控跳过）；四模块覆盖率全过阈（common `0.1612`≥`0.0612`、domain `0.5710`≥`0.4406`、infrastructure `0.4720`≥`0.1167`、application `0.8156`≥`0.7574`，web `0.6208` 只报告）；Checkstyle 17 检查 5 模块 `<error>` **0**。旁路 `sh /opt/family-tree/ft-sidecar-accept.sh 8092` → `FT_SIDECAR_ACCEPTANCE_OK`、22 项 OK、rc=0。入口本机与公网双侧 `/`、`/login.html`、`/api/auth/config`、`/api/auth/status` 全 200（config 三开关仍 true）。**切流强证据**：UTC 12:52:05 之后 `family-tree.log` 线程名 **18/18 = `http-nio-8092`**、`8091` 0 条。哨兵 `mode=k3s base=http://127.0.0.1:8092` 四行 OK、rc=0。切流后 `family-tree-error.log` `" ERROR "` **0 条**、`session:write:*` **0 键** |
| 数据一致性 | 切流前后逐字相同：35 表 / family 19 / account 204 / family_node 246 / family_member 211 / family_relation 236 / family_user_node 215 / `flyway_schema_history` 47 行；`operation_log` 1664→1665（+1 = 哨兵假凭据登录的 `LOGIN_FAIL` 审计行，属预期且不清理） |
| 监控 | `up{job="family-tree",slot="green"}=1`、`{slot="blue"}=0`（蓝槽休眠属预期，规则为 `max by (job)` 故不误报）；`/api/v1/alerts` → `{"alerts":[]}` |
| 在任与回滚 | 在任=**绿槽 8092 `v103-local`**（1/1 Running）。回滚锚=**蓝槽 `v102-local`**（`spec.replicas=0`，docker `18071605e817` / containerd `sha256:13eb32046a11…` 双在）。秒级回滚 = 反向 sed 或 `cp` 该 conf 备份 + reload；若绿槽整体不可用则蓝槽 `scale --replicas=1`（冷启 ≤3.5min）后切回。更早的 `v101-local` / `v100b-local` 镜像仍在实例可重建 |
| 遗留事项 | ① **未做登录态真机点击流复核**（标题派生的端到端 human check 与 G32 六型的线上人工复现均未做；行为正确性由 1151 用例 + `PhotoController` 逐行 `ci` + 本机真库复探 `probe-g33d.txt` 三点支撑，线上侧只验了旁路 22 项与畸形请求无新增 500）；② Redis 活跃会话 0 键属空闲窗口（ECS 登录态 30m 滑动 TTL），既不能当会话连续性证据也不能当反证；③ 历史镜像 `v100b`/`v99`…`v85` 仍占位，prune 属破坏性操作需点名授权；④ `MysqlPersistenceIntegrationTest` 5 例本地按门控跳过，线上侧以本次真库运行 + 顶版一致性替代 |

## 运维变更 2026-12-01（下）— 生产监控栈上线：Prometheus 抓取受保护的 `/actuator/prometheus` + Grafana 面板（#515）

本次含一次真实切流（8092→8091），按发版口径登记。操作对象为实例上的旁路监控栈与应用 env，**无代码变更、无迁移、无镜像构建**。

| 项目 | 内容 |
|---|---|
| 关键时刻 | 2026-12-01 21:07:54 CST / 13:07:54 UTC 监控配置首次落位 → 21:08:35 CST Token 写入 `green.env` 并更新 secret → 21:08:52 CST 蓝槽 `set image v102-local` → 21:10:38 CST / 13:10:38 UTC nginx 六处上游切流完成 → 21:16:10 CST Prometheus 生效重建 → 21:17:31 CST Grafana 就绪 |
| 变更内容 | ① 在实例上拉起独立监控栈（`family-tree-prometheus` / `family-tree-grafana`），常驻抓取蓝绿两槽的 `/actuator/prometheus`；② 给应用注入抓取 Token（secret `ft-app-env` 由 18 键增至 19 键，新增 `PROMETHEUS_SCRAPE_TOKEN`）；③ 为让新 Token 生效，把 v102 发布到蓝槽 8091 并回切流量、绿槽缩 0；④ 修正两处真实缺陷（见下） |
| 在任版本 | `family-tree-app-blue`：`v102-local`，replicas=1、1/1 Running、`/actuator/health` 200；`family-tree-app-green`：`v102-local`，`spec.replicas=0`（同镜像，不再充当旧版回滚锚） |
| 回滚锚 | 退化为「蓝槽 `set image family-tree:v101-local` + 冷启动」，containerd 镜像 `sha256:bdce40013880…` 仍在实例；`type: Recreate` 故有 ≤3.5min 停机窗口。可回滚 jar 另有归档 `/opt/family-tree/backup/jars-pre-prune-20261201/v100.jar` |
| 落点与边界 | 编排 `/opt/family-tree/docker-compose.monitoring.yml`；配置 `/opt/family-tree/monitoring/{prometheus.ecs.yml,family-tree-alerts.yml,scrape-token,grafana-*.yml/json}`；数据 `/data/family-tree/monitoring/{prometheus,grafana}`（属主 65534 / 472）；口令 `/opt/family-tree/.monitoring.env`（0600）与 `/root/grafana-admin-password.txt`（0600，值不入台账）。`network_mode: host` 但显式绑 `127.0.0.1:9090` / `127.0.0.1:3000`，`ss -ltn` 无对外监听；本机公网探测 `8.153.176.50:9090`、`:3000` 均连接失败（`000`），未动安全组 |
| 镜像来源 | `prom/prometheus:v2.53.0`（271MB，`sha256:075b1ba2c4ebb04bc3a6ab86c06ec8d8099f8fda1c96ef6d104d9bb1def1d8bc`）、`grafana/grafana:11.1.0`（453MB），均为实例侧 detached `docker pull`（前台 pull 撞 workbench `--timeout`），未使用本地 Docker |
| 修改的仓库文件 | `deploy/monitoring/family-tree-alerts.yml`（`min by (job)` → `max by (job)`，SHA256 前缀 `af6d43bdc9bbe80c`）、`deploy/ecs/monitoring/*`（新增旁路栈编排与 `prometheus.ecs.yml`）、`deploy/monitoring/grafana-dashboard-provider.yml`（新增 provider）、`docker-compose.yml` 与 `deploy/ecs/monitoring/docker-compose.monitoring.yml` 头部（补 Token 文件属主/权限口径）、`deploy/ecs/k8s/app-env.keys.txt`（19 键）、`deploy/ecs/k8s/deployment-blue.yaml`（tag → `v102-local`）、`deploy/DEPLOY.md` §5.1/§5.2、`deploy/ecs/RELEASE-SOP.md` §8/§11/新增 §15 |

### 修掉的两个真实缺陷

- **抓取 100% 失败**：`/api/v1/targets` 报 `unable to read file /etc/prometheus/scrape-token: permission denied`——Token 文件是 `root:root 0400`，而 Prometheus 容器以 `nobody`(65534) 运行。`chown 65534:65534 && chmod 400` 后 20s 内 8091 变 `health=up`、`lastError` 清空；属主要求已写入 compose 与 ECS 两份文件的注释及 SOP §15.2。
- **`FamilyTreeTargetDown` 必然误报**：规则写的是 `min by (job) (up) == 0`，与它自己注释的意图（「所有槽都抓不到才告警」）相反——蓝绿双槽常驻抓取时任一休眠槽就 pending→firing（实测 `activeAt 2026-12-01T13:12:44Z`、`value=0`）。改为 `max by (job)` 后仓库与实例同步；单目标部署下 `max` 即 `up`，判定不变。
- **改完规则仍跑旧表达式的排查坑**：`/-/reload` 返回成功、容器内 `promtool check config` 也显示 `SUCCESS: 8 rules found`，但 `/api/v1/rules` 的 `query` 仍是旧的——单文件 bind mount 绑 inode，`sed -i` 与覆盖上传都换 inode。最终用 `up -d --force-recreate prometheus` 生效，判据与处置写进 SOP §15.3。

### 验收结果

- `promtool check config /etc/prometheus/prometheus.yml` → `SUCCESS: 8 rules found`。
- `/api/v1/targets`：`127.0.0.1:8091` `health=up` 且 `lastError` 空；`127.0.0.1:8092` `connect: connection refused`（绿槽 replicas=0，属预期）；self `up`。
- `/api/v1/alerts` → `{"alerts":[]}`；`max by (job) (up{job="family-tree"})` 为 1，不再触发宕机告警。
- 指标覆盖：`up{job="family-tree"}` 两实例序列齐全；`/api/v1/label/__name__/values` 含会话写锁四项 `ft_session_write_lock_{keys,conflicts_total,max_ttl_seconds,retained_total}`；`ft_session_write_lock_keys` 查询带 `slot="blue", instance="127.0.0.1:8091"` 且有值。
- Grafana：`/login` 200；数据源 health 返回 `{"status":"OK","message":"Successfully queried the Prometheus API."}`；面板 `uid=family-tree-overview`（`Family Tree 监控面板`）已随 provider 预配可见。
- 应用侧鉴权（切流前在 8091 就地验证）：`Authorization: Bearer <token>` 200（响应 27,324 字节、含 14 条 `http_server_requests_seconds` 与 `ft_session_write_lock_keys=4`）；匿名 403；错 Token 403。
- 业务面无回归：nginx `nginx -t` 通过、六处上游全指 8091（`c8091=6 c8092=0`），绿槽缩 0 后 `ft-sentinel.sh` rc=0，公网只读冒烟 `portal=200 / login=200 / config=200`。
- 资源：`free -m` available 1,935MB（与栈启动前 1,934–1,963MB 同档）；`docker stats` `family-tree-prometheus 22.7MiB / 384MiB`；数据盘可用 33G。
- 备份：`/etc/nginx/conf.d/family-tree.conf.bak-pre-metrics-20261201`（切流前原件，即 19:08 那份六处指 8092 的配置，回滚可 `cp` 回 + reload）；`/opt/family-tree/k8s/green.env.bak-pre-metrics-20261201`（Token 注入前 env 原件）。

### 遗留事项

- Token 一旦轮换，需同步三处（secret、`/opt/family-tree/monitoring/scrape-token`、`app-env.keys.txt` 清单）并重启在任槽（`envFrom` 不热更）——已写入 SOP §15.2。
- 告警目前只落 Prometheus，未接外发通道（无 Alertmanager、无短信/webhook）；firing 只能靠人看面板，属已知取舍。
- v100/v101 台账里「Grafana 面板暂为空图」「四项指标尚未被抓取」两条欠账随本次关闭。

## 运维变更 2026-12-01（中）— 清理被取代的 `family-tree:v100-local` 镜像（#525）

| 项目 | 内容 |
|---|---|
| 执行时刻 | 2026-12-01 20:43:58 CST / 12:43:58 UTC 完成 jar 归档，随后删除镜像 |
| 授权 | 用户点名授权（指令「开始 515 525」），属清理生产资源、非常规发版 |
| 取证 | 删除前核对 `v100-local` 引用面：无任何 k8s 清单/Deployment、compose `.env`、脚本引用该 tag；缺 405 修复且已被 v100b/v101/v102 三代取代 |
| 归档 | `/opt/family-tree/backup/jars-pre-prune-20261201/v100.jar`；140,526,697 字节；SHA256 `1007fb89271dd4b5d0607cbfb0e6ff74621d9d128da84992c4888c9b8403c95b` |
| 删除动作 | `docker rmi family-tree:v100-local`；`k3s ctr -n k8s.io images rm docker.io/library/family-tree:v100-local`（删除后 containerd 侧计数 `AFTER=0`） |
| 删除前复验 | 当时在任绿槽 `family-tree-app-green` 1/1 Running、`app8092=200`、`nginx=200`、`ft-sentinel.sh` rc=0、数据盘可用 33G——确认删除不影响在线服务 |
| 影响 | 回滚链不含 v100：要回该版只能按 §4c 用归档 jar 从 `app-base` 重建镜像 |
| 遗留事项 | 更早的 `v99-local` 及 `v98/v97/…/v88/v85/v86/v81-local` 仍保留（前者是历史版本，后者仅因 Exited 容器 `family-tree-app` 的父镜像而挂着），未纳入本次授权范围 |

## v102 — 只读请求不再占用会话写闸门，写锁冲突改为自动排队重试

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-12-01 19:08:45 CST / 2026-12-01 11:08:45 UTC |
| 发布内容 | ① `GET /api/auth/me` 从写闸门的 GET 例外里摘出后不再抢锁：门户/族谱页的高频只读请求不会再同期把用户的编辑挡成「另一请求处理中，请稍后重试」；② `/me` 改为只在会话家族缺失或已失效时纠偏，不再无条件按账号当前家族覆写会话，并发「切换家族」的结果不会被随后的只读请求踩回旧家族；③ 前端撞到写锁时按 `X-Session-Lock-Remaining` 排队自动重发一次（等待 ≤2s 才重试），确有长操作时提示「约 N 秒后再试」而不是静默失败；④ 新增会话写锁四项指标、三条告警与 Grafana 面板；⑤ 回归电池新增真实登录态的「写后无残留锁」断言，并加入可自给自足、空库可反复跑的 `rg_gate.py`。写锁租约仍为 30 分钟未改；静态资源版本号 bump 至 `?v=20261201a` |
| 代码版本 | `ac7ea88bb398dcd40fe9fcfed1fb4c5cb3736560`（`v102：会话写闸门只读放行收紧并补齐 409 排队重试与锁泄漏监控`）；相对 v101 `bbc5f20`（+文档 `d868ed4`）共 27 个文件、+1057/−64 |
| 发布镜像 | `family-tree:v102-local`；镜像 ID `sha256:18071605e817ae9e77d1c0718d5d62e37591acaffc219b685c6e35ee815bc735`；332MB；`FROM family-tree:app-base` + `COPY app.jar`，层数 2 |
| jar 校验 | SHA256 `ea53c78af473f384ef0baf99a761b65935c079fbea530109dafb352e7c9b137c`；140,533,299 字节；本地 target、实例 `/root/ft-build/app.jar`、镜像内 `/app/app.jar` 三处一致（镜像内摘要用 `docker create` + `docker cp` 抽出后 `sha256sum`，distroless 基座内无 `sha256sum` 不可直跑） |
| containerd 清单 | `sha256:13eb32046a11aa473d28c36b54dd36a247375a18682434e54bd7d6d2b42aeefd`（318.5 MiB） |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261201_190313.sql.gz`；78,655 字节；SHA256 `4a6badde246b7fb4f184e99036761be4d94f5065e1a16e1f2bc6c2070c77b633`；35 个 `CREATE TABLE`；切流前另存 nginx 原件（见下） |
| 数据库变更 | 无。Flyway 顶版仍为 47（发版后读数 `max(installed_rank)=47`），表数仍为 35；无新迁移故允许蓝绿重叠 |
| 部署槽位 | 绿槽 `127.0.0.1:8092` 旁路拉起后再切流；manifest apply→`rollout status` 91s 成功，Pod `family-tree-app-green-7cbf545959-tddxm` 1/1 Running；nginx 六处上游由 8091 改为 8092（旧引用 0、新引用 6），`nginx -t` 通过、reload rc=0 |
| 在任版本 | `family-tree-app-green`：`v102-local`，replicas=1、Ready=1/1、`/actuator/health` 200 |
| 回滚锚 | 蓝槽 `family-tree-app-blue`：`v101-local`，replicas=0，containerd 镜像保留；切流前实例清单 `/opt/family-tree/k8s/deployment-green.yaml.bak.pre-v102-…`、nginx 原件 `/etc/nginx/conf.d/family-tree.conf.bak.pre-v102-20261201_190843` |
| 清单校验 | 仓库与实例的 `deployment-green.yaml` 逐字一致，SHA256 `d5890676a3be8f4ca64e446c63ebec95d74482999671a441fcb8eb1f683ff516`（`image: …:v102-local`）；`deploy/ecs/k8s/deployment-blue.yaml` 仍 pin `v101-local` 与实例休眠槽一致；旁路验收脚本 `deploy/ecs/ops/ft-sidecar-accept.sh` SHA256 `0ca26693c46ff86d55d5dc53151a6883a30b6df57a6dc1f27983c3cad1b7ed67`（本版新增匿名写不进闸门的断言与 `?v=20261201a` 断言） |

### 发布内容明细

- **闸门只读放行**：`SessionWriteGateFilter` 删掉 `AUTH_ME_PATH` 例外，放行条件回到 `GET|HEAD|OPTIONS`；冲突响应新增 `X-Session-Lock-Remaining` 头，供前端区分「马上就好」与「确有长操作在跑」。
- **`/me` 会话纠偏**：新增 `FamilyApplicationService.resolveFamilyForSession()`——会话家族仍在 `family_member` 册且家族记录存在时沿用，仅在缺失/失效时回退 `account.current_family_id`；`AuthController.me()` 据此判定是否写会话属性。正常只读请求不动会话，Spring Session 也不会回写，因此不再需要与写请求互斥。
- **前端排队重试**：`core.js` 新增 `FT.retryAfterLock` / `FT.lockQueueMessage`（`LOCK_RETRY_MAX_WAIT = 2000ms`、`LOCK_RETRY_PAD = 200ms`，只重发一次）；`api.js` 把 `fetch` 收口为 `request()` + `gateRetry()`，普通 JSON 写与文件上传共用同一条重试路径。
- **可观测性**：新增 `SessionWriteLockMetrics`（闸门与释放过滤器共用同一实例，锁统计按 SCAN 缓存），导出 `ft_session_write_lock_conflicts_total` / `_retained_total` / `_keys` / `_max_ttl_seconds`；`family-tree-alerts.yml` 加三条告警（留存数偏高、剩余租约持续逼近上限判为泄漏、冲突率偏高），Grafana 面板加对应四块图。
- **回归电池**：`ft_reg_common.rg_session_gate()` 在真实登录态下逐段断言「写落定后 `session:write:*` 无残留」（含 `/me` 两次不带锁头、单次写、5 路并发写经排队全部落定并记 `lock_hits`、切家族、`PUT /api/auth/my-node`、匿名 `POST /api/auth/login` 不进闸门）；新增 `rg_gate.py` 自带数据前置（自注册→建族带始祖），空库可反复跑、不导入 PII。

### 验收结果

- 全量测试：`./mvnw clean package` 五模块 **922** 用例（common 19 / domain 122 / infrastructure 43 / application 524 / web 214），0 失败、0 错误。
- 专项单测：`SessionWriteGateFilterTest` 覆盖只读方法放行、`/me` 不再占锁、409 头透出与锁释放；`FamilyApplicationServiceMultiFamilyTest` 覆盖「会话家族在册时不被账号当前家族踩回」；`WebMvcConfigTest` 覆盖新过滤器注册顺序与指标 Bean。
- 旁路验收（切流前，8092）：`sh /opt/family-tree/ft-sidecar-accept.sh 8092` 输出 `FT_SIDECAR_ACCEPTANCE_OK port=8092`、rc=0，含本版新增断言 `ungated-anonymous-write`（匿名写不进闸门 → 业务码 400 而非 409）、`GET /api/auth/my-node` 405、`PUT /api/auth/my-node` 403、`/actuator/prometheus` 403、假凭据登录 400、`?v=20261201a` 串与仓库一致。
- 空库电池实证（本地 scratch，严禁打生产）：`rg_gate.py` 对 `family-tree:v102-rg` 得 20 项 PASS 20 / FAIL 0 / SKIP 0，`lock_hits=10` 即 5 路并发写确有撞锁且全部经排队落定；同一份断言在桩服务上反向注入残留锁键得到 12 项 FAIL，证明直读断言不是空断言。
- 切流后入口复验：`/` 200、`/api/auth/config` 200、`/login.html` 200、公网 `http://8.153.176.50/portal.html` 200；`ft-sentinel.sh` 输出 `mode=k3s base=http://127.0.0.1:8092`、mysql/redis/health/login 四项 OK、rc=0（蓝槽缩 0 后复跑仍 rc=0）。
- **切流后残留写锁扫描（固定动作）**：`session:write:*` 键数 **0**；切流后 7 条 nginx 请求中 **HTTP 409 = 0**。
- 日志：`family-tree-error.log` 仍为 **11,567 行**（切流前后零新增），12-01（UTC）切片内 ` ERROR ` 计数 0；`family-tree.log` 中 `http-nio-8092` 44 行，确认新流量落绿槽。
- 生产业务读数（切流后只读查询）：`family 19 / account 204 / family_node 246 / family_member 211 / family_user_node 215 / family_relation 236 / family_node_link 30 / operation_log 1651`（v101 基线 1644，差值属正常用户活动），表数 35、Flyway 顶版 47。
- 资源：`/dev/vda3` 已用 48%、可用约 20G；内存 available 1,987MB；`kubectl -n prod get deploy` 绿 1/1 `v102-local`、蓝 0/0 `v101-local`。

### 遗留事项

- 四项新指标与三条告警只经单测和 `/actuator/prometheus` 匿名 403 语义验证，尚未被 Prometheus 抓取（#515 需点名授权后才上线），Grafana 面板暂为空图。**〔已闭环：见上文「运维变更 2026-12-01（下）」，抓取与面板已上线验收；抓取告警规则同时修正了 `min→max` 误报〕**
- 三只种子库电池（r3/r4/r6）未在 v102 复跑：本轮为避免把含 PII 的生产备份导入临时栈，RG 段改由 `rg_gate.py` 在空库 scratch 复验，r4 末段共用同一实现；`v100-local` 镜像清理仍待点名授权（#525）。**〔清理已闭环：见上文「运维变更 2026-12-01（中）」；种子库电池复跑仍属未做项〕**
- 切流窗口内无真实用户登录，跨槽「不掉线」仍由共享 Redis 会话 + 流量确落 8092 间接证明；后续以只读方式跟看 `session:write:*` 是否只随真实写请求短暂出现。

---

## v101 — 修复会话写锁泄漏导致用户持续看到「另一请求处理中，请稍后重试」

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-12-01 08:01:38 CST / 2026-12-01 00:01:38 UTC |
| 发布内容 | P0 热修：v100 引入的会话写闸门在每个已登录写请求后把 `session:write:<会话>` 键占满 30 分钟租约，用户在门户/族谱页持续收到「另一请求处理中，请稍后重试」且无法二次编辑。本版只改锁释放判定，使写请求结束后锁立即释放；登录换会话与登出场景仍按设计保留旧锁到租约到期，功能与错误语义无其它变化，静态资源版本号沿用 `api.js?v=20261130a` 未变 |
| 代码版本 | `bbc5f206c263bcf4cf3e48026dc6cc5fec81ac54`（`修复会话写锁在 Spring Session 包装外被判为换会话而泄漏`）；登记提交为其后的文档提交；相对 v100 `2e8d8ec` 共 5 个文件、+95/−14 |
| 发布镜像 | `family-tree:v101-local`；镜像 ID `sha256:f64524961c169afb417201590e7403a8efef9e6b80b5f70e2a2a6938e22f53e7`；`FROM family-tree:app-base`，层数 2（基座 192MB + `COPY app.jar` 141MB） |
| jar 校验 | SHA256 `e2a879bfb851c0ae8a4bcdee15efd4a0b7b4538a5afe735a299ecb40fd4b4c18`；140,526,981 字节；本地 target、实例 `/root/ft-build/app.jar`、镜像内 `/app/app.jar` 三处一致 |
| containerd 清单 | `sha256:bdce400138803027a5920702a60580c6a9ab0365768085923e83c1f894fea85a`（318.5 MiB） |
| 数据库备份 | `/opt/family-tree/backup/pre-v101_20261201_075806.sql.gz`；78,567 字节；SHA256 `ee2dc588a361a2f9775ddc8870a79a690c83bee0f3766618b1de7b0af3499697`；`GZ_OK`、35 个 `CREATE TABLE`；切流前另存 nginx 原件（见下） |
| 数据库变更 | 无。Flyway 顶版仍为 47，V45 `1232538567`、V46 `1766355062`、V47 `-2105906110` 与 v100 读数一致且 `success=1`；表数仍为 35 |
| 部署槽位 | 蓝槽 `127.0.0.1:8091` 旁路拉起后再切流；Pod `family-tree-app-blue-56c78f9d58-clx8t` 1/1 Running（Pod IP `172.21.169.176`）；nginx 六处上游由 8092 改为 8091（旧引用 0、新引用 6），`nginx -t` 通过、reload rc=0 |
| 在任版本 | `family-tree-app-blue`：`v101-local`，replicas=1、Ready=1/1、`/actuator/health` 200 |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v100b-local`，replicas=0，containerd 镜像保留；切流前实例清单 `/opt/family-tree/k8s/deployment-blue.yaml.bak.pre-v101-…`、nginx 原件 `/etc/nginx/conf.d/family-tree.conf.bak.pre-v101-20261201_080138` |
| 清单校验 | 仓库 `deploy/ecs/k8s/deployment-blue.yaml` SHA256 `515c358b5697b3280f13d82ddddc3ebfd7c913b4d9cdac54f45c695af6c7cf57`（`image: …:v101-local`）；`deploy/ecs/k8s/deployment-green.yaml` 仍 pin `v100b-local` 与实例休眠槽一致；旁路验收脚本 `deploy/ecs/ops/ft-sidecar-accept.sh` SHA256 `278ff8918bfdfcfbd03e8a80af7e566f3823f2d4bd9e811af46ca1944797d19f`（仅按 §10 规则把探针用户名改为 `__v101_sidecar_missing__`，`?v=` 断言保持 `20261130a`，因本版静态资源未变） |

### 发布内容明细

- **根因**：`SessionWriteReleaseFilter` 注册为 `SessionRepositoryFilter.DEFAULT_ORDER - 10`，位于 Spring Session 之外；而 Spring Session 4.0.5 只在 `SessionRepositoryFilter` 包装后的请求上暴露会话存储。释放逻辑在原始请求上调用 `request.getSession(false)` 恒得 `null`，命中「会话失效或换会话则保留锁到租约到期」的早退分支，于是每个正常写请求都把锁留满 `WRITE_LEASE = 30min`。
- **修复**：闸门在成功加锁时把当时那个已被包装的请求写入 `LOCK_REQUEST_ATTRIBUTE`，`releaseLock` 用它执行会话一致性判定；属性在释放后统一 `removeAttribute`，不跨请求残留。`SessionWriteGateFilter.java:1-`（+10/−1）。
- **被否方案**：① 把释放过滤器移到 `SessionRepositoryFilter` 之内——会在会话写回之前放锁，与 CSRF token、`SESSION_FAMILY_ID` 的更新产生竞态；② 直接调小 `WRITE_LEASE`——会同时削弱登出「毒丸」把旧会话锁留到到期的设计意图。
- **专项单测**：`SessionWriteGateFilterTest` 新增两条走真实 `SessionRepositoryFilter` + `MapSessionRepository` 的链路用例（正常写释放锁、登出销毁会话后保留锁）；会话 Cookie 由同一条链路签发并按 Spring Session 的 base64 口径回放，避免手写明文 `SESSION=` 被判定为匿名。
- **反向证明**：临时还原修复后重跑该测试类得 `Tests run: 12, Failures: 1`，失败正是 `releasesLockThroughRealSessionRepositoryFilterChain` 断言的 `stringRedisTemplate.execute(...)` 未被调用——与线上泄漏签名一致；随后恢复修复，12/12 通过。

### 验收结果

- 全量测试：离线 `./mvnw -o clean verify` BUILD SUCCESS，五模块 **912** 用例（common 19 / domain 122 / infrastructure 43 / application 521 / web 207，web 含 5 条 `MysqlPersistenceIntegrationTest` 默认跳过），0 失败、0 错误；`SessionWriteGateFilterTest` 12/12。
- 线上缺陷实证（切流前，只读）：07:57:59 CST Redis 存在 `session:write:85e43674-…`（会话标识已截断）且 TTL 仅余 95s；`/var/log/nginx/access.log` 显示 07:29:38–07:29:52 CST 同一真实用户（移动端浏览器，referer `portal.html`）连续 **8 次 HTTP 409**，路径为 `PUT /api/family/switch/1|39|40` 与 `GET /api/auth/me`——与用户截图横幅完全对应。
- 旁路验收（切流前，8091）：`sh /opt/family-tree/ft-sidecar-accept.sh 8091` 输出 `FT_SIDECAR_ACCEPTANCE_OK port=8091`、rc=0，18 项全 OK。
- 日志：切流前基线 `/opt/family-tree/logs/family-tree-error.log` 11,567 行，切流复验仍为 **11,567 行（新增 0 条 ERROR）**。
- 流量落槽：`/opt/family-tree/logs/family-tree.log` 末 400 条线程命中为 **45 × `http-nio-8091`、0 × `http-nio-8092`**；`k3s kubectl -n prod get deploy` 蓝 1/1 `v101-local`、绿 0/0 `v100b-local`。
- 切流后入口复验（`Host: msjzp.xyz` 走 :80）：`/` 200、`/home` 200、`/login.html` 200、`/api/auth/config` 200、`/api/menu/current` 401、`/actuator/prometheus` 403；开发机公网同口径 200/200/401/403，`/index.html` 仍引用 `api.js?v=20261130a`。
- 切流后写锁观测（nginx + Redis 只读）：08:01 之后 11 条请求，**HTTP 409 = 0**；`session:write:*` 键数 0（含切流前泄漏键已到期），`spring:session:sessions:*` 0（窗口内无真实登录，故会话连续性只能间接判，见遗留事项）。
- 哨兵：`ft-sentinel.sh` 输出 `mode=k3s base=http://127.0.0.1:8091`、4 项 OK、rc=0。
- 资源：`/dev/vda3` 已用 48%、可用约 20G；内存 available 1,962MB。
- 生产业务读数（切流后只读查询）：`family 19 / account 204 / family_node 246 / family_member 211 / family_user_node 215 / family_relation 236 / family_node_link 30 / operation_log 1644`（v100 基线 1640，差值属正常用户活动），表数 35。

### 遗留事项

- 切流窗口内无真实用户登录，跨槽「不掉线」仍只能由共享 Redis + 流量确落 8091 间接证明；已登录写链路的端到端实证由 `SessionWriteGateFilterTest` 的真实过滤器链用例承担，未向生产发起认证写请求（遵守「不得把回归测试打到生产」）。后续以只读方式跟看 `session:write:*` 是否只随真实写请求短暂出现、到期前即消失。
- `msjzp.xyz` 443 仍未完成 ICP 备案（任务 #365），公网验证仍走 IP:80 与实例内 `Host` 头等价口径。
- `FamilyStatusInterceptor` 在部分 GET 上清除过期 `SESSION_FAMILY_ID`、以及除 `/api/auth/me` 外普通 GET 不持会话写锁，属 v100 已登记的残余（任务 #51），本版未改窗口。
- 废弃镜像 `family-tree:v100-local`（缺 405 修复）与转入休眠锚后不再服务的旧镜像仍留实例，清理需另行授权（任务 #525）。
- 任务 #526（真实账号登录态写链路回归）保持挂起：需在 scratch/隔离环境用真实账号跑绑定节点、标记为我、并发编辑，不在生产执行。

---

## v100 — 成员鉴权 P0 收口、并发与关系唯一约束、HTTP 错误语义统一

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-30 22:04:38 CST / 2026-11-30 14:04:38 UTC |
| 发布内容 | 修复被移除成员仍可绑定节点的越权链路：`/api/auth/my-node` 位于 `/api/auth` 豁免前缀，改在应用层强制校验 `(familyId, userId)` 仍是 `family_member` 实时成员，绑定时不再触发对非本家族节点的自动账号回收；「标记为我」改为跨账号排他，节点已被他人标记时不可再标记；`family_node`/`family_relation` 加乐观锁版本列，账号绑定与关系边补唯一约束（V45–V47）；加固 CSRF 校验、登出与在途请求竞态、短信验证码一次性消费；统一 HTTP 错误语义（403/404/405/409/429/400/500 与 `Result` 包体并存）；Prometheus 指标端点改由平台管理员切面保护，匿名不再可达 |
| 代码版本 | `2e8d8ecce6fbfdbbeaeaf82efb79acc95b4c8304`（`补 405 语义并按修复重打绿槽镜像`）+ `c4c1a338bf98b01f5c858adca8f8302f0cc824ee`（`加固成员鉴权、并发控制与发布验证`）；相对 v99 `c82561d` 共 135 个文件、+5,412/−566 |
| 发布镜像 | `family-tree:v100b-local`；镜像 ID `sha256:42430194b930db749d5e15f3627f9125ba3f91f01a7e66bb9396dacc216dcf3a`；332,269,613 字节；`FROM family-tree:app-base`，层数 2 |
| jar 校验 | SHA256 `949fc3ac725ba941343160684ce87f70e2bab2889a168bd9ba473940f4ab266e`；140,526,856 字节；本地 target、实例 `/root/ft-build/app.jar`、镜像内 `/app/app.jar` 三处一致；H2/MySQL 的 V45–V47 均已打入 jar |
| containerd 清单 | `sha256:0e0ecc9fa9f216077a31edf1980394d50f0ef6f93de1ba142b0d912f9e028db2`（318.5 MiB） |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261130_195736.sql.gz`；78,029 字节；SHA256 `ab9d65543c586d509cdcc71165f6d2b033d661d47d43b5a0ba6c978c0e9665ee`；切流前另存 nginx 原件（见下） |
| 数据库变更 | V45 checksum `1232538567`、V46 `1766355062`、V47 `-2105906110` 均 `success=1`；已应用的 V44 `-148763501`、V43 `1436372546` checksum 未变，失败迁移 0；表数仍为 35；`uk_*` 唯一约束 16 个，新增 `uk_user_node_family_node`、`uk_user_node_family_user`、`uk_relation_family_directed`、`uk_relation_family_spouse` |
| 部署槽位 | 绿槽 `127.0.0.1:8092` 旁路拉起后再切流；Pod `family-tree-app-green-c445d7d7f-rhv6h` 1/1 Running（Pod IP `172.21.169.176`）；nginx 六处上游由 8091 改为 8092（旧引用 0、新引用 6），`nginx -t` 通过、reload rc=0；切流 `14:04:37Z` 开始、**`14:04:38Z` 完成**，用户可见中断 0 次 |
| 在任版本 | `family-tree-app-green`：`v100b-local`，replicas=1、Ready=1/1 |
| 回滚锚 | 蓝槽 `family-tree-app-blue`：`v99-local`，replicas=0，docker `202916f24ea8` 与 containerd 清单均保留；切流前 nginx 原件 `/etc/nginx/conf.d/family-tree.conf.bak.pre-v100-20261130_220412` |
| 清单校验 | 仓库 `deploy/ecs/k8s/deployment-green.yaml` SHA256 `270afc467b39802dcc30b9f1bf8389dd35da3f7ad6f4b26504fe27ab63eb819f`（`image: …:v100b-local`）；旁路验收脚本入库为 `deploy/ecs/ops/ft-sidecar-accept.sh` SHA256 `f5a2697804aa96f6bf4061b32912b6eb770ebbc74e1c8dc37792950d86273f03` |

### 发布内容明细

- **成员鉴权收口**：`FamilyUserNodeApplicationService` 在绑定/解绑路径先查 `family_member` 实时关系，非成员直接抛业务异常；不再依赖 `FamilyStatusInterceptor` 对 `/api/auth/**` 的豁免前缀，会话中残留的 `familyId` 不再构成授权凭证。回归用例覆盖「成员被移除后既不能绑定节点，也不能触发该节点原有自动账号回收」。
- **标记为我排他**：`family_user_node` 以 `uk_user_node_family_node` 保证同家族同节点唯一、`uk_user_node_family_user` 保证一人一绑定；节点已被其它账号标记时，后端拒绝二次标记并返回可读冲突。
- **并发与一致性**：V46 为 `family_node`/`family_relation` 增加 `version` 列并接入 MyBatis-Plus 乐观锁；V45 迁移既有 `sys_user.node_id` 绑定并按新唯一键去重；V47 用 `(family_id, 有向父子)` 唯一键与生成列 `spouse_node_min/max` 实现配偶边无序唯一。
- **HTTP 语义统一**：`GlobalExceptionHandler` 按异常类型映射状态码——`AccessDeniedException`→403、`ConflictException`/`DuplicateKeyException`→409、`ResourceNotFoundException`→404、`NoResourceFoundException`→404（debug）、`HttpRequestMethodNotSupportedException`→405（debug）、通用 `BusinessException`→400、兜底 `Exception`→500（ERROR）；响应体仍为 `Result`（`code`/`message`），前端 `api.js` 与 `login.js` 按包体判定，用户可见文案不变。
- **指标端点保护**：新增 `PrometheusController` 代理 Micrometer 抓取，因原生 Actuator 路径不进 MVC 切面；`/actuator/prometheus` 由 `@RequireSystemAdmin(allowMetricsToken = true)` 守护，匿名返回 403 `未登录`，抓取端可用 ≥32 位独立 Bearer Token 常量时间比对。
- **旁路验收脚本**：`deploy/ecs/ops/ft-sidecar-accept.sh` 固化 18 项断言（health/auth config/静态页与 `?v=` 资产/匿名 401/405/403/登录失败语义/指标不泄露），从本次临时脚本转正入库，后续发版直接复用。
- 缓存版本同步为 `api.js?v=20261130a`。

### 验收结果

- 全量测试：`./mvnw -B clean verify` 五模块 surefire 汇总 **910** 用例（common 19 / domain 122 / infrastructure 43 / application 521 / web 205），0 失败、0 错误；web 模块 5 条 `MysqlPersistenceIntegrationTest` 在默认 profile 跳过，随后在本地 Docker MySQL 上单跑 **5/5 通过**，未把回归打到生产。JaCoCo 门禁达标：application 0.7574、domain 0.4406、infrastructure 0.1167、common 0.0612。
- 旁路验收（切流前，8092）：`sh ft-sidecar-accept.sh 8092` 输出 `FT_SIDECAR_ACCEPTANCE_OK port=8092`、rc=0，18 项全 OK，含 `GET /api/auth/my-node 405`、`PUT /api/auth/my-node 403`、`/api/menu/current`+`/api/notification/list 401`、`/actuator/prometheus 403`。
- 两处断言纠偏：首轮 `/actuator/prometheus` 期望 401、实际 403——v100 走切面抛 `AccessDeniedException`，为正确行为；v99 该路径无 Controller，落到静态资源分支返回 HTTP 200 包裹 `code:500`（响应体 55 字节，不含指标），并在错误日志留下 52 条 `NoResourceFoundException` 堆栈。据此把断言改为 403 + `"code":403` + 显式「不得出现 `jvm_memory_used_bytes`」防泄露守卫。
- 关键修复来源：首轮绿槽旁路 `GET /api/auth/my-node` 返回 500，根因是缺少 405 映射（扫描器与方法误用反复命中并打 ERROR 堆栈），补 `handleMethodNotSupported` 后重打 `v100b-local`，因此 `v100-local` 未上线。
- 日志：切流前基线 `/opt/family-tree/logs/family-tree-error.log` 11,411 行，验收窗口后 11,567 行且**窗口内新增 0 条 ERROR**；该窗口内 `http-nio-8092` 线程 0 条（仅有的两条 8092 ERROR 属已废弃的 `v100-local`）。
- 哨兵：`mode=k3s base=http://127.0.0.1:8092`，MySQL `127.0.0.1:3308`、Redis `127.0.0.1:6381`、`health 8092=200`、假凭据登录 0 秒返回 HTTP 400，`sentinel rc=0`。
- 实例内 nginx：80 与「`-H Host: msjzp.xyz` 的 443」均为 `/` 200、`/home` 200、`/login.html` 200、`/api/auth/config` 200、`/api/menu/current` 401、`/api/notification/list` 401、`/actuator/prometheus` 403。
- 公网：从开发机访问 `http://8.153.176.50`，`/` 200、`/api/auth/config` 200、`/api/menu/current` 401、`/actuator/prometheus` 403（nginx 错误页），`GET /api/auth/my-node` 返回 **405 + `{"code":405,"data":null,"message":"请求方法不被支持"}`**——只有 v100 才有的语义，证明流量已落到绿槽；`/index.html` 实际引用 `api.js?v=20261130a`。
- 生产业务读数（切流后只读查询）：`family 19 / account 204 / family_node 246 / family_member 211 / family_node_link 30 / family_user_node 215 / family_relation 236`，表数 35；`notification 121 / operation_log 1640 / menu 22 / role 5 / role_menu 64 / platform_setting 5` 与 v99 基线一致。
- 资源：`/dev/vda3` 40G、已用 18G、可用 20G（48%）；内存总量 3,563MB、available 2,023MB。

### 遗留事项

- `msjzp.xyz` 443 仍未完成 ICP 备案（任务 #365），大陆网络侧 HTTPS 握手被重置；本次公网验证走 IP:80，实例内 HTTPS 用 `Host` 头复核为等价口径。
- 切流基线时 Redis 活跃会话为 0，跨槽「不掉线」只能由共享 Redis + 只有 v100 才返回的 405/403 经 nginx 命中间接证明，未做真实登录会话端到端连续性实测。
- 未使用真实生产账号执行已登录写操作（绑定节点、标记为我、并发编辑）回归；相关链路由单元/集成测试与旁路只读验收覆盖。
- `FamilyStatusInterceptor` 仍可能在部分 GET 上清除过期 `SESSION_FAMILY_ID`，且除 `/api/auth/me` 外的普通 GET 不持会话写锁；本批只收口了授权判定，未改窗口，属已知残余。
- Prometheus/Grafana 服务端尚未部署，本批只交付受保护抓取端点与面板模板。
- V45–V47 在切流前已作用于共享库（当时 v99 蓝槽仍在任），因其仅新增列与唯一约束、不改变 v99 读写语义。
- 废弃镜像 `family-tree:v100-local`（docker `40e2a52e3ebd`、containerd `a869a23b3e74`）仍留在实例，清理需另行授权。
- 实例 `/opt/family-tree/k8s/deployment-green.yaml` 此前仍 pin `v97-local`，本次随文档同步为 `v100b-local`，避免误 apply 旧清单把绿槽降版。

---

## v99 — 菜单置顶并移除添加始祖

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-29 20:09:57 CST / 2026-11-29 12:09:57 UTC |
| 发布内容 | 族谱菜单顺序改为「首页 → 我的家族 → 切换家族」开头，其余菜单按新顺序下发；从代码能力目录、前端动作、菜单表和角色菜单表中移除「添加始祖」，保留按父/子/配偶关系新增成员的通用节点表单 |
| 代码版本 | `cc46ffa8e82ce55e13a3d8f1c9f766b4dcd75ef0`（`调整菜单顺序并移除添加始祖入口`） |
| 发布镜像 | `family-tree:v99-local`；镜像 ID `sha256:202916f24ea82445216f56f765b5c86d3dfa096945ea3d2560849ed944310c3a`；329,815,990 字节；`FROM family-tree:app-base`，层数 2，Config 与基座一致 |
| jar 校验 | SHA256 `8881ebfafc337c6f12a2ecf336feb06328b48141559d4959ab08068778be87f3`；138,073,233 字节；本地 target、实例 `/root/ft-build/app.jar`、镜像内 `/app/app.jar` 三处一致；H2/MySQL V44 均已打入 jar |
| containerd 清单 | `sha256:1b36af92fde8c78d45960a186488979271b0c1fb5930e24639dad2b7b591d79d`（316.1 MiB） |
| 数据库备份 | `/opt/family-tree/backup/pre-v99_20261129_193518.sql.gz`；77,922 字节；SHA256 `a540495eea65b4c871b73377c822b500ff5dab89dc2a8424ce24ed2a6d63b7b0`；`gzip -t` 通过，`CREATE TABLE` 计数 35；未执行旧备份清理 |
| 数据库变更 | V44 正常应用，`success=1`、checksum `-148763501`；已应用的 V43 checksum 仍为 `1436372546`，失败迁移 0。删除 `ADD_ROOT` 的 1 条菜单与 2 条授权后为 22 菜单、5 角色、64 默认授权；35 张表与业务读数不变 |
| 部署槽位 | 蓝槽 `127.0.0.1:8091` 同槽 `Recreate`；20:08:19 CST 开始，20:09:57 CST Ready，实际停机 **98 秒**；Pod `family-tree-app-blue-65cfd85574-5vwrm`。旧清单备份 `/opt/family-tree/k8s/deployment-blue.yaml.bak.pre-v99-20261129_195548` |
| 在任版本 | `family-tree-app-blue`：`v99-local`，replicas=1、Ready=1/1；nginx 六处上游保持 8091，未改配置、未 reload |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v97-local`，replicas=0，docker `14e7cb12bed7` 与 containerd `sha256:52c0aff030481552b517ff8ea36ca8c2becb1a47cf6636ee9cd388e12ad0c944` 均保留；同槽前一版 `v98-local` 的 docker/containerd 镜像亦保留。V44 会删除配置数据，纯换镜像不能恢复 `ADD_ROOT` 与 23/66 旧读数，完整功能回滚需另行授权恢复发布前备份 |
| 蓝槽清单校验 | 仓库与实例 `/opt/family-tree/k8s/deployment-blue.yaml` 的 SHA256 均为 `1eb2a8bc6e28b2624074c6811661037ffdd0ee7931464c6bc780a159bfd779a7` |

### 发布内容明细

- 菜单目录顺序为 `HOME / FAMILY_PORTAL / FAMILY_SWITCH / TIMELINE / RELATION_PATH / MESSAGE / ALBUM / BIRTHDAY / DEATH_ANNIVERSARY / ANNIVERSARY / EVENT / FORUM / CHAT / GENERATION / FAMILY / INVITE / EXPORT_PDF / GEDCOM_EXPORT / GEDCOM_IMPORT / OPERATION_LOG / PROFILE / ADMIN`。
- V44 先清理 `role_menu.menu_key='ADD_ROOT'`，再删除 `menu.menu_key='ADD_ROOT'`，最后按新目录顺序重排剩余菜单并刷新 `update_time`；H2 与 MySQL 调整 SQL 正文一致。
- 删除 `MenuKeyEnum.ADD_ROOT`、成员默认授权排除项及 `menu.js` 的专用动作/图标；空树提示改为联系家族管理员完善成员，不再引导不存在的入口。
- 桌面顶栏、More、移动抽屉与底部候选仍由同一后端有序数组驱动，`BOTTOM_COUNT=3` 和接口失败关闭策略不变；通用新增节点弹窗仍承担父、子、配偶等关系录入。
- 缓存版本同步：`core.js?v=20261129c`、`render.js?v=20261129b`、`menu.js?v=20261129c`；`index/admin/portal/family-setup` 四页的 `core.js` 引用已同步。

### 验收结果

- 全量测试：`./mvnw -B clean package` 五模块 surefire 汇总 **792** 用例（common 19 / domain 121 / infrastructure 39 / application 473 / web 140），0 失败、0 错误、0 跳过。
- 本地 H2/浏览器验证：22 菜单与 64 授权、`ADD_ROOT` 双表清零、前三项顺序、H2/MySQL V44 一致性、桌面溢出、移动抽屉、底部候选、事件委托、刷新和接口失败关闭均通过，未触碰生产。
- 发布前基线：蓝槽 `v98-local`、绿槽 `v97-local` replicas=0；Flyway V43 success=1；23 菜单/5 角色/66 授权，`ADD_ROOT` 为 1 菜单/2 授权；35 表，family/account/node/member/link = `19/204/246/211/30`。
- 发布后数据库：Flyway V44 success=1、checksum `-148763501`，V43 checksum 未变；22 菜单/5 角色/64 授权（FAMILY_ADMIN 21 / FAMILY_GUEST 3 / FAMILY_MEMBER 18 / FAMILY_OWNER 21 / PLATFORM_ADMIN 1），`ADD_ROOT` 菜单/授权 = `0/0`；35 表及业务读数 `19/204/246/211/30` 与基线一致。
- 入口与资产：`health_8091=200`、`nginx_80=200`，公网根、登录页、`menu.js` 均 200；匿名 `/api/menu/current=401`；auth config 三开关为 `true`。生产资产版本为 `20261129c / 20261129b / 20261129c`，生产 `menu.js` 中 `ADD_ROOT` 出现 0 次。
- 哨兵：`mode=k3s base=http://127.0.0.1:8091`，MySQL、Redis、health、假凭据登录四行 OK，`sentinel rc=0`，登录 1 秒返回 HTTP 200。
- 日志：末 400 条应用日志线程名 400/400 为 `http-nio-8091`；发布后 ERROR 1 条，为 `2026-11-29 12:10:34.538 UTC` 扫描器请求 `/owa/auth/x.js` 的 `No static resource`，非迁移或菜单异常。
- 会话：Redis 活跃会话切换前后均为 1；序列化时间显示 `creationTime=2026-11-29T12:06:15.043Z`、`lastAccessedTime=2026-11-29T12:07:35.300Z`、`maxInactiveInterval=1800s`。该会话创建于 12:08:19Z 停机前且 Ready 后仍存在，只证明 Redis 会话数据跨应用重建保留；最后访问早于切换，不作真实用户端到端不掉线结论。
- 最终预检：蓝槽 1/1、绿槽 0/0；系统盘 40G/已用 18G/可用 20G（47%），内存 available 2,032MB；v98/v97/v99 三版镜像及 containerd 清单均在。

### 遗留事项

- V44 属破坏性配置迁移，按 SOP §11.3 禁止蓝绿重叠，本次采用同槽 Recreate，实际停机 98 秒；nginx 无需切流。
- 未使用真实生产账号执行已登录菜单点击；已登录菜单逻辑由 H2 集成测试与本地隔离浏览器 harness 验证，生产侧验证了迁移、顺序、匿名保护、静态资产和会话数据保留。
- 唯一发布后 ERROR 为扫描器未知静态路径 `/owa/auth/x.js`，保留原日志，不清理审计证据。

---

## v98 — 菜单 RBAC 后端下发与前端动态渲染

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-29 11:29:37 CST / 2026-11-29 03:29:37 UTC |
| 发布内容 | 菜单改由数据库有序下发：平台管理员可维护角色菜单授权，当前用户按家族角色与平台角色并集获取可见菜单；服务端保留代码能力上限、越权失败关闭、导出/导入平台开关与操作审计。前端使用同一有序数组渲染桌面顶栏、More、移动抽屉和底部候选，菜单接口失败时清空数据驱动菜单，不回退硬编码授权 |
| 代码版本 | `6f2b248d9af7100b05c5b019642ea67559d89001`（`实现菜单 RBAC 后端下发与前端动态渲染`） |
| 发布镜像 | `family-tree:v98-local`；镜像 ID `sha256:017bc8db86a7df67841613ec1c3e314eb85ada131ffecf636f3318e043869b6f`；329,814,454 字节；`FROM family-tree:app-base`，层数 2 |
| jar 校验 | SHA256 `cb2339c86cd6f2034332fdfd4f3fc185aab302e876078b9e9b7011d919d33532`；138,071,697 字节；本地 target、实例 `/root/ft-build-v98/app.jar`、镜像内 `/app/app.jar` 三处一致 |
| containerd 清单 | `sha256:f01bc1771a324b17825e2f199f55dc25ec4f88910b96a471d32230f31c5914ca`（约 314.6 MiB） |
| 数据库备份 | `/opt/family-tree/backup/pre-v98_20261129_112325.sql.gz`；75,891 字节；SHA256 `f03cbfdeb7a362d778878f0191b3c470cb41d0fecad16bb117211c0848654891`；`gzip -t` 通过，`CREATE TABLE` 计数 33 |
| 数据库变更 | V43 双库迁移正常应用，`success=1`、checksum `1436372546`，无需 `repair`；新增 `menu`/`role_menu`，迁移后 35 表。种子为 23 个菜单、5 个角色、66 条默认授权，孤儿授权 0 |
| 部署槽位 | 蓝槽 `127.0.0.1:8091`；Pod `family-tree-app-blue-d6b5d8b55-cf52j` 于 `2026-11-29T03:26:09Z` 启动；nginx 六处上游由 8092 切换为 8091（旧引用 0、新引用 6） |
| 在任版本 | `family-tree-app-blue`：`v98-local`，replicas=1、Ready=1/1 |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v97-local`，replicas=0；docker `14e7cb12bed72a` 与 containerd `sha256:52c0aff030481552b517ff8ea36ca8c2becb1a47cf6636ee9cd388e12ad0c944` 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v98-20261129_112935+0800`（切流前原件，含 6 处 `8092`） |

### 发布内容明细

- V43 新建 `menu`、`role_menu`：菜单键、名称、图标、分组、所需能力、启用/锁定状态、排序均入库；`role_menu` 只保存角色到菜单的可见授权，不新建 `user_role`。
- 家族轴仍取 `family_member.role`，平台轴仍取 `platformAdminUsernames` 白名单；无家族账号补 `FAMILY_GUEST`，当前菜单取两轴角色并集。
- `MenuKeyEnum` 是代码能力上限真源，DB 的 `required_capability` 必须与代码一致；未知角色/菜单、能力不匹配和越权授权均 WARN 后跳过。HOME、PROFILE、FAMILY_SWITCH 对非平台角色锁定。
- 新增 `GET /api/menu/current` 与平台角色菜单管理 API；保存/恢复默认在事务内按角色行加锁，记录 `PLATFORM_ROLE_MENU_SAVE` / `PLATFORM_ROLE_MENU_RESET` 审计。
- 新增 `MENU_WITHOUT_ROLE_GRANT`、`ROLE_GRANT_ORPHAN` 巡检项；前端 `menu.js` 缓存菜单固有宽度，布局仅切换 `hidden`，容器级事件委托统一处理四个菜单面。

### 验收结果

- 全量测试：`./mvnw -B clean package` 五模块 surefire 汇总 **792** 用例（common 19 / domain 121 / infrastructure 39 / application 473 / web 140），0 失败、0 错误、0 跳过；菜单专项 40 项通过。
- 本地 H2/浏览器验证：删除 `FAMILY_MEMBER/TIMELINE` 后当前菜单由 18 降为 17；桌面溢出、移动抽屉、底部候选、事件委托、刷新、接口失败关闭与恢复均通过，未触碰生产。
- 旁路验收（蓝槽 8091，切流前）：V43/菜单/角色/授权读数准确，匿名 `/api/menu/current` 与两个平台菜单管理端点均 401，`Cache-Control: private, no-store`，静态资源引用与 SHA256 一致；切流前蓝槽 ERROR 0 条。
- 授权分布：FAMILY_ADMIN 22 / FAMILY_GUEST 3 / FAMILY_MEMBER 18 / FAMILY_OWNER 22 / PLATFORM_ADMIN 1，总计 66；业务读数 family/account/node/member/link = `19/205/246/211/29`，发布前后不变。
- 切流：11:29:37 CST 备份 conf → 六处 8092→8091 → `nginx -t` 成功 → reload；切流后 8092 引用 0、8091 引用 6。
- 会话连续性：切流前后及绿槽缩容后 Redis 会话键数量均为 1，排序键 SHA256 均为 `ccbceadc2b918f6ec2694e0a8e88e5ecdfdcd5fe62289d81b8ff929ded16098a`；证明会话数据跨槽存活，未作真实用户端到端不掉线结论。
- 哨兵：`mode=k3s base=http://127.0.0.1:8091`，MySQL / Redis / health / 假凭据登录四行 OK，`sentinel rc=0`。
- 入口复验：实例内 `/`、`/api/auth/config` 200，匿名 `/api/menu/current` 401；实例内访问 `https://msjzp.xyz/` 与 `/api/auth/config` 200、匿名菜单 401，公网 `menu.js?v=20261129b` 哈希与本地一致。
- 运行时资产 SHA256：menu.js `8cf0545a8b00702609b3cbcccc21f6bf48711d937d17524c46bf09c39a082e5d`、style.css `5e1837e0db756c2de47a428334379901b34f27802f4c5fbf59ad5f213ce6fd4c`、main.js `ac9c4d47bcde993589a9c4b43caaf2383d0c7f1aeadb6b17cfe4c9ce6481dd34`。
- 最终拓扑：蓝槽 1/1、绿槽 0/0；未清理历史镜像或回滚锚。

### 遗留事项

- 生产未使用真实账号密码执行已登录菜单 UI 操作；已登录逻辑由 H2 集成测试和本地浏览器 harness 验证，生产侧验证了迁移、种子、匿名保护、静态资产和会话数据连续性。
- 切流后有一条既有 `favicon.ico` 404 ERROR（`2026-11-29 03:29:44.558`），与菜单、Flyway 或数据面无关；其余验收日志无新增应用异常。
- 本机 curl `https://msjzp.xyz/` 返回 `000`（exit 35），同一域名在实例内返回 200 且菜单资产哈希一致；本机网络失败不作为生产故障结论。

---

## v97 — 手机导航栏不再遮挡弹窗关闭按钮

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-29 08:44:11 CST / 2026-11-29 00:44:11 UTC |
| 发布内容 | 共享模态框按手机可见视口与底部安全区动态约束位置和最大高度，长内容在弹窗内部滚动，修复浏览器/系统底部导航栏遮挡关闭按钮；六页启用 `viewport-fit=cover` 并同步静态资源缓存版本。首次应用既有 V42 `role` 字典迁移，写入 5 个角色定义，不改变现有权限真源 |
| 代码版本 | `1797007`（`修复手机导航栏遮挡弹窗关闭按钮`），已 push `origin/main`；V42 迁移来自前序提交 `e830871` |
| 发布镜像 | `family-tree:v97-local`；镜像 ID `sha256:14e7cb12bed72abf97606f87b5514e18879be38f6e53c1215b672724a95634d4`；329,759,594 字节；`FROM family-tree:app-base`，层数 2，Config 与基座逐字一致 |
| jar 校验 | SHA256 `485cddb71e65cd8b37c80268624927bb485d19adaabb9fcf98f5e4bb2f348a8d`；138,016,837 字节；本地 target、实例 `/root/ft-build-v97/app.jar`、镜像内 `/app/app.jar` 三处一致 |
| containerd 清单 | `sha256:52c0aff030481552b517ff8ea36ca8c2becb1a47cf6636ee9cd388e12ad0c944`（316.1 MiB） |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261129_083539.sql.gz`；75,105 字节；SHA256 `60890c326fa7cbd07ec55cc0d05478089d22ece04c2e1e9033bcef812e9a2b2c`；`gzip -t` 通过，备份含 V42 前 32 张表，中文可读 |
| 数据库变更 | V42 正常迁移：新增 `role` 表与 `uk_role_key`、`idx_role_scope`，种子为 `PLATFORM_ADMIN`/`FAMILY_OWNER`/`FAMILY_ADMIN`/`FAMILY_MEMBER`/`FAMILY_GUEST`。迁移后 33 表、Flyway 顶版 `42`（42 条 `success=1`、0 失败），V41 checksum `-2117314451` 未变；无需 `repair` |
| 部署槽位 | 绿槽 `127.0.0.1:8092`；08:40:03 apply → 08:41:40 rollout 完成（97s）；nginx 六处上游由 8091 切换为 8092（旧引用 0、新引用 6） |
| 在任版本 | `family-tree-app-green`：`v97-local`，replicas=1、Ready=1/1、0 重启 |
| 回滚锚 | 蓝槽 `family-tree-app-blue`：`v96b-local`，replicas=0；docker `1ff25d28fcd4` 与 containerd `sha256:de9d2a941d710991b1b9c1188e58360c4be25328f5edea753815222f0f379b79` 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v97-20261129_084411`（切流前原件，含 6 处 `8091`） |

### 发布内容明细

- `js/ft/modals.js` 监听 `window.resize`、`visualViewport.resize`、`visualViewport.scroll`，发布 `--modal-viewport-width/height/top/left`；无 `visualViewport` 时回退到 `window.innerWidth/innerHeight`。
- `css/style.css` 的遮罩层跟随可见视口，模态框最大高度改为 `calc(var(--modal-viewport-height, 100vh) - env(safe-area-inset-bottom, 0px) - 16px)`；移动端与 ≤360px 的同名覆盖规则同步修改，长内容使用内部滚动、`overscroll-behavior: contain` 与触摸滚动。
- `index/admin/home/login/portal/family-setup` 六页增加 `viewport-fit=cover`；`style.css` 与 `modals.js` 版本统一为 `?v=20261129a`，并补齐 `family-setup.html` 原先无版本号的 CSS 引用。
- V42 只字典化角色，不新建 `user_role`：家族轴仍取 `family_member.role`，平台轴仍取配置白名单，未入族用户仍由查询派生。

### 验收结果

- 全量测试：`./mvnw -B clean package` 五模块 surefire 汇总 **752** 用例（common 19 / domain 121 / infrastructure 39 / application 444 / web 129），0 失败、0 错误、0 跳过。
- 本地浏览器验证（隔离环境，未触碰生产）：桌面、手机、≤360px 与底部工具栏场景均通过；长弹窗关闭按钮保持在可见区域，`node --check` 与 `git diff --check` 通过。
- 产物核验：六页均含 `viewport-fit=cover` 与 `style.css?v=20261129a`；`index.html`/`admin.html` 含 `modals.js?v=20261129a`。运行时资产 SHA256 与源码一致：modals `70b6e2f6c3495494db8a5641ceb56cd8869cb973be1adcf2ae2612ac497f066b`、style `5bebd230d0a71873a7d0d2a30f17fbd0e89ae1eed03e9f7efb04e90fb166bbed`。
- 旁路验收（绿槽 8092，切流前）：MySQL/Redis TCP 通、health 200/UP、auth config 三开关均 `true`、七处页面/路由入口 200、匿名四个保护端点均 401、假凭据登录 ≤2s 返回 HTTP 200；V42/角色种子/业务读数全部通过，`sidecar_acceptance_rc=0`。
- 切流：08:44:11 CST 备份 conf → 候选配置 diff 仅六处 8091→8092 → `nginx -t` 成功（仅既有 `conflicting server name "_"` 警告）→ reload。
- 入口复验：实例内 nginx 与公网 IP 双侧 `/`、`/home`、`/login.html`、`/index.html`、`/api/auth/config`、`/api/auth/status` 全 200；实例内另验 `/admin.html`、`/portal.html`、`/family-setup.html` 全 200；公网 modals 资产哈希与本地一致。
- 会话连续性：切流前后 Redis 活跃会话均为 **1**，排序会话键 SHA256 均为 `ccbceadc2b918f6ec2694e0a8e88e5ecdfdcd5fe62289d81b8ff929ded16098a`；证明会话数据跨槽存活，未以真实生产账号发请求，不作端到端不掉线结论。
- 切流强证据：切流后日志中 `http-nio-8092` 44 条；唯一 `http-nio-8091` 条目是 08:44:17 旧槽缩容时的 WebSocket disconnect INFO，无 ERROR。旧蓝槽 Pod 已完全退出，最终仅绿槽 1/1 Running。
- 哨兵：`mode=k3s base=http://127.0.0.1:8092`，MySQL / Redis / health / 登录冒烟四行 OK，`rc=0`。
- 数据库读数：33 表 / family 19 / account 205 / nodes 246 / members 211 / links 29，与发版前业务基线一致；role 5 行且 role_key 全唯一。
- 日志：UTC `00:40:03` 发版窗口之后 `" ERROR "` **0 条**；`family-tree-error.log` 末次写入仍为切流前 08:37。
- 资源：系统盘 40G/已用 15G/可用 23G（40%）；数据盘 49G/已用 12G/可用 36G（25%）；内存 available 1,981MB。

### 遗留事项

- 首轮旁路脚本的两处断言按真实形态修正后复跑通过：auth config 外层是 `Result`（开关在 `data` 内），匿名 `/` 按 v94 规则渲染公开 Home 因此不直接加载 modals；应用代码未因此改动。
- 未做生产真实账号写操作或真机点击，避免未授权写入；移动端交互以本地隔离浏览器验证，生产侧以资产哈希、路由入口和鉴权端点复核。
- 本次只首次应用 V42 角色字典；`menu`/`role_menu`、RBAC 管理端点与前端有序渲染/溢出尚未实现，不在本版范围。
- 公网复验走 ECS 公网 IP `8.153.176.50:80`；cloudflared quick tunnel 与 `msjzp.xyz` 备案接入状态未变。

---

## v96 — 退出登录落地页改为公开 Home

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-28 22:03:17 CST / 2026-11-28 14:03:17 UTC |
| 发布内容 | 点击「退出登录」后进入公开 Home 页而不是登录页；工作台顶栏、侧边抽屉、平台管理页三处登出入口统一走同一个 `logout()`；登出请求带 CSRF 头并等待服务端会话真正失效后再导航，修掉「退出后落地页报 500（Whitelabel Error Page）」的竞态 |
| 代码版本 | 发布时为未提交工作区（HEAD `3c4c509`）；发布后按 §11.2 硬门槛补提交：功能 commit `fd6fd88`（`js/ft/api.js` + `main.js` + `admin.js` + `index.html` + `admin.html`）、登记 commit（本台账与 SOP/manifest），均已 push `origin/main`。v96 镜像自此可由 `fd6fd88` 走 §4c `clean package` + `FROM family-tree:app-base` 复现 |
| 发布镜像 | `family-tree:v96b-local`；镜像 ID `1ff25d28fcd4`；基座 `family-tree:app-base`，层数 2（基座 import + COPY jar），Config 与基座逐字一致 |
| jar 校验 | SHA256 `5900f30e136295357c80060c6150faa6cc3e3460dbb43e294b023ba599e63c27`；138,013,355 字节；本地 target、实例 `/root/ft-build-v96b/app.jar`、镜像内 `/app/app.jar` 三处一致 |
| containerd 清单 | `sha256:de9d2a941d710991b1b9c1188e58360c4be25328f5edea753815222f0f379b79`（316.1 MiB） |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261128_212631.sql.gz`；74,987 字节；SHA256 `849a1ce004f6aab02f0a76432a34ae329ba6283528696d65e75b724c179d23cc`；`gzip -t` 通过 |
| 数据库变更 | 无新增迁移；jar 内 MySQL 迁移顶版 V41 == 历史表顶 `41`（`success=1` 共 41 条），V7 校验和 md5 与 v95 一致 → 无需 `repair` |
| 部署槽位 | 蓝槽 `127.0.0.1:8091`；nginx 六处上游由 8092 切换为 8091（旧引用剩余 0、新引用 6） |
| 在任版本 | `family-tree-app-blue`：`v96b-local`，replicas=1；22:00:25 apply → 22:01:56 rollout 完成（~91s） |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v95-local`，22:04 `scale --replicas=0` 转休眠锚；docker（`be3ba6fa83e1`）与 containerd 均保留 |
| nginx 备份 | `/root/family-tree.conf.bak.v96.20261128_220314`（切流前原件，含 6 处 `8092`） |

### 发布内容明细

- `js/ft/api.js` 新增 `LOGOUT_TARGET = '/home'`、`LOGOUT_NAV_TIMEOUT = 1500` 两个常量与模块内 `logout()`：清空模块级 `csrfToken` 与 `sessionStorage.csrfToken`，带 `X-CSRF-TOKEN` 头 `POST /api/auth/logout`（`keepalive: true`），请求落定或 1500ms 超时后 `location.href = '/home'`，导航单次触发、失败静默。
- 三处调用方改为直接 `FT.logout()`：`js/ft/main.js` 的 `#btn-logout` 与抽屉 `#drawer-btn-logout`、`js/ft/admin.js` 的 `#btn-admin-logout`（原先是 `FT.api('/api/auth/logout')` 后跳 `/login.html`）。
- `keepalive` 与超时兜底是必需的：兜底分支会立刻卸载页面，普通 `fetch` 会被中止而留不下服务端会话失效。
- 缓存版本号：`index.html` `api.js?v=20261128c` + `main.js?v=20261128a`；`admin.html` `api.js?v=20261128c` + `admin.js?v=20261128c`。

### 验收结果

- 全量测试：`./mvnw -B clean package` 五模块 surefire 汇总 **752** 用例（common 19 / domain 121 / infrastructure 39 / application 444 / web 129），0 失败、0 错误、0 跳过（报告时间与 jar 同批 21:46–21:48）。
- 产物核验：jar 内静态 `ft/api.js` 含 `LOGOUT_NAV_TIMEOUT`（2 处）、`index.html`/`admin.html` 均下发 `api.js?v=20261128c`。
- 本地浏览器验证（H2 + fakeredis 隔离环境 `127.0.0.1:8097`，未触碰生产）：登录态点登出 → `POST /api/auth/logout` **200 / 114ms**，随后导航到 `/home` 渲染真实 Home；从 `/home` 回工作台再登出、未登录态登出两条链路同验；localStorage/sessionStorage 与 `sessionStorage.csrfToken` 已清、控制台 0 报错、error 日志 `Session was invalidated` 0 条。
- 旁路验收（蓝槽 8091，切流前）：`/actuator/health` 200、`/api/auth/config` 三开关均 `true`、`/home` 200、`login.js?v=20261128b` 未变（本版无登录页改动）、蓝槽启动窗口 `Session was invalidated` 0 条。
- 切流：22:03:17 CST 备份 conf → sed 六处 8092→8091（old=0/new=6）→ `nginx -t` OK（仅既有 `conflicting server name "_"` 警告）→ reload 零中断。
- 入口复验（实例内 nginx 与公网 IP 双侧）：`/`、`/home`、`/login.html`、`/api/auth/config`、`/api/auth/status` 全 200；两侧经反代取到的 `js/ft/api.js?v=20261128c` 均含 `LOGOUT_NAV_TIMEOUT` 2 处（v95 只能出 `?v=20261128a`，据此判定新流量已落到蓝槽）。
- 切流强证据：UTC `14:` 时段应用日志线程名 **52/52 = `http-nio-8091`**，8092 零残留。
- 会话连续性：切流后 Redis 活跃会话 1 个（键 `06acb880-…`，TTL 776s、`maxInactiveInterval` 1800s → 最后访问约在 21:46 CST，早于切流），说明该会话数据跨槽存活；该用户切流后未再发请求，故不作为「端到端不掉线」实证。
- 哨兵：`mode=k3s base=http://127.0.0.1:8091`，MySQL / Redis / health / 登录冒烟四行 OK，`rc=0`。
- 数据库读数：32 表 / family 19 / account 205 / Flyway 顶版 `41`（41 条 `success=1`）——与 v95 登记逐字一致。
- 日志：切流所在 UTC 14 时段 error 日志 **0 条**；13 时段 118 条全部为扫描器 `NoResourceFoundException`（`favicon.ico`/`wp-*`/`.git/config`/`xmlrpc.php`，对应门控项 #203），应用异常 0 条。
- 资源：`/dev/vda3` 40G 已用 15G（39%，系统盘已在 24G→40G 之外扩容）、内存 avail 2,025MB。

### 遗留事项

- **本轮的「删掉 `FT.api` 透传层」未执行，按实测口径推翻原指令**：`FT.api` 全站有 **137 处调用、分布在 21 个文件**，且每个 `js/ft/*.js` 是独立 IIFE、只靠 `window.FT` 共享状态——就地删层会让 20 个文件全部 `api is not defined`。保留 `FT.api`/`FT.logout` 两个导出，只把登出链路收进 `api.js` 同一模块。
- **用户原话「不等响应」改为有界等待 1500ms**：立即导航会在落地页复现 500（登出与页面在途请求竞态，`RedisSessionRepository.save` 抛 `Session was invalidated`），等待请求落定再导航既保住会话失效、又不会让用户在 Redis 异常时卡在按钮上。
- 未做生产登录态浏览器复核（需真实生产账号写操作，未授权）；登出链路以本地隔离环境 E2E + 生产静态资产指纹双重证据替代。
- 服务端根治（登出与在途请求竞态的会话处理加固，任务 #476）未做，属超本次范围的代码改动，待点名授权。
- 本机 cloudflared quick tunnel 自 2026-11-23 起未运行（日志末条 `Unauthorized: Tunnel not found`），本轮「公网复验」按 SOP 口径走 ECS 公网 IP `8.153.176.50:80`；`msjzp.xyz` 仍受备案接入限制（#365）。
- 发版过程另产出两个失效产物：`family-tree:v96-local`（docker `dfda74929476` / containerd `e07b4d5a…`）内嵌的是被 #475 取代的旧 jar，**严禁 apply**，保留未删（清理生产资源需点名授权）。

---

## 运维变更 — 会话口径复核更正 + AOF 整理 + 数据盘回滚锚

| 项目 | 内容 |
|---|---|
| 变更时间 | 2026-11-28 21:00–21:06 CST / 13:00–13:06 UTC（无停机，应用与数据面全程在跑） |
| 变更内容 | 复核推翻「重启导致 redis 会话全丢」的既有结论并改写台账；`BGREWRITEAOF` 整理 AOF；在数据盘重建 scope ③ 的回滚锚 |
| 代码版本 | 无功能代码变更（仍为 v95 的 `f0ccb6a` 基线）；改动只在 `deploy/ecs/{RELEASE-SOP,RELEASE-LOG,README}.md` |
| 发布镜像 | 不变：`family-tree:v95-local`（绿槽在任，蓝槽休眠锚） |
| 数据库备份 | 不新增 dump，沿用 20:36:26 那份；本次仅只读查询 `operation_log` 的 `LOGIN` 时间线（⚠️ 列名是 `operation_type`/`create_time`，库时钟为 UTC） |
| 数据库变更 | 无 |
| 部署槽位 | 未切流：nginx 仍指向绿槽 8092 |
| 在任版本 | `family-tree-app-green` / `family-tree:v95-local` / replicas 1 |
| 回滚锚 | 新增数据盘锚 `/opt/family-tree/backups/rollback-20261128/`（448M，目录 700 / 文件 600，`sha256sum -c SHA256SUMS` 五行全 OK）；蓝槽休眠锚不变 |

### 复核结论（原判断错在哪）

- 三条台账曾写「容器重启 = `dbsize` 归零 / AOF 没捞回旧 key → 在线用户需重新登录」，实测**不成立**：
  - AOF 重载有效——把 `appendonlydir` 副本挂进一次性 `redis:8.8.0` 容器，`DBSIZE` 与键名同线上一致；
  - 重启窗口**本就没有活会话**——最后一次成功 `LOGIN` 是 17:40:37 CST（库内 UTC 09:40:37），距 20:49:52 的 `reboot` 已 3h09m，远超 `application-prod.yml` 的 30m 滑动脉搏 TTL；`dbsize` 3 → 2 掉的是 10m 窗口的探针 `rate:limit:*` 键；
  - 判定法已写进 SOP §12.4：先查「重启时刻往前 30m 内有无成功 LOGIN」再断言会话是否丢，别拿 `dbsize` 差值当证据。
- 真正会丢的只有 `appendfsync everysec` 之后 ≤1s 的写，以及 k3s pod 侧的内存态（v71 起会话已在 redis，不受影响）。

### AOF 整理与受控重启实证

- `BGREWRITEAOF`：7.2MB 历史 incr 流压成 `aof_base_size:971` + incr 空（当前 `aof_current_size:86019` 是重写后新写入，正常累积），`aof_last_bgrewrite_status:ok`、`DBSIZE` 不变、**在线会话未被踢**。背景：会话键量级永远够不到 `auto-aof-rewrite-min-size`（64MB），不主动 rewrite 就会让冷启动重放上万条历史写。
- 受控 `docker restart family-tree-redis`（1.022s）：探针键 TTL 578/600、用户真实会话键（`spring:session:sessions:dd49cd63-…`）TTL 1792 全部存活 → 会话可跨 redis 重启端到端成立。
- 复验：`ft-sentinel.sh rc=0`（`mode=k3s base=http://127.0.0.1:8092` 四行 OK）、`8092/actuator/health=200`、公网 `/home` 200。

### 回滚锚内容

| 文件 | 字节 | sha256（前 12） |
|---|---|---|
| `family-tree-v95-local.tar` | 331,418,112 | `1c165b929537`（`k3s ctr -n k8s.io images export`，docker 库里已无 v95） |
| `app-v95.jar` | 138,000,240 | `3d86341b3f4b`（= `/root/ft-build/family-tree-web-1.0.0-SNAPSHOT.jar`） |
| `config-snapshot-20261128.tar.gz` | 82,765 | `e768ddec53fa`（fstab、`ft-boot-recover.{sh,service}`、`{docker,containerd,k3s}.service.d/datadisk.conf`、nginx conf、`/opt/family-tree` 配置与清单） |
| `RESTORE.md` | 4,184 | `079300109e40`（A 镜像丢失 / B 配置改坏 / C 退回系统盘 三套动作） |
| `ft-make-base.sh` | 942 | `03f1604ce6d8` |

⚠️ 只覆盖镜像与配置，**不含业务数据**；与数据同盘，只防误删误改，不防 `vdb1` 整盘故障。

### 遗留事项

- 备份/数据库/照片同盘、无异地副本：**用户 2026-11-28 明确决定保持现状**（指令「3 保持原状」），不配云快照/OSS；已作为知情接受的风险登记在 SOP §14.7，不再列作待办。
- 三份文档需重传实例并核对与仓库 sha256 一致；本批文档改动待 push。

---

## 运维变更 — docker/k3s 数据根迁数据盘（scope ③）+ 真实重启演练 + 旧副本回收

| 项目 | 内容 |
|---|---|
| 变更时间 | 2026-11-28 20:36–20:54 CST / 12:36–12:54 UTC（停机窗 20:37:43–20:43，约 5.5min） |
| 变更内容 | `/var/lib/docker`（4.6G）与 `/var/lib/rancher/k3s`（4.0G）经 bind 落到 `/dev/vdb1`；整实例重启演练验证开机自愈；回收系统盘旧副本 |
| 代码版本 | 无功能代码变更（镜像与 jar 仍是 v95 的 `f0ccb6a` 基线） |
| 发布镜像 | 不变：`family-tree:v95-local`（蓝绿两侧同镜像） |
| 数据库备份 | 停机前全量 dump 落数据盘：`/opt/family-tree/backups/family_tree_20261128_203626.sql.gz`（74,879B，sha256 `8b6fd98f67f6…`，32 表，GZIP_OK） |
| 数据库变更 | 无 Flyway 版本、无表结构变更；仅镜像/容器存储的物理位置迁移（`cp -a` 98s） |
| 部署槽位 | 未切流：nginx 仍指向绿槽 8092（沿用上一条的在任态） |
| 在任版本 | `family-tree-app-green` / `family-tree:v95-local` / replicas 1 |
| 回滚锚 | `family-tree-app-blue` / `family-tree:v95-local` / replicas 0；⚠️ scope ③ 的 `.pre-datadisk` 原数据根**已在 20:54 删除**，回退只能反向 `cp -a`（需再次停服）；镜像与配置的可复原性由同日 21:03 重建的数据盘锚补齐（见上一条） |
| 系统配置 | `/etc/fstab` 追加两行 bind（**不带 `nofail`**，挂不上即挡服务）+ `/etc/systemd/system/{docker,containerd,k3s}.service.d/datadisk.conf` = `RequiresMountsFor=/data`；fstab 备份 `/etc/fstab.bak.scope3-<ts>` |

### 变更内容明细

- 落位仍用 bind，不改 `daemon.json`、不改 k3s `--data-dir`，仓库侧每一处路径字符串保持原样；SELinux `Disabled`，无 label 处理
- 一次性脚本三份（本地 `/tmp/scope3-{copy,apply,start}.sh`，sha256 `b09ea29e…` / `9f06d215…` / `186121e2…`）都带前置守卫：目标目录须为空、`.pre-datadisk` 不得已存在、服务须已停、`COPY_ALL_DONE` 标记须在；启动脚本还先断言两条 bind 已在 `/proc/mounts`，否则拒绝拉起
- 回收：`.old-20261128_202100` 四目录（删前 `comm` 比对 only-in-old=0）、两个不再引用的 named volume（`.Containers` 为空）、`.pre-datadisk` 两份原数据根、`Created` 状态残留容器 `serene_easley`

### 验收结果

- 三个坑及处置已固化进 SOP §14.3：k3s 停止后 `containerd-shim-runc-v2` 孤儿仍占 8092；libnetwork 报 `network <id> does not exist` 且重启 daemon 无效；compose 复用旧 sandbox 导致 `3308/6381` 无监听，须 `--force-recreate`
- `df`：`/dev/vda3` 24G/64% → **14G/38%**；`/dev/vdb1` 9.7G/21%
- `findmnt -T`：`/var/lib/docker`、`/var/lib/rancher/k3s`、`/opt/family-tree/data`、`/opt/family-tree/logs` 的 SOURCE 均为 `/dev/vdb1[/…]`（dev=64785）；`docker info` 镜像 13 个 family-tree tag 全在
- `ft-sentinel.sh`：`mode=k3s base=http://127.0.0.1:8092` + 四行 OK，`rc=0`（清理后复跑仍 rc=0）
- 读数对照：**迁移后与重启后两次均为** 32 表 / 19 家族 / 205 账号 / 246 节点 / 211 成员 / 29 跨族链、`success=1` 计 41，与基线逐字一致；照片 2 文件 / 1.2M 与迁移前副本计数一致
- 真实重启演练：`reboot` 20:49:38 → 实例 20:49:52 回来 → `ft-boot-recover` 20:50:32 起跑，**20:50:38 mysql healthy + redis PONG、20:52:21 应用槽 8092 health=200、rc=0**，全程无人工；§12 的 `ZONE_CONFLICT`/网络 ID 错配未复现
- 会话连续性：**当时无活会话可保持**（21:0x 复核修正原「AOF 未捞回旧 key」的判断）——重启时刻 20:49:52，而重启前最后一次成功 `LOGIN` 是 17:40:37 CST（`operation_log`，库内 UTC 09:40:37；MySQL 时钟为 UTC，与 `date -u` 对齐实测），早已超过 30m 滑动会话 TTL；`dbsize` 3 → 2 掉的是 10m 窗口的探针 `rate:limit:*` 键。AOF 重载已单独实测：把 `appendonlydir` 副本挂进一次性 `redis:8.8.0` 容器，`DBSIZE`/键名与线上一致
- 会话持久化端到端实证（21:05，见下条运维复核）：带 TTL 的探针键与用户真实会话键均跨 `docker restart family-tree-redis` 存活
- 日志：当前绿槽 pod 重启后窗口内 `" ERROR "` 计数 0
- 公网：`/`、`/home`、`/login.html` 均 200，前端指纹仍 `style.css?v=20261128d`（v95 未变）

### 遗留事项

- 备份、数据库、照片同处 `vdb1` 一块盘，**无异地副本**；建议补云快照或对象存储副本——**该建议已于 2026-12-08 经用户点名"不处理"关闭**（与 11-28「3 保持原状」同一决定），此后只作知情风险登记，不再当待办提出
- scope ③ 回滚副本已删，挪回系统盘需再次停机（SOP §14.4）
- 数据根手术只在整机停机窗口做过一次，实例上无 `rsync`，不要拿在线 `cp -a` 赌一致性

---

## 运维变更 — 日志/数据/备份落位到数据盘（含一次同版本蓝绿切流）

| 项目 | 内容 |
|---|---|
| 变更时间 | 2026-11-28 20:21–20:29 CST / 12:21–12:29 UTC |
| 变更内容 | 新增数据盘 bind 挂载（logs、data、backup、backups 四目录迁到 `/dev/vdb1`）；compose 的 mysql/redis 从 named volume 切到 `./data/mysql`、`./data/redis`；为让 pod 的 hostPath 真正指向数据盘，把流量从蓝槽 8091 切到绿槽 8092（同镜像 `v95-local`，非版本发布）；`ft-boot-recover` 增加数据盘守卫与槽位自适应 |
| 代码版本 | 无功能代码变更（镜像与 jar 仍是 v95 的 `f0ccb6a` 基线） |
| 发布镜像 | 不变：`family-tree:v95-local`（蓝绿两侧同镜像） |
| 数据库备份 | 切数据面前在数据盘另出一份 mysqldump（`/data/family-tree/backup/`），与当日 03:00 cron 产物并存 |
| 数据库变更 | 无 Flyway 版本、无表结构变更；仅数据目录物理位置迁移（InnoDB 191M + AOF 7.0M，复制约 1s） |
| 部署槽位 | nginx 8091 → 8092（6 处全量）；配置备份 `/etc/nginx/conf.d/family-tree.conf.bak.pre-datadisk-<ts>` |
| 在任版本 | `family-tree-app-green` / `family-tree:v95-local` / replicas 1 |
| 回滚锚 | `family-tree-app-blue` / `family-tree:v95-local` / replicas 0；清单备份 `deployment-green.yaml.bak.pre-datadisk-<ts>`；旧 named volume `family-tree_mysql-data`、`family-tree_redis-data` 当时保留未删（20:54 回收，见上一条） |
| 系统配置 | `/etc/fstab` 追加四条 bind（备份 `/etc/fstab.bak.pre-datadisk-<ts>`）；compose 备份 `docker-compose.yml.bak.pre-datadisk-<ts>` |

### 变更内容明细

- `/data/family-tree/{logs,data,backup,backups}` bind 到 `/opt/family-tree/` 同名目录，选项 `bind,nofail`；`/data` 本身不带 `nofail`，数据盘挂不上则挡开机而不是让 mysqld 对着空目录初始化
- 数据面迁移期间 compose 拒绝接管无标签的 `family-tree_default`，处置为「摘容器 → `docker network rm` → 由 compose 重建 → 把退役的 `family-tree-app` 重新接回」
- `ops/ft-boot-recover.sh`（sha256 `4a35c8d1744666a3…`）：`ensure_datadisk_mounts` + `guard_mysql_datadir`（`ibdata1` 缺失即中止）+ 应用槽改为探测 8091/8092 并只对 `replicas>0` 的 deployment `rollout restart`

### 验收结果

- `findmnt`：四个 `/opt/family-tree/{logs,data,backup,backups}` 的 SOURCE 均为 `/dev/vdb1[/family-tree/…]`
- `df`：`/dev/vda3` 40G/24G/64%（未回收 `.old` 副本与旧卷，仍待授权清理）；`/dev/vdb1` 49G/1.5G/4%
- `ft-sentinel.sh`：`mode=k3s base=http://127.0.0.1:8092` + 四行 OK，`rc=0`
- 生产检查：公网 `/`、`/home`、`/login.html` 均 200，前端指纹仍 `style.css?v=20261128d`（v95 未变）
- 读数对照：32 表 / 19 家族 / 205 账号 / 246 节点 / 211 成员 / 29 跨族链，迁移前后一致；`flyway_schema_history` 中 `success=1` 计 41，未重跑
- 会话连续性：**当时无活会话可保持**（21:0x 复核修正原「数据面重启使 `dbsize=0`，在线用户需重登」的判断）——该窗口最后一次成功 `LOGIN` 是 17:40:37 CST，距 20:2x 已超过 30m 会话 TTL，键早已自然过期；随后 21:05 的受控重启实测证明带 TTL 的会话键能跨 redis 重启存活
- 流量切换证据：切流后绿槽 pod `1/1 Running`、`8092/actuator/health=200`，蓝槽缩容后 `8091` 不再出现在哨兵链路
- 自愈演练：`systemctl restart ft-boot-recover.service` 空跑 `ExecMainStatus=0`，日志末行 `应用槽 8092 health=200`，零副作用

### 遗留事项

- ~~`.old-20261128_202100` 四份原目录（约 1.25G）与两个不再引用的 named volume（约 200M）仍在系统盘上，回收需点名授权~~ —— 20:54 已回收（见上一条）
- ~~`/var/lib/docker`（4.6G）与 k3s image store（4.0G）的 data-root 迁盘属下一窗口~~ —— 同日 20:36–20:43 已完成（见上一条）；备份/数据库/照片同盘无异地副本这一条**仍然成立**
- ~~真实重启路径仍未演练（仅幂等空跑），见 SOP §12.5~~ —— 20:49 已完成整实例重启演练并通过（SOP §14.5）

---

## v95 — 登录态 Home 与「首页」导航统一

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-28 18:08:37 CST / 2026-11-28 10:08:37 UTC |
| 发布内容 | 已登录用户可直接访问公开 Home 且不会掉出登录态；新增不轮换 CSRF 令牌的登录状态接口；「产品首页」导航文案统一为「首页」，并在应用「更多」菜单、抽屉导航、过渡页与平台管理页补齐首页入口 |
| 代码版本 | 发布时为未提交工作区（HEAD `853795d`）；**2026-11-28 发布后经用户口令「push」补提交：功能 commit `f0ccb6a`、登记 commit `e07b1d6`，均已 push `origin/main`**。v95 含 v91/v92/v93/v94 未提交功能基线，自此并入 `f0ccb6a` |
| 发布镜像 | `family-tree:v95-local`；镜像 ID `sha256:be3ba6fa83e1cda736aefc35ea4a8a96e3e0e4576437f0f980979deeabdde046`；基座 `family-tree:app-base`，层数 2 |
| jar 校验 | SHA256 `56ec457a39ef1cd12e64eb25ab3c312de7cd3629e9148abfbf4361e8761d9564`；138,012,694 字节；本地 target、实例 `/root/ft-build/app.jar`、镜像内 `/app/app.jar` 三处一致 |
| containerd 清单 | `sha256:d6eb71ba8037f82fbc2ea6062586732c32c112e3326df3226fedbad31f939449` |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261128_180031.sql.gz`；74,848 字节；SHA256 `1bcc54c13de6e4c8df13a50fb0e4548f595ded35a47264eeb40e4ddc35330589`；`gzip -t` 通过、32 张表、中文正常 |
| 数据库变更 | 无新增迁移；jar 内 MySQL 迁移顶版 V41 == 历史表顶 `41`、`success=1`，故无需 `repair` |
| 部署槽位 | 蓝槽 `127.0.0.1:8091`；nginx 六处上游由 8092 切换为 8091（旧引用剩余 0、新引用 6） |
| 在任版本 | `family-tree-app-blue`：`v95-local`，replicas=1；Pod Ready 1/1、0 重启；apply→rollout 86s |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v94-local`，replicas=0；docker 与 containerd 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v95-20261128_180837` |

### 发布内容明细

- `HomeController.publicHome()` 新增 `GET /home`：匿名与已登录都可进入公开 Home，内部转发到 `/home.html`，响应带 `Cache-Control: no-store`；已登录用户访问 Home 不读也不写会话属性，因此不会踢出登录。
- `AuthController.authStatus()` 新增 `GET /api/auth/status`：只回 `loggedIn` 布尔值，`request.getSession(false)` 不新建会话、也不轮换 CSRF 令牌；`/api/auth/config` 与 `/api/auth/status` 一并加入 `WebMvcConfig.PUBLIC_API_PATHS`，登录拦截与家族状态拦截共用同一份公开清单。
- Home 前端按 `/api/auth/status` 切换 `[data-auth-state]` 与 `[data-registration-entry]`：已登录时隐藏注册/邀请入口并给出进入工作台的入口，拉取失败维持现状。
- 导航文案统一：`index.html`「更多」下拉与抽屉导航、`portal.html`、`admin.html` 的 `产品首页 / 了解产品首页` 全部改为「首页」，仓库内静态资产已无 `产品首页` 残留。
- 五页（index/admin/portal/login/home）`style.css` bump 到 `?v=20261128d`，并补齐 `.header-more-item`、`.drawer-nav-item` 的块级/弹性布局与 `text-decoration: none`。

### 验收结果

- 全量测试：`./mvnw -B clean package` 六模块 **752** 个用例（common 19 / domain 121 / infrastructure 39 / application 444 / web 129 + web 汇总 19），0 失败、0 错误、0 跳过；新增 `HomeControllerTest` 5 例与 `AuthStatusTest` 3 例全绿。
- 产物核验：jar 内 `HomeController.class` 含 `publicHome`、`AuthController.class` 含 `authStatus`（`javap` 复核，防旧 class 复用）；jar 内 `index/admin/portal/login/home` 五个页面 `产品首页` 计数均为 0、`href="/home"` 计数分别为 2/1/1/1/2、`style.css?v=20261128d` 全部到位。
- 本地浏览器验证：H2 + fakeredis 隔离环境（仅 `127.0.0.1:8097`）完成匿名与登录态两种 `GET /home`、`/` 根路由分流、会话跨 Home 往返存活、`/api/auth/status` 不轮换令牌（`/me` 取令牌→调 `/status`→同令牌 `POST /api/auth/logout` 返回 200）、1280 与 390×844 视口无控制台报错。
- 旁路验收（蓝槽 8091，切流前）：`/actuator/health` 200；`/api/auth/config` 三开关 `registerEnabled/smsLoginEnabled/registerSmsVerify` 均为 `true`；匿名 `/home` 200 且标题为「族谱 — 让家族的记忆，代代相传」、`style.css?v=20261128d`；匿名 `/api/auth/status` 回 `loggedIn:false`；`/index.html` 200 且 0 处 `产品首页`、2 处 `href="/home"`。
- 鉴权验收（蓝槽旁路）：匿名 `/api/auth/me`、`/api/node/list`、`/api/admin/graph/overview`、`/api/link-proposals` 均 HTTP 401。
- 文案下发验收（蓝槽旁路）：`admin.html`、`portal.html`、`login.html` 均 0 处 `产品首页` 且各含 1 处 `href="/home"`。
- 切流：18:08:37 CST 备份 conf → sed 六处 8092→8091（旧引用 0、新引用 6）→ `nginx -t` OK → reload 零中断。
- 入口复验（本机 nginx 与公网 IP 双侧）：`/`、`/home`、`/index.html`、`/login.html`、`/admin.html`、`/portal.html` 全 200；`/api/auth/status` 回 `loggedIn:false`；经 nginx 与公网 IP 的 `index.html` 均为 `style.css?v=20261128d`（v94 只能回 `20261128b`，据此判定新流量已落到蓝槽）；公网 `/home` 200。
- 会话连续性：切流前后 Redis 活跃会话数均为 1，切流后同一会话键仍存在（key 摘要 `5466dff3…`，TTL 由 119s 自然递减至 94s 属空闲未续期）。本次可证明会话数据跨槽存活，但该用户没有向新槽发过请求，故不作为「不掉线」的端到端实证。
- 哨兵：`mode=k3s base=http://127.0.0.1:8091`，MySQL / Redis / health / 登录冒烟四行 OK，`rc=0`。
- 数据库读数：切流后 32 表 / family 19 / account 205 / Flyway 顶版 `41` `success=1`、最新家族「周氏家族」UTF-8 正常——与发版前预检逐字一致。
- 日志：蓝槽启动窗口（UTC 10:05 之后）`" ERROR "` 0 条；切流时刻（UTC 10:08:37）之后 error 日志 `" ERROR "` 0 条；发版窗口最后一条 ERROR 仍是 09:46 UTC 绿槽的扫描器 `Bin/ScreenConnect.ClientSetup.msi` 静态资源噪音（对应门控项 #203）。
- 资源：内存 avail 2,073MB、磁盘 64%（余 14G）。

### 遗留事项

- 发布当时按用户要求未 commit；发布后用户口令「push」，本批已提交并推送（功能 `f0ccb6a`、登记 `e07b1d6`）。v95 镜像可由 `f0ccb6a` 走 §4c `clean package` + `FROM family-tree:app-base` 复现；v91/v92/v93/v94 的历史镜像仍无法由各自时点的 commit 复现（代码内容已统一并入 `f0ccb6a`）。
- 未做生产登录态浏览器复核（需真实生产账号，属生产写入，未授权）；登录态 Home 的行为以本地隔离环境 E2E + 生产匿名 HTTP 双重证据替代。
- `msjzp.xyz` 仍受既有备案接入限制，本轮验证走公网 IP 80。
- Service Worker 未改动：导航仍为 network-first、离线兜底仍为 `/index.html`。

---

## v94 — 公开 Home 页面与会话感知根路由

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-28 17:33:16 CST / 2026-11-28 09:33:16 UTC |
| 发布内容 | 新增无需登录即可浏览的 Home 页面；匿名 `/` 进入 Home，已登录 `/` 仍进入族谱工作台；登录页增加“返回首页”；公开页接入注册开关与邀请码入口 |
| 代码版本 | 未提交工作区；HEAD `853795d`；v94 随 v91/v92/v93 未提交功能基线构建，用户明确要求本批不提交、不推送 |
| 发布镜像 | `family-tree:v94-local`；镜像 ID `sha256:c050a3f727cda82c7e2621e27bcbf9d580bd2508d23746a4a1fe68417bcd01b9` |
| jar 校验 | SHA256 `8d0fe2140056037aca048d1a27af29a1c58744a36bfa3e84453b2a9061bb9e3f`；138,011,714 字节；本地、实例、镜像内一致 |
| containerd 清单 | `sha256:c681e9a8aaf6f013716598b33a4e40e38855c2d300902318c80f72d760577f77` |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261128_172114.sql.gz`；74,689 字节；SHA256 `8dfb56ba2f16d9d27cd2b2789b7082c30e3c52e01efd3492068aabc3b1723775`；gzip 完整、32 张表 |
| 数据库变更 | 无新增迁移；Flyway V41 `success=1`、失败迁移 0 条；32 表 / 19 家族 / 205 账号 / 2 个有手机号账号 |
| 部署槽位 | 绿槽 `127.0.0.1:8092`；nginx 六处上游由 8091 切换为 8092 |
| 在任版本 | `family-tree-app-green`：`v94-local`，replicas=1；Pod Ready 1/1、0 重启 |
| 回滚锚 | 蓝槽 `family-tree-app-blue`：`v93-local`，replicas=0；docker 与 containerd 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v94-20261128_173316` |

### 发布内容明细

- 新增公开 Home：产品价值、功能预览、三步上手、隐私说明、邀请码入口与常见问题，仅使用通用示意内容，不读取或展示真实家族、人物、关系及照片数据。
- 根路径按服务端会话状态内部转发：匿名用户到 `/home.html`，已登录用户到 `/index.html`；根响应设置 `Cache-Control: no-store`。
- 登录页新增“返回首页”；邀请码自动去除首尾空白并转大写，进入登录页后切换注册页并回填；`mode=register` 可直接进入注册入口，注册关闭配置仍优先生效。
- 修复 URL 驱动注册 Tab 的初始化顺序，确保自动切换发生在 Tab 点击监听器注册之后。
- Home 使用外链脚本与既有 CSP，响应式导航、键盘焦点、Escape 关闭、减少动态效果偏好与语义化 FAQ 均已接入；未新增匿名业务数据接口。
- `sw.js` 未改动：导航仍为 network-first，离线兜底仍为 `/index.html`；本次不改变既有离线工作台策略。

### 验收结果

- 全量测试：`./mvnw -B clean package` 共 **747** 个用例，0 失败、0 错误、0 跳过。
- 本地浏览器验证：H2 + fakeredis 隔离环境完成桌面/移动布局、移动菜单、FAQ、注册关闭与配置失败提示、非法/有效邀请码、注册入口、登录、建族及已登录根路由验证；未访问或写入生产数据。
- 产物自检：`node --check`、`git diff --check` 通过；发布 jar 内 Home/login 五个关键静态资产与源码逐字一致。
- 镜像自检：基于 `family-tree:app-base` 构建，镜像层数 2，镜像内 jar SHA256 与发布 jar 一致；containerd 导入成功。
- 旁路验收：绿槽 health `UP`，平台配置三开关保持 `true`；匿名 `/` 返回 Home，`/home.html`、Home CSS/JS、登录页及登录 JS 均返回 200 且版本正确；根响应带 `no-store`。
- 接口验收：匿名访问 `/api/auth/me`、`/api/node/list`、`/api/link-proposals`、`/api/admin/link-proposals`、`/api/admin/graph/overview` 均返回 HTTP 401 / code 401。
- 资产摘要：生产下发的 `home.html`、`home.css`、`home.js`、`login.html`、`login.js` 分别为 `fbf1f6c5…`、`f6a9deeb…`、`0caba208…`、`840a85f3…`、`b2e41285…`，与本地源码一致。
- 数据库验收：Flyway V41 成功、失败迁移 0 条；32 表 / 19 家族 / 205 账号 / 2 个有手机号账号，与发版前基线一致。
- 生产检查：nginx 旧 8091 引用剩余 0、新 8092 引用 6；绿槽稳定后连续 5/5 次匿名根请求命中 v94 Home，本机经公网 IP 复核根、Home、登录页均返回 200 且资产版本正确；蓝槽缩容后仍为 200/UP。
- 会话连续性：切流前后 Redis 活跃会话均为 0，排序会话键 SHA256 均为空集合摘要 `e3b0c442…`；本次没有活跃会话可作“不掉线”结论。
- 哨兵：MySQL、Redis、健康检查、登录冒烟四项通过，退出码 0；健康基址为 8092。
- 日志：绿槽启动后仅有 `/favicon.ico` 静态资源 ERROR 1 条，属既有未知路径问题 #203；切流瞬间旧蓝槽 `/home.html` ERROR 1 条，未发现应用异常。

### 遗留事项

- 本次按用户要求未提交、未推送代码；当前镜像不能由某个 commit 直接复现。
- 生产浏览器视觉验收未完成：Chrome DevTools MCP 访问公网 IP 时返回 `ERR_BLOCKED_BY_CLIENT`，未改用其他方式绕过；本地浏览器验证与生产静态/运行态验收分开记录。
- Home 离线行为未重新验证；既有 Service Worker 离线兜底仍指向工作台 `/index.html`。
- `msjzp.xyz` 仍受既有备案接入限制；公网 IP 80 验证通过，未修改 DNS、安全组或网络配置。
- 未使用生产账号写入回归数据。

---

## v93 — 平台基础族谱牌位卡样式对齐

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-28 15:49:12 CST / 2026-11-28 07:49:12 UTC |
| 发布内容 | 平台管理跨族图谱中，点击家族后展示的基础族谱改用与主族谱一致的竖排牌位卡、双线框、绶带、辈分、生卒年与 deceased/missing 样式 |
| 代码版本 | 未提交工作区；HEAD `853795d`；v93 随 v91/v92 未提交功能基线构建，用户明确要求本批不提交、不推送 |
| 发布镜像 | `family-tree:v93-local`；镜像 ID `sha256:8d9959644623ff0c319bffd688c773451055fb110aadefd32aeb5dbaaa78e0ac` |
| jar 校验 | SHA256 `3d86341b3f4b6bf1c428734fd5e7a1ca58d8a9f11e73eb9b1ee064a4d1a53fe3`；138,000,240 字节；本地、实例、镜像内一致 |
| containerd 清单 | `sha256:604baf981301ff9f353f34baee9e6cff4943a8bae8f19541ef4debd090980d1e` |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261128_154317.sql.gz`；69,733 字节；SHA256 `e2012656f7c8f7b9c6daab74c5e0dbdafb4f6348b31035292c657ba7c3270c33`；gzip 完整、32 张表 |
| 数据库变更 | 无新增迁移；Flyway V41 `success=1`，失败迁移 0 条；32 表 / 15 家族 / 196 账号 / 17 条正式跨族链接 |
| 部署槽位 | 蓝槽 `127.0.0.1:8091`；nginx 六处上游由 8092 切换为 8091 |
| 在任版本 | `family-tree-app-blue`：`v93-local`，replicas=1；Pod Ready 1/1、0 重启 |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v92-local`，replicas=0；docker 与 containerd 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v93-20261128_154912` |

### 发布内容明细

- 基础族谱节点由横向信息卡调整为主族谱同款 64×132 竖排牌位卡，保留 14px 夫妻间距。
- 增加双线内框、左侧绶带、辈分、竖排姓名、底部性别与生卒年；在世与 deceased 使用不同纸色和墨色，缺失信息使用虚线弱化样式。
- 夫妻并排使用心形分隔，姓名过长时按字符数收缩字号；服务端返回文本继续经过 HTML 转义。
- `admin-graph.js` 缓存版本更新为 `20261128f`，普通用户主族谱渲染逻辑未改动。

### 验收结果

- 全量测试：`./mvnw -B clean package` 共 **744** 个用例，0 失败、0 错误、0 跳过。
- 产物自检：jar 内 `admin.html` 与 `admin-graph.js` 分别和仓库源文件逐字一致，SHA256 为 `81420bcd…` 与 `adef4783…`；镜像内 jar 与发布 jar 逐字一致；`node --check` 与 `git diff --check` 通过。
- 旁路验收：蓝槽 health `UP`，`admin.html` 下发 `admin-graph.js?v=20261128f`；牌位卡尺寸、双线框、绶带、deceased/missing 样式标记均存在；平台配置三开关保持 `true`。
- 接口验收：匿名访问 `/api/link-proposals`、`/api/admin/link-proposals`、`/api/admin/graph/overview` 均返回 HTTP 401 / code 401。
- 数据库验收：Flyway V41 成功标记为 1，失败迁移 0 条；32 表 / 15 家族 / 196 账号 / 17 条正式链接，与发版前基线一致。
- 生产检查：nginx 80 根路径、登录页、Admin 页、图谱脚本、配置端点均通过；公网 IP 80 对应入口与配置端点均通过。
- 会话连续性：切流前后 Redis 活跃会话均为 2，排序会话键 SHA256 均为 `0335cdf8abfcdaf3b35c8f56ef9eeb08162232510da11bdfcac598114333b582`。
- 流量切换证据：nginx 旧 8092 引用剩余 0、新 8091 引用 6；从 07:49:30 UTC 起的稳定窗口记录 46 条 `http-nio-8091` 请求、0 条 `http-nio-8092` 请求。
- 哨兵：MySQL、Redis、健康检查、登录冒烟四项通过，退出码 0；当前健康基址为 8091。
- 日志：蓝槽 Pod 07:45:39 UTC 启动后 `http-nio-8091` ERROR 新增 0 条；同期绿槽扫描器未知路径 ERROR 不计入蓝槽应用验收。

### 遗留事项

- 本次按用户要求未提交、未推送代码；当前镜像不能由某个 commit 直接复现。
- 生产平台提案开关保持既有安全默认，未在发布过程中代为开启。
- `msjzp.xyz` 仍受既有备案接入限制；公网 IP 80 验证通过，未修改 DNS、安全组或网络配置。
- 浏览器视觉验收未完成：`browser-use` CLI 不可用，未擅自切换其他浏览器自动化工具；本版完成的是静态资产内容、镜像与生产运行态验收，不声称已通过浏览器视觉回归。
- 未使用生产账号写入回归数据。

---

## v92 — 图谱基础树与节点链接数配色

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-28 15:09:13 CST / 2026-11-28 07:09:13 UTC |
| 发布内容 | 普通端与 Admin 端 Controller 分包、跨族链接提案治理随 v91 未提交批次一并发布；平台跨族图谱支持点击家族查看基础族谱，节点按当前视图跨族链接数量分级着色 |
| 代码版本 | 未提交工作区；HEAD `853795d`，v91 功能基线 `39d0f34`；用户明确要求本次不提交代码 |
| 发布镜像 | `family-tree:v92-local`；镜像 ID `sha256:19b8220532c95a7cb8553abb3cc533a9ff982357079765ffc32f9139d113ef72` |
| jar 校验 | SHA256 `943361b95bca79a4040a5e0a3d7030a457632663e0d2a648d7a04c5905246390`；137,999,567 字节，本地、实例、镜像内一致 |
| containerd 清单 | `sha256:b2cac8d126a1439b5151692462743ff8680fa7ebf5b925452fb940d9da62adb0` |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261128_150313.sql.gz`；69,704 字节；SHA256 `aec1a314f72192207eefe9c99161f2d961c0040c5ea3c14d79665f88e9d324ed`；gzip 完整、UTF-8 可读、32 表 |
| 数据库变更 | 无新增迁移；Flyway V41 `success=1`，失败迁移 0 条；32 表 / 15 家族 / 196 账号 / 17 条正式跨族链接 |
| 部署槽位 | 绿槽 `127.0.0.1:8092`；nginx 六处上游由 8091 切换为 8092 |
| 在任版本 | `family-tree-app-green`：`v92-local`，replicas=1 |
| 回滚锚 | 蓝槽 `family-tree-app-blue`：`v91-local`，replicas=0；docker 与 containerd 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v92-20261128_150913` |

### 发布内容明细

- 跨族治理图谱点击家族节点后，在当前详情区通过“基础族谱 / 跨族链接”页签切换；基础树仅展示姓名、性别、生卒年和世代。
- 基础树复用家族人物网络数据，支持夫妻并排、亲子/收养层级、多根、孤立节点与循环关系兜底，不重复渲染节点。
- 治理视图家族节点按当前可见跨族链接数量分为 `0`、`1`、`2–3`、`4–6`、`7–11`、`12+` 六档；异常节点保持红色。
- 链接类型筛选后重新计算节点颜色，图例和悬浮提示同步显示当前视图链接数、总链接数与异常数；人物网络模式保留原配色语义。
- v91 提案治理批次随本次发布：普通用户与平台管理员 Controller 分包，手工跨族链接改为双端投票提案与平台审核，正式链接撤销使用 POST。

### 验收结果

- 全量测试：`./mvnw -B clean package` 共 **744** 个用例，0 失败、0 错误、0 跳过。
- 隔离浏览器回归：提案创建、双端投票、撤回、重新同意、评论、通过、驳回和取消流程通过；基础树夫妻层级、循环兜底、文本转义和空树行为通过；六档节点颜色、异常红色、筛选重算与 tooltip 通过。未向生产写入回归数据。
- 旁路验收：绿槽 health `UP`，平台配置三开关保持 `true`，`admin.html` 下发 `admin-graph.js?v=20261128e`，基础树与链接数配色资产内容断言通过。
- 接口验收：匿名访问用户端与 Admin 端提案列表均返回 HTTP 401 / code 401。
- 数据库验收：Flyway V41 `success=1`，失败迁移 0 条，32 表；业务基线为 15 家族、196 账号、17 条正式跨族链接。
- 镜像自检：镜像层数 2，Entrypoint、User、WorkDir 与 v91 一致，镜像内 jar 摘要与发布 jar 逐字一致。
- 生产检查：nginx 80 根路径、登录页、Admin 页、图谱脚本、配置端点均通过；公网 IP 80 根路径、登录页、Admin 页、图谱脚本与配置端点均通过。
- 会话连续性：切流前后 Redis 活跃会话均为 1，会话键排序 SHA256 前后均为 `c47058b07c0ac4695e194e2917cb37d8f9e50e5fecc5aeb4a75e2e9d0aac065b`；TTL 分别为 1,777,264 与 1,797,101。
- 流量切换证据：nginx 旧端口引用 0、新端口引用 6；切流后窗口记录 28 条 `http-nio-8092`，另有 1 条旧槽在途日志；蓝槽于 15:09:59 CST 缩容后，最终窗口 49 条应用日志全部为 `http-nio-8092`，无 8091 残留。
- 哨兵：MySQL、Redis、健康检查、登录冒烟四项通过，退出码 0。
- 日志：按 UTC 切片，绿槽 07:04:55 启动至验收窗口应用 ERROR 日志新增 0 条。

### 遗留事项

- 本次按用户要求未提交、未推送代码；当前镜像不能由某个 commit 直接复现。
- 生产平台提案开关保持既有安全默认，未在发布过程中代为开启；需管理员在平台配置中显式启用后，用户才能发起提案。
- `msjzp.xyz` 的域名入口仍受既有备案接入限制；公网 IP 80 验证通过，未修改 DNS、安全组或网络配置。
- 未使用生产账号写入测试数据；生产验收采用匿名权限、健康、配置、会话键与日志证据。

---

## v91 — 跨族链接提案治理

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-28 09:32:17 CST / 2026-11-28 01:32:17 UTC |
| 发布内容 | 手工跨族关联改为「两端 N 个有效节点投票 + 平台审核」提案制；用户端与平台管理端提案页面、投票/撤回/取消/评论/审核/过期失效流程上线；普通端与 Admin 端 Controller 分包 |
| 代码版本 | 未提交工作区；基线 `39d0f34`，用户明确要求本次不提交代码 |
| 发布镜像 | `family-tree:v91-local`；镜像 ID `sha256:08bb7199b1017c726c2c174669f1ad642a419e95317892abe78a8e9e43f74821` |
| jar 校验 | SHA256 `45847f5292cd04ab1222cf8418b6bd3d4f7e3d726725b079cc30c06051ee4b1f`；137,996,984 字节，本地、实例、镜像内一致 |
| containerd 清单 | `sha256:45310c9f7617eeca84501e6af41d3b3f2e83ab666a9e1d1f4ab405cf8e5db345` |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261128_092856.sql.gz`；SHA256 `c67bb897c239ab69aa9a9df921e9426110e477d6521f4899d2880d59f8f10d03`；gzip 完整、29 表 |
| 数据库变更 | Flyway V41 成功；新增 `family_node_link_proposal`、`family_node_link_proposal_vote`、`family_node_link_proposal_event` 三表，并为 `family_node_link` 增加 `proposal_id` 列；共 32 表，迁移成功标记为 1 |
| 部署槽位 | 蓝槽 `127.0.0.1:8091`；nginx 六处上游由 8092 切换为 8091 |
| 在任版本 | `family-tree-app-blue`：`v91-local`，replicas=1 |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v90-local`，replicas=0；docker 与 containerd 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v91-20261128_093217` |

### 发布内容明细

- 家族管理员不能直接创建正式手工跨族链接，必须发起提案；正式链接在平台审核通过后建立。
- 平台最低同意数与家族要求共同决定有效门槛，取两者较大值；两端分别统计不同节点的有效投票。
- 投票账号须为对应家族的现有成员并绑定本家族节点；退出家族、解绑/换绑、节点或家族状态失效会使投票或提案失效。
- 支持提案列表与详情、同意、撤回同意、发起人取消、管理员评论、通过、驳回、到期和自动失效处理。
- 正式链接撤销改为 POST 接口；既有 `ACCOUNT` 自动链接与存量正式链接保持原状。
- 普通用户 Controller 与平台管理员 Controller 分别放入 `controller.user` 和 `controller.admin` 包，原 URL 映射保持不变，提案相关接口按新规则调整。

### 验收结果

- 全量测试：`./mvnw -B clean package` 共 **744** 个用例，0 失败、0 错误、0 跳过。
- 隔离验证：H2 Flyway V1–V41 启动成功；浏览器覆盖发起提案、双端投票、达到待审核、撤回后回退、重新同意、管理员评论与通过、驳回意见必填及驳回落库。
- 旁路验收：蓝槽 health `UP`，登录页 200，平台配置三开关保持 `true`，`index.html`/`admin.html` 下发 `20261128b` 静态版本。
- 接口验收：匿名访问用户端与 Admin 端提案列表均返回 401；前端提案资产包含新 API。
- 数据库验收：V41 `success=1`，三张新表存在且初始为空，`family_node_link.proposal_id` 列存在；业务基线为 10 家族、181 账号、8 条正式链接。
- 镜像自检：镜像层数 2，Entrypoint、User、WorkDir 与基座一致，镜像内 jar 摘要与发布 jar 逐字一致。
- 生产检查：nginx 80 根路径与登录页均 200，配置端点正常，静态版本为新版，提案接口受登录保护；公网 IP 80 根路径与登录页均 200。
- 会话连续性：切流前后 Redis 活跃会话均为 0，无活会话可对照；会话存储仍为 Redis，代码与配置未改。
- 流量切换证据：nginx 六处上游全部切至 8091，旧端口引用为 0；验收日志同时含切流前绿槽与切流后蓝槽线程，哨兵确认当前健康基址为 8091。
- 哨兵：MySQL、Redis、健康检查、登录冒烟四项通过，退出码 0。
- 日志：蓝槽启动至切流验收窗口应用 ERROR 日志新增 0 条。

### 遗留事项

- 本次按用户要求未提交、未推送代码；当前镜像不能由某个 commit 直接复现。
- 生产平台提案开关保持既有安全默认，未在发布过程中代为开启；需管理员在平台配置中显式启用后，用户才能发起提案。
- `msjzp.xyz` 的域名入口仍返回 403，属既有备案接入限制；公网 IP 80 验证通过，未修改 DNS、安全组或网络配置。
- 真实 Redis 登录后操作流已在原隔离浏览器验证中受本机 Redis 缺失限制；本次生产仅做匿名权限、健康与会话键检查，未使用生产账号写入测试数据。

---

## v90 — 邀请码短链接服务

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-27 21:48:33 CST / 2026-11-27 13:48:33 UTC |
| 发布内容 | 新增公开邀请短链 `/s/{inviteCode}`；邀请链接与二维码统一使用短地址，旧长链接保持兼容 |
| 代码版本 | `39d0f34` |
| 发布镜像 | `family-tree:v90-local`；镜像 ID `sha256:3a140de5f7eb792374fd399c4afa6c600bb07a5335098a9b3b8160421248f3ed` |
| jar 校验 | SHA256 `ac856138f23e5a40b05ceadc7957e7a47a7f15f3c016d3e181a83cc2240e6e8c`；本地、实例、镜像内一致 |
| containerd 清单 | `sha256:6a39513a515846927878bf6bc890d6d99ac521e1882dd47629d627ff78dfab83` |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261127_214242.sql.gz`；SHA256 `2ec9e57c3cb130ea195c2d94e0b7e6c6ad99398649bd5cab2f38f57d01582a99` |
| 数据库变更 | 无新增表、无迁移变更；29 表 / 10 家族 / 181 账号 / Flyway V40 |
| 部署槽位 | 绿槽 `127.0.0.1:8092`；nginx 六处上游由 8091 切换为 8092 |
| 在任版本 | `family-tree-app-green`：`v90-local`，replicas=1 |
| 回滚锚 | 蓝槽 `family-tree-app-blue`：`v89-local`，replicas=0；docker 与 containerd 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v90-20261127_214833` |

### 发布内容明细

- 有效邀请码访问 `/s/{inviteCode}` 时返回 302，跳转到 `/login.html?invite={规范邀请码}`。
- 邀请码按 `trim` 与大写规范化，大小写变体可访问；未知邀请码返回 404。
- 短链响应设置 `Cache-Control: no-store`，避免跳转结果被缓存。
- 后端生成的邀请链接、二维码及前端生成的邀请链接统一改为短地址。
- 原有 `/login.html?invite={inviteCode}` 长链接继续可用。

### 验收结果

- 全量测试：711 个用例，0 失败、0 错误、0 跳过；短链专项 13 个用例通过。
- 旁路验收：健康检查、平台配置、登录页、静态资源版本、短链有效码/大小写变体/未知码、旧长链接及业务基线均通过。
- 镜像自检：镜像层数与 v89 一致，镜像内 jar SHA256 与发布 jar 一致。
- 生产检查：入口、登录页、配置端点、短链及公网 80 均通过；公网短链最终到达 `https://msjzp.xyz/login.html?invite=665AYXS6`。
- 会话连续性：切流前后 Redis 活跃会话均为 2，切流后 TTL 分别为 1799 秒与 1732 秒。
- 流量切换证据：切流后 42 条应用日志均为 `http-nio-8092`，无 8091 残留。
- 哨兵：MySQL、Redis、健康检查、登录冒烟四项通过，退出码 0。
- 日志：切流后应用错误日志新增 0 条。

### 遗留事项

- 无。

---

## v89 — 平台管理员 A/B 图谱

| 项目 | 内容 |
|---|---|
| 发布时间 | 2026-11-27 12:28:09 CST / 2026-11-27 04:28:09 UTC |
| 发布内容 | 平台管理员 A 治理型跨族图谱与 B 单家族人物网络上线；修复跨族边颜色、异常虚线与筛选显示 |
| 代码版本 | `28c02a0`；SOP 登记 `367e647` |
| 发布镜像 | `family-tree:v89-local`；镜像 ID `sha256:14dcf6293da24f16d15b1eede4b08263ee8eb4b85a5edbda207e5e518ad1d52a` |
| jar 校验 | SHA256 `8f3e07d365afc0d1f0be6537a7ae0f3ee044c956a74093bca5cb692f9a09b0fe`；本地、实例、镜像内一致 |
| containerd 清单 | `sha256:6f1d2043ed2310f58d8e6f08cd09135f583db2a912879cab452f57a4d984a390` |
| 数据库备份 | `/opt/family-tree/backups/family_tree_20261127_110227.sql.gz`；SHA256 `b877239e31780339e5454499c2ae9984a0ffd49e3a193f659b4f6d7445864bdf` |
| 数据库变更 | 无新增表、无迁移变更；29 表 / 10 家族 / 171 账号 / Flyway V40 |
| 部署槽位 | 蓝槽 `127.0.0.1:8091`；nginx 六处上游由 8092 切换为 8091 |
| 在任版本 | `family-tree-app-blue`：`v89-local`，replicas=1 |
| 回滚锚 | 绿槽 `family-tree-app-green`：`v88-local`，replicas=0；docker 与 containerd 均保留 |
| nginx 备份 | `/etc/nginx/conf.d/family-tree.conf.bak.pre-v89-20261127_042809` |

### 发布内容明细

- A：平台管理员治理型跨族图谱，提供家族聚合边、质量巡检与问题筛选。
- B：单家族人物网络，展示族内关系与跨族 link，保持原树状渲染逻辑不变。
- 修复跨族链路按数值 `linkType` 筛选，血缘边与姻亲边使用不同颜色。
- 修复异常跨族链路的虚线样式，并支持仅查看异常链路。

### 验收结果

- 全量测试：708 个用例，0 失败、0 错误、0 跳过。
- A/B 阶段回归报告：`docs/test-report-phase-a-graph.md`、`docs/test-report-phase-b-graph.md`。
- 旁路验收：健康检查、平台配置、静态资源版本、图谱资产内容、匿名权限及业务基线均通过。
- 生产检查：入口、登录页、配置端点、图谱脚本及公网 80 均返回 200。
- 会话连续性：切流前后 Redis 活跃会话均为 1，TTL 1791 秒。
- 流量切换证据：切流后最近 80 行日志均为 `http-nio-8091`。
- 哨兵：MySQL、Redis、健康检查、登录冒烟四项通过，退出码 0。
- 日志：应用启动窗口无新增应用异常。

### 遗留事项

- 切流瞬间旧槽曾返回 1 次 `/js/ft/admin-graph.js` 404；同一探针经新槽立即返回 200 且内容核验通过，判定为切流期预期瞬态。
- 无其他未完成验收或已知发布问题。

---

## 后续版本登记模板

复制以下模板，在本节之前新增发布记录：

```markdown
## vNN — 版本摘要

| 项目 | 内容 |
|---|---|
| 发布时间 | YYYY-MM-DD HH:mm:ss CST / YYYY-MM-DD HH:mm:ss UTC |
| 发布内容 | 用户可读的功能、修复或配置变更摘要 |
| 代码版本 | commit SHA |
| 发布镜像 | family-tree:vNN-local；镜像 ID SHA256 |
| jar 校验 | SHA256；本地、实例、镜像内是否一致 |
| containerd 清单 | SHA256 |
| 数据库备份 | 实例路径；大小；SHA256 |
| 数据库变更 | 无 / Flyway 版本；是否新增表；是否破坏性迁移 |
| 部署槽位 | 蓝槽 8091 / 绿槽 8092；nginx 切换方向 |
| 在任版本 | Deployment 名称；镜像；replicas |
| 回滚锚 | Deployment 名称；镜像；replicas |
| nginx 备份 | 配置备份路径 |

### 发布内容明细

- 功能或修复项 1
- 功能或修复项 2

### 验收结果

- 全量测试：数量与结果
- 回归报告：仓库相对路径
- 旁路验收：结果
- 生产检查：入口、公网与关键端点结果
- 会话连续性：活跃会话对照或说明无活会话可测
- 流量切换证据：线程名或请求证据
- 哨兵与日志：结果

### 遗留事项

- 未完成验收、已知问题或预期瞬态；没有则写“无”
```
