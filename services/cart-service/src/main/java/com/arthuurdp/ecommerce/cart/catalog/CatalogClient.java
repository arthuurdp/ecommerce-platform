package com.arthuurdp.ecommerce.cart.catalog;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.arthuurdp.ecommerce.cart.shared.exceptions.CatalogUnavailableException;

@Component
public class CatalogClient {
    private final RestClient restClient;

    public CatalogClient(RestClient.Builder builder, @Value("${catalog.base-url}") String baseUrl) {
        this.restClient = builder.clone().baseUrl(baseUrl).build();
    }

    public boolean productExists(UUID productId) {
        try {
            restClient.get().uri("/v1/products/{id}", productId).retrieve().toBodilessEntity();
        } catch (HttpClientErrorException.NotFound e) {
            return false;
        } catch (RestClientException | IllegalStateException e) {
            throw new CatalogUnavailableException(e);
        }
        return true;
    }
}
