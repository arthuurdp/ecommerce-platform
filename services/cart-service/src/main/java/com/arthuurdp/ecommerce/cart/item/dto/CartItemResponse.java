package com.arthuurdp.ecommerce.cart.item.dto;

import java.util.UUID;

public record CartItemResponse(UUID productId, int quantity) {
}
