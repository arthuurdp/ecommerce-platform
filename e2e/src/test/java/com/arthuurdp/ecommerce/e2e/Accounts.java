package com.arthuurdp.ecommerce.e2e;

import io.restassured.http.ContentType;

import java.util.UUID;

import static io.restassured.RestAssured.given;

final class Accounts {
    private Accounts() {
    }

    static String registerAndLoginCustomer() {
        String email = "e2e-" + UUID.randomUUID() + "@shop.test";
        String password = "e2e-password-1";
        given().contentType(ContentType.JSON).body(credentials(email, password)).post(Gateway.URL + "/api/v1/auth/register").then().statusCode(201);
        return login(email, password);
    }

    static String login(String email, String password) {
        return given().contentType(ContentType.JSON).body(credentials(email, password)).post(Gateway.URL + "/api/v1/auth/login").then().statusCode(200).extract().path("accessToken");
    }

    private static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }
}
