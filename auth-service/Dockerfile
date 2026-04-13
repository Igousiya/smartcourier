FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir -p /app/logs
ENV AUTH_LOG_FILE=/app/logs/auth-service.log
COPY target/*.jar app.jar
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "app.jar"]
