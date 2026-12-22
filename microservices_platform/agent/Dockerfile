FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /app

COPY . .
RUN mvn clean package -DskipTests -pl agent/agent-rest -am

FROM eclipse-temurin:21-jre-alpine
WORKDIR /home
COPY --from=build /app/agent/agent-rest/target/agent-rest-*.jar app.jar
COPY farm-kart-app/docker-entrypoint.sh docker-entrypoint.sh
RUN chmod +x /home/docker-entrypoint.sh
EXPOSE 8091
ENTRYPOINT ["/home/docker-entrypoint.sh"]
CMD ["app.jar"]
