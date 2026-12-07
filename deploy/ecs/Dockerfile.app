# 发版镜像配方：只换 jar 层，基座固定为 family-tree:app-base（192MB 单层，来历见 RELEASE-SOP §4c）。
# 在实例侧构建，不在本机：基座只存在于实例的 containerd k8s.io 命名空间。
# 写法保持与旧 `printf "FROM …\nCOPY app.jar /app/app.jar\n"` 逐字等价，改动即等价性破坏。
# 仓库根 Dockerfile 是完整的 Maven 多阶段构建（需 eclipse-temurin/gcr.io），本机与实例都拉不动那两个基座，发版不走它。
FROM docker.io/library/family-tree:app-base
COPY app.jar /app/app.jar
