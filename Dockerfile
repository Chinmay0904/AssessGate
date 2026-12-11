# ---------- build stage ----------
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build

# Dependencies are resolved in their own layer so source changes do not re-download the world.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -DskipTests package

# ---------- runtime stage ----------
FROM eclipse-temurin:21-jre
WORKDIR /app

RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && groupadd --system assessify \
    && useradd --system --gid assessify assessify \
    && mkdir -p /app && chown -R assessify:assessify /app

COPY --from=build /build/target/assessify.jar /app/assessify.jar

USER assessify
EXPOSE 8080

ENV JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.security.egd=file:/dev/./urandom" \
    SPRING_PROFILES_ACTIVE=prod \
    SERVER_PORT=8080 \
    THYMELEAF_CACHE=true

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=5 \
    CMD ["sh", "-c", "curl -fsS http://127.0.0.1:8080/login >/dev/null || exit 1"]

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/assessify.jar"]
