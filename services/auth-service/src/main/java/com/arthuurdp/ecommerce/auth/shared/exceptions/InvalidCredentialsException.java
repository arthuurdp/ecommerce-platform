package com.arthuurdp.ecommerce.auth.shared.exceptions;

public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException() {
        super("The email or password is incorrect.");
    }
}
