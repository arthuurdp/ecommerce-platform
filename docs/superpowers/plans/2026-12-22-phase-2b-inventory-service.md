# Inventory Service Implementation Plan (phase 2, part 2)

> **For agentic workers:** the owner implements this plan by hand and Claude reviews each task (spec section 11). Do not implement tasks unless the owner asks. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Admins set the stock of each product, anyone can read it, and reserving stock is safe under concurrency: two orders can never both take the last unit.

**Architecture:** A new servlet-based service in `services/inventory-service`, with its own PostgreSQL database, copied from catalog-service. Stock changes are single conditional `UPDATE` statements, so the database decides who gets the last unit. Reserve, release and commit are service methods only; the checkout saga will call them in phase 4.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Spring Cloud 2026.0.0, Spring Data JPA, Flyway, PostgreSQL 18, Testcontainers 2, JUnit 6, REST Assured 7.

**Spec:** `docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md` (sections 5.1, 5.2, 6.3, 10, 11, 12)

## Global Constraints

- Base package `com.arthuurdp.ecommerce.inventory`; package by feature (`stock/`, `reservation/`) with `dto/` inside each; shared classes in `shared/` and `shared/exceptions/`, as in catalog-service.
- Port 8084. Public paths start with `/api/v1/...`; inside the service they are `/v1/...`.
- Local database `localhost:5435/inventory`, user `inventory`.
- No Lombok, no explanatory comments, no blank line after a class's opening brace, long statements on one line. DTOs are records; a `@Component` mapper converts entity to response.
- Services return entities and the controller maps them, as in catalog-service. Service methods use short names (`getByProductId`, `reserve`).
- Errors are `ProblemDetail` (RFC 9457).
- The service never reads another service's database, and does not call catalog-service in this phase.
- Migrations that have been merged are never edited; add a new one.

## Decisions the spec left open

| Topic | Decision |
|---|---|
| Creating stock rows | `PUT /v1/inventory/{productId}` creates the row if it is missing. The product is not checked against the catalog: in phase 3 the row is created by the `ProductCreated` event instead. |
| What `PUT` sets | `available`: units free to sell, from 0 to 1,000,000. `reserved` is never changed by an admin. |
| Unknown product | `GET` answers 404 with title `Stock not found`. Reserving it fails like an out-of-stock product. |
| `GET` response | `StockResponse(productId, available, reserved, updatedAt)`. Public, like the catalog. |
| Reservation scope | One reservation per order, with one line per product. All lines succeed or none do. |
| Repeated commands | Reserving, releasing or committing the same order twice changes nothing the second time. In phase 4 Kafka delivers at least once, so the saga can repeat a command. If two reserves for the same order run at the same moment, the `unique (order_id, product_id)` constraint rejects one and its transaction rolls back. |
| Concurrency technique | Conditional atomic update (spec section 12 leaves the choice), backed by `check (available >= 0)` and `check (reserved >= 0)` in the database. |
| Release and commit | Act only on lines still `RESERVED`; lines already released or committed are left alone. |
| HTTP for reservations | None in phase 2. |

## Review Focus

1. **The last unit, requested by many orders at once.** Exactly one order gets it. Task 4.
2. **Two orders that ask for the same products in opposite order.** Both succeed, with no "deadlock detected" error. Task 4.
3. **The same order reserved twice**, as a repeated saga command would do. The second call changes nothing. Task 3.
4. **A decimal or huge `available` (`1.5`, `2147483648`).** It must answer 400, not be rounded or overflow. Task 2.
5. **Expired or garbage token on the public `GET`.** Reading must still work. Task 2.

## File Structure

```
services/inventory-service/
  pom.xml
  src/main/java/com/arthuurdp/ecommerce/inventory/
    InventoryServiceApplication.java
    security/SecurityConfig.java           public and protected filter chains
    shared/    BaseEntity
      exceptions/ ResourceNotFoundException, InsufficientStockException
    stock/     Stock, StockRepository, StockService, StockController, StockMapper
      dto/        SetStockRequest, StockResponse
    reservation/ Reservation, ReservationStatus, ReservationLine, ReservationRepository, ReservationService
    web/GlobalExceptionHandler.java
  src/main/resources/application.yaml
  src/main/resources/db/migration/  V1__create_stock.sql, V2__create_reservations.sql
  src/test/java/com/arthuurdp/ecommerce/inventory/
    TestcontainersConfiguration.java, TestInventoryServiceApplication.java
    ActuatorTest.java, SecurityTest.java
    support/   AbstractIntegrationTest, TestTokens
    stock/     StockTest, StockApi
    reservation/ ReservationTest, ReservationConcurrencyTest
```

---

### Task 1: Service skeleton and security

**Files:**
- Create: `services/inventory-service/` (generated), `application.yaml`, `security/SecurityConfig.java`, `shared/BaseEntity.java`, test classes `TestcontainersConfiguration`, `TestInventoryServiceApplication`, `support/AbstractIntegrationTest`, `support/TestTokens`, `ActuatorTest`, `SecurityTest`
- Modify: `pom.xml` (root)

**Interfaces:**
- Consumes: the catalog-service files with the same names, as models.
- Produces: `TestTokens.admin()` and `TestTokens.customer()`, returning a full `Authorization` value; `AbstractIntegrationTest`; `BaseEntity` with `getCreatedAt()` and `getUpdatedAt()`.

- [ ] **Step 1: Generate the project** at https://start.spring.io with the same settings and dependencies as catalog-service: artifact `inventory-service`, package `com.arthuurdp.ecommerce.inventory`. Copy only `pom.xml` and `src/` to `services/inventory-service/`, delete the generated test and `application.properties`.

- [ ] **Step 2: Attach it to the monorepo.** Same `<parent>` and dependency list as catalog-service; add `<module>services/inventory-service</module>` to the root POM, before `e2e`.

- [ ] **Step 3: Copy the configuration.** Copy catalog-service's `application.yaml` and change: name `inventory-service`, port 8084, datasource `${INVENTORY_DB_URL:jdbc:postgresql://localhost:5435/inventory}`, `${INVENTORY_DB_USER:inventory}`, `${INVENTORY_DB_PASSWORD:inventory}`. Keep `accept-float-as-int: false` and the JWT block.

- [ ] **Step 4: Copy the test support.** `TestTokens`, `TestcontainersConfiguration` and `TestInventoryServiceApplication` as they are, with the new package. `AbstractIntegrationTest` without the `cleanDatabase` method for now: there are no tables yet. Copy `shared/BaseEntity`.

- [ ] **Step 5: Write the failing tests.** `ActuatorTest`: the same two tests as catalog-service. `SecurityTest`:

```java
@Test
void writesRequireAdmin() throws Exception {
    mvc.perform(put("/v1/anything")).andExpect(status().isUnauthorized());
    mvc.perform(put("/v1/anything").header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isForbidden());
    mvc.perform(put("/v1/anything").header(AUTHORIZATION, TestTokens.admin())).andExpect(status().isNotFound());
}
```

- [ ] **Step 6: Run** `./mvnw -pl services/inventory-service verify`. Expected: both classes fail, as they did in catalog Task 1.

- [ ] **Step 7: Write `SecurityConfig`** from catalog-service's. The public chain matches `GET /v1/inventory/**`, the actuator paths and `/error`; the protected chain needs `ADMIN`.

- [ ] **Step 8: Run and see them pass**, then commit: `feat(inventory): scaffold inventory-service with role-based security`

**Review checkpoint:** ask Claude to review before Task 2.

---

### Task 2: Set and read stock

**Files:**
- Create: `V1__create_stock.sql`, everything in `stock/`, `shared/exceptions/ResourceNotFoundException.java`, `web/GlobalExceptionHandler.java`, test `stock/StockTest.java`, test `stock/StockApi.java`
- Modify: `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: `BaseEntity`, `TestTokens`, `AbstractIntegrationTest`.
- Produces:
  - `Stock extends BaseEntity`: `getProductId()`, `getAvailable()`, `getReserved()`. Its `@Id` is `UUID productId`, set by the caller, with no generator.
  - `StockRepository extends JpaRepository<Stock, UUID>` with `void upsertAvailable(UUID productId, int available)`.
  - `StockService`: `Stock getByProductId(UUID productId)` and `Stock setAvailable(UUID productId, int available)`.
  - `StockResponse(UUID productId, int available, int reserved, Instant updatedAt)`.
  - `ResourceNotFoundException(String resource, String fieldName, Object fieldValue)` and `GlobalExceptionHandler`, copied from catalog-service. Keep the handlers for not found, validation, unreadable body and malformed parameters; drop the catalog-only ones.
  - Test helper `StockApi(MockMvc)`: `set(String productId, int available)` and `setFromJson(String productId, String json)`, both with the admin token, returning `ResultActions`.

| Endpoint | Body | Answers |
|---|---|---|
| `PUT /v1/inventory/{productId}` | `SetStockRequest(available)` | 200 with `StockResponse`, 400 |
| `GET /v1/inventory/{productId}` | | 200; 404 if there is no stock row; 400 if the ID is malformed |

- [ ] **Step 1: Write `StockTest`** (failing):

  - `adminSetsStockAndAnyoneReadsIt`: `set(id, 10)` answers 200 with `available` 10 and `reserved` 0; an anonymous `GET` returns the same.
  - `settingAgainReplacesAvailable`: `set(id, 10)` then `set(id, 3)`; the `GET` shows `available` 3 and `StockRepository.count()` is 1.
  - `zeroIsAllowed`: `set(id, 0)` answers 200.
  - `rejectsInvalidAvailable`: `-1`, `1000001`, `1.5`, `2147483648`, `"ten"` and a missing `available` answer 400, through `setFromJson`.
  - `unknownProductIs404`: title `Stock not found`.
  - `malformedIdIs400`: `GET` and `PUT` on `/v1/inventory/abc`.
  - `onlyAdminsSetStock`: `PUT` without a token answers 401, with a customer token 403.
  - `readingIgnoresInvalidToken`: `GET` with `Authorization: Bearer garbage` answers 200.

- [ ] **Step 2: Run and see them fail** with 404 or 401.

- [ ] **Step 3: Write the migration** `V1__create_stock.sql`. Table `stock`: `product_id uuid` primary key, `available integer check (available >= 0)`, `reserved integer default 0 check (reserved >= 0)`, `created_at` and `updated_at` `timestamptz default now()`, all `not null`. The checks are the last line of defense: even a bug in the code cannot make stock negative.

- [ ] **Step 4: Clean the table between tests.** Add `cleanDatabase()` to `AbstractIntegrationTest` with `truncate table stock`.

- [ ] **Step 5: Implement the feature**

  - `SetStockRequest(@NotNull @PositiveOrZero @Max(1_000_000) Integer available)`.
  - `upsertAvailable` is a native query, so two simultaneous first `PUT`s cannot both try to insert the same row:

```sql
insert into stock (product_id, available) values (:productId, :available)
on conflict (product_id) do update set available = excluded.available, updated_at = now()
```

  Annotate it with `@Modifying(clearAutomatically = true)` and `@Query(nativeQuery = true, ...)`, and name the parameters with `@Param`. Do not use `save(new Stock(...))`: the ID is set by hand, so Spring Data would run a `SELECT` and a `merge` first, and two first `PUT`s could still collide.
  - `setAvailable` is `@Transactional`: it calls `upsertAvailable`, then returns `getByProductId(productId)`. `clearAutomatically` makes that read come from the database, not from a stale copy in memory.
  - `@UpdateTimestamp` in `BaseEntity` only works when Hibernate saves the entity itself. Every change to `stock` in this service is a query, so each one sets `updated_at = now()` (or `updatedAt = CURRENT_TIMESTAMP` in JPQL) by hand.

- [ ] **Step 6: Run and see them pass**, then commit: `feat(inventory): set and read stock`

**Review checkpoint:** ask Claude to review before Task 3.

---

### Task 3: Reserve, release and commit

**Files:**
- Create: `V2__create_reservations.sql`, everything in `reservation/`, `shared/exceptions/InsufficientStockException.java`, test `reservation/ReservationTest.java`
- Modify: `StockRepository`, `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: `Stock`, `StockRepository`, `StockService.setAvailable` (for test setup).
- Produces:
  - `record ReservationLine(UUID productId, int quantity)`.
  - `enum ReservationStatus { RESERVED, RELEASED, COMMITTED }`.
  - `Reservation extends BaseEntity`: `getId()`, `getOrderId()`, `getProductId()`, `getQuantity()`, `getStatus()`, `setStatus(ReservationStatus)`; constructor `Reservation(UUID orderId, UUID productId, int quantity)`, which starts `RESERVED`. ID from `@UuidGenerator(style = VERSION_7)`.
  - `ReservationRepository`: `boolean existsByOrderId(UUID orderId)` and `List<Reservation> findByOrderIdOrderByProductId(UUID orderId)` with `@Lock(LockModeType.PESSIMISTIC_WRITE)`.
  - `StockRepository`: `int reserve(UUID productId, int quantity)`, `int release(UUID productId, int quantity)`, `int commit(UUID productId, int quantity)`. Each returns the number of rows changed: 1 or 0.
  - `ReservationService`: `void reserve(UUID orderId, List<ReservationLine> lines)`, `void release(UUID orderId)`, `void commit(UUID orderId)`, all `@Transactional`.
  - `InsufficientStockException(UUID productId) extends RuntimeException`, with `getProductId()`. Being unchecked, it rolls the transaction back. No HTTP handler: no endpoint throws it in phase 2.

- [ ] **Step 1: Write `ReservationTest`** (failing). It calls the services directly; set up stock with `StockService.setAvailable` and check it with `StockRepository.findById`. With products `A` at 10 and `B` at 5:

  - `reserveMovesUnitsFromAvailableToReserved`: reserve `[A:3, B:2]`; `A` is 7 available and 3 reserved, `B` is 3 and 2; two `RESERVED` lines for the order.
  - `reserveIsAllOrNothing`: with `B` at 1, reserving `[A:3, B:2]` throws `InsufficientStockException` with `getProductId()` equal to `B`; `A` is still 10 and 0; the order has no lines.
  - `unknownProductCannotBeReserved`: a random product ID throws `InsufficientStockException`.
  - `reservingSameOrderTwiceChangesNothing`: reserving `[A:3]` twice leaves `A` at 7 and 3, with one line.
  - `rejectsInvalidLines`: an empty list, quantity 0, quantity -1 and the same product twice throw `IllegalArgumentException`.
  - `releaseReturnsUnits`: after reserving `[A:3]`, release; `A` is 10 and 0, the line is `RELEASED`. A second release changes nothing.
  - `commitRemovesReservedUnits`: after reserving `[A:3]`, commit; `A` is 7 and 0, the line is `COMMITTED`. A second commit, and a release after it, change nothing.
  - `releaseOrCommitUnknownOrderDoesNothing`.

- [ ] **Step 2: Run and see them fail.**

- [ ] **Step 3: Write the migration** `V2__create_reservations.sql`. Table `reservations`: `id uuid` primary key, `order_id uuid`, `product_id uuid references stock (product_id)`, `quantity integer check (quantity > 0)`, `status varchar(16) check (status in ('RESERVED', 'RELEASED', 'COMMITTED'))`, `created_at`, `updated_at`, all `not null`, plus `unique (order_id, product_id)`. That unique constraint also serves the lookups by `order_id`, because `order_id` is its first column.

- [ ] **Step 4: Clean both tables between tests.** Change the statement to `truncate table reservations, stock`, as one statement for the same reason as in catalog Task 3.

- [ ] **Step 5: Implement the feature**

  - The three stock queries are JPQL `@Modifying` updates, without `clearAutomatically`: clearing would detach the reservations that `release` and `commit` loaded in the same transaction, and their new status would never be saved. The condition and the change happen in the same statement, so nobody can change the row between a check and a write:
    - `reserve`: `available - :quantity`, `reserved + :quantity`, where `available >= :quantity`.
    - `release`: `available + :quantity`, `reserved - :quantity`, where `reserved >= :quantity`.
    - `commit`: `reserved - :quantity`, where `reserved >= :quantity`.
  - `reserve`: validate the lines first. If `existsByOrderId(orderId)`, return without changes. For each line, call `StockRepository.reserve`; on 0 rows throw `InsufficientStockException`, which rolls back the lines already taken in this transaction. Then save one `Reservation` per line.
  - `release` and `commit`: load the order's lines with `findByOrderIdOrderByProductId`, which locks them; two repeated commands then run one after the other. For each `RESERVED` line, call the matching stock query and set the new status. If the query changes 0 rows, throw `IllegalStateException`: the stock no longer matches the reservation, which is a bug.
  - `Reservation.status` is `@Enumerated(EnumType.STRING)`.

- [ ] **Step 6: Run and see them pass**, then commit: `feat(inventory): reserve, release and commit stock`

**Review checkpoint:** ask Claude to review before Task 4.

---

### Task 4: Prove it under concurrency

**Files:**
- Create: test `reservation/ReservationConcurrencyTest.java`
- Modify: `ReservationService`

**Interfaces:**
- Consumes: `ReservationService.reserve`, `StockService.setAvailable`, `StockRepository.findById`, `ReservationRepository`.
- Produces: nothing new; the reserve rules from Task 3 now also hold in parallel.

- [ ] **Step 1: Write `ReservationConcurrencyTest`** (failing). A private helper starts all tasks at the same moment and counts the outcomes:

```java
private Map<String, Integer> runAtOnce(List<Runnable> tasks) throws InterruptedException {
    ExecutorService executor = Executors.newFixedThreadPool(20);
    CountDownLatch start = new CountDownLatch(1);
    Map<String, Integer> outcomes = new ConcurrentHashMap<>();
    for (Runnable task : tasks) {
        executor.submit(() -> {
            try {
                start.await();
                task.run();
                outcomes.merge("ok", 1, Integer::sum);
            } catch (Exception e) {
                outcomes.merge(e.getClass().getSimpleName(), 1, Integer::sum);
            }
        });
    }
    start.countDown();
    executor.shutdown();
    assertThat(executor.awaitTermination(60, TimeUnit.SECONDS)).isTrue();
    return outcomes;
}
```

  - `lastUnitGoesToExactlyOneOrder`: `A` at 1; 20 orders each reserve `[A:1]`. Outcomes are exactly `{ok=1, InsufficientStockException=19}`; `A` is 0 and 1; one reservation line in total.
  - `manyOrdersNeverOversell`: `A` at 50; 100 orders each reserve `[A:1]`. Exactly 50 `ok`; `A` is 0 and 50.
  - `oppositeOrderReservationsDoNotDeadlock`: `A` and `B` at 1000; 40 orders, half reserving `[A:1, B:1]` and half `[B:1, A:1]`. All 40 are `ok`; `A` and `B` are 960 and 40.

  The test class must not be `@Transactional`: each order needs its own transaction, as in production.

- [ ] **Step 2: Run and read the result.** The first two tests already pass: the conditional update from Task 3 is what makes them safe. `oppositeOrderReservationsDoNotDeadlock` fails with some outcomes named like `CannotAcquireLockException`. Order 1 locks `A` and waits for `B`; order 2 locks `B` and waits for `A`; PostgreSQL notices after about a second and cancels one of them. It is a timing problem: if it passes by luck, run it again.

- [ ] **Step 3 (optional, to see the race): break it on purpose.** In a scratch change, replace `StockRepository.reserve` in `ReservationService` with "find the stock, check `available`, set the new values, save". Run `lastUnitGoesToExactlyOneOrder`: several orders now get the last unit. Then undo the change.

- [ ] **Step 4: Fix the deadlock.** In `reserve`, sort the lines by `productId` before taking any stock. Every order then locks rows in the same order, so none can hold a row another one needs while waiting for one it holds. `release` and `commit` already read their lines ordered by `productId`.

- [ ] **Step 5: Run and see them pass**, then commit: `test(inventory): prove reservations are safe under concurrency`

**Review checkpoint:** ask Claude to review before Task 5.

---

### Task 5: Gateway, Compose, CI and end-to-end test

**Files:**
- Modify: `platform/api-gateway` (`application.yaml`, `SecurityConfig.java`, `GatewaySecurityTest.java`), `deploy/compose/compose.yaml`, `deploy/compose/.env.example`, `.github/workflows/ci.yml`, `e2e/.../Gateway.java`, `e2e/.../AuthFlowE2ETest.java`, `e2e/.../CatalogFlowE2ETest.java`, `docs/how-to-run.md`, `README.md`
- Create: `docs/phase-2-notes.md`

**Interfaces:**
- Consumes: the service from Tasks 1 to 4, the catalog flow and the `Gateway` helper in `e2e`.
- Produces: `/api/v1/inventory/**` on the gateway.

- [ ] **Step 1: Gateway tests** (failing), in `GatewaySecurityTest`:
  - `stockIsPublicToRead`: `GET /api/v1/inventory/{some UUID}` without a token answers 503.
  - `stockWritesRequireToken`: `PUT /api/v1/inventory/{some UUID}` without a token answers 401.

- [ ] **Step 2: Gateway.** A route `inventory-service`: `lb://inventory-service`, `Path=/api/v1/inventory/**`, filters `- StripPrefix=1`. Add `GET /api/v1/inventory/**` to the public chain. Run `./mvnw -pl platform/api-gateway verify`.

- [ ] **Step 3: Compose.** Copy `catalog-db` and `catalog-service` as `inventory-db` and `inventory-service`: database and user `inventory`, `INVENTORY_DB_PASSWORD` (with `:?` on the database), volume `inventory-db-data`, healthcheck on port 8084, `AUTH_JWKS_URI`, `mem_limit: 384m`. The gateway also depends on `inventory-service` being healthy. Add `INVENTORY_DB_PASSWORD=change-me` to `.env.example` and to your own `.env`.

- [ ] **Step 4: End-to-end.**
  - In `Gateway.waitUntilRoutesAreReady`, also wait until `GET /api/v1/inventory/{random UUID}` answers 404: that is inventory-service answering, so the route works.
  - In `AuthFlowE2ETest.servicesAreRegisteredInEureka`, also expect `INVENTORY-SERVICE`.
  - In `CatalogFlowE2ETest`, after the product is created: the admin sets its stock to 10 (200); without a token, `GET /api/v1/inventory/{productId}` shows `available` 10; the customer's `PUT` answers 403.
  - Run with `docker compose -f deploy/compose/compose.yaml up -d --build --wait` and `./mvnw -pl e2e verify -Pe2e`. Expected: 8 healthy containers and 3 end-to-end tests passing.

- [ ] **Step 5: CI and docs.**
  - Add `inventory-service` / `services/inventory-service` to the `images` matrix in `ci.yml`.
  - Add an "Inventory" section to `docs/how-to-run.md`: setting and reading stock through the gateway.
  - Update the status line in `README.md`: phase 2 is done.
  - Write `docs/phase-2-notes.md`, the spec's "what I learned / how to run" note for the phase, in your own words: the catalog and inventory endpoints, why the reservation is a single conditional `UPDATE`, why locks are taken in `productId` order, and anything that surprised you along the way.

- [ ] **Step 6: Run `./mvnw verify`**, then commit: `feat(inventory): expose inventory through the gateway and Compose`

**Review checkpoint:** ask Claude for the final review, then open the pull request.

**Done when:** an admin sets stock through the gateway, anyone reads it, the concurrency tests pass and CI is green. Phase 2 is then complete. Next: the phase 3 plan, which adds Kafka.
