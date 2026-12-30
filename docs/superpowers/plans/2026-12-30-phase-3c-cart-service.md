# Cart Service Implementation Plan (phase 3, part 3)

> **For agentic workers:** this plan is the owner's work (spec section 11). Claude guides one step at a time, writes tests when asked, reviews, and writes every `.md` file. Claude does not write the main code unless asked. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Customers keep a cart of products, and cart-service asks catalog-service whether a product exists before adding it.

**Architecture:** cart-service is a new Spring Boot service with its own PostgreSQL database. Adding a product makes the first REST call between two services: a `RestClient` that finds catalog-service through Eureka. When the catalog does not answer, only adding fails; reading, changing and removing keep working.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Spring Cloud 2026.0.0 (Eureka client, LoadBalancer), PostgreSQL 18, Flyway, Testcontainers 2.

**Spec:** `docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md` (sections 5.1, 5.2, 5.3, 9, 10, 11)

**Previous part:** `2026-12-28-phase-3b-user-service.md`, merged. **Next:** 3d, order-service basics, which reads this cart.

## Global Constraints

- Base package `com.arthuurdp.ecommerce.cart`; package by feature (`item/`, `catalog/`) with `dto/` inside; shared classes in `shared/` and `shared/exceptions/`.
- Port 8085. Public paths start with `/api/v1/cart`; inside the service they are `/v1/cart`.
- Local database `localhost:5437/cart`, user `cart`.
- cart-service never reads another service's database. It learns about products only through catalog-service's API.
- No shared code library.
- No Lombok, no explanatory comments, no blank line after a class's opening brace, long statements on one line. DTOs are records; a `@Component` mapper converts entity to response; services return entities.
- Errors are `ProblemDetail` (RFC 9457).
- Merged migrations are never edited; add a new one.

## Decisions the spec left open

| Topic | Decision |
|---|---|
| Whose cart | Always the token's `sub`. No endpoint receives a user ID. |
| Is there a `carts` table? | No. A cart is the set of `cart_items` rows of a user, and an empty cart has no rows. Nobody has to create a cart, so `GET` never answers 404. |
| What the cart stores | Product ID and quantity. No name or price: they would become old. The client gets them from `GET /api/v1/products?ids=...`, and checkout reads current prices (3d). |
| Adding a product already in the cart | Adds to its quantity. `PATCH` replaces the quantity. |
| Limits | 1 to 99 units of a product, and 50 different products. Catalog's `?ids=` accepts at most 100. |
| Over a limit | 409, and the cart does not change. |
| Unknown or deactivated product | 400 `Unknown product`, like `Unknown category` in catalog-service. |
| Catalog down, slow or failing | 503 `Catalog unavailable`, and nothing is added. No retries yet: Resilience4j comes in phase 7. |
| Timeouts | 1 second to connect, 2 seconds to read. |
| Token on the call to Catalog | Not sent. Reading a product is public, so Catalog does not need to know who is asking. 3d will forward the token, because the cart is private. |
| Product deactivated after it was added | It stays in the cart. Checkout decides what to do (3d). |
| Clearing the cart on `OrderConfirmed` | Phase 4, when order-service starts to send that event. Until then cart-service does not use Kafka. |

## Review Focus

1. **Catalog is down.** Adding answers 503 in about 2 seconds at most, and `GET`, `PATCH` and `DELETE` still work. Tasks 2 and 3.
2. **Eureka does not know catalog-service yet,** such as in the first minute after startup. The load balancer throws `IllegalStateException`, not a `RestClientException`, so catching only the second one gives a 500. Task 2.
3. **The same product is added twice at the same time** (a double click). Both additions count and there is one row. Task 3.
4. **Adding would pass 99 units.** The answer is 409 and the old quantity stays. Task 3.
5. **Two customers have the same product.** Changing or clearing one cart leaves the other as it was. Task 3.

## File Structure

```
services/cart-service/
  pom.xml
  src/main/java/com/arthuurdp/ecommerce/cart/
    CartServiceApplication.java
    security/  SecurityConfig, CurrentUser
    shared/    BaseEntity
      exceptions/ ResourceNotFoundException, CatalogUnavailableException,
                  UnknownProductException, CartLimitException
    catalog/   RestClientConfig, CatalogClient
    item/      CartItem, CartItemRepository, CartItemService, CartItemController, CartItemMapper
      dto/        AddCartItemRequest, UpdateCartItemRequest, CartResponse, CartItemResponse
    web/GlobalExceptionHandler.java
  src/main/resources/application.yaml
  src/main/resources/db/migration/  V1__create_cart_items.sql
  src/test/java/com/arthuurdp/ecommerce/cart/
    TestcontainersConfiguration.java, TestCartServiceApplication.java
    ActuatorTest.java, SecurityTest.java
    support/   AbstractIntegrationTest, TestTokens, CatalogStub
    catalog/   CatalogClientTest
    item/      CartTest, CartApi
```

---

### Task 1: Service skeleton and security

**Files:**
- Create: `services/cart-service/` (generated), `application.yaml`, `security/`, `shared/`, `web/GlobalExceptionHandler.java`, and the test classes `TestcontainersConfiguration`, `TestCartServiceApplication`, `support/AbstractIntegrationTest`, `support/TestTokens`, `ActuatorTest`, `SecurityTest`
- Modify: `pom.xml` (root)

**Interfaces:**
- Consumes: the user-service files with the same names, as models.
- Produces: `CurrentUser.id(Jwt)`, `TestTokens.customer()`, `TestTokens.customer(UUID)` and `TestTokens.admin()`, the same as in user-service.

- [x] **Step 1: Create the branch** `feat/cart-service` from an updated `main`.

- [x] **Step 2: Generate the project** at https://start.spring.io: Maven, Java 21, Jar, group `com.arthuurdp.ecommerce`, artifact `cart-service`, package `com.arthuurdp.ecommerce.cart`. Dependencies: Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Spring Boot Actuator, Prometheus, Eureka Discovery Client, OAuth2 Resource Server, Testcontainers. No Kafka. Copy only `pom.xml` and `src/` to `services/cart-service/`, and delete the generated test and `application.properties`.

- [x] **Step 3: Attach it to the monorepo.**
  - Same `<parent>` as user-service. Delete the generated `<properties>` and `<dependencyManagement>`: the root POM has them.
  - Description: `Shopping cart of each customer`.
  - Add the dependency `org.springframework.boot:spring-boot-starter-restclient`, without a version.
  - Add `<module>services/cart-service</module>` to the root POM, before `e2e`.

- [x] **Step 4: Copy the configuration.** user-service's `application.yaml` with: name `cart-service`, port 8085, datasource `${CART_DB_URL:jdbc:postgresql://localhost:5437/cart}`, `${CART_DB_USER:cart}`, `${CART_DB_PASSWORD:cart}`. Remove the `kafka` block.

- [x] **Step 5: Copy the code and the test support** with the new package: `SecurityConfig`, `CurrentUser`, `BaseEntity`, `ResourceNotFoundException`, `GlobalExceptionHandler`, `TestTokens`, `TestcontainersConfiguration` without Kafka, and `AbstractIntegrationTest` without `cleanDatabase` for now. Copy, do not move: check with `git status` that no user-service file changed.

- [x] **Step 6: Copy `ActuatorTest` and `SecurityTest`** from user-service. They do not change, apart from the package.

- [x] **Step 7: Run and see 3 tests pass:** `./mvnw -pl services/cart-service verify`, with the Compose stack stopped. Then commit, with this plan: `feat(cart): scaffold cart-service with token security`

**Review checkpoint:** ask Claude to review before Task 2.

---

### Task 2: Asking the catalog about a product

**Files:**
- Create: `catalog/RestClientConfig.java`, `catalog/CatalogClient.java`, `catalog/CatalogUnavailableException.java`; tests `support/CatalogStub`, `catalog/CatalogClientTest`
- Modify: `application.yaml`, `web/GlobalExceptionHandler.java`, test `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: `GET /v1/products/{id}` of catalog-service. It answers 200 for an active product and 404 for an unknown or deactivated one, and needs no token.
- Produces:
  - `CatalogClient(RestClient.Builder builder, @Value("${catalog.base-url}") String baseUrl)`, a `@Component`
  - `boolean productExists(UUID productId)`, which throws `CatalogUnavailableException` when there is no clear answer
  - `CatalogUnavailableException(Throwable cause)`, a `RuntimeException`
  - `CatalogStub` (tests): `addProduct(UUID id)`, `failWith(int status)`, `delayBy(Duration delay)`, `requestCount()`, `reset()`

- [x] **Step 1: Configure the address and the timeouts** in `application.yaml`:

```yaml
spring:
  http:
    clients:
      connect-timeout: 1s
      read-timeout: 2s

catalog:
  base-url: ${CATALOG_URL:http://catalog-service}
```

`catalog-service` is not a host here. It is the name that catalog-service registers in Eureka.

- [x] **Step 2: Write `RestClientConfig`:**

```java
@Bean
@LoadBalanced
RestClient.Builder loadBalancedRestClientBuilder(RestClientBuilderConfigurer configurer) {
    return configurer.configure(RestClient.builder());
}
```

`@LoadBalanced` replaces the service name with the address of a running instance. The `configurer` applies the timeouts from `application.yaml`; without it the client waits much longer. Checked on 2026-12-30 with these versions, also against a real Eureka.

- [x] **Step 3: Write `CatalogStub`** (Claude, when asked): a small HTTP server from the JDK that plays the part of catalog-service. `AbstractIntegrationTest` starts one for the whole test run, resets it before each test, and registers its address in a `@DynamicPropertySource`, so the tests go through the real load balancer without Eureka:

```java
registry.add("spring.cloud.discovery.client.simple.instances.catalog-service[0].uri", CATALOG::url);
```

- [x] **Step 4: Write `CatalogClientTest`** (failing):
  - `activeProductExists`: true for a product in the stub.
  - `missingProductDoesNotExist`: false when the stub answers 404.
  - `errorFromCatalogIsUnavailable`: a 500 throws `CatalogUnavailableException`.
  - `refusedRequestIsUnavailable`: a 429 throws it too. Only a 404 means that the product does not exist.
  - `slowCatalogIsUnavailable`: with a delay of 5 seconds, the exception arrives in less than 4.
  - `unknownServiceIsUnavailable`: `new CatalogClient(builder, "http://unknown-service")` throws `CatalogUnavailableException`.

- [x] **Step 5: Run and see them fail.**

- [x] **Step 6: Implement `CatalogClient`.**
  - Build the client from `builder.clone().baseUrl(baseUrl)`, because the builder is shared and `baseUrl` changes it.
  - Call `GET /v1/products/{id}` and ignore the body with `toBodilessEntity()`.
  - `HttpClientErrorException.NotFound` means `false`. Any other `RestClientException`, and `IllegalStateException`, become `CatalogUnavailableException`.

- [x] **Step 7: Handle the exception** in `GlobalExceptionHandler`: 503, title `Catalog unavailable`, detail `The product could not be checked. Try again in a moment.` The internal error is not shown to the client.

- [x] **Step 8: Run and see them pass**, then commit: `feat(cart): check products through catalog-service`

**Review checkpoint:** ask Claude to review before Task 3.

---

### Task 3: The cart

**Files:**
- Create: `V1__create_cart_items.sql`; `item/` with `dto/`; tests `item/CartTest`, `item/CartApi`
- Modify: `web/GlobalExceptionHandler.java`, test `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: `CatalogClient.productExists(UUID)`, `CurrentUser.id(Jwt)`.
- Produces (3d reads the cart through this API):
  - `AddCartItemRequest(UUID productId, Integer quantity)`, `UpdateCartItemRequest(Integer quantity)`
  - `CartResponse(List<CartItemResponse> items)`, `CartItemResponse(UUID productId, int quantity)`
  - `CartItemRepository`: `List<CartItem> findByUserIdOrderByCreatedAtAscIdAsc(UUID userId)`, `Optional<CartItem> findByUserIdAndProductId(UUID userId, UUID productId)`, `boolean existsByUserIdAndProductId(UUID userId, UUID productId)`, `long countByUserId(UUID userId)`, `void deleteByUserId(UUID userId)`, `int add(UUID userId, UUID productId, int quantity)`
  - `CartItemService`: `List<CartItem> getAll(UUID userId)`, `void addItem(UUID userId, AddCartItemRequest request)`, `void updateItem(UUID userId, UUID productId, UpdateCartItemRequest request)`, `void removeItem(UUID userId, UUID productId)`, `void clear(UUID userId)`

| Endpoint | Success | Errors |
|---|---|---|
| `GET /v1/cart` | 200, the cart, oldest item first | |
| `POST /v1/cart/items` | 200, the whole cart | 400, 409, 503 |
| `PATCH /v1/cart/items/{productId}` | 200, the whole cart | 400, 404 |
| `DELETE /v1/cart/items/{productId}` | 204 | 404 |
| `DELETE /v1/cart` | 204, also when it is empty | |

| Error | Status and title |
|---|---|
| Unknown product | 400 `Unknown product` |
| More than 99 units | 409 `Quantity limit reached` |
| A 51st product | 409 `Cart is full` |
| Product not in the cart | 404 `Cart item not found` |

`productId` is `@NotNull`. `quantity` is `@NotNull @Min(1) @Max(99)`.

- [x] **Step 1: Write `V1__create_cart_items.sql`.** `id uuid` primary key; `user_id uuid not null`; `product_id uuid not null`; `quantity integer not null check (quantity between 1 and 99)`; the two timestamps, as in the other services; `unique (user_id, product_id)`. There are no foreign keys: users and products live in other databases. The `unique` also creates the index that the queries by `user_id` need. Add `cleanDatabase` with `truncate table cart_items`.

- [x] **Step 2: Write `CartTest`** (failing), with `CartApi(MockMvc)`:
  - `newCustomerHasEmptyCart`: 200 with an empty `items`.
  - `addsProduct`: the answer and a later `GET` have the product and its quantity.
  - `addingAgainIncreasesQuantity`: 2 and then 3 give one item with 5.
  - `rejectsUnknownProduct`: 400 `Unknown product`, and the cart stays empty.
  - `catalogFailureOnlyBlocksAdding`: with a product in the cart and the stub failing with 500, `POST` answers 503 `Catalog unavailable`, while `GET`, `PATCH` and `DELETE` work.
  - `rejectsInvalidQuantity`: 0, -1, 100, 1.5 and a missing quantity answer 400 on `POST` and `PATCH`, and a missing `productId` on `POST`; the stub receives no request.
  - `quantityLimitKeepsOldQuantity`: 60 and then 40 answer 409 `Quantity limit reached`, and 60 stays; adding 39 gives 99.
  - `cartHoldsFiftyProducts`: the 51st answers 409 `Cart is full`; adding more of one already there works.
  - `updatesQuantity`: `PATCH` replaces it; 404 `Cart item not found` for a product that is not in the cart.
  - `removesProduct`: 204, and a second `DELETE` answers 404.
  - `clearsCart`: 204, also on an empty cart.
  - `cartsAreSeparate`: Alice and Bob have the same product; Bob updates, removes and clears, and Alice's cart does not change.
  - `simultaneousAddsAllCount`: 10 parallel requests adding 1 unit give one item with 10.

- [x] **Step 3: Run and see them fail.**

- [x] **Step 4: Write `CartItem` and `CartItemRepository`.** `CartItem` extends `BaseEntity`, and its `userId` and `productId` are plain UUID columns, not relationships. `add` is a native query that adds or increases in one statement, so two requests at the same time cannot lose a unit:

```java
@Transactional
@Modifying
@Query(nativeQuery = true, value = """
    insert into cart_items (id, user_id, product_id, quantity) values (uuidv7(), :userId, :productId, :quantity)
    on conflict (user_id, product_id) do update set quantity = cart_items.quantity + excluded.quantity, updated_at = now()
    where cart_items.quantity + excluded.quantity <= 99
    """)
int add(@Param("userId") UUID userId, @Param("productId") UUID productId, @Param("quantity") int quantity);
```

It returns 0 when the `where` stops the update, which means the limit was reached. It is the same idea as `reserve` in inventory-service. `uuidv7()` comes with PostgreSQL 18.

- [x] **Step 5: Implement `CartItemService`.** In `addItem`, in this order: ask the catalog; if the product is not in the cart, check that there are fewer than 50; call `add` and check the result. **`addItem` has no `@Transactional`:** inside a transaction it would hold a database connection while it waits for the catalog, and a slow catalog would use up all the connections. That is why `add` has its own. `updateItem`, `removeItem` and `clear` are `@Transactional`.

- [x] **Step 6: Implement the DTOs, `CartItemMapper`, `CartItemController` and the exceptions.** After `POST` and `PATCH`, the controller calls `getAll` and returns the whole cart. `CartLimitException` carries its title, because it has two.

- [x] **Step 7: Run and see them pass** (22 tests in the service), then commit: `feat(cart): add the shopping cart`

**Review checkpoint:** ask Claude to review before Task 4.

---

### Task 4: Gateway, Compose, CI and end-to-end test

**Files:**
- Modify: `platform/api-gateway` (`application.yaml`, `GatewaySecurityTest.java`), `deploy/compose/compose.yaml`, `deploy/compose/.env.example`, `.github/workflows/ci.yml`, `e2e/.../AuthFlowE2ETest.java`, `e2e/.../Accounts.java`, `e2e/.../CatalogFlowE2ETest.java`, `docs/how-to-run.md`, `README.md`
- Create: `e2e/.../CartFlowE2ETest.java`

**Interfaces:**
- Consumes: the service from Tasks 1 to 3; `Accounts` and `Gateway` in `e2e`.
- Produces: `/api/v1/cart/**` on the gateway; `Accounts.loginAdmin()`, with the `.env` reading that is in `CatalogFlowE2ETest` today.

- [x] **Step 1: Gateway test** (failing), `cartRequiresToken`: `GET /api/v1/cart` answers 401 without a token and with an invalid one, and 503 with `mockJwt()`.

- [x] **Step 2: Gateway.** A route `cart-service`: `lb://cart-service`, `Path=/api/v1/cart/**`, `StripPrefix=1`. The pattern also matches `/api/v1/cart` itself. Run `./mvnw -pl platform/api-gateway verify`.

- [x] **Step 3: Compose.** Copy `user-db` and `user-service` as `cart-db` and `cart-service`: database and user `cart`, `CART_DB_URL`, `CART_DB_USER`, `CART_DB_PASSWORD`, volume `cart-db-data`, healthcheck on port 8085. Remove Kafka from the variables and from `depends_on`. Do not add `catalog-service` to `depends_on`: the cart must be able to start without it. The gateway also depends on `cart-service`. Add `CART_DB_PASSWORD=change-me` to `.env.example`, and the variable to your own `.env`.

- [x] **Step 4: End-to-end** (Claude, when asked)**.**
  - `servicesAreRegisteredInEureka` also expects `CART-SERVICE`.
  - `CartFlowE2ETest.customerFillsCart`: an admin creates a product; a customer adds 2 units, waiting up to 120 seconds while the answer is 503, because cart-service may not know the catalog's address yet; adds 1 more and sees 3; an unknown product answers 400; another customer's cart is empty.
  - Run `docker compose -f deploy/compose/compose.yaml up -d --build --wait`, then `./mvnw -pl e2e verify -Pe2e`. Expected: 13 healthy containers and 5 tests passing.

- [x] **Step 5: See the failure for real.** Stop the catalog with `docker compose -f deploy/compose/compose.yaml stop catalog-service`. Adding a product answers 503, and reading the cart still answers 200. Start it again with `start`.

  Checked on 2026-12-30 by marking catalog-service as `OUT_OF_SERVICE` in Eureka instead of stopping its container. Adding answered 503; reading and changing the cart answered 200; adding worked again after the catalog came back.

- [x] **Step 6: CI.** Add `cart-service` / `services/cart-service` to the `images` matrix.

- [x] **Step 7: Docs** (Claude)**.** `docs/how-to-run.md`: a "Cart" section and the new end-to-end flow. `README.md`: cart-service in the status line.

- [ ] **Step 8: Commit:** `feat(cart): expose the cart through the gateway and Compose`

**Review checkpoint:** ask Claude for the final review, then open the pull request.

**Memory:** on 2026-12-29 the stack used 2.65 GB of the 3.67 GB that Docker has on the 8 GB computer. One more service with its database takes it to about 3.1 GB. If a container is killed or a build stops, Task 5 of the 3b plan has the change that lowers it.

**Done when:** a customer fills a cart through the gateway, an unknown product is refused, the cart keeps working with the catalog stopped, and CI is green. Next: the 3d plan, order-service basics.
