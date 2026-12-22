# Stage 1: Build with Gradle 9.8.1 and JDK 25.
FROM gradle:9.8.1-jdk25 AS builder
WORKDIR /app
COPY . .
# The image only ships the example configuration: real values come from environment variables at runtime.
RUN cp src/main/resources/application.properties.example src/main/resources/application.properties
RUN ./gradlew bootJar -x test --no-daemon

# Stage 2: Use a smaller JRE-only image to reduce image size and attack surface.
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=builder /app/build/libs/*.jar app.jar
EXPOSE 8080
CMD ["java", "-jar", "app.jar"]
