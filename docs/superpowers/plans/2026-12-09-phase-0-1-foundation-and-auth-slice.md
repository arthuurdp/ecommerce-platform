# Phase 0–1: Foundation and Auth Reference Slice Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A monorepo where `docker compose up` starts Eureka, the API gateway and the Auth Service with its own Postgres, so a client can register, log in, refresh tokens and call a protected endpoint through the gateway, all built and tested in GitHub Actions.

**Architecture:** Maven multi-module repository. The root POM inherits `spring-boot-starter-parent` and imports the Spring Cloud BOM; each app is generated with Spring Initializr and re-parented to the root. Auth Service signs RS256 JWTs with a key pair loaded from PEM files and publishes the public key as a JWK Set; the gateway and Auth Service validate tokens as OAuth2 resource servers. One shared Dockerfile builds every app.

**Tech Stack:** Java 21, Spring Boot 4.2.0, Spring Cloud 2026.0.0 (Gateway Server WebFlux, Netflix Eureka), Spring Security OAuth2 Resource Server (Nimbus JOSE), Spring Data JPA, PostgreSQL 18, Flyway, Testcontainers 2, REST Assured, Docker Compose, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-12-09-ecommerce-platform-design.md` (sections 3, 5.1 auth-service / api-gateway / discovery-server, 5.2, 5.3, 8.1, 8.2, 8.4, 9, 10, phases 0 and 1 of section 11).

**Branches:** the design and this plan are committed on `docs/platform-design` (Task 1, Step 2). Implementation happens on `feat/phase-0-1-foundation`, created from `docs/platform-design` so the docs travel with the first pull request.

## Global Constraints

- Group ID `com.arthuurdp.ecommerce`; base package `com.arthuurdp.ecommerce.<app>` (`discovery`, `gateway`, `auth`, `e2e`).
- Java 21. Spring Boot `4.2.0` and `spring-cloud.version` `2026.0.0` appear only in the root `pom.xml`.
- Initializr settings for every app: Maven, Java, Jar, Spring Boot 4.2.0, Java 21. Delete the per-module `mvnw`, `mvnw.cmd`, `.mvn/`, `HELP.md`, `.gitignore`, `.gitattributes` after unzipping; the root has them.
- Ports: gateway `8080`, auth-service `8081`, discovery-server `8761`.
- No Lombok. Records for request/response DTOs.
- IDs are `UUID`. Errors are RFC 9457 `ProblemDetail`.
- `spring.threads.virtual.enabled: true`, `spring.jpa.open-in-view: false`, `spring.jpa.hibernate.ddl-auto: validate` in servlet apps.
- Actuator exposure: `health,info,prometheus`; health probes enabled.
- Structured JSON logs (`logging.structured.format.console: ecs`) are switched on by Compose through the environment, not in `application.yaml`, so local IDE logs stay readable.
- Access token: RS256, 15-minute lifetime, claims `iss`, `sub` (account UUID), `email`, `roles` (list), header `kid`. Refresh token: 32 random bytes, Base64URL, stored as SHA-256 hex, 7-day lifetime, rotated on every use.
- No secrets in git: keys live in `secrets/` (git-ignored), passwords in `deploy/compose/.env` (git-ignored); only `.env.example` is committed.
- Postgres image `postgres:18-alpine`. Note: Postgres 18 images keep data under `/var/lib/postgresql`, so volumes mount there, not at `/var/lib/postgresql/data`.
- Spring Boot 4 notes: test annotations moved into per-technology modules (for example `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`); Jackson 3 lives in `tools.jackson`; Testcontainers 2 uses `org.testcontainers.postgresql.PostgreSQLContainer`. Copy imports from the Initializr-generated test classes when in doubt.

## Review Focus

1. **Email case and whitespace:** ` Alice@Example.com ` and `alice@example.com` are the same account: registering the second returns 409, and logging in works with either. Test in Task 5.
2. **Passwords longer than 72 bytes:** BCrypt only hashes the first 72 bytes and Spring Security's encoder throws for longer input, which would surface as a 500. A 40-character password of `é` (80 bytes) must return 400. Test in Task 5.
3. **Stolen refresh token replay:** reusing an already-rotated refresh token revokes the whole token family, so the attacker's and the victim's newer tokens both stop working. Test in Task 7.
4. **Bad tokens never cause 500:** tampered signature, expired token, token signed by another key and garbage `Authorization` headers all return 401 at the gateway and at Auth Service. Tests in Tasks 7 and 9.
5. **Missing key files:** starting Auth Service without the PEM files fails fast with a message naming the missing path, not a `NullPointerException` deep in Nimbus. Test in Task 6.

---

### Task 1: Repository foundation (phase 0)

**Files:**
- Create: `pom.xml`, `README.md`, `.editorconfig`, `.github/workflows/ci.yml`
- Create (from the first Initializr zip): `mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`
- Existing: `.gitignore`, `.gitattributes`

**Interfaces:**
- Produces: root POM `com.arthuurdp.ecommerce:ecommerce-platform:0.0.1-SNAPSHOT`, packaging `pom`, which every module uses as `<parent>` with `<relativePath>../../pom.xml</relativePath>` (or `../pom.xml` for `e2e`). The CI job name `build` that later jobs depend on.

- [ ] **Step 1: Initial commit on `main`** (skip if the owner already made it)

```bash
git add .gitignore .gitattributes
git commit -m "chore: initial repository setup"
```

- [ ] **Step 2: Commit the docs on their own branch, then branch for the work**

```bash
git switch -c docs/platform-design
git add docs
git commit -m "docs: add platform design and phase 0-1 plan"
git switch -c feat/phase-0-1-foundation
```

- [ ] **Step 3: Write the root `pom.xml`**

Parent `org.springframework.boot:spring-boot-starter-parent:4.2.0` (empty `relativePath`); properties `java.version=21`, `spring-cloud.version=2026.0.0`; `dependencyManagement` importing `org.springframework.cloud:spring-cloud-dependencies:${spring-cloud.version}` (type `pom`, scope `import`); an empty `<modules>` section that later tasks fill.

- [ ] **Step 4: Add the Maven wrapper**

Download the discovery-server zip with the `curl` command from Task 2, Step 1 into a new empty temporary folder, and copy its `mvnw`, `mvnw.cmd` and `.mvn/` to the repository root. Task 2 unzips the same archive. On Windows, mark `mvnw` executable in git: `git update-index --chmod=+x mvnw` after adding it.

- [ ] **Step 5: Verify the empty reactor builds**

Run: `./mvnw -B verify`
Expected: `BUILD SUCCESS` for `ecommerce-platform`.

- [ ] **Step 6: Write `.github/workflows/ci.yml`**

Trigger on `push` to `main` and on `pull_request`. Job `build` on `ubuntu-latest`: `actions/checkout@v4`, `actions/setup-java@v4` (distribution `temurin`, java-version `21`, cache `maven`), then `./mvnw -B verify`. Per-service path filtering is added in phase 2, when there are enough modules for it to save time.

- [ ] **Step 7: Write `README.md` and `.editorconfig`**

README: one-paragraph project description, a "Status: phase 1" line, a link to the design document, and a "Run locally" section filled in Task 10. `.editorconfig`: UTF-8, LF, 4-space indent for Java/XML, 2 spaces for YAML.

- [ ] **Step 8: Commit**

```bash
git add pom.xml mvnw mvnw.cmd .mvn README.md .editorconfig .github
git commit -m "build: add root Maven aggregator, wrapper and CI workflow"
```

---

### Task 2: discovery-server

**Files:**
- Create (Initializr): `platform/discovery-server/` (`pom.xml`, `src/main/java/com/arthuurdp/ecommerce/discovery/DiscoveryServerApplication.java`, `src/main/resources/application.yaml`, test class)
- Modify: `pom.xml` (add module `platform/discovery-server`)

**Interfaces:**
- Produces: Eureka at `http://discovery-server:8761/eureka` (Compose DNS), dashboard on host port 8761.

- [ ] **Step 1: Generate the project**

```bash
mkdir -p platform && curl -s "https://start.spring.io/starter.zip?type=maven-project&language=java&bootVersion=4.2.0.RELEASE&javaVersion=21&packaging=jar&groupId=com.arthuurdp.ecommerce&artifactId=discovery-server&name=discovery-server&packageName=com.arthuurdp.ecommerce.discovery&dependencies=cloud-eureka-server,actuator,prometheus" -o discovery-server.zip && unzip -q discovery-server.zip -d platform/discovery-server && rm discovery-server.zip
```

Same result as start.spring.io with those settings. Remove the per-module wrapper and metadata files listed in Global Constraints.

- [ ] **Step 2: Re-parent the module**

In `platform/discovery-server/pom.xml`: parent becomes the root POM, delete `<groupId>`, the `<properties>` block and the `<dependencyManagement>` block. Add `<module>platform/discovery-server</module>` to the root POM.

- [ ] **Step 3: Write the failing test** in `DiscoveryServerApplicationTests`

```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DiscoveryServerApplicationTests {
    @LocalServerPort int port;

    @Test
    void healthIsUpAndRegistryIsServed() {
        RestClient client = RestClient.create("http://localhost:" + port);
        assertThat(client.get().uri("/actuator/health").retrieve().body(String.class)).contains("\"UP\"");
        assertThat(client.get().uri("/eureka/apps").accept(MediaType.APPLICATION_JSON)
                .retrieve().toBodilessEntity().getStatusCode().value()).isEqualTo(200);
    }
}
```

- [ ] **Step 4: Run it to see it fail**

Run: `./mvnw -B -pl platform/discovery-server verify`
Expected: FAIL (`/eureka/apps` 404, since `@EnableEurekaServer` is missing).

- [ ] **Step 5: Implement**

Add `@EnableEurekaServer` to `DiscoveryServerApplication`. `application.yaml`: `spring.application.name: discovery-server`, `server.port: 8761`, `eureka.client.register-with-eureka: false`, `eureka.client.fetch-registry: false`, actuator exposure and probes per Global Constraints.

- [ ] **Step 6: Run the test to see it pass**

Run: `./mvnw -B -pl platform/discovery-server verify`
Expected: `BUILD SUCCESS`.

- [ ] **Step 7: Commit**

```bash
git add pom.xml platform/discovery-server
git commit -m "feat(discovery): add Eureka discovery server"
```

---

### Task 3: Shared Dockerfile and Compose skeleton

**Files:**
- Create: `docker/spring-app.Dockerfile`, `.dockerignore`, `deploy/compose/compose.yaml`, `deploy/compose/.env.example`

**Interfaces:**
- Produces: a Dockerfile taking build arg `MODULE` (a path such as `platform/discovery-server`) with the repository root as build context. Every app image runs as a non-root user, listens on its `server.port`, and has `curl` for health checks. Compose service names equal `spring.application.name`.

- [ ] **Step 1: Write `docker/spring-app.Dockerfile`**

Stage `build` (`eclipse-temurin:21-jdk`): copy the root `pom.xml`, `mvnw`, `.mvn` and all module sources; run `./mvnw -B -pl ${MODULE} -am package -DskipTests` with a BuildKit cache mount on `/root/.m2`; extract layers with `java -Djarmode=tools -jar ${MODULE}/target/*.jar extract --layers --launcher --destination /extracted`.
Stage `runtime` (`eclipse-temurin:21-jre`): install `curl` (`apt-get install -y --no-install-recommends curl`); create system user `spring`; copy the layers `dependencies`, `spring-boot-loader`, `snapshot-dependencies` and `application` in that order (so code-only changes reuse cached layers); `ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"`; `USER spring`; `ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]`.

`.dockerignore`: `**/target`, `.git`, `.idea`, `secrets`, `deploy/compose/.env`.

- [ ] **Step 2: Write `deploy/compose/compose.yaml` with `discovery-server` only**

Build context `../..`, dockerfile `docker/spring-app.Dockerfile`, arg `MODULE: platform/discovery-server`; ports `8761:8761`; `mem_limit: 384m`; environment `LOGGING_STRUCTURED_FORMAT_CONSOLE: ecs`; healthcheck `curl -fs http://localhost:8761/actuator/health/readiness` (interval 10s, retries 12, start_period 30s).

- [ ] **Step 3: Verify**

Run: `docker compose -f deploy/compose/compose.yaml up -d --build --wait`
Expected: `discovery-server` reports `Healthy`; `http://localhost:8761` shows the Eureka dashboard; `docker compose ... exec discovery-server whoami` prints `spring`.

- [ ] **Step 4: Commit**

```bash
git add docker .dockerignore deploy/compose
git commit -m "build: add shared Spring Dockerfile and Compose skeleton"
```

---

### Task 4: auth-service skeleton, schema and test base

**Files:**
- Create (Initializr): `services/auth-service/` with package `com.arthuurdp.ecommerce.auth`
- Create: `services/auth-service/src/main/resources/db/migration/V1__create_accounts_and_refresh_tokens.sql`
- Create: `services/auth-service/src/test/java/com/arthuurdp/ecommerce/auth/support/AbstractIntegrationTest.java`, `support/TestKeys.java`
- Create: `scripts/generate-dev-keys.sh`
- Modify: `pom.xml` (module `services/auth-service`)

**Interfaces:**
- Produces: tables `accounts(id uuid pk, email varchar(320) unique not null, password_hash varchar(100) not null, role varchar(20) not null, created_at timestamptz not null)` and `refresh_tokens(id uuid pk, account_id uuid not null references accounts, family_id uuid not null, token_hash char(64) unique not null, expires_at timestamptz not null, revoked_at timestamptz, replaced_by uuid, created_at timestamptz not null)` with an index on `refresh_tokens(family_id)`.
- Produces: `AbstractIntegrationTest`: a `@SpringBootTest` base class with `@AutoConfigureMockMvc`, which imports the Initializr `TestcontainersConfiguration` (`postgres:18-alpine` with `@ServiceConnection`), disables Eureka (`eureka.client.enabled=false`) and registers `auth.jwt.private-key-path` / `auth.jwt.public-key-path` through `@DynamicPropertySource` pointing at `TestKeys`.
- Produces: `TestKeys.privateKeyPath()` / `publicKeyPath()`, which generate one RSA-2048 pair per JVM into `target/test-keys/` as PKCS#8 (`-----BEGIN PRIVATE KEY-----`) and X.509 (`-----BEGIN PUBLIC KEY-----`) PEM files. Also `TestKeys.otherKeyPair()`, a second unrelated pair for "wrong key" tests.
- Produces: `scripts/generate-dev-keys.sh`, which writes `secrets/jwt-private.pem` and `secrets/jwt-public.pem` with `openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048` and `openssl pkey -pubout`, refusing to overwrite existing files. It runs in Git Bash on Windows.

- [ ] **Step 1: Generate the project**

Initializr dependencies: `web,data-jpa,postgresql,flyway,validation,actuator,prometheus,cloud-eureka,oauth2-resource-server,testcontainers`, artifact `auth-service`, package `com.arthuurdp.ecommerce.auth`, unzipped into `services/auth-service`. Re-parent as in Task 2, Step 2.

- [ ] **Step 2: Write the failing test** `MigrationTest extends AbstractIntegrationTest`

```java
@Autowired JdbcTemplate jdbc;

@Test
void flywayCreatesAuthTables() {
    List<String> tables = jdbc.queryForList(
        "select table_name from information_schema.tables where table_schema = 'public'", String.class);
    assertThat(tables).contains("accounts", "refresh_tokens", "flyway_schema_history");
}
```

- [ ] **Step 3: Run it to see it fail**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: FAIL (tables missing).

- [ ] **Step 4: Implement** the migration (schema above) and `application.yaml`

Values: `spring.application.name: auth-service`, `server.port: 8081`, datasource `${AUTH_DB_URL:jdbc:postgresql://localhost:5433/auth}` with `${AUTH_DB_USER:auth}` / `${AUTH_DB_PASSWORD:auth}`, the servlet settings from Global Constraints, `eureka.client.service-url.defaultZone: ${EUREKA_URL:http://localhost:8761/eureka}`, `eureka.instance.prefer-ip-address: true`, and the `auth.jwt.*` block from Task 6 with paths `${AUTH_JWT_PRIVATE_KEY_PATH:../../secrets/jwt-private.pem}` and `${AUTH_JWT_PUBLIC_KEY_PATH:../../secrets/jwt-public.pem}`.

- [ ] **Step 5: Run the test to see it pass**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: `BUILD SUCCESS`.

- [ ] **Step 6: Commit**

```bash
git add pom.xml services/auth-service scripts/generate-dev-keys.sh
git commit -m "feat(auth): scaffold auth-service with schema and Testcontainers base"
```

---

### Task 5: Registration

**Files:**
- Create in `com.arthuurdp.ecommerce.auth`:
  - `account/Account.java`, `account/Role.java`, `account/AccountRepository.java`
  - `account/RegistrationService.java`, `account/AccountController.java`
  - `account/RegisterRequest.java`, `account/AccountResponse.java`, `account/EmailAlreadyRegisteredException.java`
  - `security/SecurityConfig.java`, `security/PasswordBytes.java` (validation annotation and validator)
  - `web/ProblemHandlers.java`
- Test: `account/RegistrationTest.java`, `ActuatorTest.java`

**Interfaces:**
- Produces: `enum Role { CUSTOMER, ADMIN }`.
- Produces: `Account` entity: `UUID id` (assigned in the constructor), `String email`, `String passwordHash`, `Role role`, `Instant createdAt`.
- Produces: `AccountRepository extends JpaRepository<Account, UUID>` with `Optional<Account> findByEmail(String normalizedEmail)` and `boolean existsByEmail(String normalizedEmail)`.
- Produces: `static String RegistrationService.normalizeEmail(String raw)` (trim + `toLowerCase(Locale.ROOT)`), `Account register(String email, String rawPassword, Role role)`.
- Produces: `record RegisterRequest(@NotBlank @Email String email, @NotBlank @PasswordBytes String password)`. `@PasswordBytes` accepts 8–72 characters whose UTF-8 encoding is at most 72 bytes.
- Produces: `record AccountResponse(UUID id, String email, Role role)`.
- Produces: `SecurityConfig` beans `SecurityFilterChain` and `PasswordEncoder` (`BCryptPasswordEncoder`, strength 10). Stateless sessions, CSRF disabled. JWT validation (`oauth2ResourceServer(jwt)`) is added in Task 7, once Task 6 provides the `JwtDecoder` bean. Public: `POST /auth/register`, `POST /auth/login`, `POST /auth/refresh`, `POST /auth/logout`, `GET /.well-known/jwks.json`, `/actuator/health/**`, `/actuator/info`, `/actuator/prometheus`, `/error`. Everything else requires authentication.

- [ ] **Step 1: Write the failing tests** in `RegistrationTest extends AbstractIntegrationTest`

```java
@Test void registersCustomerAndNeverReturnsPassword()
// POST /auth/register {"email":"alice@example.com","password":"correct-horse-1"}
// -> 201, $.id is a UUID, $.email == "alice@example.com", $.role == "CUSTOMER", $.password does not exist
// -> repository row: passwordHash != "correct-horse-1" and passwordEncoder.matches("correct-horse-1", hash)

@Test void emailIsNormalizedAndDuplicatesRejected()
// register " Alice@Example.com " -> 201 with $.email == "alice@example.com"
// register "alice@example.com" -> 409, content type application/problem+json, $.title == "Email already registered"

@Test void rejectsInvalidInput()
// email "not-an-email" -> 400; password "short" -> 400; password "a".repeat(73) -> 400

@Test void rejectsPasswordLongerThan72Bytes()
// password "é".repeat(40) (40 chars, 80 bytes) -> 400, not 500

// ActuatorTest extends AbstractIntegrationTest
@Test void readinessIsPublicAndUp()        // GET /actuator/health/readiness, no token -> 200, body contains "UP"
@Test void prometheusIsPublic()            // GET /actuator/prometheus, no token -> 200, contains "jvm_memory_used_bytes"
```

- [ ] **Step 2: Run them to see them fail**

Run: `./mvnw -B -pl services/auth-service verify -Dtest=RegistrationTest`
Expected: FAIL (404 on `/auth/register`).

- [ ] **Step 3: Implement** the files above

`AccountController`: `POST /auth/register` returns `201` with a `Location: /auth/accounts/{id}` header and an `AccountResponse`. `ProblemHandlers` (`@RestControllerAdvice`) maps `EmailAlreadyRegisteredException` to a 409 `ProblemDetail` titled "Email already registered". Turn on `spring.mvc.problemdetails.enabled: true` so validation errors become 400 problem responses. Check for duplicates with `existsByEmail`, and also translate a `DataIntegrityViolationException` on the unique index to 409, so two simultaneous registrations can't produce a 500.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: `BUILD SUCCESS`, including `ActuatorTest`.

- [ ] **Step 5: Commit**

```bash
git add services/auth-service
git commit -m "feat(auth): add customer registration with BCrypt and problem details"
```

---

### Task 6: Signing keys, access tokens and JWKS

**Files:**
- Create in `com.arthuurdp.ecommerce.auth.token`: `JwtProperties.java`, `RsaKeyLoader.java`, `JwtConfig.java`, `AccessTokenService.java`, `JwksController.java`
- Test: `token/RsaKeyLoaderTest.java`, `token/AccessTokenServiceTest.java`, `token/JwksEndpointTest.java`

**Interfaces:**
- Produces: `@ConfigurationProperties("auth.jwt") record JwtProperties(Path privateKeyPath, Path publicKeyPath, String keyId, String issuer, Duration accessTokenTtl, Duration refreshTokenTtl)`. Defaults in `application.yaml`: `key-id: dev-1`, `issuer: http://auth-service`, `access-token-ttl: 15m`, `refresh-token-ttl: 7d`.
- Produces: `RsaKeyLoader.loadPrivate(Path) -> RSAPrivateKey`, `RsaKeyLoader.loadPublic(Path) -> RSAPublicKey`. These strip the PEM armour and decode with `KeyFactory.getInstance("RSA")` (`PKCS8EncodedKeySpec` / `X509EncodedKeySpec`). A missing or unreadable file throws `IllegalStateException` whose message contains the absolute path and the hint `run scripts/generate-dev-keys.sh`.
- Produces: `JwtConfig` beans `RSAKey rsaKey` (with `keyID` = `keyId`), `JwtEncoder` (`NimbusJwtEncoder` over an `ImmutableJWKSet`) and `JwtDecoder` (`NimbusJwtDecoder.withPublicKey(publicKey)`, with default validators including expiry). Auth Service validates its own tokens without calling itself over HTTP.
- Produces: `AccessTokenService.issue(Account account) -> IssuedToken`, where `record IssuedToken(String value, Instant expiresAt)`. Claims as in Global Constraints; header `kid` = `keyId`, algorithm `RS256`.
- Produces: `GET /.well-known/jwks.json` returning `{"keys":[{...public RSA JWK, kid "dev-1", "use":"sig", "alg":"RS256"}]}`, with no private parameters (`d`, `p`, `q`, ...).

- [ ] **Step 1: Write the failing tests**

```java
// RsaKeyLoaderTest (plain unit test)
@Test void loadsPemKeyPairWrittenByTestKeys()          // keys load; public modulus matches private's
@Test void missingFileFailsWithPathInMessage()          // loadPrivate(Path.of("nope/missing.pem"))
    // -> IllegalStateException, message contains "missing.pem" and "generate-dev-keys.sh"

// AccessTokenServiceTest (unit, builds JwtConfig beans by hand from TestKeys)
@Test void accessTokenCarriesRequiredClaims()
    // decode(issue(account).value()): sub == account.id, email, roles == ["CUSTOMER"],
    // iss == "http://auth-service", header kid == "dev-1", alg RS256
@Test void accessTokenLivesFifteenMinutes()             // exp - iat == 900 seconds

// JwksEndpointTest extends AbstractIntegrationTest
@Test void publishesPublicKeyOnly()
    // GET /.well-known/jwks.json -> 200, $.keys[0].kid == "dev-1", $.keys[0].kty == "RSA",
    // $.keys[0].d does not exist
```

- [ ] **Step 2: Run them to see them fail**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: FAIL (classes missing).

- [ ] **Step 3: Implement** the files above; enable the properties with `@EnableConfigurationProperties(JwtProperties.class)` on `JwtConfig`.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```bash
git add services/auth-service
git commit -m "feat(auth): sign RS256 access tokens and publish JWKS"
```

---

### Task 7: Login, refresh rotation, logout and `/auth/me`

**Files:**
- Create in `com.arthuurdp.ecommerce.auth`:
  - `token/RefreshToken.java`, `token/RefreshTokenRepository.java`, `token/RefreshTokenService.java`
  - `session/SessionController.java`, `session/SessionService.java`
  - `session/LoginRequest.java`, `session/RefreshRequest.java`, `session/TokenResponse.java`
  - `session/InvalidCredentialsException.java`, `session/InvalidRefreshTokenException.java`
- Modify: `account/AccountController.java` (add `/auth/me`), `web/ProblemHandlers.java`, `security/SecurityConfig.java` (add `.oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults()))`, which uses Task 6's `JwtDecoder` bean)
- Test: `session/LoginTest.java`, `session/RefreshTest.java`, `account/MeEndpointTest.java`

**Interfaces:**
- Consumes: `AccessTokenService.issue(Account)`, `JwtProperties.refreshTokenTtl()`, `AccountRepository.findByEmail`, `RegistrationService.normalizeEmail`, `PasswordEncoder`.
- Produces: `RefreshTokenService.create(Account account, UUID familyId) -> String rawToken`, `RefreshTokenService.rotate(String rawToken) -> Rotation` where `record Rotation(Account account, String newRawToken)`, and `RefreshTokenService.revokeFamily(String rawToken) -> void`.
- Produces: `record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn)`, where `tokenType` is always `"Bearer"` and `expiresIn` is `900`.
- Produces endpoints:
  - `POST /auth/login {email,password}` returns 200 `TokenResponse`.
  - `POST /auth/refresh {refreshToken}` returns 200 `TokenResponse`.
  - `POST /auth/logout {refreshToken}` returns 204.
  - `GET /auth/me` (bearer) returns 200 `AccountResponse`.

Rules:
- **Unknown email and wrong password** return the same 401 problem, titled "Invalid email or password". For an unknown email, still run `passwordEncoder.matches` against a fixed dummy BCrypt hash, so response times don't reveal which emails exist.
- **Rotation:** look up by the SHA-256 hex of the raw token.
  - Not found, or expired: 401.
  - Already revoked (reuse detected): revoke every token in the family, then 401.
  - Otherwise: set `revoked_at` and `replaced_by` on the old token, and create a new token in the same family. All of this in one transaction.
- **Logout:** revokes the family. Unknown tokens still get 204, so logout leaks nothing.
- **`/auth/me`:** reads `sub` from the `Jwt` principal and loads the account. A missing account returns 401.

- [ ] **Step 1: Write the failing tests**

```java
// LoginTest
@Test void loginReturnsBearerTokens()             // 200, tokenType "Bearer", expiresIn 900, both tokens non-blank
@Test void loginAcceptsEmailInAnyCase()           // registered "alice@example.com", login " ALICE@example.com " -> 200
@Test void wrongPasswordAndUnknownEmailLookIdentical()
    // both 401 with identical $.title "Invalid email or password" and identical $.detail

// RefreshTest
@Test void refreshRotatesTokens()                 // refresh(r1) -> 200 with r2 != r1; refresh(r1) again -> 401
@Test void reuseOfRotatedTokenRevokesFamily()     // refresh(r1)->r2; refresh(r1) -> 401; refresh(r2) -> 401
@Test void logoutRevokesRefreshToken()            // logout(r1) -> 204; refresh(r1) -> 401
@Test void garbageRefreshTokenIs401()             // refresh("not-a-token") -> 401

// MeEndpointTest
@Test void meReturnsCurrentAccount()              // bearer access token -> 200, $.email matches
@Test void meWithoutTokenIs401()
@Test void meWithTamperedTokenIs401()             // flip one char in the signature part
@Test void meWithTokenFromAnotherKeyIs401()       // token signed with TestKeys.otherKeyPair()
@Test void meWithExpiredTokenIs401()              // token built with exp in the past, signed by the real test key
@Test void meWithMalformedHeaderIs401()           // "Authorization: Bearer x.y" -> 401, never 500
```

- [ ] **Step 2: Run them to see them fail**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: FAIL (404s, missing classes).

- [ ] **Step 3: Implement** the files and rules above.

- [ ] **Step 4: Run the tests to see them pass**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```bash
git add services/auth-service
git commit -m "feat(auth): add login, rotating refresh tokens, logout and /auth/me"
```

---

### Task 8: Admin bootstrap

**Files:**
- Create: `services/auth-service/src/main/java/com/arthuurdp/ecommerce/auth/account/AdminBootstrap.java`
- Test: `account/AdminBootstrapTest.java`

**Interfaces:**
- Consumes: `RegistrationService.register(email, rawPassword, Role.ADMIN)`, `AccountRepository.existsByEmail`.
- Produces: an `ApplicationRunner` that reads `auth.admin.email` / `auth.admin.password` (environment `ADMIN_EMAIL` / `ADMIN_PASSWORD`). It does nothing when either is blank, creates the admin when absent, and leaves an existing account untouched. The email is logged at INFO; the password never is.

- [ ] **Step 1: Write the failing tests** (`@TestPropertySource(properties = {"auth.admin.email=admin@shop.test", "auth.admin.password=admin-pass-123"})`)

```java
@Test void createsAdminOnStartup()       // account admin@shop.test exists with Role.ADMIN; login returns roles ["ADMIN"]
@Test void runningAgainDoesNotDuplicate() // call adminBootstrap.run(null) again -> still exactly one account with that email
```

- [ ] **Step 2: Run them to see them fail**

Run: `./mvnw -B -pl services/auth-service verify -Dtest=AdminBootstrapTest`
Expected: FAIL.

- [ ] **Step 3: Implement** `AdminBootstrap`.

- [ ] **Step 4: Run all auth tests**

Run: `./mvnw -B -pl services/auth-service verify`
Expected: `BUILD SUCCESS`.

- [ ] **Step 5: Commit**

```bash
git add services/auth-service
git commit -m "feat(auth): bootstrap admin account from environment"
```

---

### Task 9: api-gateway

**Files:**
- Create (Initializr): `platform/api-gateway/` with package `com.arthuurdp.ecommerce.gateway`; dependencies `cloud-gateway-reactive,cloud-eureka,oauth2-resource-server,actuator,prometheus`
- Create: `gateway/SecurityConfig.java`, `src/main/resources/application.yaml`
- Test: `GatewaySecurityTest.java`
- Modify: `pom.xml` (module `platform/api-gateway`)

**Interfaces:**
- Consumes: Auth Service JWKS at `${AUTH_JWKS_URI:http://localhost:8081/.well-known/jwks.json}` (property `spring.security.oauth2.resourceserver.jwt.jwk-set-uri`).
- Produces: route `auth-service`: `Path=/api/auth/**` to `lb://auth-service` with filter `StripPrefix=1`, so `/api/auth/me` becomes `/auth/me`. The client's `Authorization` header is forwarded unchanged.
- Produces: `SecurityWebFilterChain`, CSRF disabled. Public: `POST /api/auth/register`, `POST /api/auth/login`, `POST /api/auth/refresh`, `POST /api/auth/logout`, `/actuator/health/**`, `/actuator/info`, `/actuator/prometheus`. All other exchanges require a valid JWT.
- Config: `server.port: 8080`, `spring.application.name: api-gateway`, Eureka defaultZone `${EUREKA_URL:http://localhost:8761/eureka}`, actuator per Global Constraints. In Spring Cloud 2026.0.0 the route properties live under `spring.cloud.gateway.server.webflux.routes`.

- [ ] **Step 1: Generate the project and re-parent it** (as in Task 2, Steps 1–2).

- [ ] **Step 2: Write the failing tests** in `GatewaySecurityTest` (`@SpringBootTest(webEnvironment = RANDOM_PORT, properties = "eureka.client.enabled=false")` with `@AutoConfigureWebTestClient`)

```java
@Test void protectedRouteWithoutTokenIs401()      // GET /api/auth/me -> 401
@Test void protectedRouteWithJunkTokenIs401()      // Authorization: Bearer garbage -> 401, never 500
@Test void publicRouteSkipsAuthentication()        // POST /api/auth/login -> status is not 401
                                                    // (503: no auth-service instances in the test)
@Test void validJwtPassesSecurity()                // .mutateWith(mockJwt()) GET /api/auth/me -> status is not 401 (503)
@Test void unknownPathRequiresAuthentication()     // GET /api/nothing -> 401
```

- [ ] **Step 3: Run them to see them fail**

Run: `./mvnw -B -pl platform/api-gateway verify`
Expected: FAIL (no routes, default security).

- [ ] **Step 4: Implement** `SecurityConfig` and `application.yaml`.

- [ ] **Step 5: Run the tests to see them pass**

Run: `./mvnw -B -pl platform/api-gateway verify`
Expected: `BUILD SUCCESS`.

- [ ] **Step 6: Commit**

```bash
git add pom.xml platform/api-gateway
git commit -m "feat(gateway): route /api/auth to auth-service and enforce JWT"
```

---

### Task 10: Full Compose stack and end-to-end smoke test

**Files:**
- Modify: `deploy/compose/compose.yaml`, `deploy/compose/.env.example`, `README.md`
- Create: `e2e/pom.xml`, `e2e/src/test/java/com/arthuurdp/ecommerce/e2e/AuthFlowE2ETest.java`, `docs/how-to-run.md`
- Modify: `pom.xml` (module `e2e`)

**Interfaces:**
- Consumes: the gateway at `http://localhost:8080` and Eureka at `http://localhost:8761`.
- Produces: the `e2e` module (plain jar, parent = root POM; test dependencies `org.junit.jupiter:junit-jupiter`, `io.rest-assured:rest-assured`, `org.assertj:assertj-core`, all versions managed by Spring Boot). Its tests run only with `-Pe2e`: by default `maven-surefire-plugin` has `<skipTests>true</skipTests>`, and profile `e2e` sets it to `false`. Base URLs come from system properties `e2e.gatewayUrl` (default `http://localhost:8080`) and `e2e.eurekaUrl` (default `http://localhost:8761`).
- Produces: Compose services `discovery-server`, `auth-db`, `auth-service`, `api-gateway`. Only ports 8080 and 8761 are published to the host.

- [ ] **Step 1: Extend `compose.yaml`**
  - **`auth-db`:** `postgres:18-alpine`; environment `POSTGRES_DB=auth`, `POSTGRES_USER=auth`, `POSTGRES_PASSWORD=${AUTH_DB_PASSWORD}`; command `postgres -c shared_buffers=32MB -c max_connections=30`; `mem_limit: 128m`; named volume at `/var/lib/postgresql`; healthcheck `pg_isready -U auth -d auth`.
  - **`auth-service`:** build `MODULE: services/auth-service`, `mem_limit: 384m`.
    - Environment: `AUTH_DB_URL=jdbc:postgresql://auth-db:5432/auth`, `AUTH_DB_USER=auth`, `AUTH_DB_PASSWORD`, `EUREKA_URL=http://discovery-server:8761/eureka`, `AUTH_JWT_PRIVATE_KEY_PATH=/run/keys/jwt-private.pem`, `AUTH_JWT_PUBLIC_KEY_PATH=/run/keys/jwt-public.pem`, `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`.
    - Volume `../../secrets:/run/keys:ro`.
    - `depends_on`: `auth-db` and `discovery-server` with condition `service_healthy`.
    - Healthcheck on port 8081's readiness endpoint.
  - **`api-gateway`:** build `MODULE: platform/api-gateway`, ports `8080:8080`, `mem_limit: 384m`.
    - Environment: `EUREKA_URL`, `AUTH_JWKS_URI=http://auth-service:8081/.well-known/jwks.json`, `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`.
    - `depends_on`: `auth-service` healthy.
    - Healthcheck on port 8080.
  - **`.env.example`:** `AUTH_DB_PASSWORD=change-me`, `ADMIN_EMAIL=admin@shop.test`, `ADMIN_PASSWORD=change-me-admin`.

- [ ] **Step 2: Write the e2e test** `AuthFlowE2ETest`

```java
@Test void customerJourneyThroughGateway()
// email = "e2e-" + UUID + "@shop.test"
// POST /api/auth/register -> 201
// POST /api/auth/login -> 200, take accessToken + refreshToken
// GET /api/auth/me with bearer -> 200, $.email == email
// GET /api/auth/me without token -> 401
// POST /api/auth/refresh with refreshToken -> 200 and a different refreshToken
// POST /api/auth/refresh with the old refreshToken -> 401

@Test void servicesAreRegisteredInEureka()
// GET {eurekaUrl}/eureka/apps (Accept: application/json) -> body contains "AUTH-SERVICE" and "API-GATEWAY"
```

- [ ] **Step 3: Run it against the stack**

```bash
bash scripts/generate-dev-keys.sh
cp deploy/compose/.env.example deploy/compose/.env
docker compose -f deploy/compose/compose.yaml up -d --build --wait
./mvnw -B -pl e2e verify -Pe2e
```

Expected: all 4 containers `Healthy`, then `BUILD SUCCESS` with 2 tests run. Eureka registration can lag about 30 seconds after the containers report healthy, so `servicesAreRegisteredInEureka` polls for up to 60 seconds (a small retry loop) before failing.

- [ ] **Step 4: Check that the default build skips e2e**

Run: `./mvnw -B verify`
Expected: `BUILD SUCCESS`, with `AuthFlowE2ETest` reported as skipped.

- [ ] **Step 5: Write `docs/how-to-run.md`** and fill the README's "Run locally" section

Prerequisites (Docker Desktop, JDK 21, Git Bash), the commands from Step 3, URLs (gateway 8080, Eureka dashboard 8761), sample curl calls for register, login and me, and how to stop (`docker compose ... down`, or `down -v` to wipe data).

- [ ] **Step 6: Commit**

```bash
git add pom.xml deploy/compose e2e docs/how-to-run.md README.md
git commit -m "feat: run auth slice through gateway in Compose with e2e smoke test"
```

---

### Task 11: CI images and Compose smoke job

**Files:**
- Modify: `.github/workflows/ci.yml`

**Interfaces:**
- Consumes: job `build` (Task 1), `docker/spring-app.Dockerfile` (Task 3), the e2e module (Task 10).
- Produces:
  - **Job `compose-smoke`** (needs `build`): runs `bash scripts/generate-dev-keys.sh`, `cp deploy/compose/.env.example deploy/compose/.env`, `docker compose -f deploy/compose/compose.yaml up -d --build --wait`, then `./mvnw -B -pl e2e verify -Pe2e`. On failure it dumps `docker compose logs`. It always runs `docker compose down -v`.
  - **Job `images`** (needs `compose-smoke`; only on `push` to `main`): matrix `app` = `discovery-server` (`platform/discovery-server`), `api-gateway` (`platform/api-gateway`), `auth-service` (`services/auth-service`). It logs in to `ghcr.io` with `GITHUB_TOKEN` (`permissions: packages: write`), then builds with `docker/build-push-action` using build arg `MODULE` and tags `ghcr.io/<owner-lowercased>/ecommerce-<app>:${{ github.sha }}` and `:latest`. Lowercase the owner in a shell step: GHCR rejects uppercase.

- [ ] **Step 1: Add both jobs** to `ci.yml`.

- [ ] **Step 2: Verify on GitHub**

Push the branch and open a pull request.
Expected: `build` and `compose-smoke` are green on the pull request; `images` is skipped (not `main`).

- [ ] **Step 3: Commit**

```bash
git add .github/workflows/ci.yml
git commit -m "ci: add Compose smoke test and GHCR image publishing"
```

- [ ] **Step 4: Phase 1 done check** (against the spec's phase 1 row)

After the merge to `main`:
- All jobs are green, and the three images appear under the owner's GitHub Packages.
- Locally, `docker compose up` works, the register/login/refresh/me flow works through the gateway, a request without a token gets 401, and both apps appear on the Eureka dashboard.
