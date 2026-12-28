FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN apk add --no-cache curl \
 && addgroup -S app && adduser -S app -G app \
 && mkdir -p /app/logs && chown -R app:app /app
COPY --from=build --chown=app:app /app/target/*.jar app.jar
USER app
ENV SERVER_PORT=8086 \
    JAVA_OPTS="-Xms128m -Xmx256m"
EXPOSE 8086
VOLUME /app/logs
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD curl -fs http://localhost:${SERVER_PORT}/actuator/health || exit 1
ENTRYPOINT ["sh","-c","java $JAVA_OPTS -jar app.jar --logging.file.name=/app/logs/parts.log"]
