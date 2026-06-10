FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -q
COPY src ./src
RUN mvn package -DskipTests -q

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
COPY --from=build /app/target/studylock-backend-0.0.1-SNAPSHOT.jar app.jar

RUN addgroup -S studylock && adduser -S studylock -G studylock
USER studylock

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
