# syntax=docker/dockerfile:1
# Etapa 1 (SDK): compila o Quarkus com JDK 25 e o Maven da própria imagem oficial.
# O Maven Wrapper (mvnw) continua sendo usado no modo dev; aqui a imagem já traz o Maven,
# o que evita baixar a distribuição do wrapper dentro do build.
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /src
COPY pom.xml ./
COPY src src
RUN --mount=type=cache,target=/root/.m2 mvn -B package -DskipTests

# Etapa 2 (runtime): somente JRE, mesma base usada nos Dockerfiles do professor.
FROM registry.access.redhat.com/ubi9/openjdk-25-runtime:1.24
ENV LANGUAGE='en_US:en' \
    QUARKUS_PROFILE=prod \
    JAVA_OPTS_APPEND="-Dquarkus.http.host=0.0.0.0 -Djava.util.logging.manager=org.jboss.logmanager.LogManager" \
    JAVA_APP_JAR="/deployments/quarkus-run.jar"
COPY --from=build --chown=185 /src/target/quarkus-app/lib/ /deployments/lib/
COPY --from=build --chown=185 /src/target/quarkus-app/*.jar /deployments/
COPY --from=build --chown=185 /src/target/quarkus-app/app/ /deployments/app/
COPY --from=build --chown=185 /src/target/quarkus-app/quarkus/ /deployments/quarkus/
# Usuário não-root (UID 185 da imagem base).
USER 185
EXPOSE 8080
# Prontidão: só responde 200 quando a conexão com o PostgreSQL está ativa.
HEALTHCHECK --interval=10s --timeout=5s --start-period=60s --retries=6 \
  CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8080 && printf "GET /q/health/ready HTTP/1.0\r\nHost: localhost\r\n\r\n" >&3 && head -n1 <&3 | grep -q " 200"'
ENTRYPOINT ["/opt/jboss/container/java/run/run-java.sh"]
