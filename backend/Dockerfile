# syntax=docker/dockerfile:1
# Backend image: built by CI (`docker build backend`) after the tests have passed, so the build skips them.
# Two stages, like a Maven build followed by a slim runtime: the JDK builds the jar, only the JRE runs it.

FROM eclipse-temurin:25.0.5.1_2-jdk-alpine-3.24 AS build
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Dependencies in their own layer: changing the code does not download them again
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp dependency:go-offline
COPY src src
# Spring Boot's layered jar unpacked into layers (libraries, loader, snapshots, application) — a new version
# changes only the application layer, the server downloads only that
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp package -DskipTests \
    && java -Djarmode=tools -jar target/orlik-manager-*.jar extract --layers --launcher --destination /extracted

FROM eclipse-temurin:25.0.5.1_2-jre-alpine-3.24
RUN addgroup -S orlik && adduser -S -G orlik orlik
WORKDIR /app
COPY --from=build /extracted/dependencies/ ./
COPY --from=build /extracted/spring-boot-loader/ ./
COPY --from=build /extracted/snapshot-dependencies/ ./
COPY --from=build /extracted/application/ ./
USER orlik
EXPOSE 8081
# Heap up to 75 % of the container's memory limit (compose: mem_limit)
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "org.springframework.boot.loader.launch.JarLauncher"]
