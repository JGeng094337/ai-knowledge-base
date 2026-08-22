FROM eclipse-temurin:21-jre

WORKDIR /app

# KNOWLEDGE_POINT：这个 Dockerfile 不在容器里执行 Maven 打包。
# 先在宿主机执行：mvnw.cmd -DskipTests package
# 然后 Docker 构建时把 target 目录下已经生成的 jar 复制进镜像。
COPY target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
