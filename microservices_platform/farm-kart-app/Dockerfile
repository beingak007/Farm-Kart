FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /app

COPY . .
RUN mvn clean package -DskipTests -pl farm-kart-app/farm-kart-app-rest -am

FROM eclipse-temurin:21-jre-alpine
WORKDIR /home
COPY --from=build /app/farm-kart-app/farm-kart-app-rest/target/farm-kart-app-rest-*.jar farm-kart-app-rest.jar
COPY farm-kart-app/docker-entrypoint.sh docker-entrypoint.sh
RUN chmod +x /home/docker-entrypoint.sh
EXPOSE 8080
ENTRYPOINT ["/home/docker-entrypoint.sh"]
CMD ["farm-kart-app-rest.jar"]
