FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build
COPY pom.xml .
COPY src/ src/
RUN cp src/main/resources/application.properties.example src/main/resources/application.properties \
    && mvn --batch-mode --no-transfer-progress package

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /build/target/engine-wms-*.jar app.jar
ENV SPRING_PROFILES_ACTIVE=render
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
