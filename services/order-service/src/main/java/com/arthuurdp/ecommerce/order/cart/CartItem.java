package com.arthuurdp.ecommerce.order.cart;

import java.util.UUID;

public record CartItem(UUID productId, int quantity) {
}
