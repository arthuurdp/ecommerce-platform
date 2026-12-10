package com.arthuurdp.ecommerce.auth.session.dto;

public record TokenResponse(String accessToken, String refreshToken, String tokenType, long expiresIn) {
}
