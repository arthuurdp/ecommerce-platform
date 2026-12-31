package com.arthuurdp.ecommerce.order.catalog;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.arthuurdp.ecommerce.order.shared.exceptions.ServiceUnavailableException;

@Component
public class CatalogClient {
    private final RestClient restClient;

    public CatalogClient(RestClient.Builder builder, @Value("${catalog.base-url}") String baseUrl) {
        this.restClient = builder.clone().baseUrl(baseUrl).build();
    }

    public List<CatalogProduct> findProducts(Collection<UUID> ids) {
        try {
            return restClient.get().uri(uri -> uri.path("/v1/products").queryParam("ids", ids).build()).retrieve().body(new ParameterizedTypeReference<List<CatalogProduct>>() {});
        } catch (RestClientException | IllegalStateException e) {
            throw new ServiceUnavailableException("Catalog", e);
        }
    }
}
