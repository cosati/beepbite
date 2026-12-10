# syntax=docker/dockerfile:1
# Build this image on the desktop, never on the Pi (see docs/deployment.md).
# The jar does not depend on the CPU, so the build stage runs on the build machine's own
# platform. Only the runtime stage uses the target platform (linux/arm64 for the Pi), and it
# runs no commands, so no emulation is needed.

FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B -q -DskipTests package \
    && cp target/backend-*.jar /app.jar

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app.jar app.jar
USER nobody
EXPOSE 8080
# JVM memory flags are set with JAVA_TOOL_OPTIONS in deploy/docker-compose.yml.
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
