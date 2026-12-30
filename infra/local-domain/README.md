# Run Farm Kart locally at www.farmkart.com (IntelliJ + Spring Boot)

> On a **Windows laptop**? Same setup, Windows commands: [WINDOWS.md](WINDOWS.md).

Everything below is **local-only**: the `/etc/hosts` trick makes
`www.farmkart.com` resolve to your own machine. Nobody else on the internet
sees it. (For the real public domain you would need to buy `farmkart.com`,
point its DNS at a server, deploy there and add HTTPS.)

## 0. One-time machine setup

| Need | Why | Check |
|---|---|---|
| **JDK 21** | Project targets Java 21; the default `java` on this machine is 1.8 | `ls /usr/lib/jvm/java-21-openjdk-amd64` |
| Docker | MySQL / Postgres / Redis containers | `docker ps` |
| Node 20+ | Vite UI | `node -v` |
| nginx | Serves port 80 for www.farmkart.com | `nginx -v` |
| IntelliJ plugin **EnvFile** | Point run configs at `dev-local.env.example` | Settings → Plugins |

## 1. Infra containers

```bash
docker compose up -d mysql postgres redis    # elasticsearch optional (catalog search)
./scripts/kafka-infra.sh start dev           # optional (event delivery)
```

## 2. IntelliJ run configurations

Open `microservices_platform/pom.xml` as a Maven project, then
**File → Project Structure → SDK → JDK 21** (`/usr/lib/jvm/java-21-openjdk-amd64`).

For each service: Run → Edit Configurations → **+ Spring Boot**:

| Run config (main class) | Port | Needed? |
|---|---|---|
| `com.farmkart.rest.FarmKartRestApplication` | 8080 | **Yes** — runs the DB migrations too |
| `com.farmkart.security.rest.SecurityServiceApplication` | 8093 | **Yes** — login/OTP/OAuth |
| `com.farmkart.notification.rest.NotificationServiceApplication` | 8087 | Optional |
| `com.farmkart.agent.rest.AgentServiceApplication` | 8091 | Optional |
| `com.farmkart.cloud.discovery.CloudDiscoveryApplication` | 8084 | Optional (Eureka) |
| `com.farmkart.cloud.gateway.CloudGatewayApplication` | 8079 | Optional (gateway) |

On every config set:

- **Active profiles**: `dev`
- **EnvFile**: enable → add `dev-local.env.example` (repo root).
  Not running discovery/gateway? Copy it to `dev-local.env` (gitignored) and
  set `EUREKA_ENABLED=false` to silence Eureka connection errors.

Start order: infra → **FarmKartRestApplication** (wait for Flyway migrations)
→ **SecurityServiceApplication** → the rest.

## 3. UI

```bash
cd farm-kart-ui && npm install && npm run dev     # http://localhost:5173
```

## 4. www.farmkart.com on this machine

```bash
# a) hosts entry — browser resolves the domain to 127.0.0.1
echo '127.0.0.1 farmkart.com www.farmkart.com' | sudo tee -a /etc/hosts

# b) nginx on port 80 — UI (5173) + APIs (8080/8093/...) one origin ke peeche
sudo cp infra/local-domain/farmkart.local.conf /etc/nginx/sites-available/
sudo ln -sf /etc/nginx/sites-available/farmkart.local.conf /etc/nginx/sites-enabled/
sudo nginx -t && sudo systemctl reload nginx
```

Open **http://www.farmkart.com** — nginx sends `/` to Vite (HMR included) and
`/farm-kart`, `/security-service`, `/notification-service`, `/agent-service`
straight to the Spring Boot services. `farm-kart-ui/vite.config.js` already
allows the host (Vite 6 blocks unknown `Host` headers otherwise).

## Quick smoke test

```bash
curl -s http://www.farmkart.com/farm-kart/actuator/health
curl -s http://www.farmkart.com/security-service/actuator/health
curl -s http://www.farmkart.com/security-service/api/v1/auth/sso/providers
```

## Troubleshooting

- **"Blocked request. This host is not allowed"** → restart `npm run dev`
  (picks up `allowedHosts` from vite.config.js).
- **`Schema-validation: missing table`** on security-service → migrations not
  applied yet → start FarmKartRestApplication once first.
- **Wrong DB / weird data** → an env var from the shell profile leaked; make
  sure EnvFile points at `dev-local.env.example` (it pins localhost values).
- **Port 80 busy** → `sudo ss -ltnp 'sport = :80'` and stop whatever holds it,
  or change `listen 80` in the conf.
