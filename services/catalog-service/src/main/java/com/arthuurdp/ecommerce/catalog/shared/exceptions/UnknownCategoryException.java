package com.arthuurdp.ecommerce.catalog.shared.exceptions;

public class UnknownCategoryException extends RuntimeException {
    private String categoryId;

    public UnknownCategoryException(String categoryId) {
        super("Category not found: " + categoryId);
        this.categoryId = categoryId;
    }

    public String getCategoryId() {
        return categoryId;
    }
}
