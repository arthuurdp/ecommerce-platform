package com.arthuurdp.ecommerce.inventory.shared.exceptions;

public class ResourceNotFoundException extends RuntimeException {
    private final String resource;

    public ResourceNotFoundException(String resource, String fieldName, Object fieldValue) {
        super(String.format("%s not found with %s : '%s'", resource, fieldName, fieldValue));
        this.resource = resource;
    }

    public String getResource() {
        return resource;
    }
}
