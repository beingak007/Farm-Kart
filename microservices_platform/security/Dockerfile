FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

COPY . .
RUN mvn clean package -DskipTests -pl security/security-rest -am

FROM eclipse-temurin:21-jre-alpine
WORKDIR /home
COPY --from=build /app/security/security-rest/target/security-rest-*.jar app.jar
COPY farm-kart-app/docker-entrypoint.sh docker-entrypoint.sh
RUN chmod +x /home/docker-entrypoint.sh
EXPOSE 8093
ENTRYPOINT ["/home/docker-entrypoint.sh"]
CMD ["app.jar"]
