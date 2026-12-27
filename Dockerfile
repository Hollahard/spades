FROM eclipse-temurin:21-jdk-jammy AS builder

WORKDIR /app
COPY gradlew settings.gradle.kts build.gradle.kts gradle.properties ./
COPY gradle ./gradle
COPY core ./core
COPY server ./server

RUN sed -i '/^org\.gradle\.java\.home=/d' gradle.properties \
    && sed -i 's/\r$//' gradlew \
    && chmod +x gradlew \
    && SERVER_ONLY=true ./gradlew :server:installDist --no-daemon --no-configuration-cache

FROM eclipse-temurin:21-jre-jammy

WORKDIR /app
COPY --from=builder /app/server/build/install/server ./

ENV PORT=8080
EXPOSE 8080

CMD ["./bin/server"]
