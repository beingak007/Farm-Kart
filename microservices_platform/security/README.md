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
- **Redis** — OTP store, OTP rate limits, JWT revocation denylist. **Required.**
- **Kafka** — publishes `UserRegisteredEvent` through the transactional outbox.
  Optional for login/OTP debugging: registration still works (the event waits
  in `event_outbox` until a broker is up); only event *delivery* needs Kafka.
- **JWT secret** — must equal the other services' `JWT_SECRET`: this service
  issues the tokens the rest of the platform validates.

---

## Local debugging — what to change

**No code changes are needed.** Everything is driven by environment variables;
the only trap on this machine is that the shell profile exports another
project's variables (a remote company `MYSQL_DATASOURCE_URL`, a too-short
`JWT_SECRET`). Spring prefers env vars over `application.yml` defaults, so a
bare run can silently hit the **wrong database**. Always pin the env first.

### 1. Environment file — one file, whole stack

**`dev-local.env.example`** (repo root) is a flat, sectioned KEY=VALUE file that
every service reads — point at it directly, no copy needed (all values are
local defaults, no secrets):

- **IntelliJ**: Run Config → EnvFile plugin → select `dev-local.env.example`
- **Shell**: `set -a && source dev-local.env.example && set +a`
- **Docker**: `docker compose --env-file dev-local.env.example ...`

Sections: mysql (farmkart / notification / agent), postgres (framework /
warehouse), redis, kafka, jwt, eureka/discovery, gateway (+ static-routing
upstream URLs incl. `SECURITY_URL=http://localhost:8093`), sms (console),
oauth/sso, aws s3, elasticsearch, agent llm, observability.

To add real secrets (`OPENAI_API_KEY`, `GOOGLE_CLIENT_ID`, AWS keys) first:

```bash
cp dev-local.env.example dev-local.env     # *.env is gitignored — never pushed
```

For standalone security-service debugging set `EUREKA_ENABLED=false` in your copy.

### 2. Start the infra

```bash
docker compose up -d mysql redis          # from the repo root
./scripts/kafka-infra.sh start dev        # OPTIONAL — only for event delivery
```

### 3. Migrate the schema — LOCAL machine only

This service has `spring.flyway.enabled: false` and `ddl-auto: validate` — it
**never** migrates anything, locally or in prod. The migrations live in
farm-kart-app (`ContextFlywayRunner`, contexts `core`, `farmer`, …) and run
automatically when **farm-kart-app** starts. So on a fresh local DB:

```bash
scripts/dev-run.sh app        # starts farm-kart-app once → applies all Flyway
                              # migrations to localhost:3306/farmkart, then Ctrl+C
```

Why this can't touch prod from your machine:

- `scripts/dev-run.sh` **overwrites** every datasource env var with
  `localhost` values before launching — the company DB vars in your shell
  profile are neutralized.
- The `prod` profile has **no datasource defaults**: without `JWT_SECRET`,
  `MYSQL_DATASOURCE_PASSWORD` etc. injected by the deploy environment it fails
  to start instead of falling back anywhere.
- Prod migrations happen only when the deployed farm-kart-app container boots.

If the security service starts with `Schema-validation: missing table` →
migrations haven't run yet → do the step above.

### 4a. Debug from IntelliJ IDEA (recommended)

1. Open `microservices_platform/pom.xml` as a Maven project.
2. Run Configuration → **Spring Boot** → main class
   `com.farmkart.security.rest.SecurityServiceApplication`
   (module `security-rest`).
3. Active profiles: `dev`.
4. Environment variables: point the *EnvFile* plugin at `dev-local.env.example`
   (repo root), or paste its contents. **Do not skip this** — otherwise the IDE
   may inherit the wrong shell env.
5. Set breakpoints in `AuthService`, `OtpService`, `OAuthService`,
   `JwtAuthenticationFilter` (common-rest) and hit Debug.

### 4b. Debug via Maven + remote JDWP

```bash
scripts/dev-run.sh security \
  -Dspring-boot.run.jvmArguments="-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:5005"
```

Then attach IntelliJ: Run → *Attach to Process* / Remote JVM Debug →
`localhost:5005`. (Use `suspend=y` to break before startup.)

### 5. Verify it's up

```bash
curl -s http://localhost:8093/security-service/actuator/health
# Swagger UI:  http://localhost:8093/security-service/swagger-ui.html
# Via gateway: http://localhost:8079/security-service/swagger-ui.html
```

Startup shows the `SECURITY` ASCII banner from
`security-rest/src/main/resources/banner.txt`.

### Debug tips

- **OTP in dev**: `SMS_PROVIDER=console` → the 6-digit OTP is printed in the
  service log; grep for it after `send-otp`.
- **Reset OTP throttling** while testing (3 sends / 15 min, 5 verify attempts):
  `docker exec -it $(docker ps -qf name=redis) redis-cli --scan --pattern 'otp*' | xargs -r docker exec -i $(docker ps -qf name=redis) redis-cli del`
  (or simply `FLUSHDB` on the local Redis).
- **UI against local service**: `npm run dev` in `farm-kart-ui` — the Vite
  proxy already sends `/security-service/*` to `localhost:8093`.
- **Token works across services** only when `JWT_SECRET` matches farm-kart-app.

---

## Endpoint stubs — copy-paste curl

Base URL (direct): `http://localhost:8093/security-service`
(via gateway: `http://localhost:8079/security-service`)

```bash
BASE=http://localhost:8093/security-service/api/v1
```

### Register (sends OTP, no tokens yet)

```bash
curl -s -X POST $BASE/auth/register -H 'Content-Type: application/json' -d '{
  "name": "Raj Kumar",
  "email": "raj@example.com",
  "mobile": "9876543210",
  "role": "VENDOR",
  "password": "SecurePass123"
}'
```

### Send OTP → Verify OTP (login; creates the user if mobile is new)

```bash
curl -s -X POST $BASE/auth/send-otp -H 'Content-Type: application/json' \
  -d '{"mobile":"9876543210"}'
# → OTP appears in the service console log (SMS_PROVIDER=console)

curl -s -X POST $BASE/auth/verify-otp -H 'Content-Type: application/json' \
  -d '{"mobile":"9876543210","otp":"<6-digit-from-log>"}'
# → { accessToken, refreshToken, userId, role }
```

### Password login

```bash
curl -s -X POST $BASE/auth/login -H 'Content-Type: application/json' \
  -d '{"username":"raj@example.com","password":"SecurePass123"}'
```

### OAuth login (Google / Microsoft — live)

```bash
curl -s -X POST $BASE/auth/oauth/login -H 'Content-Type: application/json' \
  -d '{"provider":"GOOGLE","idToken":"<google-id-token>"}'

curl -s -X POST $BASE/auth/oauth/login -H 'Content-Type: application/json' \
  -d '{"provider":"MICROSOFT","accessToken":"<ms-graph-access-token>"}'
```

### Enterprise SSO (STUB)

```bash
# Provider directory — lists GOOGLE/MICROSOFT (live) + SAML/OIDC (stub, enabled=false)
curl -s $BASE/auth/sso/providers

# Stub login — always 501 until SAML/OIDC integration lands
curl -s -X POST $BASE/auth/sso/login -H 'Content-Type: application/json' \
  -d '{"provider":"SAML","samlResponse":"<base64>"}'
# → 501 "Enterprise SSO (SAML) is not enabled yet..."

# Unknown provider → 400
curl -s -X POST $BASE/auth/sso/login -H 'Content-Type: application/json' \
  -d '{"provider":"FACEBOOK"}'
```

### Forgot / reset password

```bash
curl -s -X POST $BASE/auth/forgot-password -H 'Content-Type: application/json' \
  -d '{"username":"raj@example.com"}'
# → reset OTP in console log (key "reset:<mobile>")

curl -s -X POST $BASE/auth/reset-password -H 'Content-Type: application/json' \
  -d '{"username":"raj@example.com","otp":"<otp>","newPassword":"NewSecurePass123"}'
```

### Logout (revokes the token; allDevices=true kills every session)

```bash
curl -s -X POST "$BASE/auth/logout?allDevices=false" \
  -H "Authorization: Bearer <accessToken>"
```

### Use the token against the core app

```bash
curl -s http://localhost:8080/farm-kart/api/v1/products \
  -H "Authorization: Bearer <accessToken>"
```

---

## Run locally (no debugger)

```bash
scripts/dev-run.sh security          # from the repo root
# or
./mvnw -pl security/security-rest spring-boot:run -Dspring-boot.run.profiles=dev
```

Swagger UI: http://localhost:8093/security-service/swagger-ui.html
Via gateway: http://localhost:8079/security-service/swagger-ui.html
