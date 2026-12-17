package com.arthuurdp.ecommerce.catalog.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record UpdateProductRequest(@NotBlank String name, @NotBlank String description, @NotNull Long priceCents) {
}
