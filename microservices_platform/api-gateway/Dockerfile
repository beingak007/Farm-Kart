FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /app

COPY . .
RUN mvn clean package -DskipTests -pl api-gateway/api-gateway-rest -am

FROM eclipse-temurin:21-jre-alpine
WORKDIR /home
COPY --from=build /app/api-gateway/api-gateway-rest/target/api-gateway-rest-*.jar app.jar
COPY farm-kart-app/docker-entrypoint.sh docker-entrypoint.sh
RUN chmod +x /home/docker-entrypoint.sh
EXPOSE 8079
ENTRYPOINT ["/home/docker-entrypoint.sh"]
CMD ["app.jar"]
