# Kafka and Outbox Implementation Plan (phase 3, part 1)

> **For agentic workers:** this plan is shared work (spec section 11). Each task names who builds it. Claude does not implement the owner's tasks unless asked. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Creating a product creates its stock row through Kafka, and registering an account publishes an event, without losing events when Kafka is down or applying them twice.

**Architecture:** Kafka joins the Compose stack as one small node. A service that emits an event writes it to its own `outbox` table in the same transaction as its data, and a scheduled publisher sends pending rows to Kafka. Consumers record each `eventId` in a `processed_events` table in the same transaction as their change, so a repeated message does nothing.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Spring Kafka 4.2.0, Apache Kafka 4.4.0 (KRaft), PostgreSQL 18, Flyway, Jackson 3, Testcontainers 2, Awaitility.

**Spec:** `docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md` (sections 5.1, 6.1, 6.2, 10, 11)

## Where this fits in phase 3

Phase 3 is too large for one plan. Each part works on its own, and its plan is written when the previous part is merged.

| Part | Content | Built by |
|---|---|---|
| **3a (this plan)** | Kafka, outbox, idempotent consumer; `UserRegistered` and `ProductCreated` | Owner, with Claude guiding |
| 3b | user-service: profile created from `UserRegistered`, addresses | Owner |
| 3c | cart-service: first REST call between services | Owner |
| 3d | order-service basics: checkout creates a `PENDING` order with price snapshots | Owner |

## Memory: the design's assumption does not hold

The design assumes a 16 GB laptop. This one has 7.7 GB, and Docker gets about 3.7 GB of it.

| Stack | Sum of `mem_limit`, plus about 0.5 GB for Kafka | Fits in Docker |
|---|---|---|
| Today | 2.3 GB | yes |
| After 3a (Kafka) | 2.8 GB | yes |
| After 3b (user-service) | 3.3 GB | barely |
| After 3c (cart-service) | 3.8 GB | no |

- Kafka runs with the image's own memory settings; it used about 380 MB when idle on this laptop. Stop the Compose stack before running tests, because Testcontainers starts its own Kafka and PostgreSQL.
- Before 3c: reduce what each Spring app uses, or start only the services being worked on. That step belongs to the 3b plan. CI has enough memory to run everything.

## Global Constraints

- Envelope, as JSON: `{ eventId, type, occurredAt, payload }`. Message key = aggregate ID.
- Topics: `auth.events` (`UserRegistered`) and `catalog.events` (`ProductCreated`), 3 partitions, 1 replica. Dead-letter topic: `<topic>.DLT`.
- No shared code library: each service has its own copy of the outbox and event classes. Contracts are documented in `docs/events.md`.
- Messages are plain JSON strings (`StringSerializer` / `StringDeserializer`), so no Java class names travel in headers.
- No Lombok, no explanatory comments, no blank line after a class's opening brace, long statements on one line.
- Merged migrations are never edited; add a new one.
- Kafka is not published on a host port, like every other internal service.

## Decisions the spec left open

| Topic | Decision |
|---|---|
| Where the consumer reference lives | inventory-service. The spec says auth-service, but auth-service consumes nothing. |
| Outbox access | `JdbcClient` with plain SQL, not a JPA entity. It joins the same transaction as JPA. |
| Order of events | Rows are sent in the order of a `seq` identity column. Only one instance publishes at a time, through a PostgreSQL advisory lock; otherwise two instances could send two events of the same product out of order. |
| Kafka down | The business request still succeeds. Rows stay pending and are sent when Kafka returns. |
| Delivery | At least once. If the publisher stops between sending and marking a row, the row is sent again. |
| Failed messages | 3 retries, 1 second apart, then the DLT. Malformed JSON goes to the DLT at once: retrying cannot fix it. |
| Unknown event type | Ignored, so a producer can add types without breaking consumers. |
| Payloads | `UserRegistered { userId, email }`, `ProductCreated { productId }`. Consumers need nothing else today. |
| New stock row | `available` 0. If an admin already set the stock, the event leaves it alone. |
| Products created before this phase | No event. Their stock row is still created by `PUT /v1/inventory/{productId}`. |

Not in this plan: deleting old rows from `outbox` and `processed_events` (phase 7), and trace propagation through Kafka (phase 5).

## Review Focus

1. **Kafka is down when a customer registers or an admin creates a product.** The request succeeds and the event is sent later. Task 1.
2. **The business change is rolled back.** No event is stored or sent. Tasks 1 and 2.
3. **The same message arrives twice.** The second one changes nothing. Task 3.
4. **The event arrives after the admin already set the stock.** The admin's number stays. Task 3.
5. **A malformed message arrives.** It goes to the DLT and the next messages are still processed. Task 3.

---

### Task 1: Kafka and the outbox reference in auth-service

**Built by:** the owner and Claude together. The owner writes the code one step at a time; Claude explains each step before it, writes the tests when asked, and reviews. The result is the pattern for Task 2.

**Files:**
- Modify: `deploy/compose/compose.yaml`, `services/auth-service/pom.xml`, `services/auth-service/src/main/resources/application.yaml`, `account/RegistrationService.java`, test `TestcontainersConfiguration.java`, test `support/AbstractIntegrationTest.java`
- Create: `V2__create_outbox.sql`; in `outbox/`: `EventEnvelope`, `OutboxMessage`, `OutboxRepository`, `Outbox`, `OutboxPublisher`, `OutboxConfig`; `account/event/UserRegistered.java`; tests `outbox/OutboxTest.java` and `account/UserRegisteredEventTest.java`; `docs/events.md`

**Interfaces:**
- Consumes: `RegistrationService.register(String email, String rawPassword, Role role)`.
- Produces (Task 2 copies the whole `outbox/` package):
  - `record EventEnvelope<T>(UUID eventId, String type, Instant occurredAt, T payload)`
  - `record OutboxMessage(UUID id, String topic, String messageKey, String payload)`, where `payload` is the complete envelope as JSON and `id` is the `eventId`
  - `OutboxRepository`: `void append(OutboxMessage message)`, `boolean tryLock()`, `List<OutboxMessage> findPending(int limit)`, `void markSent(UUID id)`
  - `Outbox`: `void publish(String topic, String key, String type, Object payload)`
  - `OutboxPublisher`: `int publishPending()`, returning how many rows were sent
  - Property `outbox.poll-interval`, default `1s`
  - Compose service `kafka`, reachable by other containers at `kafka:9092`; environment variable `KAFKA_BOOTSTRAP_SERVERS`

- [x] **Step 1: Add the dependencies** to auth-service: `spring-boot-starter-kafka`; for tests, `spring-boot-starter-kafka-test` and `org.testcontainers:testcontainers-kafka`. Spring Boot manages the versions.

- [x] **Step 2: Add Kafka to the tests.** `TestcontainersConfiguration` gets a second `@Bean @ServiceConnection`: `KafkaContainer` from `org.testcontainers.kafka`, image `apache/kafka:4.4.0`. `AbstractIntegrationTest` sets `outbox.poll-interval=1h`, so tests decide when to publish, and adds `outbox` to its `truncate`.

- [x] **Step 3: Write the failing tests.**

`UserRegisteredEventTest`, through `POST /v1/auth/register`:
  - `registrationStoresEventInOutbox`: one pending row, topic `auth.events`, key equal to the account ID; in the JSON, `type` is `UserRegistered`, `payload.userId` is the account ID, `payload.email` is the normalized email, and `eventId` equals the row's `id`.
  - `rejectedRegistrationStoresNoEvent`: registering the same email again answers 409 and there is still one row.

`OutboxTest`:
  - `publishesPendingMessagesInOrder`: three messages with the same key; `publishPending()` returns 3, a consumer reads them in the order they were stored, and a second call returns 0.
  - `rolledBackTransactionStoresNothing`: `publish` inside a transaction that then throws leaves no row.
  - `requiresTransaction`: `publish` outside a transaction throws `IllegalTransactionStateException`.
  - `keepsMessagesWhenKafkaFails`: an `OutboxPublisher` built with a mocked `KafkaTemplate` whose first send succeeds and second fails; of three rows, `publishPending()` returns 1 and two rows stay pending; the third is never attempted. Call it through a `TransactionTemplate`: an object built by hand has no Spring proxy, so its `@Transactional` does nothing.

- [x] **Step 4: Run and see them fail:** `./mvnw -pl services/auth-service verify`.

- [x] **Step 5: Write `V2__create_outbox.sql`.** Table `outbox`: `id uuid` primary key, `seq bigint generated always as identity`, `topic varchar(100)`, `message_key varchar(100)`, `payload text`, `created_at timestamptz default now()`, all `not null`, and `sent_at timestamptz`, null while pending. Index: `create index ix_outbox_pending on outbox (seq) where sent_at is null`, which stays small because it only holds pending rows.

- [x] **Step 6: Implement the `outbox/` package.**
  - `Outbox.publish` is `@Transactional(propagation = Propagation.MANDATORY)`: calling it outside a transaction is a bug, and this makes it fail at once.
  - `tryLock` runs `select pg_try_advisory_xact_lock(:key)` with a constant key. The lock is released when the transaction ends.
  - `findPending` orders by `seq`.
  - `publishPending` is `@Scheduled(fixedDelayString = "${outbox.poll-interval:1s}")` and `@Transactional`. If `tryLock` is false, return 0. Otherwise read up to 100 rows; for each, send with `KafkaTemplate<String, String>`, wait for the broker's answer for up to 10 seconds, and mark it sent. On the first failure, log a warning and stop: later rows must not overtake the failed one. Rows already marked stay marked.
  - `OutboxConfig` has `@EnableScheduling` and declares the topic `auth.events` as a `NewTopic` bean.

- [x] **Step 7: Configure Kafka** in `application.yaml`: `spring.kafka.bootstrap-servers: ${KAFKA_BOOTSTRAP_SERVERS:localhost:9092}`, and under `spring.kafka.producer.properties`: `max.block.ms: 5000`, `request.timeout.ms: 5000`, `delivery.timeout.ms: 10000`. With the defaults, one attempt could hold a database transaction open for more than a minute when Kafka is down.

- [x] **Step 8: Publish from `RegistrationService.register`**, inside its transaction, after `saveAndFlush`: topic `auth.events`, key = account ID, type `UserRegistered`, payload `UserRegistered(UUID userId, String email)`. The admin account created at startup publishes one too.

- [x] **Step 9: Run and see the tests pass.**

- [x] **Step 10: Add Kafka to Compose.** This is the Compose example from the official image page (https://hub.docker.com/r/apache/kafka, "Overriding the default broker configuration"), with three changes: the service is called `kafka`, clients are told to use `kafka:9092` instead of `localhost`, and there is a healthcheck.

```yaml
  kafka:
    image: apache/kafka:4.4.0
    environment:
      KAFKA_NODE_ID: 1
      KAFKA_PROCESS_ROLES: broker,controller
      KAFKA_LISTENERS: PLAINTEXT://:9092,CONTROLLER://:9093
      KAFKA_ADVERTISED_LISTENERS: PLAINTEXT://kafka:9092
      KAFKA_CONTROLLER_LISTENER_NAMES: CONTROLLER
      KAFKA_LISTENER_SECURITY_PROTOCOL_MAP: CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT
      KAFKA_CONTROLLER_QUORUM_VOTERS: 1@localhost:9093
      KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR: 1
      KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR: 1
      KAFKA_TRANSACTION_STATE_LOG_MIN_ISR: 1
      KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS: 0
      KAFKA_NUM_PARTITIONS: 3
    healthcheck:
      test: ["CMD-SHELL", "nc -z localhost 9092"]
      interval: 5s
      retries: 20
```

  - There is no volume: messages survive `stop` and `start`, but not `down`.
  - auth-service gets `KAFKA_BOOTSTRAP_SERVERS: kafka:9092`, and `kafka` with `condition: service_healthy` under `depends_on`.

- [x] **Step 11: Write `docs/events.md`** (Claude)**:** the envelope, delivery rules (at least once, ordered per key), and one entry per event with topic, key, payload, producer and consumers. Start with `UserRegistered`; its first consumer arrives in 3b.

- [x] **Step 12: Check it on the real stack.** Start Compose, register an account, and read the topic:

```bash
docker compose -f deploy/compose/compose.yaml exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 --topic auth.events --from-beginning --timeout-ms 10000
```

  Then stop the `kafka` container, register another account (expected: 201), start it again, and see the second event arrive.

- [x] **Step 13: Commit:** `feat(auth): publish UserRegistered through a transactional outbox`

**Review checkpoint:** ask Claude to review before Task 2.

---

### Task 2: `ProductCreated` from catalog-service

**Built by:** the owner, following auth-service. Claude reviews.

**Files:**
- Modify: `services/catalog-service/pom.xml`, `application.yaml`, `product/ProductService.java`, test `TestcontainersConfiguration.java`, test `support/AbstractIntegrationTest.java`, `deploy/compose/compose.yaml`, `docs/events.md`
- Create: `V3__create_outbox.sql`, the `outbox/` package, `product/event/ProductCreated.java`, test `product/ProductCreatedEventTest.java`

**Interfaces:**
- Consumes: the `outbox/` package from Task 1, copied with the package name changed.
- Produces: messages on `catalog.events`, key = product ID, type `ProductCreated`, payload `ProductCreated(UUID productId)`.

- [x] **Step 1: Copy the setup from auth-service:** the three dependencies, the `spring.kafka` block, the Kafka container and `outbox.poll-interval=1h` in the tests, the `outbox` table in the `truncate`, the migration as `V3`, and the `outbox/` package. In `OutboxConfig`, the topic is `catalog.events`.

- [x] **Step 2: Write `ProductCreatedEventTest`** (failing), with `ProductApi` and `CategoryApi`:
  - `creatingProductStoresEvent`: one pending row, topic `catalog.events`, key and `payload.productId` equal to the product ID, `type` `ProductCreated`.
  - `rejectedProductStoresNoEvent`: a product with an unknown category answers 400 and the outbox is empty.
  - `updatingProductStoresNoEvent`: after `update`, `deactivate` and `activate`, there is still only the creation event.

- [x] **Step 3: Run and see them fail:** `./mvnw -pl services/catalog-service verify`.

- [x] **Step 4: Publish from `ProductService.create`,** after `save`. The method has no `@Transactional` today and needs one: without it, `save` commits on its own, and `Outbox.publish` refuses to run because there is no transaction.

- [x] **Step 5: Run and see them pass.**

- [x] **Step 6: Compose and docs.** catalog-service gets `KAFKA_BOOTSTRAP_SERVERS` and waits for `kafka`. Claude adds `ProductCreated` to `docs/events.md`.

- [x] **Step 7: Commit:** `feat(catalog): publish ProductCreated through the outbox`

**Review checkpoint:** ask Claude to review before Task 3.

---

### Task 3: Idempotent consumer in inventory-service

**Built by:** the owner and Claude together, as in Task 1. The result is the pattern for user-service in 3b.

**Files:**
- Modify: `services/inventory-service/pom.xml`, `application.yaml`, `stock/StockRepository.java`, `stock/StockService.java`, test `TestcontainersConfiguration.java`, test `support/AbstractIntegrationTest.java`, `deploy/compose/compose.yaml`
- Create: `V3__create_processed_events.sql`; in `event/`: `EventEnvelope`, `ProcessedEventRepository`, `KafkaConsumerConfig`; in `stock/event/`: `ProductCreated`, `CatalogEventListener`, `ProductCreatedHandler`; test `stock/CatalogEventListenerTest.java`

**Interfaces:**
- Consumes: messages on `catalog.events` as produced by Task 2.
- Produces (3b copies this pattern):
  - `record EventEnvelope(UUID eventId, String type, Instant occurredAt, JsonNode payload)`
  - `ProcessedEventRepository`: `boolean markProcessed(UUID eventId)`, true only the first time
  - `ProductCreatedHandler`: `void handle(UUID eventId, ProductCreated event)`, `@Transactional`
  - `StockService`: `void createIfMissing(UUID productId)`; `StockRepository`: `void insertIfMissing(UUID productId)`

- [x] **Step 1: Add the setup:** the three dependencies, the Kafka container in the tests, and `processed_events` in the `truncate`.

- [x] **Step 2: Write `CatalogEventListenerTest`** (failing). It sends JSON with `KafkaTemplate` and waits with Awaitility:
  - `productCreatedCreatesEmptyStock`: the product's stock becomes 0 available and 0 reserved.
  - `keepsStockAlreadySetByAdmin`: stock set to 10, then the event arrives; it is still 10 and the event is in `processed_events`.
  - `repeatedEventIsAppliedOnce`: calling `handle` twice with the same `eventId` leaves one row in `processed_events`; the stock row is deleted between the calls and is not created again.
  - `unknownEventTypeIsIgnored`: a `ProductRenamed` event followed by a `ProductCreated` for another product; the second is processed and the first creates nothing.
  - `malformedMessageGoesToDeadLetterTopic`: `not json` followed by a valid event with the same key; the text appears on `catalog.events.DLT` and the valid event is processed.

- [x] **Step 3: Run and see them fail:** `./mvnw -pl services/inventory-service verify`.

- [x] **Step 4: Write `V3__create_processed_events.sql`:** table `processed_events` with `event_id uuid` primary key and `processed_at timestamptz not null default now()`.

- [x] **Step 5: Implement the consumer.**
  - `markProcessed`: `insert into processed_events (event_id) values (:eventId) on conflict do nothing`; true if 1 row changed.
  - `insertIfMissing`: `insert into stock (product_id, available) values (:productId, 0) on conflict (product_id) do nothing`.
  - `CatalogEventListener` is a `@KafkaListener(topics = "catalog.events")` that receives a `String`, reads the envelope with `JsonMapper`, ignores types other than `ProductCreated`, and calls the handler.
  - `ProductCreatedHandler.handle`: if `markProcessed` is false, return; otherwise `createIfMissing`. Both writes share one transaction: if the stock insert fails, the event is not marked and will be retried. It is a separate class from the listener because `@Transactional` does not work on a call inside the same object.
  - `KafkaConsumerConfig`: a `DefaultErrorHandler` with `FixedBackOff(1000, 3)`, `JacksonException` (from `tools.jackson.core`) as not retryable, and a `DeadLetterPublishingRecoverer` whose destination is `<topic>.DLT`. It also declares `catalog.events` and `catalog.events.DLT`, so the service can start before catalog-service.
  - `application.yaml`: `group-id: inventory-service` and `auto-offset-reset: earliest`, so events published before the first start are not missed.

  `insertIfMissing` alone would already be safe to repeat. `processed_events` is here because phase 4's `ReserveStock` and the services that follow need the general pattern.

- [x] **Step 6: Run and see them pass.**

- [x] **Step 7: Compose and docs.** inventory-service gets `KAFKA_BOOTSTRAP_SERVERS` and waits for `kafka`. In `docs/events.md`, Claude lists inventory-service as the consumer of `ProductCreated`.

- [x] **Step 8: Commit:** `feat(inventory): create stock from ProductCreated events`

**Review checkpoint:** ask Claude to review before Task 4.

---

### Task 4: End-to-end test and docs

**Built by:** the owner; Claude writes the test if asked.

**Files:**
- Modify: `e2e/.../CatalogFlowE2ETest.java`, `docs/how-to-run.md`, `README.md`

**Interfaces:**
- Consumes: the whole stack from Tasks 1 to 3.

- [x] **Step 1: Extend `adminPublishesProductThatAnyoneCanBrowse`.** After creating the product and before setting its stock, poll `GET /api/v1/inventory/{productId}` for up to 30 seconds until it answers 200 with `available` 0. That proves the event went through Kafka. The rest of the test stays the same.

- [x] **Step 2: Run it.** `docker compose -f deploy/compose/compose.yaml up -d --build --wait`, then `./mvnw -pl e2e verify -Pe2e`. Expected: 9 healthy containers and 3 tests passing.

- [x] **Step 3: Docs** (Claude)**.**
  - `docs/how-to-run.md`: a "Kafka" section with the console consumer command, and a note to stop the Compose stack before running tests on a machine with little memory. In "Inventory", a new product now starts with stock 0 instead of answering 404.
  - `README.md`: the status line says phase 3 is in progress, with Kafka and the outbox done.

- [ ] **Step 4: Run `./mvnw verify`** with the Compose stack stopped, then commit: `test(e2e): check that a new product gets stock through Kafka`

**Done when:** creating a product through the gateway creates its stock row without any REST call between the services, registering works while Kafka is stopped and the event arrives later, a repeated event changes nothing, and CI is green. Next: the 3b plan, user-service.
