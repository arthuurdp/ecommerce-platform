package com.arthuurdp.ecommerce.auth.session;

import com.arthuurdp.ecommerce.auth.account.Account;
import com.arthuurdp.ecommerce.auth.account.AccountRepository;
import com.arthuurdp.ecommerce.auth.account.RegistrationService;
import com.arthuurdp.ecommerce.auth.security.PasswordBytes;
import com.arthuurdp.ecommerce.auth.token.AccessTokenService;
import com.arthuurdp.ecommerce.auth.token.JwtProperties;
import com.arthuurdp.ecommerce.auth.token.RefreshTokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

@Service
public class SessionService {
    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokens;
    private final RefreshTokenService refreshTokens;
    private final long accessTokenSeconds;
    private final String dummyHash;

    public SessionService(AccountRepository accounts, PasswordEncoder passwordEncoder, AccessTokenService accessTokens, RefreshTokenService refreshTokens, JwtProperties properties) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.accessTokens = accessTokens;
        this.refreshTokens = refreshTokens;
        this.accessTokenSeconds = properties.accessTokenTtl().toSeconds();
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public TokenResponse login(String email, String rawPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > PasswordBytes.MAX_BYTES) {
            throw new InvalidCredentialsException();
        }
        Optional<Account> account = accounts.findByEmail(RegistrationService.normalizeEmail(email));
        String hash = account.map(Account::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(rawPassword, hash);
        if (account.isEmpty() || !matches) {
            throw new InvalidCredentialsException();
        }
        return issue(account.get(), refreshTokens.create(account.get(), UUID.randomUUID()));
    }

    public TokenResponse refresh(String rawRefreshToken) {
        RefreshTokenService.Rotation rotation = refreshTokens.rotate(rawRefreshToken);
        return issue(rotation.account(), rotation.newRawToken());
    }

    public void logout(String rawRefreshToken) {
        refreshTokens.revokeFamily(rawRefreshToken);
    }

    private TokenResponse issue(Account account, String rawRefreshToken) {
        return new TokenResponse(accessTokens.issue(account).value(), rawRefreshToken, "Bearer", accessTokenSeconds);
    }
}
