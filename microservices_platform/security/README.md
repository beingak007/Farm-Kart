# Security Service

Standalone authentication microservice for the Farm Kart platform. Every login
path lives here:

- **Password login** — `POST /api/v1/auth/login` (email or mobile as username)
- **Mobile OTP** — `POST /api/v1/auth/send-otp`, `POST /api/v1/auth/verify-otp`
- **Registration** — `POST /api/v1/auth/register`
- **OAuth** — `POST /api/v1/auth/oauth/login` (Google ID token, Microsoft access token)
- **Enterprise SSO (stub)** — `GET /api/v1/auth/sso/providers`,
  `POST /api/v1/auth/sso/login` (answers 501 until SAML/OIDC goes live)
- **Password reset** — `POST /api/v1/auth/forgot-password`, `POST /api/v1/auth/reset-password`
- **Logout / revocation** — `POST /api/v1/auth/logout` (Redis denylist)

## Shape

| Module | Contents |
|---|---|
| `security-client` | Auth DTOs (`com.farmkart.security.client.dto`) |
| `security-services` | `AuthService`, `OtpService`, `OAuthService`, `SsoService` (stub), `JwtUtil` |
| `security-rest` | Bootable app on port **8093**, context path `/security-service` |

## Dependencies

- **MySQL** — the shared `farmkart` schema (users, refresh_token, event_outbox).
  The core farm-kart app owns and migrates that schema; this service runs no
  Flyway. On a fresh database, start `farm-kart-app` once before this service.
- **Redis** — OTP store, OTP rate limits, JWT revocation denylist.
- **Kafka** — publishes `UserRegisteredEvent` through the transactional outbox.
- **JWT secret** — must equal the other services' `JWT_SECRET`: this service
  issues the tokens the rest of the platform validates.

## Run locally

```bash
scripts/dev-run.sh security          # from the repo root
# or
./mvnw -pl security/security-rest spring-boot:run -Dspring-boot.run.profiles=dev
```

Swagger UI: http://localhost:8093/security-service/swagger-ui.html
Via gateway: http://localhost:8079/security-service/swagger-ui.html
