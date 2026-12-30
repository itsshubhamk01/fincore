FROM maven:3.9.16-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml ./
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn -B -ntp -Dmaven.test.skip=true package

FROM eclipse-temurin:21-jre-alpine
RUN addgroup -S fincore && adduser -S -G fincore fincore
WORKDIR /app
COPY --from=build /build/target/fincore-0.1.0-SNAPSHOT.jar app.jar
ENV SERVER_ADDRESS=0.0.0.0
USER fincore
EXPOSE 8080
ENTRYPOINT ["java","-jar","app.jar"]
