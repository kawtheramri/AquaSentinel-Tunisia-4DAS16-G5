
# ==========================================================
# AQUASENTINEL - service-interventions
# Build multi-etapes : JDK 17 -> JRE 17
# ==========================================================

# Etape 1 : Build
FROM eclipse-temurin:17-jdk AS builder

WORKDIR /build

# Configuration Maven
COPY mvnw .
COPY .mvn/ .mvn/
COPY pom.xml .

# Autoriser l'execution du Maven Wrapper
RUN chmod +x mvnw

# Telecharger les dependances
RUN ./mvnw dependency:go-offline -q

# Copier les sources
COPY src/ src/

# Compiler le projet
RUN ./mvnw clean package -DskipTests -q

# Etape 2 : Runtime
FROM eclipse-temurin:17-jre AS runtime

WORKDIR /app

# curl est requis par le healthcheck Docker (/actuator/health)
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

# Creer un utilisateur non privilegie
RUN groupadd --system spring \
    && useradd --system --gid spring spring

# Copier le JAR et attribuer les droits
COPY --from=builder --chown=spring:spring \
    /build/target/service-interventions-0.0.1-SNAPSHOT.jar app.jar

# Utilisateur non-root
USER spring:spring

# Port Spring Boot
EXPOSE 8085

# Arret propre
STOPSIGNAL SIGTERM

# Demarrage
ENTRYPOINT ["java", "-jar", "app.jar"]
