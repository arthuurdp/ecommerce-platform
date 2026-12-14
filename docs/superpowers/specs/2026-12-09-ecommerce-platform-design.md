# E-commerce Platform: Design

Date: 2026-12-09
Status: Approved by owner on 2026-12-09

## 1. Intent

A backend/DevOps portfolio project: an online store split into microservices, built with Java 21, Spring Boot, PostgreSQL and Flyway, run with Docker Compose and on a local Kubernetes cluster.

The owner has never built a microservices system. The project has two jobs:

1. **Learning.** The owner must be able to explain every part in an interview: why each service exists, why each tool is there, and what happens when something fails.
2. **Showcase.** A reviewer opening the repository should see a system that runs with one command, has CI, tests, metrics, logs and traces, and handles the hard part of distributed systems: a checkout that spans several services without a shared transaction.

Depth beats breadth. A working, observable checkout saga across services is worth more than a long list of half-done features.

## 2. Goals, non-goals, anti-goals

### Goals

- 8 business services plus an API gateway and a discovery server, each independently buildable, testable and deployable.
- Database per service: one PostgreSQL container per service, schema owned by Flyway migrations in that service.
- JWT authentication issued by a dedicated Auth Service, validated at the gateway and in every service.
- Asynchronous events over Kafka, published reliably (transactional outbox) and consumed idempotently.
- A checkout saga with compensation: stock is released and the order cancelled when payment fails.
- Observability: metrics (Prometheus + Grafana), logs (Loki, with an optional ELK profile) and distributed traces (Tempo), all correlated by trace ID.
- Local Kubernetes (kind) deployment with Helm, autoscaling and zero-downtime rollouts.
- CI/CD with GitHub Actions: build, test, image publishing, and a deploy-and-smoke-test run on an ephemeral kind cluster.
- Everything runs on a 16 GB Windows laptop.

### Non-goals

- Any frontend. The API is exercised with HTTP files / curl / Postman and the end-to-end smoke test.
- Real money, multiple currencies, taxes, shipping cost calculation.
- Product search engine, recommendations, reviews, wishlists.
- Cloud deployment (possible optional phase after phase 7, not designed here).
- Service mesh, gRPC, GraphQL, event sourcing/CQRS, Spring Cloud Config Server.
- Sending real SMS or emails by default.

### Anti-goals (failure even if it "works")

- Services that share a database, read each other's tables or join across databases.
- Features added without tests, metrics and logs.
- Secrets (Stripe keys, JWT private keys, passwords) committed to git.
- Code the owner cannot explain.
- A stack that does not fit in the laptop's memory budget.
- The "all services first, infrastructure bolted on at the end" shape of most abandoned versions of this project.

## 3. Constraints

- **Language/framework:** Java 21, latest stable Spring Boot 4.x and the matching Spring Cloud release train. Maven.
  - Spring Boot 4 uses Jackson 3 (`tools.jackson` packages) and modular starters (Flyway needs `spring-boot-starter-flyway`, which Initializr's "Flyway Migration" adds). Most online tutorials are Spring Boot 3; expect small differences.
- **Database:** PostgreSQL, one container per service, Flyway migrations.
- **Repository:** a single Git repository (monorepo) containing every service and all deployment files, hosted on GitHub.
- **Projects are generated with Spring Initializr**, one per service, then attached to the root POM (section 9).
- **Hardware:** 16 GB RAM, Windows 11, Docker Desktop (WSL2). Docker gets roughly 8–10 GB. Compose and the kind cluster never run at the same time.
- **Cost:** zero. Stripe in test mode, Mailpit for email, local Kubernetes.
- **Way of working (owner's choice "C, mixed"):** Claude builds the reference slice and the infrastructure-heavy phases and explains them; the owner builds most business services following the reference pattern; Claude reviews.

## 4. Approaches considered

### Build order (owner picked A)

- **A. Thin end-to-end slice first, then grow (chosen).** Phase 1 delivers one request path through gateway, discovery, a service, its database, Docker and CI. Every later phase extends something already running. Always demoable; infrastructure learned in small steps; problems surface early.
- **B. All services first, infrastructure later.** Fast visible features, but metrics, tracing, logging and health checks get retrofitted into every service at once, and CI arrives last. Rejected.
- **C. Infrastructure first.** Kubernetes, Helm, observability and CI before business code. Weeks with nothing to observe. Rejected.

### Other decisions and the alternatives behind them

| Decision | Chosen | Alternative | Why |
|---|---|---|---|
| Kubernetes target | Local kind cluster (owner) | Managed cloud cluster | Free; cloud kept as an optional later phase. |
| Message broker | Kafka, single node, KRaft (owner) | RabbitMQ | Event log with replay; most requested in Java backend roles. Memory capped. |
| Databases | One Postgres container per service (owner) | One shared server, separate databases | Physical isolation; costs only ~0.5 GB more. |
| Authentication | Own JWT in a separate Auth Service (owner) | Keycloak | Fits memory; teaches token signing/validation; mirrors the Keycloak split so Keycloak could replace Auth Service later without touching others. |
| Logs | Loki by default, ELK as an optional Compose profile (Claude, accepted) | ELK always on | ELK needs 3–4 GB; Loki shares Grafana with metrics and traces. |
| Service discovery | Eureka under Compose; disabled on Kubernetes via profile (owner: Eureka; Claude: the switch) | Eureka everywhere | Kubernetes Services already do discovery and load balancing. |
| Sync calls | REST with Spring `RestClient` (Claude) | gRPC, OpenFeign | gRPC adds setup for little gain; OpenFeign is in maintenance mode. |
| Saga style | Orchestrated by Order Service (Claude's recommendation, accepted by owner) | Choreography (each service reacts to the previous one's event) | The whole checkout state machine lives in one place: easier to follow, test and explain. Choreography is fine for 2 steps but gets hard to trace at 4. |
| Payments | Stripe test mode + a `fake` provider profile (Claude) | Fake only | Real integration incl. webhooks, while CI and reviewers run without keys. |
| Email | Mailpit (SMTP catcher with web UI); SendGrid/Twilio adapters optional (Claude) | Real providers by default | Free, no risk of emailing real people. |
| K8s packaging | Helm, one shared chart for all Spring services (Claude) | Kustomize, raw manifests | Reuse across 10 Spring apps; strong CV keyword. |
| Cart storage | Postgres now, Redis in phase 7 (owner) | Redis from the start | One less tool while learning the core. |

## 5. Architecture

```
                    client (curl / Postman / smoke test)
                                  |
                           [ api-gateway ]  :8080   JWT check, routing, rate limit (phase 7)
                                  |
        ------------------------------------------------------------------
        |        |         |          |        |        |         |        |
      auth     user     catalog   inventory   cart    order    payment  notification
      :8081    :8082    :8083     :8084       :8085   :8086    :8087    :8088
        |        |         |          |        |        |         |        |
      pg-auth  pg-user  pg-catalog pg-inv   pg-cart  pg-order  pg-pay   pg-notif

   [ discovery-server :8761 ]  (Eureka, Compose only)
   [ kafka :9092 ]  events and saga commands
   [ prometheus | loki | tempo | grafana ]  observability
   [ mailpit ]  email inbox UI
```

- **Clients only talk to the gateway.** Services are not exposed outside the Docker/Kubernetes network.
- **Synchronous calls (REST)** are used only when the caller needs an answer now: Order reads the cart and current prices at checkout.
- **Asynchronous messages (Kafka)** for everything that can happen later or spans services: registration fan-out, product creation, the checkout saga, notifications.
- **IDs** are UUIDs. **Money** is stored as `long` minor units (cents) with a single configured currency (default `USD`, Stripe test mode).
- **Errors** use RFC 9457 Problem Details (Spring's `ProblemDetail`).
- **Java 21 virtual threads** are enabled (`spring.threads.virtual.enabled=true`) in the servlet-based services.

### 5.1 Services

**auth-service** (Claude builds, phase 1)
- Owns credentials: email, BCrypt password hash, roles (`CUSTOMER`, `ADMIN`), refresh tokens.
- `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /auth/me`.
- Access token: JWT signed with RS256, 15-minute lifetime, claims `sub` (user ID), `email`, `roles`.
- Refresh token: random opaque value, stored hashed, 7-day lifetime, rotated on every use (reuse of an old one revokes the family).
- Publishes the public key as a JWK Set at `GET /.well-known/jwks.json`.
- The private key is loaded from a PEM file path given by configuration (a Compose-mounted file, a Kubernetes Secret). A script generates a dev key pair into a git-ignored folder. Keys are never generated silently at startup, since restarts would invalidate every token.
- An admin account is created at startup from `ADMIN_EMAIL` / `ADMIN_PASSWORD` environment variables if it does not exist. No passwords in migrations.
- From phase 3: publishes `UserRegistered` through the outbox.

**user-service** (owner builds, phase 3)
- Owns profiles: name, phone, shipping addresses.
- Creates the profile when it consumes `UserRegistered`; never handles passwords.
- `GET/PUT /users/me`, address CRUD under `/users/me/addresses`.

**catalog-service** (owner builds, phase 2)
- Owns products (name, description, price in cents, category, active flag) and categories.
- Public: `GET /products` (paginated, filter by category), `GET /products/{id}`, `GET /categories`.
- Admin (`ADMIN` role): create/update/deactivate products and categories.
- Internal batch lookup used by Order at checkout: `GET /products?ids=...`.
- From phase 3: publishes `ProductCreated`.

**inventory-service** (owner builds, phase 2)
- Owns stock per product: `available`, `reserved`, and reservations per order.
- Admin: `PUT /inventory/{productId}` to set stock. Public: `GET /inventory/{productId}`.
- Reservation must be safe under concurrency: two orders can never both take the last unit. Done with a conditional atomic update (`UPDATE ... SET available = available - :q WHERE available >= :q`) or optimistic locking; proven by a concurrent integration test.
- Phase 2: reserve/release/commit exist as service methods with tests. Phase 3: stock row created on `ProductCreated`. Phase 4: driven by saga commands.

**cart-service** (owner builds, phase 3)
- One cart per user: items with product ID and quantity.
- `GET /cart`, `POST /cart/items`, `PATCH /cart/items/{productId}`, `DELETE /cart/items/{productId}`, `DELETE /cart`.
- Validates product existence against Catalog when adding an item.
- Clears the cart when it consumes `OrderConfirmed`.

**order-service** (owner builds basics in phase 3; saga paired in phase 4)
- Owns orders, order items (with the price at the time of purchase) and the saga state.
- `POST /orders/checkout` with `{ paymentMethod }`: reads the cart (REST, forwarding the user's JWT), reads current prices from Catalog, creates the order, starts the saga, returns `202 Accepted` with the order ID.
- `GET /orders`, `GET /orders/{id}` for the order history and status (the client polls).
- Admin: `PATCH /orders/{id}/status` to `SHIPPED` / `DELIVERED`, which emits events for shipping notifications.
- Stores the customer email from the JWT so notifications don't need another lookup.

**payment-service** (paired, phase 4)
- Owns payment attempts per order.
- `stripe` profile: creates and confirms a Stripe PaymentIntent server-side, using Stripe's test payment method IDs (`pm_card_visa` succeeds, `pm_card_chargeDeclined` fails). Since there is no frontend, the client passes the test payment method ID in the checkout request.
- Webhook endpoint `POST /payments/webhooks/stripe`: verifies the signature and handles duplicate deliveries idempotently. Forwarded locally with the Stripe CLI.
- `fake` profile (default in Compose and CI): the same contract, no network; `pm_card_chargeDeclined` fails and anything else succeeds.

**notification-service** (owner builds, phase 4)
- Consumes `UserRegistered`, `OrderConfirmed`, `OrderCancelled`, `OrderShipped`, `OrderDelivered` and sends emails through SMTP (Mailpit locally).
- Owns a log of sent notifications, which doubles as its idempotency record.
- A `NotificationSender` interface with SMTP as default; SendGrid/Twilio implementations enabled only when keys are configured.

**api-gateway** (Claude builds, phase 1)
- Spring Cloud Gateway (reactive). Routes `/api/v1/<service>/**` to each service.
- Validates the JWT against Auth Service's JWK Set; public routes (register, login, refresh, product browsing, JWKS) bypass the check.
- Phase 7: rate limiting with the Redis rate limiter.

**discovery-server** (Claude builds, phase 1)
- Eureka server. Compose only.

### 5.2 Security model

- The gateway rejects missing or invalid tokens early.
- **Every service also validates the JWT itself** (OAuth2 Resource Server against the same JWK Set). Nothing inside the network is trusted just because it got past the gateway.
- The JWK Set URL is a plain configuration property pointing at Auth Service by network DNS name (`http://auth-service:8081/.well-known/jwks.json` in both Compose and Kubernetes), not a `lb://` URI, because the resource server fetches it with its own HTTP client. Keys are cached, so Auth Service being briefly down does not break token validation.
- The API is versioned in the path. Gateway routes strip only `/api`, so `GET /api/v1/auth/me` reaches Auth Service as `GET /v1/auth/me`. Each service owns its versions: a breaking change adds `/v2/...` endpoints in the service and a matching gateway route, while `/v1` keeps working.
- Services read the user ID from the token's `sub` claim and roles from `roles`. Admin endpoints require `ADMIN`.
- Service-to-service REST calls made on behalf of a user forward that user's JWT.
- Kafka messages carry no user tokens; consumers trust the broker network (Kafka authentication is a non-goal).

### 5.3 Discovery: Compose vs Kubernetes

- **Compose (`default` profile):** every app registers with Eureka. The gateway routes to `lb://<service-name>`; `RestClient` calls between services use a `@LoadBalanced` builder, so `http://catalog-service/...` resolves through Eureka.
- **Kubernetes (`kubernetes` profile):** `eureka.client.enabled=false`. Gateway routes and `RestClient` base URLs point at Kubernetes Service DNS names (`http://catalog-service:8083`), and Kubernetes balances across pods.
- Base URLs are configuration properties, so the switch is configuration only, no code branches.

## 6. Events and the checkout saga

### 6.1 Messaging rules

- **Transactional outbox:** a service that changes data and emits an event writes both in the same database transaction (an `outbox` table). A scheduled publisher sends pending rows to Kafka and marks them sent. No event is lost if Kafka is down, and none is sent for a rolled-back change.
- **Idempotent consumers:** every message has an `eventId`. Consumers record processed IDs in a `processed_events` table inside the same transaction as their change, and skip duplicates. Delivery is at-least-once.
- **Envelope:** JSON `{ eventId, type, occurredAt, payload }`. Message key = aggregate ID (order ID, product ID, user ID), so all messages about one order stay in order on one partition.
- **Payloads carry what consumers need** so they don't call back: `UserRegistered` and the order events include the customer email; `ChargePayment` includes amount, currency and payment method ID; stock commands include product IDs and quantities.
- **No shared code library.** Each service defines its own event classes. Contracts are documented in `docs/events.md`. This avoids coupling every service to a shared JAR.
- Failed messages are retried a few times, then sent to a dead-letter topic (`<topic>.DLT`).
- Trace context propagates through Kafka headers (Micrometer observation enabled on templates and listeners).

### 6.2 Topics

| Topic | Producer | Messages | Consumers |
|---|---|---|---|
| `auth.events` | auth | `UserRegistered` | user, notification |
| `catalog.events` | catalog | `ProductCreated` | inventory |
| `inventory.commands` | order | `ReserveStock`, `ReleaseStock`, `CommitStock` | inventory |
| `inventory.events` | inventory | `StockReserved`, `StockReservationFailed` | order |
| `payment.commands` | order | `ChargePayment` | payment |
| `payment.events` | payment | `PaymentSucceeded`, `PaymentFailed` | order |
| `order.events` | order | `OrderConfirmed`, `OrderCancelled`, `OrderShipped`, `OrderDelivered` | cart, notification |

### 6.3 Checkout saga (orchestrated by Order Service)

```
POST /orders/checkout
  -> order PENDING, outbox: ReserveStock
StockReserved             -> AWAITING_PAYMENT, outbox: ChargePayment
StockReservationFailed    -> CANCELLED (OUT_OF_STOCK), outbox: OrderCancelled
PaymentSucceeded          -> CONFIRMED, outbox: CommitStock + OrderConfirmed
PaymentFailed             -> CANCELLED (PAYMENT_FAILED), outbox: ReleaseStock + OrderCancelled
admin PATCH status        -> SHIPPED / DELIVERED, outbox: OrderShipped / OrderDelivered
```

- `CommitStock` turns the reservation into a sale. `ReleaseStock` returns the reserved units to `available`.
- Order status transitions are enforced in one place (an explicit state machine method), and illegal transitions are rejected.
- Phase 7 adds a timeout job: orders stuck in `PENDING`/`AWAITING_PAYMENT` too long are cancelled and their stock released.

## 7. Observability

- **Metrics:** every Spring app exposes `/actuator/prometheus` (Micrometer). Prometheus scrapes them. Grafana dashboards, provisioned as JSON files in the repo, show request rate, error rate and latency per service (RED), JVM memory/GC, Kafka consumer lag and order outcomes (a custom counter for confirmed/cancelled orders).
- **Logs:** apps log JSON to stdout using Spring Boot's built-in structured logging (ECS format), including `traceId` and `spanId`. Grafana Alloy ships container logs to Loki.
- **Traces:** Micrometer Tracing with the OpenTelemetry bridge exports over OTLP to Tempo. A single checkout shows as one trace across gateway, order, Kafka, inventory, payment and notification.
- **Correlation:** Grafana links from a log line to its trace and from a trace to its logs.
- **ELK profile:** `docker compose --profile elk up` starts Elasticsearch, Logstash and Kibana fed from the same JSON logs. Off by default for memory reasons.
- **Health:** actuator liveness/readiness probes, used by Compose healthchecks and Kubernetes probes.

## 8. Deployment

### 8.1 Docker

- One Dockerfile pattern shared by all Spring apps: multi-stage build, Spring Boot layered JAR, Eclipse Temurin 21 JRE base, non-root user.
- JVM sized for containers: `-XX:MaxRAMPercentage=75` with container memory limits of about 300–400 MB per app.

### 8.2 Docker Compose (development)

- `deploy/compose/compose.yaml` starts the apps, 8 Postgres containers (memory-capped, small `shared_buffers`), Kafka (KRaft, heap ~512 MB), Mailpit and the observability stack.
- Healthchecks plus `depends_on: condition: service_healthy` give a clean startup order.
- `.env.example` is committed; `.env` (Stripe keys, admin credentials) is git-ignored.
- Estimated memory: ~6 GB without ELK.

### 8.3 Kubernetes (kind, local)

- `deploy/kind/cluster.yaml`: a kind cluster with a port mapping so the gateway is reachable on `localhost`. No ingress controller is needed (ingress-nginx is retired; the Gateway API is an optional extra).
- `deploy/helm/spring-service`: one chart used by every Spring app with a values file per service (Deployment, Service, ConfigMap, Secret refs, probes, resource requests/limits, HPA).
- Postgres per service: a StatefulSet template using the official `postgres` image with a PersistentVolumeClaim. (Bitnami charts are avoided because of their 2025 licensing/catalog changes.)
- Kafka: a single-node KRaft StatefulSet using the official `apache/kafka` image. The Strimzi operator is an optional extra.
- `kubernetes` Spring profile: Eureka off, Service DNS URLs.
- metrics-server installed in kind so the Horizontal Pod Autoscaler works. Rolling updates with readiness probes give zero-downtime deploys.
- A lighter observability set on the cluster: Prometheus and Grafana.

### 8.4 CI/CD (GitHub Actions)

- **Per-service CI:** path filters run only the jobs for changed services: `mvn -B verify` (unit and Testcontainers integration tests; Docker is available on GitHub-hosted Ubuntu runners), then image build.
- **Images:** pushed to GitHub Container Registry (GHCR) on merges to `main`, tagged with the commit SHA.
- **Deploy check:** on `main`, a job creates a kind cluster inside the runner, installs everything with Helm (fake payment profile) and runs the end-to-end smoke test.
- **Local deployment:** a script (`scripts/deploy-kind.sh` plus a PowerShell twin) installs or upgrades the same charts on the owner's kind cluster. A pipeline cannot reach a laptop cluster, so this is how CD works for a local target, and the README says so honestly.

## 9. Repository layout and project generation

```
ecommerce-platform/
  pom.xml                     root: parent spring-boot-starter-parent, Spring Cloud BOM, <modules>
  services/
    auth-service/  user-service/  catalog-service/  inventory-service/
    cart-service/  order-service/  payment-service/  notification-service/
  platform/
    api-gateway/  discovery-server/
  deploy/
    compose/  kind/  helm/  observability/   (Prometheus, Loki, Tempo, Alloy, Grafana config)
  e2e/                        end-to-end smoke test
  scripts/                    dev key generation, deploy helpers
  docs/                       this design, events.md, ADRs, how-to-run
  .github/workflows/
```

- Each service is generated with Spring Initializr (Maven, Java 21, Jar, latest stable Spring Boot 4.x), unzipped into its folder, and its `<parent>` changed to the root POM. Spring Boot and Spring Cloud versions live only in the root POM.
- Each service is generated when its phase starts.
- **Base dependencies for every business service:** Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Spring Boot Actuator, Prometheus, Eureka Discovery Client, OAuth2 Resource Server, Testcontainers.
- **Extras:** notification: Java Mail Sender. Payment: `com.stripe:stripe-java` (added by hand). Kafka users (all business services from phase 3): Spring for Apache Kafka. Optionally `springdoc-openapi` for API docs (added by hand).
- **api-gateway:** Reactive Gateway, Eureka Discovery Client, OAuth2 Resource Server, Actuator, Prometheus.
- **discovery-server:** Eureka Server, Actuator, Prometheus.
- **Later phases:** Distributed Tracing + OTLP (phase 5), Resilience4J (phase 7), Spring Data Redis (phase 7).
- **Skipped:** DevTools, Docker Compose Support. No Lombok (owner's decision); records cover DTOs, and entities are written by hand.
- Inside a service: package by feature (`product/`, `category/`, `outbox/`), not by layer.
- Ports as in section 5.

## 10. Testing

- **Unit tests** for domain logic: the order state machine, reservation rules, token creation.
- **Integration tests with Testcontainers** (real Postgres, real Kafka) for repositories, Flyway migrations, outbox publishing and idempotent consumers.
- **Concurrency test** for stock reservation (many parallel reservations for the last units).
- **End-to-end smoke test** (`e2e/`): register, log in, create a product, set stock, add to cart, checkout with a succeeding and a declining payment method, assert final order states and that the cancelled order's stock came back. It runs against Compose locally and kind in CI.
- **Load test** (phase 7): a k6 script that drives checkout traffic and shows the HPA adding pods.

## 11. Phases

Each phase ends demoable, with CI green and a short "what I learned / how to run" note in `docs/`.

| # | Phase | Built by | Done when |
|---|---|---|---|
| 0 | Repo foundation: root POM, `.gitignore`/`.gitattributes`, README skeleton, CI workflow, empty Compose file | Claude | CI runs green on `main` |
| 1 | Reference slice: discovery-server, api-gateway, auth-service + Postgres, Dockerfile pattern, Compose, dev key script, Testcontainers tests, metrics endpoint, JSON logs | Claude, explained step by step | `docker compose up`; register, log in, call `GET /api/auth/me` through the gateway with a token (401 without); refresh works; services visible in Eureka; CI builds images |
| 2 | catalog-service and inventory-service (no Kafka yet) | Owner, Claude reviews | Admin creates products and sets stock; public browsing with pagination; concurrency test passes |
| 3 | Kafka in Compose; outbox and idempotent-consumer reference in auth-service (Claude); user-service, cart-service, order-service basics; `ProductCreated` creates stock rows | Owner, with the Claude reference | Registering creates a profile through Kafka; cart works; checkout creates a `PENDING` order with price snapshots |
| 4 | Checkout saga: payment-service (fake + Stripe test), notification-service with Mailpit, compensation, shipping status updates | Paired | Successful checkout is `CONFIRMED`, cart cleared, email visible in Mailpit; declined payment is `CANCELLED` with stock released; e2e smoke test green |
| 5 | Observability: Prometheus, Grafana dashboards, Loki, Tempo, trace propagation through Kafka; ELK profile | Claude, explained | One checkout visible as one trace; dashboards show RED metrics and Kafka lag; logs searchable by trace ID |
| 6 | Kubernetes: kind cluster, Helm chart, Postgres and Kafka StatefulSets, `kubernetes` profile, HPA, CI deploy-and-smoke job, local deploy script | Claude, explained | Whole platform runs on kind; smoke test passes in CI on kind; a rolling update shows no failed requests |
| 7 | Hardening: Resilience4j on REST calls, gateway rate limiting with Redis, saga timeout job, Redis-backed cart, k6 load test showing autoscaling | Mixed | Load test shows HPA scaling; killing a service mid-checkout ends in a consistent state |

Optional afterwards: cloud deployment, Keycloak swap, Strimzi, Gateway API.

## 12. Left to the builder

- Exact request/response shapes beyond the endpoint list, table schemas and migration contents.
- Dashboard panel details, retry counts and backoff values, HPA thresholds.
- Choice between a conditional update or optimistic locking for reservations, provided the concurrency test passes.
- Naming of internal classes and packages within the package-by-feature rule.

## 13. Open items and notes

- **Maven group ID:** `com.arthuurdp.ecommerce` for every project. Base package per app: `com.arthuurdp.ecommerce.<app>` (for example `com.arthuurdp.ecommerce.auth`).
- Dev JWT key pair lives in the git-ignored `secrets/` folder at the repository root.
