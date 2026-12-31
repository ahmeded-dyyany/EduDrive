FROM eclipse-temurin:21-jdk-alpine AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
COPY src/main src/main
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S edu && adduser -S -G edu edu
WORKDIR /app
COPY --from=build /src/target/*.jar api.jar
USER edu
EXPOSE 8080
ENTRYPOINT ["java","-jar","api.jar"]
