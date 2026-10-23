# syntax=docker/dockerfile:1

# ---- build ----
FROM eclipse-temurin:21-jdk-noble AS build
WORKDIR /workspace

# 의존성 레이어: 빌드 스크립트가 바뀌지 않으면 캐시를 재사용한다.
# `gradle dependencies` 는 메타데이터만 받으므로, 모든 configuration 을 resolve 해서 jar 까지 받아 둔다.
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
COPY <<'EOF' /tmp/resolve-dependencies.gradle
allprojects {
    def resolvable = configurations.matching { it.canBeResolved }
    tasks.register('resolveDependencies') {
        doLast { resolvable.each { it.resolve() } }
    }
}
EOF
RUN chmod +x gradlew \
    && ./gradlew resolveDependencies --no-daemon --quiet --init-script /tmp/resolve-dependencies.gradle

COPY src ./src
# 테스트는 CI 의 별도 단계에서 실행한다.
RUN ./gradlew bootJar --no-daemon --quiet \
    && find build/libs -name '*.jar' ! -name '*-plain.jar' -exec cp {} application.jar \; \
    && java -Djarmode=tools -jar application.jar extract --layers --destination extracted

# ---- runtime ----
FROM eclipse-temurin:21-jre-noble
WORKDIR /app

RUN groupadd --system --gid 10001 spring \
    && useradd --system --uid 10001 --gid spring --no-create-home --shell /usr/sbin/nologin spring

# 자주 바뀌지 않는 레이어부터 복사해 서버 pull 크기를 줄인다.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

ENV TZ=Asia/Seoul \
    JVM_MAX_RAM_PERCENTAGE=60.0 \
    JAVA_OPTS=""

USER spring:spring
EXPOSE 8080

# 힙은 컨테이너 메모리 한도의 JVM_MAX_RAM_PERCENTAGE(%)로 잡는다. 비어 있으면 60%.
# (compose 가 값 없는 변수를 넘기면 위 ENV 기본값까지 지워지므로 여기서 한 번 더 기본값을 둔다)
# JAVA_OPTS 에 -Xmx 를 주면 그 값이 우선한다.
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=${JVM_MAX_RAM_PERCENTAGE:-60.0} -XX:+ExitOnOutOfMemoryError -Duser.timezone=Asia/Seoul ${JAVA_OPTS} -jar /app/application.jar"]
