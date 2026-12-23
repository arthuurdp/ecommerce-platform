package com.arthuurdp.ecommerce.inventory.stock.dto;

import java.time.Instant;
import java.util.UUID;

public record StockResponse(UUID productId, int available, int reserved, Instant createdAt, Instant updatedAt) {
}
