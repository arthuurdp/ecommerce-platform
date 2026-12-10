package com.arthuurdp.ecommerce.auth.token;

import com.arthuurdp.ecommerce.auth.account.Account;
import com.arthuurdp.ecommerce.auth.session.InvalidRefreshTokenException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {
    private static final int TOKEN_BYTES = 32;

    private final RefreshTokenRepository tokens;
    private final JwtProperties properties;
    private final SecureRandom random = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository tokens, JwtProperties properties) {
        this.tokens = tokens;
        this.properties = properties;
    }

    public record Rotation(Account account, String newRawToken) {
    }

    @Transactional
    public String create(Account account, UUID familyId) {
        String raw = newRawToken();
        tokens.save(new RefreshToken(account, familyId, hash(raw), Instant.now().plus(properties.refreshTokenTtl())));
        return raw;
    }

    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Rotation rotate(String rawToken) {
        Instant now = Instant.now();
        RefreshToken current = tokens.findByTokenHash(hash(rawToken)).orElseThrow(InvalidRefreshTokenException::new);
        if (current.isRevoked()) {
            tokens.revokeFamily(current.getFamilyId(), now);
            throw new InvalidRefreshTokenException();
        }
        if (current.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }
        String raw = newRawToken();
        RefreshToken next = tokens.save(new RefreshToken(current.getAccount(), current.getFamilyId(), hash(raw), now.plus(properties.refreshTokenTtl())));
        current.revoke(now, next.getId());
        return new Rotation(current.getAccount(), raw);
    }

    @Transactional
    public void revokeFamily(String rawToken) {
        tokens.findByTokenHash(hash(rawToken)).ifPresent(token -> tokens.revokeFamily(token.getFamilyId(), Instant.now()));
    }

    private String newRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
