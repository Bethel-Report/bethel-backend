# =========================
# Build Stage
# =========================
FROM maven:3.9.11-eclipse-temurin-21 AS build

WORKDIR /app

COPY pom.xml .

RUN mvn dependency:go-offline -B

ARG OTEL_JAVA_AGENT_VERSION=2.21.0
RUN mvn -B dependency:copy \
    -Dartifact=io.opentelemetry.javaagent:opentelemetry-javaagent:${OTEL_JAVA_AGENT_VERSION} \
    -DoutputDirectory=/otel -Dmdep.stripVersion=true

COPY src ./src

RUN mvn clean package -DskipTests


# =========================
# Runtime Stage
# =========================
FROM eclipse-temurin:21-jre

WORKDIR /app

COPY --from=build /app/target/*.jar app.jar
COPY --from=build /otel/opentelemetry-javaagent.jar /opt/otel/opentelemetry-javaagent.jar

EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]
