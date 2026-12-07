# syntax=docker/dockerfile:1.7
# The identical build stage is cached across all six service images.
FROM maven:3.9.11-eclipse-temurin-17 AS build
WORKDIR /workspace
COPY . .
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn -B -q -DskipTests package
RUN javac outils/HealthCheck.java -d /health

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir -p /app/data && chown -R 10001:10001 /app
COPY --from=build /workspace/service-configuration/target/service-configuration-1.0.0-SNAPSHOT.jar /app/app.jar
COPY --from=build /health/HealthCheck.class /app/HealthCheck.class
COPY depot-configuration/ /app/depot-configuration/
USER 10001:10001
ENV JAVA_TOOL_OPTIONS="-Xms64m -Xmx256m -Dfile.encoding=UTF-8 -Ddisable-axoniq-console-message=true"
EXPOSE 9999
HEALTHCHECK --interval=15s --timeout=6s --start-period=60s --retries=10 CMD ["java", "-cp", "/app", "HealthCheck", "http://localhost:9999/actuator/health/readiness"]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
