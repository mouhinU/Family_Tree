#!/bin/sh
# ft-release-check.sh — 发版过程中的状态复查（只读）
# 用法：sh /tmp/ft-release-check.sh      （放在实例上跑，避免 workbench exec 的单行引号地狱）
#
# 2026-12-06 数据面切到宿主原生 mysqld 后，本脚本的库读数改走原生（见 RELEASE-SOP.md §16）。
# 原先的 `docker exec family-tree-mysql` 读的是冻结回滚锚：Flyway 顶版与行数永远停在切换那一刻，
# 发版后拿它对照会误判成「迁移没跑」。口令来自 /root/.my.cnf，不在命令行里出现。
# 2026-12-07 §17 批次 D：所有 docker 段改为「有 docker 才查」——批次 E 卸掉 dockerd 后本脚本仍要能跑完，
# 且镜像清单的真源是 `k3s ctr -n k8s.io images ls`（发版链已改 buildkit 直写该命名空间，见 §4c）。
Q() {
  mysql -N --default-character-set=utf8mb4 -e "$1" 2>/dev/null
}

echo "=== 数据面真源（应为 /data/mysql-native，非容器）"
Q "SELECT CONCAT('server=', VERSION(), '  datadir=', @@datadir, '  port=', @@port, '  host=', @@hostname);"

echo "=== 镜像与容器（k3s containerd 为真源；docker 段仅批次 E 之前有输出）"
k3s ctr -n k8s.io images ls 2>/dev/null | awk '/family-tree/ {print $1, $3}' || echo "k3s ctr 取不到镜像"
if command -v docker >/dev/null 2>&1; then
    docker images 2>/dev/null | grep -E "flyway|family-tree" | awk '{print $1":"$2, $3}'
    docker ps -a --format '{{.Names}}\t{{.Status}}\t{{.Image}}' 2>/dev/null | grep family-tree
fi

echo "=== Flyway 历史（V7 / 顶部版本）"
# 顶部版本必须按 installed_rank 取：version 是 VARCHAR，字符串序 '9' > '40'
Q "SELECT version,checksum,success,description FROM family_tree.flyway_schema_history WHERE version IN ('7') OR installed_rank=(SELECT MAX(installed_rank) FROM family_tree.flyway_schema_history);"

echo "=== 业务基线（表数 / family / account / max(id) / 最新家族名）"
Q "SELECT (SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='family_tree'), (SELECT COUNT(*) FROM family_tree.family), (SELECT COUNT(*) FROM family_tree.account), (SELECT MAX(id) FROM family_tree.family), (SELECT name FROM family_tree.family ORDER BY id DESC LIMIT 1);"

echo "=== 丧偶列是否存在（V7 的效果）"
Q "SELECT COLUMN_NAME,COLUMN_TYPE,COLUMN_DEFAULT FROM information_schema.columns WHERE table_schema='family_tree' AND table_name='family_relation' AND column_name='is_widowed';"

echo "=== 对外与内部健康"
# 应用端口从 nginx 反代现取（k3s 蓝绿在任交替，写死 8090 在 compose 退役后恒 000）。
# awk 取第 2 列：uniq -c 的行是「计数 端口」，用 tr -dc '0-9' 会粘成 68091 这种假端口。
AP=$(grep -oE '127\.0\.0\.1:809[0-9]' /etc/nginx/conf.d/family-tree.conf 2>/dev/null | sed 's/.*://' | sort | uniq -c | sort -rn | head -1 | awk '{print $2}')
echo "nginx 反代在任端口=${AP:-未取到}"
[ -n "$AP" ] && { echo -n "app_health_${AP}="; curl -s -o /dev/null -w '%{http_code} ' --max-time 8 "http://127.0.0.1:$AP/actuator/health"; echo; }
echo -n "app_health_8090="; curl -s -o /dev/null -w '%{http_code} ' --max-time 8 http://127.0.0.1:8090/actuator/health; echo "（compose 退役后 000 属预期）"
echo -n "nginx_80="; curl -s -o /dev/null -w '%{http_code} ' --max-time 8 http://127.0.0.1/; echo
echo -n "nginx_443_ip="; curl -sk -o /dev/null -w '%{http_code} ' --max-time 8 https://127.0.0.1/; echo

echo "=== 应用日志尾部（compose 在任取 docker logs，否则取 k3s 在任槽）"
if command -v docker >/dev/null 2>&1 && [ "$(docker inspect -f '{{.State.Running}}' family-tree-app 2>/dev/null)" = "true" ]; then
    docker logs --tail 15 family-tree-app 2>&1 | tail -15
    echo "host 日志（同一 hostPath，k3s pod 也写这儿）：$(ls -t /opt/family-tree/logs 2>/dev/null | head -1)"
else
    k3s kubectl -n prod logs deploy/family-tree-app-blue --tail=15 2>/dev/null \
      || k3s kubectl -n prod logs deploy/family-tree-app-green --tail=15 2>/dev/null \
      || echo "两个槽都取不到日志（都在 replicas=0？先看 deploy 行数）"
    ls -t /opt/family-tree/logs 2>/dev/null | head -2
fi
