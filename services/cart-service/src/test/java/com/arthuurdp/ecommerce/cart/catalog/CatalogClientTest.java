package com.arthuurdp.ecommerce.cart.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeout;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClient;

import com.arthuurdp.ecommerce.cart.shared.exceptions.CatalogUnavailableException;
import com.arthuurdp.ecommerce.cart.support.AbstractIntegrationTest;

class CatalogClientTest extends AbstractIntegrationTest {
    @Autowired
    CatalogClient catalogClient;

    @Autowired
    RestClient.Builder restClientBuilder;

    @Test
    void activeProductExists() {
        UUID productId = UUID.randomUUID();
        CATALOG.addProduct(productId);

        assertThat(catalogClient.productExists(productId)).isTrue();
    }

    @Test
    void missingProductDoesNotExist() {
        assertThat(catalogClient.productExists(UUID.randomUUID())).isFalse();
        assertThat(CATALOG.requestCount()).isEqualTo(1);
    }

    @Test
    void errorFromCatalogIsUnavailable() {
        CATALOG.failWith(500);

        assertThatThrownBy(() -> catalogClient.productExists(UUID.randomUUID())).isInstanceOf(CatalogUnavailableException.class);
    }

    @Test
    void refusedRequestIsUnavailable() {
        CATALOG.failWith(429);

        assertThatThrownBy(() -> catalogClient.productExists(UUID.randomUUID())).isInstanceOf(CatalogUnavailableException.class);
    }

    @Test
    void slowCatalogIsUnavailable() {
        UUID productId = UUID.randomUUID();
        CATALOG.addProduct(productId);
        CATALOG.delayBy(Duration.ofSeconds(5));

        assertTimeout(Duration.ofSeconds(4), () -> assertThatThrownBy(() -> catalogClient.productExists(productId)).isInstanceOf(CatalogUnavailableException.class));
    }

    @Test
    void unknownServiceIsUnavailable() {
        CatalogClient clientOfUnknownService = new CatalogClient(restClientBuilder, "http://unknown-service");

        assertThatThrownBy(() -> clientOfUnknownService.productExists(UUID.randomUUID())).isInstanceOf(CatalogUnavailableException.class);
    }
}
