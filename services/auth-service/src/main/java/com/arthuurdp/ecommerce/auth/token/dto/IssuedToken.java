package com.arthuurdp.ecommerce.auth.token.dto;

import java.time.Instant;

public record IssuedToken(String value, Instant expiresAt) {
}
