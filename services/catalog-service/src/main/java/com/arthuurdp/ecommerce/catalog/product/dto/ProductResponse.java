package com.arthuurdp.ecommerce.catalog.product.dto;

import java.time.Instant;
import java.util.UUID;

public record ProductResponse(UUID id, String name, String description, long priceCents, UUID categoryId, String categoryName, boolean active, Instant createdAt, Instant updatedAt) {
}
