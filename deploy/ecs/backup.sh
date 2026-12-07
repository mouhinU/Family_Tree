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
