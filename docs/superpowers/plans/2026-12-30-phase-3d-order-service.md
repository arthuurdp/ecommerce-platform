# Order Service Implementation Plan (phase 3, part 4)

> **For agentic workers:** this plan is the owner's work (spec section 11). Claude guides one step at a time, writes tests when asked, reviews, and writes every `.md` file. Claude does not write the main code unless asked. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A customer checks out the cart and gets a `PENDING` order that keeps the prices of that moment, and can read their own orders.

**Architecture:** order-service is a new Spring Boot service with its own PostgreSQL database. Checkout makes two REST calls, to cart-service with the customer's token and to catalog-service without one, and then saves the order in one short transaction. An `Idempotency-Key` header makes repeating a checkout safe. Nothing is reserved or charged yet: the saga comes in phase 4.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Spring Cloud 2026.0.0 (Eureka client, LoadBalancer), PostgreSQL 18, Flyway, Testcontainers 2.

**Spec:** `docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md` (sections 5, 5.1, 5.2, 5.3, 6.3, 9, 10, 11)

**Previous part:** `2026-12-30-phase-3c-cart-service.md`, merged. **Next:** phase 4, the checkout saga. This is the last part of phase 3.

## Global Constraints

- Base package `com.arthuurdp.ecommerce.order`; package by feature (`checkout/`, `order/`, `cart/`, `catalog/`) with `dto/` inside; shared classes in `shared/` and `shared/exceptions/`.
- Port 8086. Public paths start with `/api/v1/orders`; inside the service they are `/v1/orders`.
- Local database `localhost:5438/orders`, user `orders`. (`order` is a reserved word in SQL, so the table is `orders` too.)
- order-service never reads another service's database.
- No shared code library: `RestClientConfig` and the shared classes are copied from cart-service.
- No Lombok, no explanatory comments, no blank line after a class's opening brace, long statements on one line. DTOs are records; a `@Component` mapper converts entity to response; services return entities.
- IDs are UUIDs. Money is a whole number of cents.
- Errors are `ProblemDetail` (RFC 9457).
- Merged migrations are never edited; add a new one.

## Decisions the spec left open

| Topic | Decision |
|---|---|
| Whose orders | Always the token's `sub`. Another customer's order answers 404 `Order not found`, the same as one that does not exist. |
| Repeated checkout | `POST /checkout` requires an `Idempotency-Key` header with a UUID that the client creates, one per purchase. The same customer and key always give the same order, so a double click or a retry after a timeout cannot buy twice. Stripe's API uses the same header. |
| Same key with another payment method | The first order is returned unchanged. |
| Key checked first | Before calling the cart. In phase 4 a confirmed order clears the cart, so a late retry would otherwise find it empty and fail. |
| Empty cart | 409 `Cart is empty`. |
| Product unknown or deactivated since it was added | 409 `Products unavailable`, with the IDs in a `productIds` property, and no order. The customer removes them and tries again. Nothing is left out silently. |
| Cart or catalog down, slow or failing | 503 `Cart unavailable` or `Catalog unavailable`, and no order. No retries yet: Resilience4j comes in phase 7. |
| Tokens on the calls | The cart is private, so its call forwards the customer's token. The catalog is public, so its call sends none. |
| What an item keeps | Product ID, name, unit price and quantity. An old order must not change when the catalog does. |
| Currency | One for the whole shop, from the property `orders.currency` (default `USD`), saved in each order. An amount without its currency is not a price. |
| Payment method | Only the ID, such as `pm_card_visa`: letters, digits and `_`, up to 100. It is saved because phase 4 charges it later, and it is never returned. |
| Statuses | The enum and the database `check` have the six from the spec: `PENDING`, `AWAITING_PAYMENT`, `CONFIRMED`, `CANCELLED`, `SHIPPED`, `DELIVERED`. This part only uses `PENDING`. |
| Stock | Not checked. Between a check and the purchase, someone else could take the last unit. Phase 4 reserves it instead. |
| The cart after checkout | It stays as it is. Phase 4 clears it when the order is confirmed. |
| List of orders | Paged like the catalog, newest first, without the items. `GET /orders/{id}` has the items. |

Not in this plan, all for phase 4: the saga and Kafka, transitions between statuses, the admin's `PATCH /orders/{id}/status`, and a limit on the total (Stripe accepts at most 99,999,999 cents per payment). A shipping address is not in the design.

## Review Focus

1. **Double click on "buy".** Ten equal requests at the same moment create one order, and all ten receive it. Task 3.
2. **The price changes after the purchase.** The order keeps the old one. Tasks 3 and 5.
3. **A product was deactivated while it was in the cart.** The answer is 409 with its ID, and there is no order. Task 3.
4. **The catalog or the cart is down.** Checkout answers 503 and saves nothing; reading orders still works. Tasks 2, 3 and 5.
5. **A customer uses the ID of someone else's order.** The answer is 404. Task 4.

## File Structure

```
services/order-service/
  pom.xml
  src/main/java/com/arthuurdp/ecommerce/order/
    OrderServiceApplication.java
    security/  SecurityConfig, CurrentUser
    shared/    BaseEntity, RestClientConfig
      exceptions/ ResourceNotFoundException, ServiceUnavailableException,
                  EmptyCartException, ProductsUnavailableException
    cart/      CartClient, Cart, CartItem
    catalog/   CatalogClient, CatalogProduct
    checkout/  CheckoutService, CheckoutController
      dto/        CheckoutRequest
    order/     Order, OrderItem, OrderStatus, OrderRepository, OrderService, OrderController, OrderMapper
      dto/        OrderSummaryResponse, OrderResponse, OrderItemResponse
    web/GlobalExceptionHandler.java
  src/main/resources/application.yaml
  src/main/resources/db/migration/  V1__create_orders.sql
  src/test/java/com/arthuurdp/ecommerce/order/
    TestcontainersConfiguration.java, TestOrderServiceApplication.java
    ActuatorTest.java, SecurityTest.java
    support/   AbstractIntegrationTest, TestTokens, ServicesStub, OrderApi
    cart/      CartClientTest
    catalog/   CatalogClientTest
    checkout/  CheckoutTest
    order/     OrderTest
```

---

### Task 1: Service skeleton and security

**Files:**
- Create: `services/order-service/` (generated), `application.yaml`, `security/`, `shared/`, `web/GlobalExceptionHandler.java`, and the test classes `TestcontainersConfiguration`, `TestOrderServiceApplication`, `support/AbstractIntegrationTest`, `support/TestTokens`, `ActuatorTest`, `SecurityTest`
- Modify: `pom.xml` (root)

**Interfaces:**
- Consumes: the cart-service files with the same names, as models.
- Produces:
  - `CurrentUser`: `static UUID id(Jwt jwt)` and `static String email(Jwt jwt)`, from the `sub` and `email` claims
  - `TestTokens.customer()`, `TestTokens.customer(UUID)` and `TestTokens.admin()`, now also with an `email` claim, `<user ID>@shop.test`

- [x] **Step 1: Create the branch** `feat/order-service` from an updated `main`.

- [x] **Step 2: Generate the project** at https://start.spring.io: Maven, Java 21, Jar, group `com.arthuurdp.ecommerce`, artifact `order-service`, package `com.arthuurdp.ecommerce.order`. Dependencies: the same as cart-service (Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Spring Boot Actuator, Prometheus, Eureka Discovery Client, OAuth2 Resource Server, Testcontainers). No Kafka. Copy only `pom.xml` and `src/` to `services/order-service/`, and delete the generated test and `application.properties`.

- [x] **Step 3: Attach it to the monorepo.** Same `<parent>` and dependency list as cart-service, including `spring-boot-starter-restclient`. Description: `Checkout and orders`. Add `<module>services/order-service</module>` to the root POM, before `e2e`.

- [x] **Step 4: Copy the configuration.** cart-service's `application.yaml`, with its timeouts, and: name `order-service`, port 8086, datasource `${ORDER_DB_URL:jdbc:postgresql://localhost:5438/orders}`, `${ORDER_DB_USER:orders}`, `${ORDER_DB_PASSWORD:orders}`. Instead of the `catalog` block:

```yaml
cart:
  base-url: ${CART_URL:http://cart-service}

catalog:
  base-url: ${CATALOG_URL:http://catalog-service}

orders:
  currency: ${ORDERS_CURRENCY:USD}
```

- [x] **Step 5: Copy the code and the test support** with the new package: `SecurityConfig`, `CurrentUser`, `BaseEntity`, `RestClientConfig` (now in `shared/`, because two clients use it), `ResourceNotFoundException`, `GlobalExceptionHandler` with only its 404, `TestTokens`, `TestcontainersConfiguration`, and `AbstractIntegrationTest` without `cleanDatabase` and without the stub for now. Add the `email` method and claim. Copy, do not move: check with `git status` that no cart-service file changed.

- [x] **Step 6: Copy `ActuatorTest` and `SecurityTest`.** Only the package changes.

- [x] **Step 7: Run and see 3 tests pass:** `./mvnw -pl services/order-service verify`. Then commit, with this plan: `feat(order): scaffold order-service with token security`

**Review checkpoint:** ask Claude to review before Task 2.

---

### Task 2: Reading the cart and the prices

**Files:**
- Create: `cart/` (three classes), `catalog/` (two classes), `shared/exceptions/ServiceUnavailableException.java`; tests `support/ServicesStub`, `cart/CartClientTest`, `catalog/CatalogClientTest`
- Modify: `web/GlobalExceptionHandler.java`, test `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes:
  - `GET /v1/cart` of cart-service, with the customer's token: `{"items": [{"productId": "...", "quantity": 2}]}`
  - `GET /v1/products?ids=...` of catalog-service: a plain list of the active products, where unknown and deactivated ones are missing. It accepts up to 100 IDs, and a cart has at most 50.
- Produces:
  - `CartClient(RestClient.Builder builder, @Value("${cart.base-url}") String baseUrl)`: `List<CartItem> getItems(String token)`; `Cart(List<CartItem> items)`; `CartItem(UUID productId, int quantity)`
  - `CatalogClient(RestClient.Builder builder, @Value("${catalog.base-url}") String baseUrl)`: `List<CatalogProduct> findProducts(Collection<UUID> ids)`; `CatalogProduct(UUID id, String name, long priceCents)`
  - `ServiceUnavailableException(String service, Throwable cause)`, a `RuntimeException` with `getService()`, which is `Cart` or `Catalog`
  - `ServicesStub` (tests): `putInCart(UUID productId, int quantity)`, `emptyCart()`, `addProduct(UUID id, String name, long priceCents)`, `removeProduct(UUID id)`, `failCartWith(int status)`, `failCatalogWith(int status)`, `delayBy(Duration delay)`, `cartAuthorization()` and `catalogAuthorization()` (the last `Authorization` header received, or null), `requestCount()`, `reset()`

- [x] **Step 1: Write `ServicesStub`** (Claude, when asked): like `CatalogStub` in cart-service, but one server that plays both services. `AbstractIntegrationTest` registers its address under both names, `cart-service` and `catalog-service`, and resets it before each test.

- [x] **Step 2: Write the client tests** (failing).
  - `CartClientTest`: `readsCartWithCustomerToken` (the items are right, and the stub received `Bearer <token>`); `emptyCartHasNoItems`; `failingCartIsUnavailable`, for the statuses 401, 404 and 500.
  - `CatalogClientTest`: `findsProducts` (two IDs give two products with name and price); `leavesOutMissingProducts` (one of two IDs is unknown, and only the other one comes back); `sendsNoToken`; `failingCatalogIsUnavailable`, for the statuses 404 and 500; `slowCatalogIsUnavailable` (with a delay of 5 seconds, the exception arrives in less than 4).
  - In both, `unknownServiceIsUnavailable`: a client built with `http://unknown-service` throws `ServiceUnavailableException`.

- [x] **Step 3: Run and see them fail.**

- [x] **Step 4: Implement the two clients,** built from `builder.clone().baseUrl(baseUrl)` as in cart-service.
  - `CartClient`: add the token with `.headers(headers -> headers.setBearerAuth(token))` and read the body as `Cart`.
  - `CatalogClient`: `.uri(uri -> uri.path("/v1/products").queryParam("ids", ids).build())` sends `ids=...&ids=...`. Read a list with `new ParameterizedTypeReference<List<CatalogProduct>>() {}`: `List<CatalogProduct>.class` does not exist in Java. The catalog sends more fields than the record has, and the extra ones are ignored.
  - In both, `RestClientException` and `IllegalStateException` become `ServiceUnavailableException`. Here a 404 is not an answer about a product, as it was in 3c: these addresses always exist, so a 404 means that something is wrong.

  The requests, the list and the token were checked on 2026-12-30 with these versions, through the load balancer.

- [x] **Step 5: Handle the exception** in `GlobalExceptionHandler`: 503, title `<service> unavailable`, detail `The order was not created. Try again in a moment.`

- [x] **Step 6: Run and see them pass** (16 tests in the service), then commit: `feat(order): read the cart and the prices from their services`

**Review checkpoint:** ask Claude to review before Task 3.

---

### Task 3: Checkout

**Files:**
- Create: `V1__create_orders.sql`; `order/` without its controller; `checkout/` with `dto/`; `EmptyCartException`, `ProductsUnavailableException`; tests `checkout/CheckoutTest`, `support/OrderApi`
- Modify: `web/GlobalExceptionHandler.java`, test `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: the two clients from Task 2, `CurrentUser` from Task 1.
- Produces:
  - `CheckoutRequest(String paymentMethod)`
  - `OrderSummaryResponse(UUID id, OrderStatus status, String currency, long totalCents, Instant createdAt)`
  - `Order(UUID userId, UUID idempotencyKey, String customerEmail, String paymentMethod, String currency)` with `void addItem(UUID productId, String productName, long unitPriceCents, int quantity)`, which also adds to `totalCents`
  - `OrderRepository`: `Optional<Order> findByUserIdAndIdempotencyKey(UUID userId, UUID idempotencyKey)`
  - `OrderService`: `Optional<Order> findByIdempotencyKey(UUID userId, UUID idempotencyKey)`, `Order create(Order order)`
  - `CheckoutService`: `Order checkout(Jwt jwt, UUID idempotencyKey, CheckoutRequest request)`

| `POST /v1/orders/checkout` | Answer |
|---|---|
| Order created, or the same key again | 202, an `OrderSummaryResponse`, with `Location: /v1/orders/{id}` |
| No key, a key that is not a UUID, or an invalid payment method | 400 |
| Empty cart | 409 `Cart is empty` |
| Products that cannot be bought | 409 `Products unavailable`, with `productIds` |
| Cart or catalog without a clear answer | 503 |

202 means "accepted, not finished": in phase 4 the stock and the payment are still ahead when the client gets this answer.

- [ ] **Step 1: Write `V1__create_orders.sql`.**
  - `orders`: `id uuid` primary key; `user_id uuid`; `idempotency_key uuid`; `customer_email varchar(320)`, the size auth-service uses; `status varchar(20)` with a `check` for the six statuses; `payment_method varchar(100)`; `currency varchar(3)`; `total_cents bigint check (total_cents > 0)`; the two timestamps; all `not null`; and `unique (user_id, idempotency_key)`.
  - `create index ix_orders_user_id_created_at on orders (user_id, created_at desc, id desc)`, for the list in Task 4.
  - `order_items`: `id uuid` primary key; `order_id uuid references orders (id)`; `product_id uuid`; `product_name varchar(200)`; `unit_price_cents bigint check (unit_price_cents > 0)`; `quantity integer check (quantity > 0)`; all `not null`; and `unique (order_id, product_id)`.
  - Add `cleanDatabase` with `truncate table order_items, orders`.

- [ ] **Step 2: Write `CheckoutTest`** (failing), with `OrderApi(MockMvc)` offering `checkout(UUID userId, UUID key)`, `checkoutFromJson(UUID userId, String key, String json)`, `get(UUID userId, UUID orderId)` and `list(UUID userId, int page, int size)`. It checks the saved rows with `JdbcTemplate`, because `GET` comes in Task 4:
  - `createsPendingOrder`: 2 units at 4990 and 1 at 1000 answer 202 with `PENDING`, `USD` and 10980. The rows have the name, price and quantity of each product, the email from the token and the payment method. `Location` ends with the returned `id`.
  - `keepsPriceOfThePurchase`: the catalog's price changes after the checkout, and the saved item does not.
  - `sameKeyReturnsSameOrder`: the second answer has the same `id`, there is one row, and the stub receives no new request, even with the cart now empty.
  - `simultaneousCheckoutsCreateOneOrder`: 10 parallel requests with the same key all answer 202 with the same `id`, and there is one order.
  - `newKeyCreatesNewOrder`: and two customers with the same key get one order each.
  - `rejectsEmptyCart`: 409 `Cart is empty`, and no row.
  - `rejectsUnavailableProducts`: one of two products is missing from the catalog; 409 `Products unavailable`, `productIds` has only that one, and no row.
  - `unavailableServicesCreateNothing`: the cart failing with 500, and then the catalog, answer 503 with their titles, and no row.
  - `rejectsInvalidRequest`: 400 without the header, with the key `abc`, and with a payment method that is missing, blank, `pm card` or 101 characters long; the stub receives no request.

- [ ] **Step 3: Run and see them fail.**

- [ ] **Step 4: Write the entities and the repository.** `Order` has `@OneToMany(mappedBy = "order", cascade = CascadeType.PERSIST)` to its items, with `@OrderBy("productName, productId")`: saving the order saves them too. `OrderItem` has a lazy `@ManyToOne` back to `Order`. `productId` is a plain UUID, because products live in another database. The new order's status is `PENDING`.

- [ ] **Step 5: Implement `OrderService.create`,** `@Transactional`, which saves the order. It is one line today. In phase 4 it also writes the first saga message to the outbox, in this same transaction, and that is why it is separate from `CheckoutService`.

- [ ] **Step 6: Implement `CheckoutService.checkout`,** in this order:
  1. If the customer already has an order with this key, return it.
  2. Read the cart. If it is empty, throw `EmptyCartException`.
  3. Read the products. If any is missing, throw `ProductsUnavailableException` with the missing IDs.
  4. Build the `Order` with the catalog's names and prices, and the cart's quantities.
  5. Call `OrderService.create`. If it throws `DataIntegrityViolationException`, a request with the same key was faster: find that order and return it. If there is none, throw the exception again, because it was a different problem.

  **`checkout` has no `@Transactional`,** for two reasons. As in `addItem`, a transaction would hold a database connection during the two calls. And after a failed `insert`, PostgreSQL refuses every other command in that transaction, so the search in item 5 only works because `create` had its own, which is already over.

  Checked on 2026-12-30: with 10 equal requests at the same moment, 9 ended in the `unique` constraint and all 10 returned the same order.

- [ ] **Step 7: Implement the controller, the DTO, `OrderMapper` and the exceptions.** The key is `@RequestHeader("Idempotency-Key") UUID idempotencyKey`: Spring already answers 400 when it is missing or not a UUID. `paymentMethod` is `@NotBlank @Size(max = 100) @Pattern(regexp = "[A-Za-z0-9_]+")`. Add the IDs to the 409 with `problem.setProperty("productIds", ...)`.

- [ ] **Step 8: Run and see them pass**, then commit: `feat(order): create a pending order at checkout`

**Review checkpoint:** ask Claude to review before Task 4.

---

### Task 4: Reading orders

**Files:**
- Create: `order/OrderController.java`, `order/dto/OrderResponse.java`, `order/dto/OrderItemResponse.java`; test `order/OrderTest`
- Modify: `order/OrderRepository.java`, `order/OrderService.java`, `order/OrderMapper.java`

**Interfaces:**
- Consumes: `Order` and `OrderSummaryResponse` from Task 3, `OrderApi` in the tests.
- Produces:
  - `OrderResponse(UUID id, OrderStatus status, String currency, long totalCents, List<OrderItemResponse> items, Instant createdAt, Instant updatedAt)`
  - `OrderItemResponse(UUID productId, String productName, long unitPriceCents, int quantity)`
  - `OrderRepository`: `Page<Order> findByUserId(UUID userId, Pageable pageable)`, `Optional<Order> findByIdAndUserId(UUID id, UUID userId)`
  - `OrderService`: `Page<Order> getAll(UUID userId, Pageable pageable)`, `Order getById(UUID userId, UUID id)`

| Endpoint | Success |
|---|---|
| `GET /v1/orders?page=0&size=20` | 200, a `PagedModel` of `OrderSummaryResponse`, newest first |
| `GET /v1/orders/{id}` | 200, an `OrderResponse` with its items |

- [ ] **Step 1: Write `OrderTest`** (failing):
  - `readsOrderWithItems`: every field, with the items in order of name.
  - `listsOwnOrdersNewestFirst`: Alice has two orders and Bob has one; Alice sees her two, the newest first, without `items`.
  - `listIsPaged`: three orders with `size=2` give two pages; `size=0`, `size=101` and `page=-1` answer 400.
  - `newCustomerHasNoOrders`: 200 with an empty `content`.
  - `cannotReadAnotherCustomersOrder`: Bob gets 404 `Order not found` for Alice's order, and the same for an ID that does not exist.
  - `readingWorksWithoutOtherServices`: with the cart and the catalog failing, both `GET`s answer 200.
  - `paymentMethodIsNotReturned`: neither answer contains `pm_card_visa`.

- [ ] **Step 2: Run and see them fail.**

- [ ] **Step 3: Implement the two endpoints.**
  - The list uses the page rules of `ProductController`, with `Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))`.
  - `findByIdAndUserId` needs `@EntityGraph(attributePaths = "items")`. The items are lazy and `open-in-view` is off, so without it the mapper runs after the database session is closed and fails with `LazyInitializationException`.
  - `findByUserId` must **not** have it. With a page and a collection in the same query, Hibernate reads every order of the customer and cuts the page in memory. The list has no items, so it does not need them.

- [ ] **Step 4: Check the number of queries.** Run `OrderTest` with `-Dspring.jpa.show-sql=true`: one `select` for an order with its items, and at most two for a page.

- [ ] **Step 5: Run and see them pass**, then commit: `feat(order): let customers read their orders`

**Review checkpoint:** ask Claude to review before Task 5.

---

### Task 5: Gateway, Compose, CI and end-to-end test

**Files:**
- Modify: `platform/api-gateway` (`application.yaml`, `GatewaySecurityTest.java`), `deploy/compose/compose.yaml`, `deploy/compose/.env.example`, `.github/workflows/ci.yml`, `e2e/.../AuthFlowE2ETest.java`, `e2e/.../CartFlowE2ETest.java`, `docs/how-to-run.md`, `README.md`, the design
- Create: `e2e/.../OrderFlowE2ETest.java`, `e2e/.../Products.java`

**Interfaces:**
- Consumes: the service from Tasks 1 to 4; `Accounts` and `Gateway` in `e2e`.
- Produces: `/api/v1/orders/**` on the gateway; `Products` in `e2e`, with the product creation that is in `CartFlowE2ETest` today.

- [ ] **Step 1: Gateway test** (failing), `ordersRequireToken`: `GET /api/v1/orders` and `POST /api/v1/orders/checkout` answer 401 without a token, and 503 with `mockJwt()`.

- [ ] **Step 2: Gateway.** A route `order-service`: `lb://order-service`, `Path=/api/v1/orders/**`, `StripPrefix=1`. The gateway passes the `Idempotency-Key` header on without any configuration. Run `./mvnw -pl platform/api-gateway verify`.

- [ ] **Step 3: Compose.** Copy `cart-db` and `cart-service` as `order-db` and `order-service`: database and user `orders`, `ORDER_DB_URL`, `ORDER_DB_USER`, `ORDER_DB_PASSWORD`, volume `order-db-data`, healthcheck on port 8086. Do not add the cart or the catalog to `depends_on`. The gateway also depends on `order-service`. Add `ORDER_DB_PASSWORD=change-me` to `.env.example`, and the variable to the `.env` of **each** computer.

- [ ] **Step 4: End-to-end** (Claude, when asked)**.**
  - `servicesAreRegisteredInEureka` also expects `ORDER-SERVICE`.
  - `OrderFlowE2ETest.customerChecksOut`: a customer with an empty cart gets 409; adds 2 units of a product at 4990; checks out, repeating with the same key while the answer is 503, for up to 120 seconds; the order is `PENDING` with a total of 9980; the same key gives the same order; the admin raises the price, and the order does not change; another customer gets 404.
  - Run `docker compose -f deploy/compose/compose.yaml up -d --build --wait`, then `./mvnw -pl e2e verify -Pe2e`. Expected: 15 healthy containers and 6 tests passing.

- [ ] **Step 5: See the failure for real.** Stop the cart with `docker compose -f deploy/compose/compose.yaml stop cart-service`. A checkout with a new key answers 503, a repeated old key still answers 202, and `GET /api/v1/orders` answers 200. Start it again with `start`.

- [ ] **Step 6: CI.** Add `order-service` / `services/order-service` to the `images` matrix.

- [ ] **Step 7: Docs** (Claude)**.** `docs/how-to-run.md`: an "Orders" section and the new end-to-end flow. `README.md`: order-service in the status line, and phase 3 done. The design: the `Idempotency-Key` header in section 5.1.

- [ ] **Step 8: Commit:** `feat(order): expose orders through the gateway and Compose`

**Review checkpoint:** ask Claude for the final review, then open the pull request.

## Memory on the 8 GB computer

Measured on the Linux computer on 2026-12-30, with the 13 containers of today and after two end-to-end runs:

| Settings | Total |
|---|---|
| Today (`MaxRAMPercentage=75`) | 2.86 GB |
| `MaxRAMPercentage=40` | 2.85 GB |
| The same, plus `-Xss512k`, a 64 MB code cache, `MALLOC_ARENA_MAX=2` and a 256 MB heap for Kafka | 2.73 GB |

**Lowering the heap does not solve it, so Task 5 of the 3b plan would not reach its target.** In auth-service only about 120 MB of the 360 MB are heap; about 170 MB are classes and compiled code, which that setting does not touch.

order-service and its database add about 0.4 GB, for a total of about 3.3 GB. Docker has 3.67 GB on the Windows computer, which leaves almost nothing for image builds. There:

- Checkout does not use inventory-service or user-service. After the start, `docker compose -f deploy/compose/compose.yaml stop inventory-service user-service` frees about 0.8 GB. Start them again before the end-to-end tests, which need every service.
- If a build stops or a container is killed, build with the stack stopped: `down`, then `build`, then `up -d --wait`.
- Run the complete stack and all the end-to-end tests on the Linux computer, or let CI do it.

Phase 4 adds two more services, so it needs a real solution before it starts.

**Done when:** a customer checks out through the gateway and reads a `PENDING` order with the prices of that moment, repeating the request does not create a second one, reading orders works with the cart stopped, and CI is green. That also completes phase 3. Next: the plan for phase 4, the checkout saga.
