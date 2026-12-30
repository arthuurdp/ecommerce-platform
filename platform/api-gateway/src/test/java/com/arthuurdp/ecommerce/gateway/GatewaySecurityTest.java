package com.arthuurdp.ecommerce.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.reactive.server.SecurityMockServerConfigurers.mockJwt;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureWebTestClient
class GatewaySecurityTest {
    @Autowired
    WebTestClient client;

    @Test
    void protectedRouteWithoutTokenIs401() {
        client.get().uri("/api/v1/auth/me").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void protectedRouteWithJunkTokenIs401() {
        client.get().uri("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer garbage").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void publicRouteSkipsAuthentication() {
        HttpStatus status = (HttpStatus) client.post().uri("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .returnResult(String.class)
                .getStatus();

        assertThat(status).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void publicRouteIgnoresInvalidAuthorizationHeader() {
        client.post().uri("/api/v1/auth/refresh")
                .header(HttpHeaders.AUTHORIZATION, "Bearer garbage")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue("{}")
                .exchange()
                .expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void validJwtPassesSecurity() {
        HttpStatus status = (HttpStatus) client.mutateWith(mockJwt()).get().uri("/api/v1/auth/me")
                .exchange()
                .returnResult(String.class)
                .getStatus();

        assertThat(status).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void browsingIsPublic() {
        client.get().uri("/api/v1/products").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        client.get().uri("/api/v1/products/0190a8e2-0000-7000-8000-000000000000").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        client.get().uri("/api/v1/categories").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        client.get().uri("/api/v1/categories").header(HttpHeaders.AUTHORIZATION, "Bearer garbage").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void catalogWritesRequireToken() {
        client.post().uri("/api/v1/products").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isUnauthorized();
        client.put().uri("/api/v1/products/0190a8e2-0000-7000-8000-000000000000").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isUnauthorized();
        client.patch().uri("/api/v1/products/0190a8e2-0000-7000-8000-000000000000/deactivate").exchange().expectStatus().isUnauthorized();
        client.post().uri("/api/v1/categories").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void stockIsPublicToRead() {
        client.get().uri("/api/v1/inventory/0190a8e2-0000-7000-8000-000000000000").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
        client.get().uri("/api/v1/inventory/0190a8e2-0000-7000-8000-000000000000").header(HttpHeaders.AUTHORIZATION, "Bearer garbage").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void stockWritesRequireToken() {
        client.put().uri("/api/v1/inventory/0190a8e2-0000-7000-8000-000000000000").contentType(MediaType.APPLICATION_JSON).bodyValue("{}").exchange().expectStatus().isUnauthorized();
    }

    @Test
    void profileRequiresToken() {
        client.get().uri("/api/v1/users/me").exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer garbage").exchange().expectStatus().isUnauthorized();
        client.mutateWith(mockJwt()).get().uri("/api/v1/users/me").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void cartRequiresToken() {
        client.get().uri("/api/v1/cart").exchange().expectStatus().isUnauthorized();
        client.get().uri("/api/v1/cart").header(HttpHeaders.AUTHORIZATION, "Bearer garbage").exchange().expectStatus().isUnauthorized();
        client.mutateWith(mockJwt()).get().uri("/api/v1/cart").exchange().expectStatus().isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void unknownPathRequiresAuthentication() {
        client.get().uri("/api/nothing").exchange().expectStatus().isUnauthorized();
    }
}