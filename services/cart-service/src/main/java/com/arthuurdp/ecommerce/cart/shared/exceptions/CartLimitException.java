package com.arthuurdp.ecommerce.cart.shared.exceptions;

public class CartLimitException extends RuntimeException {
    private final String title;

    public CartLimitException(String title, String message) {
        super(message);
        this.title = title;
    }

    public String getTitle() {
        return title;
    }
}
