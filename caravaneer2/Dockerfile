FROM gradle:latest AS builder
copy . /app
WORKDIR /app
RUN gradle shadowJar

FROM openjdk:17-jdk-slim
WORKDIR /app

COPY --from=builder /app/build/libs/*.jar app.jar
EXPOSE 8080

ENTRYPOINT ["java", "-jar", "app.jar"]