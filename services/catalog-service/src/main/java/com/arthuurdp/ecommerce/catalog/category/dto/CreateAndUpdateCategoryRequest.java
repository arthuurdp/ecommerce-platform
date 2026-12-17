package com.arthuurdp.ecommerce.catalog.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAndUpdateCategoryRequest(@NotBlank @Size(max = 80) @Pattern(regexp = "\\P{Cntrl}*") String name) {
    public CreateAndUpdateCategoryRequest {
        name = name == null ? null : name.trim();
    }
}
