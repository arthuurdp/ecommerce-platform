package com.arthuurdp.ecommerce.auth.token;

import java.time.Instant;

public record IssuedToken(String value, Instant expiresAt) {
}
