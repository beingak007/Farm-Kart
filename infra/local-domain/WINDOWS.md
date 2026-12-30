# Farm Kart on a Windows laptop — same www.farmkart.com setup

Same stack as the Linux guide ([README.md](README.md)), Windows commands.
Everything is local-only: the hosts-file trick works only on that laptop.

## 1. Install the tools (PowerShell **as Administrator**)

```powershell
winget install EclipseAdoptium.Temurin.21.JDK     # JDK 21 (project needs 21, not 8!)
winget install OpenJS.NodeJS.LTS                  # Node 20+ for the Vite UI
winget install Git.Git
winget install Docker.DockerDesktop               # needs WSL2; reboot after install
# IntelliJ if not installed:
winget install JetBrains.IntelliJIDEA.Community
```

Start **Docker Desktop** once after the reboot and let it finish WSL2 setup.

## 2. Clone + infra

```powershell
git clone https://github.com/beingak007/Farm-Kart.git
cd Farm-Kart
docker compose up -d mysql postgres redis         # elasticsearch optional
```

(Kafka is optional; `scripts/kafka-infra.sh` is bash — run it from Git Bash,
or skip it: login/OTP flows work without Kafka.)

## 3. IntelliJ

1. Open `microservices_platform/pom.xml` → *Open as Project*.
2. File → Project Structure → SDK → **Temurin 21**.
3. Settings → Plugins → install **EnvFile**.
4. Run → Edit Configurations → **+ Spring Boot** (same table as the Linux
   README): first `FarmKartRestApplication` (8080 — runs the Flyway
   migrations), then `SecurityServiceApplication` (8093); notification/agent/
   discovery/gateway optional.
5. On each config: Active profiles = `dev`, EnvFile → select
   `dev-local.env.example` from the repo root (paths in it are host-neutral,
   it works on Windows as-is). Not running Eureka? Copy it to
   `dev-local.env` and set `EUREKA_ENABLED=false`.

Maven from the terminal (no bash on Windows — use the `.cmd` wrapper):

```powershell
cd microservices_platform
.\mvnw.cmd -pl security\security-rest spring-boot:run "-Dspring-boot.run.profiles=dev"
```

## 4. UI

```powershell
cd farm-kart-ui
npm install
npm run dev          # http://localhost:5173
```

## 5. www.farmkart.com on the laptop

**Hosts entry** (PowerShell as Administrator):

```powershell
Add-Content -Path C:\Windows\System32\drivers\etc\hosts -Value "127.0.0.1 farmkart.com www.farmkart.com"
```

**Option A — quickest, no nginx:** open **http://www.farmkart.com:5173**.
The Vite dev server proxies `/farm-kart` and `/security-service` itself, and
`vite.config.js` already allows the farmkart.com host.

**Option B — clean URL on port 80 (nginx for Windows):**

1. Download the zip from https://nginx.org/en/download.html → extract to `C:\nginx`.
2. Copy `infra\local-domain\farmkart.local.conf` → `C:\nginx\conf\farmkart.local.conf`.
3. Edit `C:\nginx\conf\nginx.conf` — inside the `http { ... }` block add:
   `include farmkart.local.conf;`
4. Start / reload:

```powershell
cd C:\nginx
start nginx          # later: .\nginx.exe -s reload   |   stop: .\nginx.exe -s quit
```

5. Port 80 busy? Usually IIS: `net stop w3svc` (admin), or find the holder:
   `netstat -ano | findstr :80`.

Open **http://www.farmkart.com** 🎉

## Smoke test

```powershell
curl.exe -s http://www.farmkart.com/farm-kart/actuator/health
curl.exe -s http://www.farmkart.com/security-service/actuator/health
curl.exe -s http://www.farmkart.com/security-service/api/v1/auth/sso/providers
```

## Windows-specific gotchas

- **`java -version` shows 1.8** → an old JDK is first on PATH; IntelliJ SDK
  setting is what matters, and for the terminal set
  `JAVA_HOME` to the Temurin 21 folder and prepend `%JAVA_HOME%\bin` to PATH.
- **Flyway/`Schema-validation: missing table`** on security-service → start
  `FarmKartRestApplication` once first (it owns the migrations).
- **Docker ports clash** (3306/5432/6379 already used by local installs of
  MySQL/Postgres/Redis) → stop the Windows services or remap ports in
  `docker-compose.yml` *and* `dev-local.env`.
- **Line endings**: keep `git config core.autocrlf input` so shell scripts
  stay runnable from Git Bash/WSL.
