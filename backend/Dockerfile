FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY backend/ ./backend/
RUN mvn -f backend/pom.xml -pl pathfinder-app -am -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /workspace/backend/pathfinder-app/target/pathfinder-app-0.1.0-SNAPSHOT.jar /app/app.jar
COPY data/ /app/data/
ENV PATHFINDER_DATA_DIR=/app/data
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
