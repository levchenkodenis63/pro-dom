# Сборка
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B package -DskipTests

# Запуск
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/prodom-assistant-*.jar app.jar
ENV TZ=Europe/Samara
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
