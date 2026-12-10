package com.arthuurdp.ecommerce.auth.account.exception;

public class EmailAlreadyRegisteredException extends RuntimeException {
    public EmailAlreadyRegisteredException(String email) {
        super("An account already exists with the email: " + email);
    }
}
