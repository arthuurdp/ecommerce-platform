package com.arthuurdp.ecommerce.auth.session;

public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {
}
