# Catalog Service Implementation Plan (phase 2, part 1)

> **For agentic workers:** the owner implements this plan by hand and Claude reviews each task (spec section 11). Do not implement tasks unless the owner asks. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Admins create and edit categories and products; anyone can browse active products with pagination, through the gateway.

**Architecture:** A new servlet-based service in `services/catalog-service`, with its own PostgreSQL database, following the auth-service pattern. It only validates JWTs, using the public key that auth-service publishes; it never signs them. inventory-service gets its own plan after this one, because the two services share nothing.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Spring Cloud 2026.0.0, Spring Data JPA, Flyway, PostgreSQL 18, Testcontainers 2, JUnit 6, REST Assured 7.

**Spec:** `docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md` (sections 5.1, 5.2, 10, 11)

## Global Constraints

- Base package `com.arthuurdp.ecommerce.catalog`; package by feature (`category/`, `product/`) with `dto/` inside each; exceptions shared by both features live in `shared/exceptions/`.
- Port 8083. Public paths start with `/api/v1/...`; inside the service they are `/v1/...`.
- No Lombok. DTOs are records, entities are written by hand, and a `@Component` mapper converts entity to response, like `AccountMapper`.
- IDs are UUIDs. Money is a whole number of cents in `priceCents`.
- Errors are `ProblemDetail` (RFC 9457).
- Spring Boot and Spring Cloud versions live only in the root POM.
- The service never reads another service's database.
- Migrations that have been merged are never edited; add a new one.

## Decisions the spec left open

| Topic | Decision |
|---|---|
| Deactivate and reactivate | Categories: `PATCH /v1/categories/{id}/deactivate` and `/activate`; their `PUT` changes only the name. Products: the same, `PATCH /v1/products/{id}/deactivate` and `/activate`; their `PUT` changes every field except `active`. There is no `DELETE`: later phases will refer to products by ID. |
| Inactive products | Never returned by a `GET`. By ID they answer 404. |
| Inactive category | Hidden from `GET /categories`; by ID it answers 404. Rejected for new products. Products already in it stay on sale. |
| Category names | Unique, ignoring case. A duplicate answers 409. |
| Page size | Default 20, maximum 100. Page number from 0 to 1000. Order is fixed: name, then ID. |
| `GET /products?ids=` | Plain list, at most 100 IDs, active products only. An ID that is not found is left out. |
| Price | 1 to 99,999,999 cents (Stripe's limit for USD). |

## Review Focus

1. **Decimal price (`10.50`).** Jackson silently turns it into 10 cents by default. It must answer 400. Task 3.
2. **NUL character (`\u0000`) in a name or description.** PostgreSQL rejects it, which becomes a 500. It must answer 400. Tasks 2 and 3.
3. **`size=0`, `size=101` or `page=-1`.** It must answer 400, not a 500 or a huge query. Tasks 2 and 4.
4. **Expired token on a public `GET`.** Browsing must still work. Task 4.
5. **Two categories that differ only in case (`Books`, `BOOKS`).** The second must answer 409. Task 2.

## File Structure

```
services/catalog-service/
  pom.xml
  src/main/java/com/arthuurdp/ecommerce/catalog/
    CatalogServiceApplication.java
    security/SecurityConfig.java           public and protected filter chains
    shared/    BaseEntity (created_at, updated_at)
      exceptions/ ResourceNotFoundException, NameAlreadyExistsException, UnknownCategoryException
    category/  Category, CategoryRepository, CategoryService, CategoryController, CategoryMapper
      dto/        CreateAndUpdateCategoryRequest, CategoryResponse
    product/   Product, ProductRepository, ProductService, ProductController, ProductMapper
      dto/        CreateProductRequest, UpdateProductRequest, ProductResponse
    web/GlobalExceptionHandler.java
  src/main/resources/application.yaml
  src/main/resources/db/migration/  V1__create_categories.sql, V2__create_products.sql
  src/test/java/com/arthuurdp/ecommerce/catalog/
    TestcontainersConfiguration.java, TestCatalogServiceApplication.java
    ActuatorTest.java, SecurityTest.java
    support/   AbstractIntegrationTest, TestTokens
    category/  CategoryTest, CategoryApi
    product/   ProductTest, ProductBrowsingTest, ProductApi
```

---

### Task 1: Service skeleton and security

**Files:**
- Create: `services/catalog-service/` (generated), `application.yaml`, `security/SecurityConfig.java`, `support/AbstractIntegrationTest.java`, `support/TestTokens.java`, `ActuatorTest.java`, `SecurityTest.java`
- Modify: `pom.xml` (root)

**Interfaces:**
- Consumes: the auth-service `pom.xml`, `application.yaml`, `SecurityConfig` and `AbstractIntegrationTest` as models.
- Produces: `TestTokens.admin()` and `TestTokens.customer()`, both returning a full `Authorization` value (`"Bearer ..."`); `AbstractIntegrationTest`.

- [ ] **Step 1: Generate the project** at https://start.spring.io

Maven, Java 21, Jar, Spring Boot 4.2.0, group `com.arthuurdp.ecommerce`, artifact `catalog-service`, package `com.arthuurdp.ecommerce.catalog`. Dependencies: Spring Web, Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Spring Boot Actuator, Prometheus, Eureka Discovery Client, OAuth2 Resource Server, Testcontainers.

Copy only `pom.xml` and `src/` to `services/catalog-service/`. Delete `CatalogServiceApplicationTests.java` and `application.properties`.

- [ ] **Step 2: Attach it to the monorepo**

In the new `pom.xml`, use the same `<parent>` as auth-service and remove `groupId`, `version`, `<properties>` and `<dependencyManagement>`. The dependency list should end up equal to auth-service's. Add `<module>services/catalog-service</module>` to the root POM.

- [ ] **Step 3: Write `application.yaml`**

Copy the auth-service file, then:
- Name `catalog-service`, port 8083.
- Datasource `${CATALOG_DB_URL:jdbc:postgresql://localhost:5434/catalog}`, `${CATALOG_DB_USER:catalog}`, `${CATALOG_DB_PASSWORD:catalog}`.
- Remove the whole `auth:` block.
- Add, under `spring:`

```yaml
  jackson:
    deserialization:
      accept-float-as-int: false
  security:
    oauth2:
      resourceserver:
        jwt:
          jwk-set-uri: ${AUTH_JWKS_URI:http://localhost:8081/.well-known/jwks.json}
          authorities-claim-name: roles
          authority-prefix: ROLE_
```

The last two lines turn the token's `roles: ["ADMIN"]` into the authority `ROLE_ADMIN`, which is what `hasRole("ADMIN")` looks for.

- [ ] **Step 4: Write the test support**

Make `TestcontainersConfiguration` public. Create `AbstractIntegrationTest` from the auth-service one, without `@DynamicPropertySource` and without the database cleanup (there are no tables yet), importing both `TestcontainersConfiguration.class` and `TestTokens.class`. Create `TestTokens` exactly like this:

```java
@TestConfiguration(proxyBeanMethods = false)
public class TestTokens {
    private static final KeyPair KEY_PAIR = generate();

    @Bean
    JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withPublicKey((RSAPublicKey) KEY_PAIR.getPublic()).build();
    }

    public static String admin() {
        return bearer("ADMIN");
    }

    public static String customer() {
        return bearer("CUSTOMER");
    }

    private static String bearer(String role) {
        RSAKey key = new RSAKey.Builder((RSAPublicKey) KEY_PAIR.getPublic()).privateKey(KEY_PAIR.getPrivate()).build();
        JwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .claim("roles", List.of(role))
                .build();
        return "Bearer " + encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
```

This replaces only the key. The role mapping from Step 3 still runs, so the tests cover it. The `jwt()` helper from Spring Security Test would skip that mapping.

- [ ] **Step 5: Write the failing tests**

`ActuatorTest`: same two tests as auth-service. `SecurityTest`:

```java
@Test
void writesRequireAdmin() throws Exception {
    mvc.perform(post("/v1/anything")).andExpect(status().isUnauthorized());
    mvc.perform(post("/v1/anything").header(AUTHORIZATION, TestTokens.customer())).andExpect(status().isForbidden());
    mvc.perform(post("/v1/anything").header(AUTHORIZATION, TestTokens.admin())).andExpect(status().isNotFound());
}
```

401 means "I don't know who you are"; 403 means "I know, and you may not". The 404 proves that the admin got past security.

- [ ] **Step 6: Run and see them fail**

Run: `./mvnw -pl services/catalog-service verify`
Expected: both test classes fail. Without a `SecurityConfig`, Spring's defaults answer 403 to the anonymous request (CSRF protection), let the customer through (404), and close the readiness endpoint (401).

- [ ] **Step 7: Implement `SecurityConfig`** with two filter chains, as in auth-service

- Public chain, `@Order(1)`: `GET /v1/products/**`, `GET /v1/categories/**`, the same actuator paths as auth-service, and `/error`.
- Protected chain, `@Order(2)`: `anyRequest().hasRole("ADMIN")` and the JWT resource server.

- [ ] **Step 8: Run and see them pass**, then commit

```bash
git add pom.xml services/catalog-service
git commit -m "feat(catalog): scaffold catalog-service with role-based security"
```

**Review checkpoint:** ask Claude to review before Task 2.

---

### Task 2: Categories

**Files:**
- Create: `V1__create_categories.sql`, `shared/BaseEntity.java`, `shared/exceptions/`, everything in `category/`, `web/GlobalExceptionHandler.java`, `category/CategoryApi.java`, `category/CategoryTest.java`
- Modify: `support/AbstractIntegrationTest.java` (truncate `categories` before each test)

**Interfaces:**
- Consumes: `TestTokens`, `AbstractIntegrationTest`.
- Produces:
  - `BaseEntity`: `@MappedSuperclass` with `createdAt` (`@CreationTimestamp`) and `updatedAt` (`@UpdateTimestamp`), getters only.
  - `Category extends BaseEntity`: `getId()`, `getName()`, `isActive()`, constructor `Category(String name)` (starts active). The ID comes from `@UuidGenerator(style = VERSION_7)`.
  - `CategoryRepository extends JpaRepository<Category, UUID>`, with `Page<Category> findByActiveTrue(Pageable)` and `Optional<Category> findByIdAndActiveTrue(UUID)`.
  - `CategoryResponse(UUID id, String name, boolean active, Instant createdAt, Instant updatedAt)`.
  - `ResourceNotFoundException` (404, title `<Resource> not found`) and `NameAlreadyExistsException` (409, title `<Resource> name already exists`), both built with the resource name, so products can reuse them.
  - Test helper `CategoryApi(MockMvc)`, in the test package `category`: `create(String name)`, `createAndGetId(String name)`, `rename(String id, String name)`, `activate(String id)`, `deactivate(String id)`. All send the admin token. The class is `public`, so product tests can import it.

| Endpoint | Body | Answers |
|---|---|---|
| `GET /v1/categories?page=0&size=20` | | 200, `PagedModel<CategoryResponse>`, active only, ordered by name then ID |
| `GET /v1/categories/{id}` | | 200; 404 if unknown or inactive; 400 if the ID is malformed |
| `POST /v1/categories` | `CreateAndUpdateCategoryRequest(name)` | 201, 400, 409 |
| `PUT /v1/categories/{id}` | `CreateAndUpdateCategoryRequest(name)` | 200, 400, 404, 409 |
| `PATCH /v1/categories/{id}/activate` | | 200, 404 |
| `PATCH /v1/categories/{id}/deactivate` | | 200, 404 |

Both `GET`s are public; everything else needs the `ADMIN` role.

- [ ] **Step 1: Write `CategoryTest`** (failing). One test per line:

  - `adminCreatesCategory`: `"  Books  "` answers 201 with `$.name` `Books` (trimmed) and `$.active` `true`; it appears in an anonymous `GET`.
  - `duplicateNameIsRejectedIgnoringCase`: create `Books`, then `BOOKS` answers 409 with title `Category name already exists`.
  - `listIsOrderedAndHidesInactive`: create `Music`, `Books`, `Games`; deactivate `Games`; `$.content[*].name` equals `["Books", "Music"]` and `$.page.totalElements` is 2.
  - `listsActiveCategoriesInPages`: with 3 categories, `size=2` returns `Books`, `Games` with `$.page.size` 2, `number` 0, `totalElements` 3, `totalPages` 2; `page=1` returns `Music`.
  - `rejectsInvalidPaging`: `size=0`, `size=101`, `page=-1`, `page=1001` and `page=abc` answer 400.
  - `anyoneReadsActiveCategoryById`: anonymous `GET` by ID answers 200.
  - `inactiveOrUnknownCategoryByIdIs404`: both answer 404 with title `Category not found`; `GET /v1/categories/abc` answers 400.
  - `deactivateAndActivateCategory`: each answers 200 with the new `$.active`, and the list hides, then shows, the category.
  - `activatingOrDeactivatingUnknownCategoryIs404`.
  - `onlyAdminsManageCategories`: deactivating without a token answers 401, with a customer token 403.
  - `adminRenamesCategory`: 200 with the new name; `active` is unchanged.
  - `renameChangingOnlyTheCaseIsAllowed`: renaming `Books` to `BOOKS` answers 200. The category must not collide with itself.
  - `renameToExistingNameIsRejected`: renaming `Music` to `books` answers 409.
  - `renameUnknownCategoryIs404`.
  - `rejectsInvalidName`: blank, only spaces, 81 characters and `"a\\u0000b"` in the JSON answer 400, on create and on rename.

- [ ] **Step 2: Run** `./mvnw -pl services/catalog-service verify`. Expected: the new tests fail with 404 or 401.

- [ ] **Step 3: Write the migration.** Table `categories`: `id uuid` primary key, `name varchar(80)`, `active boolean`, `created_at timestamptz`, `updated_at timestamptz`, all `not null`. The case-insensitive rule is an index on an expression:

```sql
create unique index uq_categories_name on categories (lower(name));
```

- [ ] **Step 4: Implement the feature**

  - `name`: `@NotBlank @Size(max = 80) @Pattern(regexp = "\\P{Cntrl}*")`, trimmed in the compact constructor like `RegisterRequest`. The pattern refuses control characters, including NUL. Create and rename share one request, because both carry only the name.
  - Paging: `page` is `@Min(0) @Max(1000)` with default 0, `size` is `@Min(1) @Max(100)` with default 20, and the service builds `PageRequest.of(page, size, Sort.by("name", "id"))`. Return `new PagedModel<>(page)` (`org.springframework.data.web`): serializing `Page` directly is not a stable JSON format.
  - The service uses `saveAndFlush` and turns `DataIntegrityViolationException` into `NameAlreadyExistsException`, on create and on rename. Checking first with a `SELECT` is not enough: two simultaneous requests would both pass it, and on rename it finds the category itself.
  - `GlobalExceptionHandler` maps not found to 404 and name taken to 409, with the titles above.

- [ ] **Step 5: Run and see them pass**, then commit: `feat(catalog): add category management`

**Review checkpoint:** ask Claude to review before Task 3.

---

### Task 3: Create, edit and read a product

**Files:**
- Create: `V2__create_products.sql`, everything in `product/`, `shared/exceptions/UnknownCategoryException.java`, `product/ProductApi.java`, `product/ProductTest.java`
- Modify: `web/GlobalExceptionHandler.java`, `support/AbstractIntegrationTest.java`

**Interfaces:**
- Consumes: `BaseEntity`, `Category`, `CategoryRepository.findByIdAndActiveTrue`, `ResourceNotFoundException`, `CategoryApi`.
- Produces:
  - `Product extends BaseEntity`: `getId()`, `getName()`, `getDescription()`, `getPriceCents()`, `getCategory()`, `isActive()`, constructor `Product(Category category, String name, String description, long priceCents)` (starts active). The ID comes from `@UuidGenerator(style = VERSION_7)`, as in `Category`.
  - `ProductRepository extends JpaRepository<Product, UUID>`, with `Optional<Product> findById(UUID)` and `Optional<Product> findByIdAndActiveTrue(UUID)`, both annotated `@EntityGraph(attributePaths = "category")`; `findById` is an `@Override` of the inherited method.
  - `ProductService`, returning entities like `CategoryService`: `create(CreateProductRequest)`, `update(UUID, UpdateProductRequest)`, `activate(UUID)`, `deactivate(UUID)`, `getActiveById(UUID)`. `CategoryService` uses the same short names.
  - `ProductResponse(UUID id, String name, String description, long priceCents, UUID categoryId, String categoryName, boolean active, Instant createdAt, Instant updatedAt)`.
  - `UnknownCategoryException(UUID categoryId)`: 400, title `Unknown category`.
  - Test helper `ProductApi(MockMvc)`, in the test package `product` and independent of `CategoryApi`: `create(String categoryId, String name, long priceCents)` returns `ResultActions`, `createAndGetId(...)` with the same parameters returns the ID, and `update(String id, String categoryId, String name, long priceCents)` returns `ResultActions`; these use the description `"A description"`. `activate(String id)` and `deactivate(String id)` call the `PATCH` endpoints. `createFromJson(String json)` and `updateFromJson(String id, String json)` send any body, for the validation tests. All send the admin token.

| Endpoint | Body | Answers |
|---|---|---|
| `POST /v1/products` | `CreateProductRequest(categoryId, name, description, priceCents)` | 201 with `Location: /v1/products/{id}`, 400 |
| `PUT /v1/products/{id}` | `UpdateProductRequest`: the same fields | 200, 400, 404 |
| `GET /v1/products/{id}` | | 200; 404 if unknown or inactive; 400 if the ID is malformed |
| `PATCH /v1/products/{id}/activate` | | 200, 404 |
| `PATCH /v1/products/{id}/deactivate` | | 200, 404 |

The `GET` is public; everything else needs the `ADMIN` role.

- [ ] **Step 1: Write `ProductTest`** (failing). It builds a `CategoryApi` and a `ProductApi` from the same `MockMvc`. Every test starts with a category `Books` created through `CategoryApi`:

  - `adminCreatesProductAndAnyoneReadsIt`: 201 with a `Location` header; an anonymous `GET` by ID returns `priceCents` 4990, `categoryName` `Books` and `active` `true`.
  - `onlyAdminsManageProducts`: `POST`, `PUT` and `PATCH` without a token answer 401, with a customer token 403.
  - `rejectsInvalidPrice`: `0`, `-1`, `10.50`, `100000000` and a missing `priceCents` all answer 400.
  - `rejectsInvalidText`: blank name, 201-character name, 2001-character description, blank description, and `\\u0000` in the name or in the description answer 400. A description with a line break (`\\n`) answers 201.
  - `unknownOrInactiveCategoryIsRejected`: a random `categoryId` and a deactivated category both answer 400 with title `Unknown category`; a missing `categoryId` answers 400.
  - `adminUpdatesProduct`: change every field and move the product to an active category `Music`; the `GET` shows the new values and `categoryName` `Music`.
  - `editingKeepsInactiveCategory`: deactivate `Books`; a `PUT` that keeps the product in `Books` answers 200.
  - `movingProductToInactiveCategoryIsRejected`: with `Music` deactivated, a `PUT` that moves the product there answers 400 with title `Unknown category`.
  - `deactivatedProductIsHidden`: after `PATCH .../deactivate` (200, `active` `false`), the `GET` answers 404 with title `Product not found`; after `PATCH .../activate` (200, `active` `true`), the `GET` answers 200 again.
  - `inactiveProductCanStillBeEdited`: a `PUT` on a deactivated product answers 200 and leaves it inactive.
  - `activatingOrDeactivatingUnknownProductIs404`: title `Product not found`.
  - `unknownProductIs404`: a `GET` and a `PUT` with a random ID both answer 404 with title `Product not found`.
  - `malformedIdIs400`: `GET`, `PUT` and `PATCH .../deactivate` on `/v1/products/abc`.

- [ ] **Step 2: Run** `./mvnw -pl services/catalog-service verify`. Expected: the new tests fail with 404 or 401.

- [ ] **Step 3: Write the migration** `V2__create_products.sql`. Table `products`: `id uuid` primary key, `category_id uuid references categories (id)`, `name varchar(200)`, `description varchar(2000)`, `price_cents bigint check (price_cents > 0)`, `active boolean default true`, `created_at timestamptz default now()`, `updated_at timestamptz default now()`, all `not null`. Add an index:

```sql
create index ix_products_category_id on products (category_id);
```

  PostgreSQL does not index foreign keys on its own, and Task 4 filters by this column.

- [ ] **Step 4: Clean both tables between tests.** In `AbstractIntegrationTest`, change the statement to `truncate table products, categories`, after Step 3: before the migration exists, there is no `products` table. Keep it as one statement. PostgreSQL refuses to truncate `categories` alone once `products` points to it, even when `products` is empty, so two separate statements fail in either order.

- [ ] **Step 5: Implement the feature**

  - `priceCents` is `@NotNull @Positive @Max(99_999_999) Long`. A decimal such as `10.50` already answers 400, because Task 1 set `accept-float-as-int: false`.
  - `categoryId` is `@NotNull UUID`. `name` follows the category rule with a maximum of 200, trimmed in the compact constructor. `description` is `@NotBlank @Size(max = 2000) @Pattern(regexp = "[^\\x00]*")`: it refuses NUL but still allows line breaks, which `\\P{Cntrl}` would refuse.
  - `Product.category` is `@ManyToOne(fetch = FetchType.LAZY, optional = false)` with `@JoinColumn(name = "category_id")`.
  - On create, load the category with `findByIdAndActiveTrue`; if it is missing, throw `UnknownCategoryException`. A random ID and an inactive category give the same answer.
  - On update, activate and deactivate, find the product with `findById`, not `findByIdAndActiveTrue`: an inactive product must still be editable, or it could never be reactivated. If `categoryId` is the product's current category, keep it even if it is inactive; only a different category is loaded with `findByIdAndActiveTrue`.
  - Product names are not unique, so there is no `try`/`catch` around the save, unlike categories.
  - The controller maps the entity, as with categories, after the transaction has ended (`open-in-view: false`). `ProductMapper` reads `product.getCategory().getName()`, so the category must already be loaded: that is why both repository methods carry the `@EntityGraph`. Without it you get the same `LazyInitializationException` as in auth-service. On create, the category is the entity you loaded, so it is already there.
  - Put `@Transactional` on `update`, `activate` and `deactivate`. Without it, the product found by `findById` is detached when that call returns, `save` runs `merge`, and `merge` returns a new copy whose category was never loaded: the mapper then throws `LazyInitializationException` despite the `@EntityGraph`.
  - `GlobalExceptionHandler` maps `UnknownCategoryException` to 400 with title `Unknown category`. Missing products reuse `ResourceNotFoundException("Product", "id", id)`.

- [ ] **Step 6: Run and see them pass**, then commit: `feat(catalog): add product management`

**Review checkpoint:** ask Claude to review before Task 4.

---

### Task 4: Browse products

**Files:**
- Create: `product/ProductBrowsingTest.java`
- Modify: `ProductRepository`, `ProductService`, `ProductController`

**Interfaces:**
- Consumes: `CategoryApi.createAndGetId`, `CategoryApi.deactivate`, `ProductApi.createAndGetId`, `ProductApi.deactivate`, `ProductMapper`.
- Produces:
  - `ProductRepository`: `Page<Product> findByActiveTrue(Pageable)`, `Page<Product> findByCategoryIdAndActiveTrue(UUID, Pageable)` and `List<Product> findByIdInAndActiveTrue(Collection<UUID>)`, all with `@EntityGraph(attributePaths = "category")`.
  - `ProductService`: `getAllActive(UUID categoryId, PageRequest)`, where a null `categoryId` means every category, and `getActiveByIds(List<UUID>)`.
  - The two listing endpoints. order-service will use the second one in phase 3.

| Endpoint | Answer |
|---|---|
| `GET /v1/products?categoryId=&page=0&size=20` | `PagedModel<ProductResponse>`: `content` plus `page.size`, `page.number`, `page.totalElements`, `page.totalPages` |
| `GET /v1/products?ids=a,b,c` | `List<ProductResponse>` |

- [ ] **Step 1: Write `ProductBrowsingTest`** (failing):

  - `listsActiveProductsInPages`: with 3 active products and 1 inactive, `size=2` returns 2 items, `$.page.totalElements` 3 and `$.page.totalPages` 2; `page=1` returns the third. Assert the names in order.
  - `filtersByCategory`: only products of that category. An unknown category returns an empty `content` with 200; `categoryId=abc` answers 400.
  - `productsInInactiveCategoryStayListed`: after the category is deactivated, its products still appear, with and without the filter.
  - `rejectsInvalidPaging`: `size=0`, `size=101`, `page=-1`, `page=1001` and `page=abc` answer 400.
  - `findsProductsByIds`: two active, one inactive and one random ID return exactly the two active ones.
  - `rejectsMoreThan100Ids`: 100 IDs answer 200, 101 IDs answer 400.
  - `rejectsMalformedIds`: `ids=abc` answers 400.
  - `browsingIgnoresInvalidToken`: `Authorization: Bearer garbage` answers 200.

- [ ] **Step 2: Run and see them fail.**

- [ ] **Step 3: Implement the endpoints**

  - Use two methods on the same path: `@GetMapping(params = "ids")` and `@GetMapping(params = "!ids")`.
  - Take `page` (`@Min(0) @Max(1000)`, default 0) and `size` (`@Min(1) @Max(100)`, default 20) as `@RequestParam`, and build `PageRequest.of(page, size, Sort.by("name", "id"))`. Do not accept a `Pageable` parameter: it lets the client sort by any field. Sorting by name alone is not stable when two names are equal, and an item could show up on two pages.
  - Return `new PagedModel<>(page)` (`org.springframework.data.web`). Serializing `Page` directly is not a stable JSON format.
  - Put `@EntityGraph(attributePaths = "category")` on the list queries. Without it, a page of 20 products can run one extra query per category (the N+1 problem).

- [ ] **Step 4: Check the number of queries.** Run one test with `-Dspring.jpa.show-sql=true` and confirm that a page runs at most two `select`s: the page and the count.

- [ ] **Step 5: Run and see them pass**, then commit: `feat(catalog): add paginated product browsing`

**Review checkpoint:** ask Claude to review before Task 5.

---

### Task 5: Gateway, Compose, CI and end-to-end test

**Files:**
- Modify: `platform/api-gateway` (`application.yaml`, `SecurityConfig.java`, `GatewaySecurityTest.java`), `deploy/compose/compose.yaml`, `deploy/compose/.env.example`, `.github/workflows/ci.yml`, `docs/how-to-run.md`, `README.md`
- Create: `e2e/src/test/java/com/arthuurdp/ecommerce/e2e/CatalogFlowE2ETest.java`

**Interfaces:**
- Consumes: the service from Tasks 1 to 4 and the existing Compose stack.
- Produces: `/api/v1/products/**` and `/api/v1/categories/**` on the gateway.

- [ ] **Step 1: Write the failing gateway tests**

  - `browsingIsPublic`: `GET /api/v1/products` and `GET /api/v1/categories` without a token answer 503. In this test there is no Eureka, so 503 means "passed security, found no instance".
  - `catalogWritesRequireToken`: `POST /api/v1/products` without a token answers 401.

- [ ] **Step 2: Implement in the gateway.** Route `catalog-service`: `lb://catalog-service`, predicate `Path=/api/v1/products/**,/api/v1/categories/**`, filter `StripPrefix=1`. Add both paths to the public chain for `GET` only. Run `./mvnw -pl platform/api-gateway verify`. Expected: all pass.

- [ ] **Step 3: Extend Compose**

  - `catalog-db`: copy `auth-db`, with database and user `catalog`, variable `CATALOG_DB_PASSWORD` and volume `catalog-db-data`.
  - `catalog-service`: copy `auth-service` (including `mem_limit: 384m`) without the keys volume and the admin and JWT variables; add `AUTH_JWKS_URI: http://auth-service:8081/.well-known/jwks.json`; healthcheck on port 8083. It depends on `catalog-db` and `discovery-server`, but not on `auth-service`: the key is fetched on the first token, so one service does not need the other to start.
  - `api-gateway` also depends on `catalog-service` being healthy.
  - Add `CATALOG_DB_PASSWORD=change-me` to `.env.example` **and to your own `.env`**. Without it, Compose refuses to start.

- [ ] **Step 4: Write `CatalogFlowE2ETest`**

Read `ADMIN_EMAIL` and `ADMIN_PASSWORD` from `../deploy/compose/.env` with `java.util.Properties`, so it works in CI and on your machine. Use random names, because the database keeps data between runs.

First, in a `@BeforeAll`, wait up to 120 seconds until the gateway routes to both services, as `AuthFlowE2ETest` does: an empty login (`POST /api/v1/auth/login` with `{}`) must answer 400, and `GET /api/v1/categories` must answer 200. Before Eureka has propagated, both answer 503. JUnit does not guarantee which test class runs first, so this class cannot rely on the wait in `AuthFlowE2ETest`. Move the waiting loop into a small shared helper in the `e2e` module instead of copying it.

Flow, all through the gateway:
1. Log in as admin; create a category and a product (201 each).
2. Without a token, find the product by ID, and in `GET /api/v1/products?categoryId=...` (200).
3. Register and log in as a customer; creating a product answers 403.

- [ ] **Step 5: Run the real stack**

```bash
docker compose -f deploy/compose/compose.yaml up -d --build --wait
./mvnw -pl e2e verify -Pe2e
```

Expected: 6 healthy containers, and 3 end-to-end tests passing.

- [ ] **Step 6: Finish CI and docs.** Add `catalog-service` / `services/catalog-service` to the `images` matrix in `ci.yml`. Add the catalog examples to `docs/how-to-run.md` and update the status line in `README.md`.

- [ ] **Step 7: Run `./mvnw verify`**, then commit: `feat(catalog): expose catalog through the gateway and Compose`

**Review checkpoint:** ask Claude for the final review, then open the pull request.

**Done when:** an admin creates products, anyone browses them with pagination through the gateway, and CI is green. Next: the inventory-service plan, with the concurrency test.
