package com.arthuurdp.ecommerce.cart.shared.exceptions;

public class CatalogUnavailableException extends RuntimeException {
    public CatalogUnavailableException(Throwable cause) {
        super("Catalog unavailable", cause);
    }
}
