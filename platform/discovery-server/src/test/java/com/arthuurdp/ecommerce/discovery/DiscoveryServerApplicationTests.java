package com.arthuurdp.ecommerce.discovery;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DiscoveryServerApplicationTests {

    @LocalServerPort
    int port;

    @Test
    void healthIsUpAndRegistryIsServed() {
        RestClient client = RestClient.create("http://localhost:" + port);

        String health = client.get().uri("/actuator/health").retrieve().body(String.class);
        assertThat(health).contains("\"UP\"");

        int registryStatus = client.get().uri("/eureka/apps")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .toBodilessEntity()
                .getStatusCode()
                .value();
        assertThat(registryStatus).isEqualTo(200);
    }
}
