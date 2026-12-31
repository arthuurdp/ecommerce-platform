package com.arthuurdp.ecommerce.order.catalog;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.RestClient;

import com.arthuurdp.ecommerce.order.shared.exceptions.ServiceUnavailableException;
import com.arthuurdp.ecommerce.order.support.AbstractIntegrationTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeout;

class CatalogClientTest extends AbstractIntegrationTest {
    @Autowired
    CatalogClient catalogClient;

    @Autowired
    RestClient.Builder restClientBuilder;

    @Test
    void findsProducts() {
        UUID book = UUID.randomUUID();
        UUID mug = UUID.randomUUID();
        SERVICES.addProduct(book, "Clean Code", 4990);
        SERVICES.addProduct(mug, "Mug", 1000);

        assertThat(catalogClient.findProducts(List.of(book, mug))).containsExactlyInAnyOrder(new CatalogProduct(book, "Clean Code", 4990), new CatalogProduct(mug, "Mug", 1000));
        assertThat(SERVICES.requestCount()).isEqualTo(1);
    }

    @Test
    void leavesOutMissingProducts() {
        UUID book = UUID.randomUUID();
        SERVICES.addProduct(book, "Clean Code", 4990);

        assertThat(catalogClient.findProducts(List.of(book, UUID.randomUUID()))).containsExactly(new CatalogProduct(book, "Clean Code", 4990));
    }

    @Test
    void sendsNoToken() {
        catalogClient.findProducts(List.of(UUID.randomUUID()));

        assertThat(SERVICES.requestCount()).isEqualTo(1);
        assertThat(SERVICES.catalogAuthorization()).isNull();
    }

    @ParameterizedTest
    @ValueSource(ints = {404, 500})
    void failingCatalogIsUnavailable(int status) {
        SERVICES.failCatalogWith(status);

        assertCatalogUnavailable(catalogClient);
    }

    @Test
    void slowCatalogIsUnavailable() {
        SERVICES.delayBy(Duration.ofSeconds(5));

        assertTimeout(Duration.ofSeconds(4), () -> assertCatalogUnavailable(catalogClient));
    }

    @Test
    void unknownServiceIsUnavailable() {
        assertCatalogUnavailable(new CatalogClient(restClientBuilder, "http://unknown-service"));
    }

    private static void assertCatalogUnavailable(CatalogClient client) {
        assertThatThrownBy(() -> client.findProducts(List.of(UUID.randomUUID()))).isInstanceOfSatisfying(ServiceUnavailableException.class, e -> assertThat(e.getService()).isEqualTo("Catalog"));
    }
}
