# The backend only; players run the game itself on their own computer.
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
# The wrapper pins the Gradle version, so the image builds with the same one as your machine.
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN sh ./gradlew --no-daemon --version
COPY rules ./rules
COPY backend/build.gradle.kts ./backend/
COPY backend/src/main ./backend/src/main
COPY client/build.gradle.kts ./client/
RUN sh ./gradlew --no-daemon :backend:installDist

FROM eclipse-temurin:21-jre-alpine
RUN adduser -D -u 10001 game
WORKDIR /app
COPY --from=build /src/backend/build/install/backend/ ./
USER game
EXPOSE 8080
HEALTHCHECK --interval=15s --timeout=5s --start-period=20s CMD wget -qO- http://127.0.0.1:8080/ready || exit 1
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-XX:+ExitOnOutOfMemoryError", "-cp", "/app/lib/*", "com.hilthongames.towerdefense.backend.Main"]
