package com.arthuurdp.ecommerce.catalog.category.dto;

import java.time.Instant;
import java.util.UUID;

public record CategoryResponse(UUID id, String name, boolean active, Instant createdAt, Instant updatedAt) {
}
