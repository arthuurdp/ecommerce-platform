package com.arthuurdp.ecommerce.auth.token;

import com.arthuurdp.ecommerce.auth.account.Account;
import com.arthuurdp.ecommerce.auth.account.Role;
import com.arthuurdp.ecommerce.auth.support.TestKeys;
import com.arthuurdp.ecommerce.auth.token.config.JwtConfig;
import com.arthuurdp.ecommerce.auth.token.config.JwtProperties;
import com.arthuurdp.ecommerce.auth.token.dto.IssuedToken;
import com.nimbusds.jose.jwk.RSAKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AccessTokenServiceTest {
    private final JwtProperties properties = new JwtProperties(TestKeys.privateKeyPath(), TestKeys.publicKeyPath(), "dev-1", "http://auth-service", Duration.ofMinutes(15), Duration.ofDays(7));
    private final JwtConfig config = new JwtConfig();
    private final RSAKey rsaKey = config.rsaKey(properties);
    private final JwtDecoder decoder = config.jwtDecoder(rsaKey);
    private final AccessTokenService service = new AccessTokenService(config.jwtEncoder(rsaKey), properties);
    private final Account account = new Account("alice@example.com", "hash", Role.CUSTOMER);

    @BeforeEach
    void giveAccountAnId() {
        ReflectionTestUtils.setField(account, "id", UUID.randomUUID());
    }

    @Test
    void accessTokenCarriesRequiredClaims() {
        Jwt jwt = decoder.decode(service.issue(account).value());

        assertThat(jwt.getSubject()).isEqualTo(account.getId().toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("alice@example.com");
        assertThat(jwt.getClaimAsStringList("roles")).isEqualTo(List.of("CUSTOMER"));
        assertThat(jwt.getIssuer()).hasToString("http://auth-service");
        assertThat(jwt.getHeaders()).containsEntry("kid", "dev-1").containsEntry("alg", "RS256");
    }

    @Test
    void accessTokenLivesFifteenMinutes() {
        IssuedToken token = service.issue(account);
        Jwt jwt = decoder.decode(token.value());

        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofSeconds(900));
        assertThat(token.expiresAt()).isEqualTo(jwt.getExpiresAt());
    }
}
