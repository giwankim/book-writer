FROM eclipse-temurin:25-jre
ARG SERVICE
COPY ${SERVICE}/build/libs/app.jar /app.jar
ENTRYPOINT ["java", "-jar", "/app.jar"]
