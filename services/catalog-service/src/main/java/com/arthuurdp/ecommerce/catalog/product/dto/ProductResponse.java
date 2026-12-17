package com.arthuurdp.ecommerce.catalog.product.dto;

import java.time.Instant;

public record ProductResponse(String id, String categoryId, String name, String description, Long priceCents, Instant createdAt, Instant updatedAt) {
}
