package com.arthuurdp.ecommerce.order.cart;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.arthuurdp.ecommerce.order.shared.exceptions.ServiceUnavailableException;

@Component
public class CartClient {
    private final RestClient restClient;

    public CartClient(RestClient.Builder builder, @Value("${cart.base-url}") String baseUrl) {
        this.restClient = builder.clone().baseUrl(baseUrl).build();
    }

    public List<CartItem> getItems(String token) {
        try {
            return restClient.get().uri("/v1/cart").headers(headers -> headers.setBearerAuth(token)).retrieve().body(Cart.class).items();
        } catch (RestClientException | IllegalStateException e) {
            throw new ServiceUnavailableException("Cart", e);
        }
    }
}
