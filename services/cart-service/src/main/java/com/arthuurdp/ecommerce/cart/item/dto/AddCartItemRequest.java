package com.arthuurdp.ecommerce.cart.item.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record AddCartItemRequest(@NotNull UUID productId, @NotNull @Min(1) @Max(99) Integer quantity) {
}
