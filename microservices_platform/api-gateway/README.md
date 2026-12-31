# API Gateway — Spring Cloud Gateway (Farm Kart-style)
#
# Port: 8079
# Single entry for:
#   /farm-kart/**            → lb://farm-kart            (farm-kart-app :8080)
#   /notification-service/** → lb://notification-service (:8087)
#   /agent-service/**        → lb://agent                (:8091)
#
# Requires discovery-service (Eureka) on :8084 unless profile `static-routing` is active.
#
# Build:  cd microservices_platform && mvn -pl api-gateway -am package
# Run:    java -jar api-gateway/target/api-gateway-*.jar
#
# Static local (no Eureka):
#   java -jar ... --spring.profiles.active=dev,static-routing
