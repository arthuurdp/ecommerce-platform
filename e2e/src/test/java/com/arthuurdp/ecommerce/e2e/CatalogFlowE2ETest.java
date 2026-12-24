package com.arthuurdp.ecommerce.e2e;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class CatalogFlowE2ETest {
    private static final String GATEWAY = Gateway.URL;
    private static final Path ENV_FILE = Path.of(System.getProperty("e2e.envFile", "../deploy/compose/.env"));

    @BeforeAll
    static void waitForGateway() throws InterruptedException {
        Gateway.waitUntilRoutesAreReady();
    }

    @Test
    void adminPublishesProductThatAnyoneCanBrowse() throws IOException {
        Properties env = readEnvFile();
        String adminEmail = env.getProperty("ADMIN_EMAIL", "");
        String adminPassword = env.getProperty("ADMIN_PASSWORD", "");
        assertThat(adminEmail).as("ADMIN_EMAIL in " + ENV_FILE).isNotBlank();
        assertThat(adminPassword).as("ADMIN_PASSWORD in " + ENV_FILE).isNotBlank();

        String adminToken = login(adminEmail, adminPassword);
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String categoryName = "E2E Category " + suffix;
        String productName = "E2E Product " + suffix;

        String categoryId = given().auth().oauth2(adminToken).contentType(ContentType.JSON).body("""
                {"name": "%s"}
                """.formatted(categoryName)).post(GATEWAY + "/api/v1/categories").then().statusCode(201).extract().path("id");

        String productId = given().auth().oauth2(adminToken).contentType(ContentType.JSON).body(productJson(categoryId, productName)).post(GATEWAY + "/api/v1/products").then().statusCode(201).extract().path("id");

        Response product = given().get(GATEWAY + "/api/v1/products/" + productId);
        product.then().statusCode(200);
        assertThat(product.<String>path("name")).isEqualTo(productName);
        assertThat(product.<String>path("categoryName")).isEqualTo(categoryName);
        assertThat(product.<Integer>path("priceCents")).isEqualTo(4990);

        List<String> idsInCategory = given().queryParam("categoryId", categoryId).get(GATEWAY + "/api/v1/products").then().statusCode(200).extract().path("content.id");
        assertThat(idsInCategory).containsExactly(productId);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> assertThat(availableStock(productId)).isZero());

        given().auth().oauth2(adminToken).contentType(ContentType.JSON).body(stockJson(10)).put(GATEWAY + "/api/v1/inventory/" + productId).then().statusCode(200);
        assertThat(availableStock(productId)).isEqualTo(10);

        String customerToken = registerAndLoginCustomer();
        given().auth().oauth2(customerToken).contentType(ContentType.JSON).body(productJson(categoryId, "Customer product " + suffix)).post(GATEWAY + "/api/v1/products").then().statusCode(403);
        given().auth().oauth2(customerToken).contentType(ContentType.JSON).body(stockJson(99)).put(GATEWAY + "/api/v1/inventory/" + productId).then().statusCode(403);
        assertThat(availableStock(productId)).isEqualTo(10);
    }

    private static int availableStock(String productId) {
        return given().get(GATEWAY + "/api/v1/inventory/" + productId).then().statusCode(200).extract().path("available");
    }

    private static Properties readEnvFile() throws IOException {
        assertThat(ENV_FILE).as("environment file used by Compose").exists();
        Properties env = new Properties();
        try (Reader reader = Files.newBufferedReader(ENV_FILE)) {
            env.load(reader);
        }
        return env;
    }

    private static String registerAndLoginCustomer() {
        String email = "e2e-" + UUID.randomUUID() + "@shop.test";
        String password = "e2e-password-1";
        given().contentType(ContentType.JSON).body(credentials(email, password)).post(GATEWAY + "/api/v1/auth/register").then().statusCode(201);
        return login(email, password);
    }

    private static String login(String email, String password) {
        return given().contentType(ContentType.JSON).body(credentials(email, password)).post(GATEWAY + "/api/v1/auth/login").then().statusCode(200).extract().path("accessToken");
    }

    private static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }

    private static String stockJson(int available) {
        return """
                {"available": %d}
                """.formatted(available);
    }

    private static String productJson(String categoryId, String name) {
        return """
                {"categoryId": "%s", "name": "%s", "description": "Created by the end-to-end test", "priceCents": 4990}
                """.formatted(categoryId, name);
    }
}
