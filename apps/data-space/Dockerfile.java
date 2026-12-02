# ---- Build Stage ----
FROM mcr.microsoft.com/openjdk/jdk:21-ubuntu AS build
WORKDIR /app
COPY java/ship_odms/ .
# 표준 모델 명세의 단일 원본(shared/standard-model)을 빌드에 넣는다. compose 의 additional_contexts(stdmodel)로 받는다.
COPY --from=stdmodel openapi.yaml /shared/openapi.yaml
RUN ./gradlew build --no-daemon -PopenapiSrc=/shared/openapi.yaml

# ---- JRE Extract Stage ----
FROM mcr.microsoft.com/openjdk/jdk:21-ubuntu AS jre-extract
RUN jlink \
    --add-modules java.base,java.sql,java.logging,java.desktop,java.naming,java.management,java.security.jgss,java.instrument,java.compiler,jdk.unsupported \
    --output /javaruntime \
    --strip-debug --compress=2 --no-header-files --no-man-pages

# ---- Runtime Stage ----
FROM ubuntu:22.04
ENV LANG C.UTF-8
ENV JAVA_HOME=/opt/java/openjdk
ENV PATH="$JAVA_HOME/bin:$PATH"
# 환경변수 전달
ENV CODESPACE_NAME="${CODESPACE_NAME}"
ENV GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN="${GITHUB_CODESPACES_PORT_FORWARDING_DOMAIN}"

# JRE 복사
COPY --from=jre-extract /javaruntime $JAVA_HOME

# 앱 복사
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar

# DB 파일(ship_odms.db)은 앱이 기동할 때 SQLite JDBC 가 만들고 Hibernate(ddl-auto=update)가 표를 만든다.
# compose 에서는 호스트의 DB 파일을 이 경로에 마운트한다.
# 예전에는 여기서 apt 로 sqlite3 를 설치해 빈 DB 를 만들었으나, 컨테이너 안에서 sqlite3 명령을 쓰는 곳이 없고
# 소스가 바뀔 때마다 Ubuntu 패키지 저장소에 접속해야 해서(저장소가 막힌 네트워크에서 빌드 실패) 없앴다(2026-11-30).

EXPOSE 8088
CMD ["sh", "-c", "java -jar app.jar"]
