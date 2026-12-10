package com.arthuurdp.ecommerce.auth.account;

import com.arthuurdp.ecommerce.auth.support.AbstractIntegrationTest;
import com.arthuurdp.ecommerce.auth.support.AuthApi.Tokens;
import com.arthuurdp.ecommerce.auth.support.AuthApi;
import com.arthuurdp.ecommerce.auth.support.TestKeys;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MeEndpointTest extends AbstractIntegrationTest {
    @Autowired
    MockMvc mvc;

    @Autowired
    AccountRepository accounts;

    AuthApi api;
    Tokens tokens;

    @BeforeEach
    void setUp() throws Exception {
        api = new AuthApi(mvc);
        tokens = api.registerAndLogin("alice@example.com", "correct-horse-1");
    }

    @Test
    void meReturnsCurrentAccount() throws Exception {
        api.me("Bearer " + tokens.accessToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void meWithoutTokenIs401() throws Exception {
        api.me(null).andExpect(status().isUnauthorized());
    }

    @Test
    void meWithTamperedTokenIs401() throws Exception {
        String token = tokens.accessToken();
        char last = token.charAt(token.length() - 2);
        String tampered = token.substring(0, token.length() - 2) + (last == 'A' ? 'B' : 'A') + token.charAt(token.length() - 1);

        api.me("Bearer " + tampered).andExpect(status().isUnauthorized());
    }

    @Test
    void meWithTokenFromAnotherKeyIs401() throws Exception {
        String token = sign(TestKeys.otherKeyPair(), Instant.now(), Instant.now().plus(Duration.ofMinutes(15)));

        api.me("Bearer " + token).andExpect(status().isUnauthorized());
    }

    @Test
    void meWithExpiredTokenIs401() throws Exception {
        Instant issuedAt = Instant.now().minus(Duration.ofHours(2));
        String token = sign(TestKeys.keyPair(), issuedAt, issuedAt.plus(Duration.ofMinutes(15)));

        api.me("Bearer " + token).andExpect(status().isUnauthorized());
    }

    @Test
    void meWithMalformedHeaderIs401() throws Exception {
        api.me("Bearer x.y").andExpect(status().isUnauthorized());
    }

    private String sign(KeyPair keyPair, Instant issuedAt, Instant expiresAt) {
        Account account = accounts.findByEmail("alice@example.com").orElseThrow();
        RSAKey key = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic()).privateKey((RSAPrivateKey) keyPair.getPrivate()).keyID("dev-1").build();
        NimbusJwtEncoder encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("http://auth-service")
                .subject(account.getId().toString())
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .claim("email", account.getEmail())
                .claim("roles", List.of("CUSTOMER"))
                .build();
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).keyId("dev-1").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
