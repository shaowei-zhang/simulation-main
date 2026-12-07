FROM bellsoft/liberica-openjdk-debian:17.0.11-cds

LABEL maintainer="bingo" \
      org.opencontainers.image.title="simulation-system" \
      org.opencontainers.image.description="能源楼仿真系统后端（Spring Boot 4 + PostgreSQL）"

# TZ：容器默认 UTC，日志时间会比北京时间晚 8 小时，排查问题时极易看错。
# 这里给的是「容器环境的默认值」，与 application.yaml 里的 ${VAR:默认值} 一一对应，
# 优先级：docker run -e / compose environment > 本 ENV > yaml 里写的默认值。
ENV TZ=Asia/Shanghai \
    LANG=C.UTF-8 \
    SPRING_PROFILES_ACTIVE=dev \
    SERVER_PORT=9401 \
    APP_IMAGE_DIR=/home/baker/apps/simulation-system/img \
    DB_URL="jdbc:postgresql://10.100.23.42:5433/postgres?useUnicode=true&characterEncoding=utf8&useSSL=true&autoReconnect=true&reWriteBatchedInserts=true" \
    DB_USER=baker \
    DB_PASSWORD=baker \
    JAVA_OPTS="-Xms512m -Xmx1536m -XX:+UseG1GC -XX:+HeapDumpOnOutOfMemoryError"

WORKDIR /home/baker/apps/simulation-system

# 只拷 jar，且重命名为 app.jar：
#   1) 版本号变了不用改 ENTRYPOINT
#   2) COPY 比 ADD 明确（ADD 会自动解压 tar / 下载 URL，这里不需要）
#   3) 必须是 mvn package 产出的「fat jar」，即含 BOOT-INF/ 目录，
#      否则启动直接报 no main manifest attribute
COPY target/simulation-system-0.0.1-SNAPSHOT.jar app.jar

# 图片落盘目录。只创建，**不要**写 VOLUME：
#   VOLUME 会让 docker run 自动创建一个匿名卷，看起来"数据已持久化"，
#   但 docker compose up --build / docker rm 之后，新容器绑定的是新的空匿名卷，
#   图片整体消失 —— 线上 /api/images/* 全部 404 的典型原因。
#   持久化必须由 docker run -v 或 docker-compose 的 volumes 显式指定。
RUN mkdir -p /home/baker/apps/simulation-system/img

EXPOSE 9401

# exec：让 java 成为 1 号进程，docker stop 才能收到 SIGTERM 走优雅停机，
#       否则 sh 收信号后直接退出，java 被强杀，正在写库的事务可能中断。
# 所有 --xxx 启动参数都改由上面的环境变量提供，由 application.yaml 的
# ${VAR:默认值} 读取。好处：配置只有一处来源，不会出现「命令行参数覆盖了 yaml，
# 改 yaml 却不生效」这种排查半天的问题。
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
