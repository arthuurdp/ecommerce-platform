package com.arthuurdp.ecommerce.e2e;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class CartFlowE2ETest {
    private static final String CART = Gateway.URL + "/api/v1/cart";

    @BeforeAll
    static void waitForGateway() throws InterruptedException {
        Gateway.waitUntilRoutesAreReady();
    }

    @Test
    void customerFillsCart() throws IOException {
        String productId = createProduct();
        String aliceToken = Accounts.registerAndLoginCustomer();
        String bobToken = Accounts.registerAndLoginCustomer();

        Response firstAdd = await().atMost(Duration.ofSeconds(120)).pollInterval(Duration.ofSeconds(1)).until(() -> addItem(aliceToken, productId, 2), response -> response.statusCode() != 503);
        assertOnlyItem(firstAdd, productId, 2);

        assertOnlyItem(addItem(aliceToken, productId, 1), productId, 3);

        Response unknownProduct = addItem(aliceToken, UUID.randomUUID().toString(), 1);
        unknownProduct.then().statusCode(400);
        assertThat(unknownProduct.<String>path("title")).isEqualTo("Unknown product");

        assertOnlyItem(given().auth().oauth2(aliceToken).get(CART), productId, 3);

        Response bobCart = given().auth().oauth2(bobToken).get(CART);
        bobCart.then().statusCode(200);
        assertThat(bobCart.jsonPath().getList("items")).isEmpty();
    }

    private static Response addItem(String token, String productId, int quantity) {
        return given().auth().oauth2(token).contentType(ContentType.JSON).body("""
                {"productId": "%s", "quantity": %d}
                """.formatted(productId, quantity)).post(CART + "/items");
    }

    private static void assertOnlyItem(Response cart, String productId, int quantity) {
        cart.then().statusCode(200);
        assertThat(cart.jsonPath().getList("items.productId", String.class)).containsExactly(productId);
        assertThat(cart.jsonPath().getList("items.quantity", Integer.class)).containsExactly(quantity);
    }

    private static String createProduct() throws IOException {
        String adminToken = Accounts.loginAdmin();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        String categoryId = given().auth().oauth2(adminToken).contentType(ContentType.JSON).body("""
                {"name": "E2E Cart Category %s"}
                """.formatted(suffix)).post(Gateway.URL + "/api/v1/categories").then().statusCode(201).extract().path("id");

        return given().auth().oauth2(adminToken).contentType(ContentType.JSON).body("""
                {"categoryId": "%s", "name": "E2E Cart Product %s", "description": "Created by the end-to-end test", "priceCents": 4990}
                """.formatted(categoryId, suffix)).post(Gateway.URL + "/api/v1/products").then().statusCode(201).extract().path("id");
    }
}
