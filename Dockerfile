FROM node:22-alpine AS web-builder

WORKDIR /web
COPY web/package.json web/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY web/ ./
RUN npm run build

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
COPY --from=web-builder /web/dist ./web/dist

ENV PORT=8080
EXPOSE 8080

CMD ["./bin/server"]
