# Build : Maven + JDK 17
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# Execution : JRE 17
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl \
 && addgroup -S app && adduser -S app -G app \
 && mkdir -p /app/logs && chown -R app:app /app
COPY --from=build --chown=app:app /app/target/*.jar app.jar
USER app
EXPOSE 8087
VOLUME /app/logs
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD curl -fs -H "X-Gateway-Secret: aquasentinel-gateway-2026" http://localhost:8087/actuator/health || exit 1
ENTRYPOINT ["java","-jar","app.jar","--logging.file.name=/app/logs/billing.log"]
