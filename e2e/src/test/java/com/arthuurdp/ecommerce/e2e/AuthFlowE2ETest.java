package com.arthuurdp.ecommerce.e2e;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

class AuthFlowE2ETest {
    private static final String GATEWAY = System.getProperty("e2e.gatewayUrl", "http://localhost:8080");
    private static final String EUREKA = System.getProperty("e2e.eurekaUrl", "http://localhost:8761");

    @BeforeAll
    static void waitUntilGatewayRoutesToAuthService() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(120));
        int status = 0;
        while (Instant.now().isBefore(deadline)) {
            try {
                status = given().contentType(ContentType.JSON).body("{}").post(GATEWAY + "/api/v1/auth/login").statusCode();
                if (status == 400) {
                    return;
                }
            } catch (Exception e) {
                status = -1;
            }
            Thread.sleep(2000);
        }

        assertThat(status).as("gateway answer for an empty login, which auth-service rejects with 400").isEqualTo(400);
    }

    @Test
    void customerJourneyThroughGateway() {
        String email = "e2e-" + UUID.randomUUID() + "@shop.test";
        String credentials = """
                {"email": "%s", "password": "e2e-password-1"}
                """.formatted(email);

        given().contentType(ContentType.JSON).body(credentials).post(GATEWAY + "/api/v1/auth/register").then().statusCode(201);

        Response login = given().contentType(ContentType.JSON).body(credentials).post(GATEWAY + "/api/v1/auth/login");
        login.then().statusCode(200);
        String accessToken = login.path("accessToken");
        String refreshToken = login.path("refreshToken");

        String meEmail = given().auth().oauth2(accessToken).get(GATEWAY + "/api/v1/auth/me").then().statusCode(200).extract().path("email");
        assertThat(meEmail).isEqualTo(email);

        given().get(GATEWAY + "/api/v1/auth/me").then().statusCode(401);

        String newRefreshToken = given().contentType(ContentType.JSON).body(refreshBody(refreshToken)).post(GATEWAY + "/api/v1/auth/refresh").then().statusCode(200).extract().path("refreshToken");
        assertThat(newRefreshToken).isNotEqualTo(refreshToken);

        given().contentType(ContentType.JSON).body(refreshBody(refreshToken)).post(GATEWAY + "/api/v1/auth/refresh").then().statusCode(401);
    }

    @Test
    void servicesAreRegisteredInEureka() throws InterruptedException {
        Instant deadline = Instant.now().plus(Duration.ofSeconds(60));
        String apps = "";
        while (Instant.now().isBefore(deadline)) {
            apps = given().accept(ContentType.JSON).get(EUREKA + "/eureka/apps").asString();
            if (apps.contains("AUTH-SERVICE") && apps.contains("API-GATEWAY")) {
                break;
            }
            Thread.sleep(2000);
        }

        assertThat(apps).contains("AUTH-SERVICE", "API-GATEWAY");
    }

    private static String refreshBody(String refreshToken) {
        return """
                {"refreshToken": "%s"}
                """.formatted(refreshToken);
    }
}
