# User Service Implementation Plan (phase 3, part 2)

> **For agentic workers:** this plan is the owner's work (spec section 11). Claude guides one step at a time, writes tests when asked, reviews, and writes every `.md` file. Claude does not write the main code unless asked. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Registering an account creates a profile through Kafka, and customers manage their own name, phone and shipping addresses.

**Architecture:** user-service is a new Spring Boot service with its own PostgreSQL database. It consumes `UserRegistered` with the idempotent-consumer pattern built in inventory-service. Its endpoints take the user from the token's `sub` claim, never from the URL, so a customer can only reach their own data.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Spring Kafka 4.2.0, PostgreSQL 18, Flyway, Jackson 3, Testcontainers 2, Awaitility.

**Spec:** `docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md` (sections 5.1, 5.2, 6.1, 6.2, 9, 10, 11)

**Previous part:** `2026-12-23-phase-3a-kafka-and-outbox.md`, merged. **Next:** 3c, cart-service, with the first REST call between services.

## Global Constraints

- Base package `com.arthuurdp.ecommerce.user`; package by feature (`profile/`, `address/`) with `dto/` inside each; shared classes in `shared/` and `shared/exceptions/`.
- Port 8082. Public paths start with `/api/v1/users`; inside the service they are `/v1/users`.
- Local database `localhost:5436/users`, user `users`. (`user` is a reserved word in PostgreSQL.)
- Topic `auth.events`, consumer group `user-service`, dead-letter topic `auth.events.DLT`.
- user-service never handles passwords and never reads another service's database.
- No shared code library: the event classes are copied from inventory-service.
- No Lombok, no explanatory comments, no blank line after a class's opening brace, long statements on one line. DTOs are records; a `@Component` mapper converts entity to response; services return entities.
- Errors are `ProblemDetail` (RFC 9457).
- Merged migrations are never edited; add a new one.

## Decisions the spec left open

| Topic | Decision |
|---|---|
| Who the request is about | Always the token's `sub`. No endpoint receives a user ID. |
| Another customer's address | Answers 404, the same as an address that does not exist, so nobody can find out which IDs are real. |
| Email | Not stored or returned here. auth-service owns it, and `GET /auth/me` returns it. |
| New profile | Only `userId`. `fullName` and `phone` are null until the customer fills them in. |
| Reading before the event arrives | 404 `Profile not found`. It resolves itself within seconds. Only the event creates profiles. |
| Accounts whose event is gone | Kafka keeps messages for 7 days, and `docker compose down` deletes them. The `outbox` table still has every event, so clearing `sent_at` sends them again. Repeats are harmless because the consumer is idempotent. |
| `PUT /users/me` | Replaces both fields. `fullName` is required; a missing or null `phone` clears it. |
| Phone format | International format (E.164): `+` and 7 to 15 digits, not starting with 0. |
| Country format | Two capital letters (ISO 3166-1), such as `BR`. The code is not checked against the official list. |
| Admins | They have a profile like everyone else. There are no admin endpoints in this service. |

Not in this plan: a default address (checkout in 3d takes no address), a limit on addresses per user, deleting a profile, and changing an email.

## Review Focus

1. **A customer uses the ID of someone else's address** in `GET`, `PUT` or `DELETE`. The answer is 404 and the address does not change. Task 3.
2. **A customer opens the profile before the event arrives.** The answer is 404, not 500, and the profile appears later. Tasks 2 and 4.
3. **`UserRegistered` is sent again after the customer filled in the profile.** The name and phone stay. Task 2.
4. **An address is created for a user without a profile.** The answer is 404, not a foreign key error. Task 3.
5. **A name with only spaces, or a phone with letters.** The answer is 400. Task 2.

## File Structure

```
services/user-service/
  pom.xml
  src/main/java/com/arthuurdp/ecommerce/user/
    UserServiceApplication.java
    security/  SecurityConfig, CurrentUser
    shared/    BaseEntity
      exceptions/ ResourceNotFoundException
    event/     EventEnvelope, ProcessedEventRepository, KafkaConsumerConfig
    profile/   Profile, ProfileRepository, ProfileService, ProfileController, ProfileMapper
      dto/        UpdateProfileRequest, ProfileResponse
      event/      UserRegistered, AuthEventListener, UserRegisteredHandler
    address/   Address, AddressRepository, AddressService, AddressController, AddressMapper
      dto/        AddressRequest, AddressResponse
    web/GlobalExceptionHandler.java
  src/main/resources/application.yaml
  src/main/resources/db/migration/  V1__create_profiles.sql, V2__create_processed_events.sql, V3__create_addresses.sql
  src/test/java/com/arthuurdp/ecommerce/user/
    TestcontainersConfiguration.java, TestUserServiceApplication.java
    ActuatorTest.java, SecurityTest.java
    support/   AbstractIntegrationTest, TestTokens
    profile/   ProfileTest, ProfileApi, AuthEventListenerTest
    address/   AddressTest, AddressApi
```

---

### Task 1: Service skeleton and security

**Files:**
- Create: `services/user-service/` (generated), `application.yaml`, `security/SecurityConfig.java`, `security/CurrentUser.java`, `shared/BaseEntity.java`, and the test classes `TestcontainersConfiguration`, `TestUserServiceApplication`, `support/AbstractIntegrationTest`, `support/TestTokens`, `ActuatorTest`, `SecurityTest`
- Modify: `pom.xml` (root)

**Interfaces:**
- Consumes: the inventory-service files with the same names, as models.
- Produces:
  - `CurrentUser`: `static UUID id(Jwt jwt)`, from the `sub` claim
  - `TestTokens`: `static String customer()`, `static String customer(UUID userId)`, `static String admin()`, each returning a full `Authorization` value

- [x] **Step 1: Create the branch** `feat/user-service` from an updated `main`.

- [x] **Step 2: Generate the project** at https://start.spring.io: Maven, Java 21, Jar, group `com.arthuurdp.ecommerce`, artifact `user-service`, package `com.arthuurdp.ecommerce.user`. Any Spring Boot 4 version will do, because the root POM sets the real one. Dependencies: Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Spring Boot Actuator, Prometheus, Eureka Discovery Client, OAuth2 Resource Server, Spring for Apache Kafka, Testcontainers. Copy only `pom.xml` and `src/` to `services/user-service/`, and delete the generated test and `application.properties`.

- [x] **Step 3: Attach it to the monorepo.** Same `<parent>` and dependency list as inventory-service. Description: `Customer profiles and shipping addresses`. Add `<module>services/user-service</module>` to the root POM, before `e2e`.

- [x] **Step 4: Copy the configuration.** inventory-service's `application.yaml` with: name `user-service`, port 8082, datasource `${USER_DB_URL:jdbc:postgresql://localhost:5436/users}`, `${USER_DB_USER:users}`, `${USER_DB_PASSWORD:users}`, and consumer `group-id: user-service`.

- [x] **Step 5: Copy the test support** with the new package. `AbstractIntegrationTest` goes without `cleanDatabase` for now, because there are no tables. In `TestTokens`, add `customer(UUID userId)`, which puts that ID in the `sub` claim. Copy `shared/BaseEntity`.

- [x] **Step 6: Write the failing tests.** `ActuatorTest`: the same two tests as inventory-service. `SecurityTest`:

```java
@Test
void everyEndpointRequiresToken() throws Exception {
    mvc.perform(get("/v1/anything")).andExpect(status().isUnauthorized());
    mvc.perform(get("/v1/anything").header(AUTHORIZATION, "Bearer garbage")).andExpect(status().isUnauthorized());
    mvc.perform(get("/v1/anything").header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isNotFound());
    mvc.perform(get("/v1/anything").header(AUTHORIZATION, TestTokens.admin())).andExpect(status().isNotFound());
}
```

- [x] **Step 7: Run and see them fail:** `./mvnw -pl services/user-service verify`, with the Compose stack stopped.

- [x] **Step 8: Write `SecurityConfig` and `CurrentUser`.** Two differences from inventory-service: the public chain matches only the actuator paths and `/error`, and the protected chain uses `anyRequest().authenticated()` instead of a role.

- [x] **Step 9: Run and see them pass**, then commit: `feat(user): scaffold user-service with token security`

**Review checkpoint:** ask Claude to review before Task 2.

---

### Task 2: Profile from `UserRegistered`

**Files:**
- Create: `V1__create_profiles.sql`, `V2__create_processed_events.sql`; `event/` (three classes); `profile/` with `dto/` and `event/`; `shared/exceptions/ResourceNotFoundException.java`; `web/GlobalExceptionHandler.java`; tests `profile/ProfileTest`, `profile/ProfileApi`, `profile/AuthEventListenerTest`
- Modify: test `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: `CurrentUser.id(Jwt)` and `TestTokens.customer(UUID)` from Task 1; messages on `auth.events`, described in `docs/events.md`.
- Produces:
  - `ProfileService`: `void createIfMissing(UUID userId)`, `Profile getByUserId(UUID userId)`, `Profile update(UUID userId, UpdateProfileRequest request)`
  - `Profile` with `getUserId()`, `getFullName()`, `getPhone()`
  - `UpdateProfileRequest(String fullName, String phone)`
  - `ProfileResponse(UUID userId, String fullName, String phone, Instant createdAt, Instant updatedAt)`
  - `UserRegisteredHandler`: `void handle(UUID eventId, UserRegistered event)`, `@Transactional`
  - `UserRegistered(UUID userId)`. The message also has `email`, which this service ignores.

- [x] **Step 1: Write the migrations.**
  - `profiles`: `user_id uuid` primary key, `full_name varchar(120)` and `phone varchar(16)` both nullable, `created_at` and `updated_at timestamptz not null default now()`.
  - `processed_events`: the same as in inventory-service.
  - Add `cleanDatabase` to `AbstractIntegrationTest`: `truncate table processed_events, profiles`.

- [x] **Step 2: Write `AuthEventListenerTest`** (failing), modelled on `CatalogEventListenerTest`:
  - `userRegisteredCreatesEmptyProfile`: after the event, the profile exists with null `fullName` and `phone`. The message includes `email`, as the real one does.
  - `repeatedEventIsAppliedOnce`: `handle` twice with the same `eventId`; the profile is deleted between the calls and is not created again.
  - `eventDoesNotOverwriteProfile`: the profile has a name and a phone (set with `JdbcTemplate`, because `PUT` does not exist yet), then an event with a **new** `eventId` arrives for the same user; both values stay.
  - `unknownEventTypeIsIgnored`: an `EmailChanged` event creates nothing, and the `UserRegistered` after it is processed.
  - `malformedMessageGoesToDeadLetterTopic`: `not json` appears on `auth.events.DLT`, and the valid event behind it is processed.

- [x] **Step 3: Implement the consumer.** Copy `event/` from inventory-service, with the topics `auth.events` (3 partitions) and `auth.events.DLT` (1 partition) in `KafkaConsumerConfig`. `ProfileRepository.insertIfMissing(UUID userId)` is a native insert with `on conflict do nothing`. `Profile` uses the user ID as its `@Id`, with no generator.

- [x] **Step 4: Run and see `AuthEventListenerTest` pass.**

- [x] **Step 5: Write `ProfileTest`** (failing), with `ProfileApi(MockMvc)` offering `get(UUID userId)` and `update(UUID userId, String json)`. Tests create the profile with `profileService.createIfMissing`.
  - `readsOwnProfile`: 200 with `userId` equal to the token's `sub`, and null `fullName` and `phone`.
  - `missingProfileIs404`: `GET` and `PUT` answer 404 with title `Profile not found`.
  - `updatesProfile`: `{"fullName": " Alice Smith ", "phone": "+5511987654321"}` answers 200 with `Alice Smith`, and a later `GET` returns the same.
  - `phoneIsOptional`: updating without `phone` clears the stored one.
  - `rejectsInvalidProfile`: 400 for a missing name, `"   "`, a name of 121 characters, a name with a control character, and the phones `abc`, `11987654321`, `+0123456789` and `+1234567890123456`.
  - `updateChangesOnlyOwnProfile`: Bob's update leaves Alice's profile as it was.

- [x] **Step 6: Implement `GET` and `PUT /v1/users/me`.** The controller receives `@AuthenticationPrincipal Jwt jwt` and passes `CurrentUser.id(jwt)` to the service. Request rules:
  - `fullName`: `@NotBlank`, `@Size(max = 120)`, `@Pattern(regexp = "\\P{Cntrl}*")`, trimmed in the compact constructor
  - `phone`: `@Pattern(regexp = "\\+[1-9]\\d{6,14}")`

- [x] **Step 7: Run and see them pass**, then commit: `feat(user): create profiles from UserRegistered and let customers edit them`

**Review checkpoint:** ask Claude to review before Task 3.

---

### Task 3: Shipping addresses

**Files:**
- Create: `V3__create_addresses.sql`; `address/` with `dto/`; tests `address/AddressTest`, `address/AddressApi`
- Modify: test `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: `ProfileService.getByUserId(UUID)`, `CurrentUser.id(Jwt)`.
- Produces:
  - `AddressRequest(String recipient, String line1, String line2, String city, String region, String postalCode, String country)`, used by `POST` and `PUT`
  - `AddressResponse(UUID id, String recipient, String line1, String line2, String city, String region, String postalCode, String country, Instant createdAt, Instant updatedAt)`
  - `AddressRepository`: `List<Address> findByProfileUserIdOrderByCreatedAtAscIdAsc(UUID userId)`, `Optional<Address> findByIdAndProfileUserId(UUID id, UUID userId)`
  - `AddressService`: `getAll(UUID userId)`, `getById(UUID userId, UUID id)`, `create(UUID userId, AddressRequest request)`, `update(UUID userId, UUID id, AddressRequest request)`, `void delete(UUID userId, UUID id)`

| Endpoint | Success |
|---|---|
| `GET /v1/users/me/addresses` | 200, a plain list, oldest first; empty if there are none |
| `POST /v1/users/me/addresses` | 201, with `Location: /v1/users/me/addresses/{id}` |
| `GET /v1/users/me/addresses/{id}` | 200 |
| `PUT /v1/users/me/addresses/{id}` | 200, replaces every field |
| `DELETE /v1/users/me/addresses/{id}` | 204 |

| Field | Rule |
|---|---|
| `recipient` | required, up to 120 characters |
| `line1` | required, up to 200 |
| `line2` | optional, up to 200 |
| `city` | required, up to 100 |
| `region` | optional, up to 100 |
| `postalCode` | required, up to 20 |
| `country` | required, `[A-Z]{2}` |

Text fields are trimmed and reject control characters, as in `UpdateProfileRequest`.

- [x] **Step 1: Write `V3__create_addresses.sql`.** `id uuid` primary key; `user_id uuid not null references profiles (user_id)`; one column per field with the sizes above, and `not null` on the required ones; the two timestamps; and `create index ix_addresses_user_id on addresses (user_id)`. Add `addresses` to the `truncate`.

- [x] **Step 2: Write `AddressTest`** (failing):
  - `addsAddress`: 201, the `Location` header ends with the returned `id`, and `GET` on it answers 200 with the same fields.
  - `listsOwnAddressesOldestFirst`: Alice has two addresses and Bob has one; Alice's list has her two, in creation order.
  - `updatesAddress`: every field changes, and leaving out `line2` clears it.
  - `deletesAddress`: 204, then `GET` and a second `DELETE` answer 404.
  - `cannotReachAnotherCustomersAddress`: with Bob's token, `GET`, `PUT` and `DELETE` on Alice's address answer 404 with title `Address not found`; Alice still reads it unchanged.
  - `creatingWithoutProfileIs404`: title `Profile not found`.
  - `rejectsInvalidAddress`: 400 for each required field missing, `line1` of 201 characters, and the countries `br`, `BRA` and `B1`.

- [x] **Step 3: Run and see them fail.**

- [x] **Step 4: Implement `address/`.** `Address` has a lazy `@ManyToOne` to `Profile`, like `Product` to `Category`: both live in this service's database. Always look an address up by its ID **and** the user ID, in one query. Loading by ID alone and comparing the owner afterwards is easy to forget in one endpoint.

- [x] **Step 5: Run and see them pass**, then commit: `feat(user): add shipping addresses`

**Review checkpoint:** ask Claude to review before Task 4.

---

### Task 4: Gateway, Compose, CI and end-to-end test

**Files:**
- Modify: `platform/api-gateway` (`application.yaml`, `GatewaySecurityTest.java`), `deploy/compose/compose.yaml`, `deploy/compose/.env.example`, `.github/workflows/ci.yml`, `e2e/.../AuthFlowE2ETest.java`, `docs/events.md`, `docs/how-to-run.md`, `README.md`
- Create: `e2e/.../UserFlowE2ETest.java`

**Interfaces:**
- Consumes: the service from Tasks 1 to 3, and `Gateway` in `e2e`.
- Produces: `/api/v1/users/**` on the gateway.

- [x] **Step 1: Gateway test** (failing), `profileRequiresToken` in `GatewaySecurityTest`: `GET /api/v1/users/me` answers 401 without a token, and 503 with `mockJwt()`. The 503 proves that the route exists.

- [x] **Step 2: Gateway.** A route `user-service`: `lb://user-service`, `Path=/api/v1/users/**`, filters `- StripPrefix=1`. `SecurityConfig` does not change: every path that is not listed as public already needs a token. Run `./mvnw -pl platform/api-gateway verify`.

- [x] **Step 3: Compose.** Copy `inventory-db` and `inventory-service` as `user-db` and `user-service`: database and user `users`, `USER_DB_URL`, `USER_DB_USER`, `USER_DB_PASSWORD` (with `:?` on the database), volume `user-db-data`, healthcheck on port 8082. The gateway also depends on `user-service` being healthy. Add `USER_DB_PASSWORD=change-me` to `.env.example` and to your own `.env`.

- [x] **Step 4: End-to-end.**
  - In `AuthFlowE2ETest.servicesAreRegisteredInEureka`, also expect `USER-SERVICE`.
  - `UserFlowE2ETest.registeringCreatesProfile`: register and log in; wait up to 120 seconds for `GET /api/v1/users/me` to answer 200; update the name; add an address; a second customer gets 404 for that address.
  - Run `docker compose -f deploy/compose/compose.yaml up -d --build --wait`, then `./mvnw -pl e2e verify -Pe2e`. Expected: 11 healthy containers and 4 tests passing.

- [x] **Step 5: CI.** Add `user-service` / `services/user-service` to the `images` matrix in `ci.yml`.

- [x] **Step 6: Docs** (Claude)**.**
  - `docs/events.md`: user-service consumes `UserRegistered`, and what it does with it.
  - `docs/how-to-run.md`: a "Profile and addresses" section, and a troubleshooting entry for an account without a profile, with the command that sends the events again:

```bash
docker compose -f deploy/compose/compose.yaml exec auth-db psql -U auth -d auth -c "update outbox set sent_at = null where topic = 'auth.events'"
```

  - `README.md`: user-service in the status line.

- [x] **Step 7: Try the replay.** Your accounts from before this plan may have no profile. Run the command above and check that the admin's `GET /api/v1/users/me` answers 200, and that a profile you had already filled in did not change.

- [x] **Step 8: Commit:** `feat(user): expose profiles through the gateway and Compose`

**Review checkpoint:** ask Claude to review before Task 5.

---

### Task 5: Make room in memory

**Skipped on 2026-12-29.** The owner decided to keep `MaxRAMPercentage=75` and continue on another computer. The numbers below stay here in case memory becomes a problem.

**Built by:** the owner and Claude together. Claude measures and explains; the owner edits.

Measured on 2026-12-24, after the end-to-end tests. Docker has 3.67 GB in total:

| Container | Used | Limit |
|---|---|---|
| auth-service | 376 MB | 384 MB |
| catalog-service | 373 MB | 384 MB |
| inventory-service | 364 MB | 384 MB |
| discovery-server | 295 MB | 384 MB |
| api-gateway | 272 MB | 384 MB |
| kafka | 539 MB | none |
| each database | 40 to 56 MB | 128 MB |
| **Total** | **2.3 GB** | |

At about 420 MB for each new service with its database, the stack reaches 2.7 GB after this plan, 3.1 GB after 3c and 3.5 GB after 3d. That leaves almost nothing for image builds.

The services are also close to their own limit. `-XX:MaxRAMPercentage=75` lets the heap grow to 288 MB of the 384 MB, which leaves 96 MB for everything else the JVM needs (classes, compiled code, threads). When the total passes the limit, Docker kills the container.

**Target:** every Spring container at 300 MB or less after the end-to-end tests. The stack then uses about 2.5 GB, and 3.2 GB after 3d. Phase 4 adds two more services and will need another look.

**Files:**
- Modify: `docker/spring-app.Dockerfile`; `deploy/compose/compose.yaml` only if Step 4 is needed

- [x] **Step 1: Measure before changing anything.** With the stack up, run the end-to-end tests twice, then:

```powershell
docker stats --no-stream --format "table {{.Name}}\t{{.MemUsage}}"
```

Measured on 2026-12-29 with user-service running, after two end-to-end runs. No container had restarted:

| Container | Before |
|---|---|
| auth-service | 377 MB |
| catalog-service | 371 MB |
| inventory-service | 373 MB |
| user-service | 373 MB |
| discovery-server | 275 MB |
| api-gateway | 272 MB |
| kafka | 501 MB |
| four databases | 173 MB |
| **Total** | **2.65 GB** |

- [ ] **Step 2: Lower the heap** in the Dockerfile's `JAVA_TOOL_OPTIONS`, from `MaxRAMPercentage=75` to `MaxRAMPercentage=40` (about 154 MB), keeping `ExitOnOutOfMemoryError`. This is a starting value that has not been tried yet.

- [ ] **Step 3: Rebuild and measure again,** in the same way as Step 1. Check three things: the end-to-end tests pass, no container restarted, and each Spring container is at 300 MB or less. If a service runs out of heap, raise the value to 50. If memory outside the heap is what is too high, add `-Xss512k -XX:ReservedCodeCacheSize=64m` and measure again.

- [ ] **Step 4: Only if the total is still above 2.5 GB:** add `KAFKA_HEAP_OPTS: -Xms256m -Xmx256m` to `kafka`. With that setting, Kafka used 345 MB on 2026-12-23.

- [ ] **Step 5: Write the results down** (Claude): the measured table in this plan, and the new heap value in section 8.1 of the design, which says 75.

- [ ] **Step 6: Run `./mvnw verify`** with the Compose stack stopped, then commit: `perf(docker): lower the JVM heap so the stack fits in memory`

**Review checkpoint:** ask Claude for the final review, then open the pull request.

**Done when:** registering through the gateway creates a profile without any REST call between the services, customers edit only their own profile and addresses, a replayed event changes nothing, and CI is green. Next: the 3c plan, cart-service.
