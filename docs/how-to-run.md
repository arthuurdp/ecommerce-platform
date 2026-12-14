# How to run

## Prerequisites

- Docker Desktop (running)
- JDK 21 (only to run tests or apps outside Docker)
- Git Bash on Windows (for the scripts in `scripts/`)

## Start the platform with Docker Compose

Run these once, from the repository root:

```bash
bash scripts/generate-dev-keys.sh
cp deploy/compose/.env.example deploy/compose/.env
```

- `generate-dev-keys.sh` creates the JWT signing key pair in `secrets/`, which git ignores. It refuses to overwrite existing keys.
- Edit `deploy/compose/.env` if you want other passwords. That file is git-ignored too.

Start everything:

```bash
docker compose -f deploy/compose/compose.yaml up -d --build --wait
```

`--wait` returns when every container reports healthy.

| What | URL |
|---|---|
| API gateway (the only API entry point) | http://localhost:8080 |
| Eureka dashboard | http://localhost:8761 |

## Try it

```bash
curl -s -X POST localhost:8080/api/v1/auth/register -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","password":"correct-horse-1"}'

curl -s -X POST localhost:8080/api/v1/auth/login -H "Content-Type: application/json" \
  -d '{"email":"alice@example.com","password":"correct-horse-1"}'

curl -s localhost:8080/api/v1/auth/me -H "Authorization: Bearer <accessToken from login>"

curl -s -X POST localhost:8080/api/v1/auth/refresh -H "Content-Type: application/json" \
  -d '{"refreshToken":"<refreshToken from login>"}'
```

An admin account is created at startup from `ADMIN_EMAIL` / `ADMIN_PASSWORD` in `.env`.

## Tests

| Command | What it runs |
|---|---|
| `./mvnw verify` | Unit and integration tests for every module (Testcontainers starts Postgres, so Docker must be running) |
| `./mvnw -pl e2e verify -Pe2e` | End-to-end smoke test against the running Compose stack |

## Stop

```bash
docker compose -f deploy/compose/compose.yaml down
```

Add `-v` to also delete the database volume.

## Troubleshooting

- **`Unable to establish loopback connection` when running tests on Windows:** the JDK cannot create its internal Unix-domain socket in your Temp folder. Point it somewhere else:
  ```powershell
  [Environment]::SetEnvironmentVariable("JAVA_TOOL_OPTIONS", "-Djdk.net.unixdomain.tmpdir=C:/tmp", "User")
  ```
  Create `C:\tmp` first, then restart your terminal or IDE.
- **`Cannot read JWT private key`:** run `bash scripts/generate-dev-keys.sh`.
  On Linux, if the file exists but the container still cannot read it, run `chmod 644 secrets/jwt-private.pem`: OpenSSL creates it readable only by you, and the container runs as another user. Do this only for local development keys.
