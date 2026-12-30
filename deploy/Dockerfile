# =====================================================================
#  后端镜像：多阶段构建（Maven 编译 -> JRE 运行）
#  构建上下文必须是项目根目录（含 backend/ 与 sql/）：
#     docker build -f deploy/Dockerfile -t campus-lost-found:1.0.0 .
# =====================================================================

# ---------- 构建阶段 ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# 先只拷 pom，利用 Docker 层缓存：依赖不变时不必每次重新下载
COPY backend/pom.xml ./
RUN mvn -B -q dependency:go-offline

# 再拷源码编译
COPY backend/src ./src
RUN mvn -B -q clean package -DskipTests

# ---------- 运行阶段 ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

# 时区：容器默认 UTC，会让日志时间与业务时间差 8 小时
RUN apk add --no-cache tzdata \
    && cp /usr/share/zoneinfo/Asia/Shanghai /etc/localtime \
    && echo "Asia/Shanghai" > /etc/timezone

# 非 root 运行，降低容器逃逸风险
RUN addgroup -S app && adduser -S -G app app \
    && mkdir -p /app/logs /data/campus-lost-found/uploads \
    && chown -R app:app /app /data

COPY --from=build --chown=app:app /build/target/*.jar /app/app.jar

USER app
ENV TZ=Asia/Shanghai \
    SPRING_PROFILES_ACTIVE=prod \
    UPLOAD_DIR=/data/campus-lost-found/uploads \
    LOG_FILE=/app/logs/campus-lost-found.log

EXPOSE 8080

# 存活探针：容器内没有 curl，用 alpine 自带的 busybox wget
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s --retries=3 \
    CMD wget -qO- http://127.0.0.1:8080/api/probe/health > /dev/null || exit 1

# 容器里 PID 1 需要能正确接收 SIGTERM 才会优雅停机
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]
