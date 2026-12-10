package com.arthuurdp.ecommerce.auth.session;

public class InvalidCredentialsException extends RuntimeException {
    public InvalidCredentialsException() {
        super("The email or password is incorrect.");
    }
}
