# syntax=docker/dockerfile:1
# Build once per code revision; deploy by digest. Configuration is supplied at runtime (Helm ConfigMap).
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle build.gradle gradle.properties ./
COPY gradle gradle
RUN chmod +x gradlew && ./gradlew --no-daemon --quiet --version
COPY src src
COPY api api
RUN ./gradlew --no-daemon --quiet shadowJar

FROM eclipse-temurin:25-jre
RUN groupadd --system --gid 10001 hello \
    && useradd --system --uid 10001 --gid hello --no-create-home --shell /usr/sbin/nologin hello
WORKDIR /app
COPY --from=build --chown=10001:10001 /src/build/libs/hello-0.1-all.jar /app/app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-jar", "/app/app.jar"]
