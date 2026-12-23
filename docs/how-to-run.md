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

### Catalog

Reading the catalog needs no token. Creating and editing categories and products needs an admin token: log in with `ADMIN_EMAIL` / `ADMIN_PASSWORD` and use its `accessToken`.

```bash
curl -s -X POST localhost:8080/api/v1/categories -H "Authorization: Bearer <admin accessToken>" \
  -H "Content-Type: application/json" -d '{"name":"Books"}'

curl -s -X POST localhost:8080/api/v1/products -H "Authorization: Bearer <admin accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"categoryId":"<category id>","name":"Clean Code","description":"A book about writing readable code","priceCents":4990}'

curl -s "localhost:8080/api/v1/categories"
curl -s "localhost:8080/api/v1/products?page=0&size=20"
curl -s "localhost:8080/api/v1/products?categoryId=<category id>"
curl -s "localhost:8080/api/v1/products?ids=<product id>,<another product id>"
curl -s localhost:8080/api/v1/products/<product id>

curl -s -X PATCH localhost:8080/api/v1/products/<product id>/deactivate -H "Authorization: Bearer <admin accessToken>"
```

- Prices are whole cents: `4990` is 49.90.
- Lists are paged: `page` starts at 0, `size` is 20 by default and at most 100, and the order is by name.
- `?ids=` returns a plain list of up to 100 active products, for other services that need several products at once.
- A deactivated product or category answers 404 and disappears from the lists. Products already in a deactivated category stay on sale.

### Inventory

Reading stock needs no token. Setting it needs an admin token, as in the catalog.

```bash
curl -s -X PUT localhost:8080/api/v1/inventory/<product id> -H "Authorization: Bearer <admin accessToken>" \
  -H "Content-Type: application/json" -d '{"available":10}'

curl -s localhost:8080/api/v1/inventory/<product id>
```

- `available` is the number of units free to sell, from 0 to 1,000,000. `PUT` replaces it and never changes `reserved`.
- `reserved` is the number of units held for orders that are not finished yet. It stays at 0 for now: nothing reserves stock over HTTP, and the checkout will do it in phase 4.
- A product whose stock was never set answers 404. The service does not check that the product exists in the catalog.

## Tests

| Command | What it runs |
|---|---|
| `./mvnw verify` | Unit and integration tests for every module (Testcontainers starts Postgres, so Docker must be running) |
| `./mvnw -pl e2e verify -Pe2e` | End-to-end tests against the running Compose stack: the auth flow, and the catalog flow with stock |

## Stop

```bash
docker compose -f deploy/compose/compose.yaml down
```

Add `-v` to also delete the database volumes.

## Troubleshooting

- **`Unable to establish loopback connection` when running tests on Windows:** the JDK cannot create its internal Unix-domain socket in your Temp folder. Point it somewhere else:
  ```powershell
  [Environment]::SetEnvironmentVariable("JAVA_TOOL_OPTIONS", "-Djdk.net.unixdomain.tmpdir=C:/tmp", "User")
  ```
  Create `C:\tmp` first, then restart your terminal or IDE.
- **`Cannot read JWT private key`:** run `bash scripts/generate-dev-keys.sh`.
  On Linux, if the file exists but the container still cannot read it, run `chmod 644 secrets/jwt-private.pem`: OpenSSL creates it readable only by you, and the container runs as another user. Do this only for local development keys.
