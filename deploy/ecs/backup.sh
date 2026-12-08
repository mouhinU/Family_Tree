#!/usr/bin/env bash
# 族谱管理系统 — ECS 每日数据库备份
#
# 与 deploy/scripts/backup.sh 的区别：那份面向宿主机装了 mysql 客户端的 compose 部署，
# 本份面向 ECS 的**宿主原生 mysqld**（2026-12-06 数据面切换后的现网真源，见 RELEASE-SOP.md §16）。
#
# 备份目标由 FT_BACKUP_TARGET 选择：
#   native（默认）  systemd mysqld，端口 127.0.0.1:3306，datadir=/data/mysql-native；
#                   root 凭据取自 /root/.my.cnf（mode 600，keys=user/password/socket），走 unix socket。
#   container       compose 栈的 family-tree-mysql —— 切换后是**冻结回滚锚**，默认不备份；
#                   仅在需要复核锚点内容时显式 FT_BACKUP_TARGET=container。
# 默认值必须是 native：切换后应用只写宿主库，若 cron 继续 dump 容器，就会每天产出一份越放越旧的
# 死副本、而 backups 目录看起来「备份正常」——真正的数据在无人 dump 的那一侧。
#
# 安装（ecs-setup.sh 部署完后手工执行一次）：
#   crontab -u root -e
#   0 3 * * * /opt/family-tree/backup.sh >> /var/log/family-tree-backup.log 2>&1
#
# 配置快照由 FT_BACKUP_CONFIG 选择：on（默认）额外产出 config-<ts>.tar.gz，含 grafana.db、
#   告警与抓取规则、nginx/k8s 清单与 env、自建 systemd 单元、root crontab；off 只跑库。
#   该 tar 含明文凭据，只落本机同盘（见下方「配置快照」段注释）。
#
# 注意：备份文件与数据库在同一块盘（/dev/vdb1 -> /data，backups 经 bind 露在 /opt/family-tree/backups）。
# 只靠这个文件不等于有异地副本，请另外在 ECS 控制台配自动快照策略，或把 backups 目录同步到 OSS。
set -euo pipefail

BACKUP_DIR=${BACKUP_DIR:-/opt/family-tree/backups}
RETENTION_DAYS=${RETENTION_DAYS:-7}
TARGET=${FT_BACKUP_TARGET:-native}
TS=$(date +%Y%m%d_%H%M%S)

mkdir -p "${BACKUP_DIR}"
umask 077

case "${TARGET}" in
native)
    command -v mysqldump >/dev/null 2>&1 || { echo "[$(date '+%F %T')] 失败：宿主没有 mysqldump"; exit 1; }
    [ -r /root/.my.cnf ] || { echo "[$(date '+%F %T')] 失败：读不到 /root/.my.cnf（原生 root 凭据来源，别在命令行里写口令）"; exit 1; }
    # --set-gtid-purged=OFF：dump 里不含 GTID 语句，同版本可直接回灌
    mysqldump --protocol=socket --single-transaction --routines --triggers --events \
      --set-gtid-purged=OFF --default-character-set=utf8mb4 family_tree \
      2>/dev/null | gzip > "${BACKUP_DIR}/family_tree_native_${TS}.sql.gz"
    ;;
container)
    command -v docker >/dev/null 2>&1 || { echo "[$(date '+%F %T')] 失败：FT_BACKUP_TARGET=container 但宿主没有 docker"; exit 1; }
    docker exec family-tree-mysql sh -c \
      'exec mysqldump --single-transaction --routines --triggers --events --set-gtid-purged=OFF --default-character-set=utf8mb4 -uroot -p"$MYSQL_ROOT_PASSWORD" family_tree' \
      2>/dev/null | gzip > "${BACKUP_DIR}/family_tree_container_${TS}.sql.gz"
    ;;
*)
    echo "[$(date '+%F %T')] 失败：FT_BACKUP_TARGET=${TARGET} 既不是 native 也不是 container"
    exit 1
    ;;
esac

OUT="${BACKUP_DIR}/family_tree_${TARGET}_${TS}.sql.gz"
SIZE=$(du -h "${OUT}" | cut -f1)
TABLES=$(gzip -dc "${OUT}" | grep -c "^CREATE TABLE")
# 空备份比没备份更危险：gzip 成功但内容是空的，只有这里能发现
[ "${TABLES}" -gt 0 ] || { echo "[$(date '+%F %T')] 备份异常：CREATE TABLE 计数为 0"; exit 1; }
echo "[$(date '+%F %T')] 备份成功 family_tree_${TARGET}_${TS}.sql.gz size=${SIZE} tables=${TABLES}"

find "${BACKUP_DIR}" -name "family_tree_*.sql.gz" -mtime +"${RETENTION_DAYS}" -delete
echo "[$(date '+%F %T')] 当前保留 $(ls -1 "${BACKUP_DIR}" | wc -l) 份（${RETENTION_DAYS} 天内）"

# ---------------------------------------------------------------------------
# 配置快照：数据库之外唯一不可再生的状态
#
# 为什么这些文件算"数据"而不是"仓库的副本"：
#   - /var/lib/grafana/grafana.db 是仪表盘、数据源、用户与口令的唯一真源。口令轮换走
#     PUT /api/user/password，只落 db 不落 grafana.ini（该文件仍是发行版出厂件）。
#   - /opt/family-tree/k8s/green.env 与 .env/.sms.env/.monitoring.env 的上游真源
#     （`docker inspect family-tree-app`）已随 §17 批次 E 的 docker 退役消失，本机这份即唯一副本。
#   - /etc/prometheus/family-tree-alerts.yml 现网与仓库曾分叉（告警判定改过 max by (job)）。
# 缺了这些，恢复出来的只有库和镜像：监控栈与部署面得从头重猜。
#
# ⚠️ 该 tar 含明文凭据（scrape-token 与三个 env 文件），只允许落本机同盘。
#    任何异地同步（OSS / 快照跨区）必须先加密或排除本件，否则等于把密钥搬到第二处。
# ---------------------------------------------------------------------------
CONFIG_TARGET=${FT_BACKUP_CONFIG:-on}
if [ "${CONFIG_TARGET}" = "on" ]; then
    CONFIG_CANDIDATES=(
        etc/prometheus/prometheus.yml
        etc/prometheus/family-tree-alerts.yml
        etc/prometheus/scrape-token
        etc/grafana/grafana.ini
        etc/grafana/provisioning
        var/lib/grafana/grafana.db
        var/lib/grafana/dashboards
        etc/my.cnf.d/zz-family-tree.cnf
        etc/redis.conf
        etc/nginx/conf.d/family-tree.conf
        opt/family-tree/k8s/deployment-blue.yaml
        opt/family-tree/k8s/deployment-green.yaml
        opt/family-tree/k8s/green.env
        opt/family-tree/.env
        opt/family-tree/.sms.env
        opt/family-tree/.monitoring.env
        etc/systemd/system/prometheus.service
        etc/systemd/system/grafana-server.service
        etc/systemd/system/ft-boot-recover.service
        etc/systemd/system/buildkitd.service
    )
    PRESENT=()
    for rel in "${CONFIG_CANDIDATES[@]}"; do
        [ -e "/${rel}" ] && PRESENT+=("${rel}")
    done
    # set -u 下空数组展开会直接报错，先把"一个都不存在"这种异常形态挡在这里
    [ "${#PRESENT[@]}" -gt 0 ] || { echo "[$(date '+%F %T')] 备份异常：配置候选项在本机一个都不存在"; exit 1; }
    # 必须齐的锚点：缺任一即说明快照已退化，不能只报"成功"
    for anchor in var/lib/grafana/grafana.db opt/family-tree/k8s/green.env etc/prometheus/family-tree-alerts.yml; do
        contains=0
        for p in "${PRESENT[@]}"; do [ "${p}" = "${anchor}" ] && contains=1; done
        [ "${contains}" = "1" ] || { echo "[$(date '+%F %T')] 备份异常：配置锚点缺失 /${anchor}"; exit 1; }
    done

    STAGE=$(mktemp -d)
    trap 'rm -rf "${STAGE}"' EXIT
    crontab -l -u root >"${STAGE}/root.crontab" 2>/dev/null || : >"${STAGE}/root.crontab"
    CONF_OUT="${BACKUP_DIR}/config-${TS}.tar.gz"
    # -C / 让成员名不带前导斜杠；GNU tar 的多个 -C 按参数顺序生效，故暂存目录放最后
    tar -czf "${CONF_OUT}" -C / "${PRESENT[@]}" -C "${STAGE}" root.crontab
    chmod 600 "${CONF_OUT}"
    MEMBERS=$(tar tzf "${CONF_OUT}" | wc -l)
    # 反证口径：空 tar / 只含 crontab 的 tar 会被这两条挡下
    [ "${MEMBERS}" -gt "${#PRESENT[@]}" ] || { echo "[$(date '+%F %T')] 备份异常：配置快照成员数 ${MEMBERS} 未超过源条目数 ${#PRESENT[@]}"; exit 1; }
    gzip -t "${CONF_OUT}" || { echo "[$(date '+%F %T')] 备份异常：配置快照 gzip 校验失败"; exit 1; }
    echo "[$(date '+%F %T')] 配置成功 config-${TS}.tar.gz sources=${#PRESENT[@]} members=${MEMBERS} size=$(du -h "${CONF_OUT}" | cut -f1)"
    find "${BACKUP_DIR}" -name "config-*.tar.gz" -mtime +"${RETENTION_DAYS}" -delete
elif [ "${CONFIG_TARGET}" = "off" ]; then
    echo "[$(date '+%F %T')] 配置快照按 FT_BACKUP_CONFIG=off 跳过（grafana.db 与 env 不在数据库备份里）"
else
    echo "[$(date '+%F %T')] 失败：FT_BACKUP_CONFIG=${CONFIG_TARGET} 既不是 on 也不是 off"
    exit 1
fi
