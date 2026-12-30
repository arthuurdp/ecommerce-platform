package com.arthuurdp.ecommerce.cart.item.dto;

import java.util.List;

public record CartResponse(List<CartItemResponse> items) {
}
