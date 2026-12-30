# How to run

## Prerequisites

- Docker, running: Docker Desktop on Windows, or Docker Engine with the Compose plugin on Linux
- JDK 21 (only to run tests or apps outside Docker)
- Git Bash on Windows (for the scripts in `scripts/`)
- On Linux, access to Docker without `sudo` (only to run `./mvnw verify`, which starts its own containers)

## Start the platform with Docker Compose

Run these once, from the repository root:

```bash
bash scripts/generate-dev-keys.sh
cp deploy/compose/.env.example deploy/compose/.env
```

- `generate-dev-keys.sh` creates the JWT signing key pair in `secrets/`, which git ignores, and makes it readable by the containers. It never overwrites existing keys: run it again and it only fixes their permissions.
- Edit `deploy/compose/.env` if you want other passwords, before the first start: changing them later has no effect on databases and accounts that already exist (see [Troubleshooting](#troubleshooting)). That file is git-ignored too, so each computer has its own.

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
- A new product gets its stock with 0 units a few seconds after it is created, through a Kafka event. Until the event arrives, or for an ID that is not a product, the answer is 404.
- `PUT` does not check that the product exists in the catalog.

### Profile and addresses

Every request here needs a token, and always works on the account that the token belongs to. There is no account ID in the URL.

```bash
curl -s localhost:8080/api/v1/users/me -H "Authorization: Bearer <accessToken>"

curl -s -X PUT localhost:8080/api/v1/users/me -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" -d '{"fullName":"Alice Smith","phone":"+5511987654321"}'

curl -s -X POST localhost:8080/api/v1/users/me/addresses -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" \
  -d '{"recipient":"Alice Smith","line1":"Rua das Flores, 100","line2":"Apto 42","city":"Curitiba","region":"PR","postalCode":"80000-000","country":"BR"}'

curl -s localhost:8080/api/v1/users/me/addresses -H "Authorization: Bearer <accessToken>"
curl -s localhost:8080/api/v1/users/me/addresses/<address id> -H "Authorization: Bearer <accessToken>"
curl -s -X DELETE localhost:8080/api/v1/users/me/addresses/<address id> -H "Authorization: Bearer <accessToken>"
```

- A new account gets an empty profile a few seconds after it registers, through a Kafka event. Until the event arrives, the answer is 404.
- `phone` is optional and uses the international format: `+`, the country code and the number, with no spaces.
- `line2` and `region` are optional. `country` is a two-letter code in capitals, such as `BR`.
- `PUT` replaces every field, on the profile and on `/addresses/<address id>`: an optional field that is left out is cleared.
- The address of another customer answers 404, the same as one that does not exist.

### Cart

Every request needs a token and works on the cart of the account that the token belongs to. Nobody has to create a cart: a new customer has an empty one.

```bash
curl -s localhost:8080/api/v1/cart -H "Authorization: Bearer <accessToken>"

curl -s -X POST localhost:8080/api/v1/cart/items -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" -d '{"productId":"<product id>","quantity":2}'

curl -s -X PATCH localhost:8080/api/v1/cart/items/<product id> -H "Authorization: Bearer <accessToken>" \
  -H "Content-Type: application/json" -d '{"quantity":5}'

curl -s -X DELETE localhost:8080/api/v1/cart/items/<product id> -H "Authorization: Bearer <accessToken>"
curl -s -X DELETE localhost:8080/api/v1/cart -H "Authorization: Bearer <accessToken>"
```

- `POST` adds to the quantity already in the cart. `PATCH` replaces it. Both answer with the whole cart.
- The cart stores only product IDs and quantities. Get names and current prices from `GET /api/v1/products?ids=...`.
- A cart holds up to 50 different products and 99 units of each. Going over a limit answers 409, and the cart does not change.
- Before adding a product, cart-service asks catalog-service if it exists. An unknown or deactivated product answers 400.
- A product that is deactivated after it was added stays in the cart.

If catalog-service does not answer, adding a product answers 503 `Catalog unavailable`, and the rest of the cart keeps working. To see it, stop the catalog, try to add a product and then read the cart:

```bash
docker compose -f deploy/compose/compose.yaml stop catalog-service
docker compose -f deploy/compose/compose.yaml start catalog-service
```

Adding can also answer 503 for a short time after a start, until cart-service finds catalog-service in Eureka.

### Kafka

Services announce what happened through Kafka events, described in [events.md](events.md). Kafka has no port open on your machine, so its tools run inside the container.

Read every message of a topic (`auth.events`, `auth.events.DLT`, `catalog.events` or `catalog.events.DLT`):

```bash
docker compose -f deploy/compose/compose.yaml exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic catalog.events --from-beginning --timeout-ms 10000
```

It stops after 10 seconds without new messages, and the `TimeoutException` it prints then is expected.

See how far a consumer has read, here inventory-service (`LAG` is the number of messages still waiting). For user-service, use `--group user-service`:

```bash
docker compose -f deploy/compose/compose.yaml exec kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:9092 --describe --group inventory-service
```

- In Git Bash on Windows, put `MSYS_NO_PATHCONV=1` before these commands. Otherwise Git Bash changes the `/opt/...` path.
- Messages survive `stop` and `start`, but `down` deletes them.

## Tests

| Command | What it runs |
|---|---|
| `./mvnw verify` | Unit and integration tests for every module (Testcontainers starts Postgres and Kafka, so Docker must be running) |
| `./mvnw -pl e2e verify -Pe2e` | End-to-end tests against the running Compose stack: the auth flow, the catalog flow with stock created through Kafka, the user flow with a profile created through Kafka, and the cart flow with products checked in the catalog. The catalog and cart flows log in as the admin from `deploy/compose/.env` |

On a machine with 8 GB of memory, stop the Compose stack before `./mvnw verify`: the tests start their own Postgres and Kafka containers.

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
- **`set CART_DB_PASSWORD in deploy/compose/.env`, or the same for another variable:** a new service needs a variable that your `.env` does not have yet. Copy the missing line from `deploy/compose/.env.example`.
- **The admin login answers 401, or the catalog and cart end-to-end tests fail with `Expected status code <200> but was <401>`:** `ADMIN_PASSWORD` in `.env` is not the password of the admin in the database. auth-service creates the admin only if the account does not exist, so changing the variable later does not change the password. Put the original value back, or delete **all local data** with `docker compose -f deploy/compose/compose.yaml down -v` and start again.
- **`password authentication failed` in the log of a service:** the same happens with the database passwords. PostgreSQL sets them when the volume is created, and the solutions are the same.
- **`Profile not found` for an account that registered a while ago:** user-service never received its `UserRegistered` event, for example because the account is older than user-service and Kafka's messages were deleted by `down`. Ask auth-service to send its events again:
  ```bash
  docker compose -f deploy/compose/compose.yaml exec auth-db psql -U auth -d auth -c "update outbox set sent_at = null where topic = 'auth.events'"
  ```
  The missing profiles appear a few seconds later. This is safe to repeat: existing profiles do not change.
- **`Cannot read JWT private key`, or auth-service exits with code 1 on Linux:** run `bash scripts/generate-dev-keys.sh`. It creates the keys if they are missing, and otherwise makes the existing ones readable: OpenSSL creates the private key readable only by you, and the container runs as another user. Windows does not have this problem.
