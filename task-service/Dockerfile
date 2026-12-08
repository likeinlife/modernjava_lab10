FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY task-service/pom.xml task-service/
COPY assignment-service/pom.xml assignment-service/
COPY devops/spotbugs-exclude.xml devops/spotbugs-exclude.xml
RUN mvn -B -pl task-service -am dependency:go-offline
COPY task-service/src task-service/src
RUN mvn -B -pl task-service -am package -DskipTests
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/task-service/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
