# syntax=docker/dockerfile:1
# Servico notificacoes (Fase 2.5): mesmo padrao do back/Dockerfile.
# Etapa 1: compila com o Maven da imagem oficial (JDK 25).
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
COPY pom.xml ./
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B package -DskipTests

# Etapa 2: somente JRE, usuario nao-root (UID 185 da imagem base).
FROM registry.access.redhat.com/ubi9/openjdk-25-runtime:1.24
# MaxRAMPercentage=70: a JVM dimensiona o heap pelo limite do contêiner (256 MB no compose).
ENV LANGUAGE='en_US:en' \
    QUARKUS_PROFILE=prod \
    JAVA_OPTS="-XX:MaxRAMPercentage=70" \
    JAVA_OPTS_APPEND="-Dquarkus.http.host=0.0.0.0 -Djava.util.logging.manager=org.jboss.logmanager.LogManager" \
    JAVA_APP_JAR="/deployments/quarkus-run.jar"
COPY --from=build --chown=185 /src/target/quarkus-app/lib/ /deployments/lib/
COPY --from=build --chown=185 /src/target/quarkus-app/*.jar /deployments/
COPY --from=build --chown=185 /src/target/quarkus-app/app/ /deployments/app/
COPY --from=build --chown=185 /src/target/quarkus-app/quarkus/ /deployments/quarkus/
USER 185
EXPOSE 8080
# Vivo e conectado ao banco e ao RabbitMQ (readiness).
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=6 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /q/health/ready HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3 && head -n1 <&3 | grep -q " 200"'
ENTRYPOINT ["/opt/jboss/container/java/run/run-java.sh"]
