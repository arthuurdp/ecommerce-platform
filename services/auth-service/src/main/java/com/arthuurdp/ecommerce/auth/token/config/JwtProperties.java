package com.arthuurdp.ecommerce.auth.token.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;

@ConfigurationProperties("auth.jwt")
public record JwtProperties(Path privateKeyPath, Path publicKeyPath, String keyId, String issuer, Duration accessTokenTtl, Duration refreshTokenTtl) {
}
