package com.arthuurdp.ecommerce.auth.session;

public class InvalidRefreshTokenException extends RuntimeException {
    public InvalidRefreshTokenException() {
        super("The refresh token is invalid, expired or revoked.");
    }
}
