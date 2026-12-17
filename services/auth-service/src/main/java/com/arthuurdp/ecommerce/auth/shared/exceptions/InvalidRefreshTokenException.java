package com.arthuurdp.ecommerce.auth.shared.exceptions;

public class InvalidRefreshTokenException extends RuntimeException {
    public InvalidRefreshTokenException() {
        super("The refresh token is invalid, expired or revoked.");
    }
}
