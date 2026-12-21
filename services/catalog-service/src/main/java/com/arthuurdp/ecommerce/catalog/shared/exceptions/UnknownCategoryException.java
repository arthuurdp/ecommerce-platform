package com.arthuurdp.ecommerce.catalog.shared.exceptions;

import java.util.UUID;

public class UnknownCategoryException extends RuntimeException {
    public UnknownCategoryException(UUID categoryId) {
        super("Category not found: " + categoryId);
    }
}
