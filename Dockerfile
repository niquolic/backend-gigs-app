# Stage 1: Build with Gradle 9.8.1 and JDK 25.
FROM gradle:9.8.1-jdk25 AS builder
WORKDIR /app
COPY . .
RUN ./gradlew bootJar -x test --no-daemon

# Stage 2: Use a smaller JRE-only image to reduce image size and attack surface.
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=builder /app/build/libs/*.jar app.jar
# Not root: a fault in the application must not give the rights on the whole container.
USER 10001:10001
EXPOSE 8080
# The production profile requires its values at runtime: see README.md.
ENV SPRING_PROFILES_ACTIVE=prod
CMD ["java", "-jar", "app.jar"]
