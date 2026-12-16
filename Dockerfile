FROM gradle:8.14-jdk21 AS build
WORKDIR /src
COPY settings.gradle.kts build.gradle.kts ./
COPY src/main ./src/main
RUN gradle --no-daemon installDist

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -u 10001 game
WORKDIR /app
COPY --from=build /src/build/install/game-backend/ ./
USER game
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=20s CMD wget -qO- http://127.0.0.1:8080/ready || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-cp", "/app/lib/*", "com.hilthongames.backend.Main"]
