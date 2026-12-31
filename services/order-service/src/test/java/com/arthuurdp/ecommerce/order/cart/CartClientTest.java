package com.arthuurdp.ecommerce.order.cart;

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

class CartClientTest extends AbstractIntegrationTest {
    private static final String TOKEN = "customer-token";

    @Autowired
    CartClient cartClient;

    @Autowired
    RestClient.Builder restClientBuilder;

    @Test
    void readsCartWithCustomerToken() {
        UUID book = UUID.randomUUID();
        UUID mug = UUID.randomUUID();
        SERVICES.putInCart(book, 2);
        SERVICES.putInCart(mug, 1);

        assertThat(cartClient.getItems(TOKEN)).containsExactlyInAnyOrder(new CartItem(book, 2), new CartItem(mug, 1));
        assertThat(SERVICES.cartAuthorization()).isEqualTo("Bearer " + TOKEN);
    }

    @Test
    void emptyCartHasNoItems() {
        assertThat(cartClient.getItems(TOKEN)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 404, 500})
    void failingCartIsUnavailable(int status) {
        SERVICES.failCartWith(status);

        assertCartUnavailable(cartClient);
    }

    @Test
    void unknownServiceIsUnavailable() {
        assertCartUnavailable(new CartClient(restClientBuilder, "http://unknown-service"));
    }

    private static void assertCartUnavailable(CartClient client) {
        assertThatThrownBy(() -> client.getItems(TOKEN)).isInstanceOfSatisfying(ServiceUnavailableException.class, e -> assertThat(e.getService()).isEqualTo("Cart"));
    }
}
