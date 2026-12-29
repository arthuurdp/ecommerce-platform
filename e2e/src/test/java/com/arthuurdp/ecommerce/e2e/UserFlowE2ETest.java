package com.arthuurdp.ecommerce.e2e;

import io.restassured.http.ContentType;
import io.restassured.response.Response;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

class UserFlowE2ETest {
    private static final String PROFILE = Gateway.URL + "/api/v1/users/me";
    private static final String ADDRESSES = PROFILE + "/addresses";

    @BeforeAll
    static void waitForGateway() throws InterruptedException {
        Gateway.waitUntilRoutesAreReady();
    }

    @Test
    void registeringCreatesProfile() {
        String aliceToken = Accounts.registerAndLoginCustomer();
        String bobToken = Accounts.registerAndLoginCustomer();

        await().atMost(Duration.ofSeconds(120)).pollInterval(Duration.ofSeconds(1)).untilAsserted(() -> given().auth().oauth2(aliceToken).get(PROFILE).then().statusCode(200));

        given().auth().oauth2(aliceToken).contentType(ContentType.JSON).body("""
                {"fullName": "Alice Smith", "phone": "+5511987654321"}
                """).put(PROFILE).then().statusCode(200);

        Response profile = given().auth().oauth2(aliceToken).get(PROFILE);
        profile.then().statusCode(200);
        assertThat(profile.<String>path("fullName")).isEqualTo("Alice Smith");
        assertThat(profile.<String>path("phone")).isEqualTo("+5511987654321");

        String addressId = given().auth().oauth2(aliceToken).contentType(ContentType.JSON).body("""
                {"recipient": "Alice Smith", "line1": "Rua das Flores, 100", "city": "Curitiba", "region": "PR", "postalCode": "80000-000", "country": "BR"}
                """).post(ADDRESSES).then().statusCode(201).extract().path("id");

        String city = given().auth().oauth2(aliceToken).get(ADDRESSES + "/" + addressId).then().statusCode(200).extract().path("city");
        assertThat(city).isEqualTo("Curitiba");

        String title = given().auth().oauth2(bobToken).get(ADDRESSES + "/" + addressId).then().statusCode(404).extract().path("title");
        assertThat(title).isEqualTo("Address not found");
    }
}
