# ============================================================
# Root Dockerfile for platforms (e.g. Render Web Service) that
# build from the repository root without setting rootDir: backend.
# Mirrors backend/Dockerfile.
# ============================================================

# ============================================================
# Stage 1: Build Spring Boot application
# ============================================================
FROM maven:3.9.9-eclipse-temurin-17 AS builder

WORKDIR /app

# Copy Maven configuration first for better Docker layer caching
COPY backend/pom.xml .

# Download dependencies, retrying transient Maven Central rate limits (HTTP 429).
RUN mvn -B \
    -Daether.transport.http.retryHandler.count=5 \
    -Daether.transport.http.retryHandler.interval=5000 \
    -Daether.transport.http.retryHandler.intervalMax=60000 \
    dependency:go-offline

# Copy source code
COPY backend/src ./src

# Build application
RUN mvn -B \
    -Daether.transport.http.retryHandler.count=5 \
    -Daether.transport.http.retryHandler.interval=5000 \
    -Daether.transport.http.retryHandler.intervalMax=60000 \
    clean package -DskipTests


# ============================================================
# Stage 2: Run Spring Boot application
# ============================================================
FROM eclipse-temurin:17-jre-alpine AS runner

WORKDIR /app

# Create non-root user
RUN addgroup -S spring && adduser -S spring -G spring

# Copy generated JAR (exclude any *.jar.original left by the Spring Boot repackage)
COPY --from=builder /app/target/backend-*.jar app.jar

# Use non-root user
USER spring:spring

# Spring Boot port inside container
EXPOSE 8080

ENV SERVER_PORT=8080
ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:MaxRAMPercentage=75.0 -XX:TieredStopAtLevel=1 -Djava.security.egd=file:/dev/urandom"

ENTRYPOINT ["java", "-jar", "app.jar"]
