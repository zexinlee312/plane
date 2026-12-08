# Multi-stage build for Plane Java API (Java 21 + Spring Boot 3.4)
FROM maven:3.9.9-eclipse-temurin-21-alpine AS builder
WORKDIR /build
COPY pom.xml .
COPY plane-common/pom.xml plane-common/pom.xml
COPY plane-domain/pom.xml plane-domain/pom.xml
COPY plane-auth/pom.xml plane-auth/pom.xml
COPY plane-app-api/pom.xml plane-app-api/pom.xml
COPY plane-public-api/pom.xml plane-public-api/pom.xml
COPY plane-worker/pom.xml plane-worker/pom.xml
COPY plane-bootstrap/pom.xml plane-bootstrap/pom.xml
COPY . .
RUN mvn -B -DskipTests package

FROM eclipse-temurin:21-jre-alpine AS runtime
WORKDIR /app
RUN addgroup -S plane && adduser -S plane -G plane
COPY --from=builder /build/plane-bootstrap/target/plane-bootstrap-*.jar /app/app.jar
USER plane
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
