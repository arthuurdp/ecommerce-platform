package com.arthuurdp.ecommerce.catalog.category;

import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.catalog.category.dto.CategoryResponse;

@Component
public class CategoryMapper {
    public CategoryResponse toResponse(Category category) {
        return new CategoryResponse(
                category.getId(),
                category.getName(),
                category.isActive(),
                category.getCreatedAt(),
                category.getUpdatedAt()
        );
    }
}
