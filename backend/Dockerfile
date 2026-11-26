# Build stage
FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
COPY src ./src
RUN mvn --batch-mode --no-transfer-progress -DskipTests package

# Runtime stage - optimized for Render Free Tier (512 MB RAM)
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /workspace/target/backend-0.0.1-SNAPSHOT.jar /app/app.jar

# Create non-root user
RUN addgroup -g 10001 -S appgroup && \
    adduser -u 10001 -S -G appgroup appuser && \
    chown -R appuser:appgroup /app

USER appuser

# Expose port (Render sets PORT env var)
EXPOSE 8081

# JVM tuned for 512 MB container limit
# -Xms128m -Xmx384m leaves ~128 MB for Metaspace, threads, GC, OS
# -XX:+UseSerialGC uses single-threaded GC (lower memory overhead)
# -XX:MaxMetaspaceSize=128m caps class metadata
# -Dserver.port=${PORT:8081} binds to Render's assigned port
ENTRYPOINT ["sh", "-c", "java -Xms128m -Xmx384m -XX:+UseSerialGC -XX:MaxMetaspaceSize=128m -Dserver.port=${PORT:-8081} -jar /app/app.jar"]