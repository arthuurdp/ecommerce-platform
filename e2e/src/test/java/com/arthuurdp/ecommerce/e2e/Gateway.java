package com.arthuurdp.ecommerce.e2e;

import io.restassured.http.ContentType;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.function.IntSupplier;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

final class Gateway {
    static final String URL = System.getProperty("e2e.gatewayUrl", "http://localhost:8080");

    private Gateway() {
    }

    static void waitUntilRoutesAreReady() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(120));
        int authStatus = 0;
        int catalogStatus = 0;
        int inventoryStatus = 0;
        while (Instant.now().isBefore(deadline)) {
            authStatus = statusOf(() -> given().contentType(ContentType.JSON).body("{}").post(URL + "/api/v1/auth/login").statusCode());
            catalogStatus = statusOf(() -> given().get(URL + "/api/v1/categories").statusCode());
            inventoryStatus = statusOf(() -> given().get(URL + "/api/v1/inventory/" + UUID.randomUUID()).statusCode());
            if (authStatus == 400 && catalogStatus == 200 && inventoryStatus == 404) {
                return;
            }
            Thread.sleep(2000);
        }

        assertThat(authStatus).as("gateway answer for an empty login, which auth-service rejects with 400").isEqualTo(400);
        assertThat(catalogStatus).as("gateway answer for the public category list").isEqualTo(200);
        assertThat(inventoryStatus).as("gateway answer for the stock of an unknown product, which inventory-service rejects with 404").isEqualTo(404);
    }

    private static int statusOf(IntSupplier request) {
        try {
            return request.getAsInt();
        } catch (Exception e) {
            return -1;
        }
    }
}
