package com.arthuurdp.ecommerce.cart.shared.exceptions;

import java.util.UUID;

public class UnknownProductException extends RuntimeException {
    public UnknownProductException(UUID productId) {
        super("Unknown product: " + productId);
    }
}
