# =====================================================================
# Stage 1: 使用 Maven 构建 Spring Boot 可执行 JAR
# 构建上下文为仓库根目录（由 docker-compose.yml 指定 context: .）
# =====================================================================
FROM maven:3.9.9-eclipse-temurin-17 AS builder

WORKDIR /build

COPY backend/pom.xml ./pom.xml
RUN mvn -B -q dependency:go-offline

COPY backend/src ./src
RUN mvn -B -DskipTests clean package

# =====================================================================
# Stage 2: 轻量运行时（JDK 17 + Node.js 22，支持云端直接拉起 STDIO MCP）
# =====================================================================
FROM eclipse-temurin:17-jre-jammy

ENV TZ=Asia/Shanghai

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl ca-certificates gnupg tzdata \
    && mkdir -p /etc/apt/keyrings \
    && curl -fsSL https://deb.nodesource.com/gpgkey/nodesource-repo.gpg.key \
       | gpg --dearmor -o /etc/apt/keyrings/nodesource.gpg \
    && echo "deb [signed-by=/etc/apt/keyrings/nodesource.gpg] https://deb.nodesource.com/node_22.x nodistro main" \
       > /etc/apt/sources.list.d/nodesource.list \
    && apt-get update \
    && apt-get install -y --no-install-recommends nodejs \
    && ln -snf /usr/share/zoneinfo/$TZ /etc/localtime \
    && echo $TZ > /etc/timezone \
    && rm -rf /var/lib/apt/lists/*

WORKDIR /app

COPY --from=builder /build/target/*.jar /app/app.jar
COPY tools /app/tools

RUN mkdir -p /app/uploads

EXPOSE 8080

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]
