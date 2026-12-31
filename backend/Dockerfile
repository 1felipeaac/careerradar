# ==============================================================================
# CareerRadar Backend - Multi-Stage Production Dockerfile
# Stage 1: Build Spring Boot executable JAR with Maven + Eclipse Temurin JDK 21
# Stage 2: Minimal Alpine JRE 21 runtime with non-root user and healthcheck
# ==============================================================================

FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /workspace

# Leverage Docker layer caching for Maven dependencies
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# Copy source and build fat JAR (tests are validated in CI / mvn verify)
COPY src ./src
RUN mvn -B package -DskipTests && \
    find target -maxdepth 1 -type f -name '*.jar' ! -name '*-plain.jar' -exec cp {} /workspace/app.jar \;

FROM eclipse-temurin:21-jre-alpine AS runtime

# Create dedicated non-root system group and user
RUN addgroup -S careerradar && \
    adduser -S -G careerradar -h /app -s /sbin/nologin careerradar

WORKDIR /app

COPY --from=builder --chown=careerradar:careerradar /workspace/app.jar /app/app.jar

USER careerradar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=5s --start-period=45s --retries=3 \
    CMD wget -q -O /dev/null http://127.0.0.1:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-Djava.security.egd=file:/dev/./urandom", "-jar", "/app/app.jar"]
