package com.arthuurdp.ecommerce.catalog.product.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateProductRequest(@NotNull UUID categoryId, @NotBlank @Size(max = 200) @Pattern(regexp = "\\P{Cntrl}*") String name, @NotBlank @Size(max = 2000) @Pattern(regexp = "[^\\x00]*") String description, @NotNull @Positive @Max(99_999_999) Long priceCents, @NotNull Boolean active) {
    public UpdateProductRequest {
        name = name == null ? null : name.trim();
    }
}
