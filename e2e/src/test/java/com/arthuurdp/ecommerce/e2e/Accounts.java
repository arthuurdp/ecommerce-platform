package com.arthuurdp.ecommerce.e2e;

import io.restassured.http.ContentType;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

final class Accounts {
    private static final Path ENV_FILE = Path.of(System.getProperty("e2e.envFile", "../deploy/compose/.env"));

    private Accounts() {
    }

    static String registerAndLoginCustomer() {
        String email = "e2e-" + UUID.randomUUID() + "@shop.test";
        String password = "e2e-password-1";
        given().contentType(ContentType.JSON).body(credentials(email, password)).post(Gateway.URL + "/api/v1/auth/register").then().statusCode(201);
        return login(email, password);
    }

    static String loginAdmin() throws IOException {
        Properties env = readEnvFile();
        String email = env.getProperty("ADMIN_EMAIL", "");
        String password = env.getProperty("ADMIN_PASSWORD", "");
        assertThat(email).as("ADMIN_EMAIL in " + ENV_FILE).isNotBlank();
        assertThat(password).as("ADMIN_PASSWORD in " + ENV_FILE).isNotBlank();
        return login(email, password);
    }

    static String login(String email, String password) {
        return given().contentType(ContentType.JSON).body(credentials(email, password)).post(Gateway.URL + "/api/v1/auth/login").then().statusCode(200).extract().path("accessToken");
    }

    private static Properties readEnvFile() throws IOException {
        assertThat(ENV_FILE).as("environment file used by Compose").exists();
        Properties env = new Properties();
        try (Reader reader = Files.newBufferedReader(ENV_FILE)) {
            env.load(reader);
        }
        return env;
    }

    private static String credentials(String email, String password) {
        return """
                {"email": "%s", "password": "%s"}
                """.formatted(email, password);
    }
}
