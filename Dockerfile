FROM bellsoft/liberica-openjdk-debian:17.0.11-cds
MAINTAINER bingo
ADD simulation-system-0.0.1-SNAPSHOT.jar simulation-system-0.0.1-SNAPSHOT.jar
EXPOSE 9401
ENTRYPOINT sh -c "java $JAVA_OPTS -jar simulation-system-0.0.1-SNAPSHOT.jar --server.port=9401"