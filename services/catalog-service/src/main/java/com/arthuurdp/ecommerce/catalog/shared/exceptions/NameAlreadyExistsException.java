package com.arthuurdp.ecommerce.catalog.shared.exceptions;

public class NameAlreadyExistsException extends RuntimeException {
    private final String resource;

    public NameAlreadyExistsException(String resource, String name) {
        super("A " + resource + " with the name '" + name + "' is already registered.");
        this.resource = resource;
    }

    public String getResource() {
        return resource;
    }
}