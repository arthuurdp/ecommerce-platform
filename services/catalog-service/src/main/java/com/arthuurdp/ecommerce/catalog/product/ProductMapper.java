package com.arthuurdp.ecommerce.catalog.product;

import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.catalog.product.dto.ProductResponse;

@Component
public class ProductMapper {
    public ProductResponse toResponse(Product product) {
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                product.getPriceCents(),
                product.getCategory().getId(),
                product.getCategory().getName(),
                product.isActive(),
                product.getCreatedAt(),
                product.getUpdatedAt()
        );
    }
}
