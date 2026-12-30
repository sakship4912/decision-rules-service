# Build the page and the jar first: see scripts in README.md
FROM eclipse-temurin:21-jre-alpine
COPY service/target/rules-engine.jar /app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=70", "-jar", "/app.jar"]
