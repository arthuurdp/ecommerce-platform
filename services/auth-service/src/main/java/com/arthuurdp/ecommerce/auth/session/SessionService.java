package com.arthuurdp.ecommerce.auth.session;

import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.arthuurdp.ecommerce.auth.account.Account;
import com.arthuurdp.ecommerce.auth.account.AccountRepository;
import com.arthuurdp.ecommerce.auth.account.RegistrationService;
import com.arthuurdp.ecommerce.auth.security.PasswordBytes;
import com.arthuurdp.ecommerce.auth.session.dto.TokenResponse;
import com.arthuurdp.ecommerce.auth.session.exception.InvalidCredentialsException;
import com.arthuurdp.ecommerce.auth.token.AccessTokenService;
import com.arthuurdp.ecommerce.auth.token.RefreshTokenService;
import com.arthuurdp.ecommerce.auth.token.config.JwtProperties;
import com.arthuurdp.ecommerce.auth.token.dto.Rotation;

@Service
public class SessionService {
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;
    private final long accessTokenSeconds;
    private final String dummyHash;

    public SessionService(AccountRepository accountRepository, PasswordEncoder passwordEncoder, AccessTokenService accessTokenService, RefreshTokenService refreshTokenService, JwtProperties jwtProperties) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
        this.accessTokenSeconds = jwtProperties.accessTokenTtl().toSeconds();
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public TokenResponse login(String email, String rawPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > PasswordBytes.MAX_BYTES) {
            throw new InvalidCredentialsException();
        }
        Optional<Account> account = accountRepository.findByEmail(RegistrationService.normalizeEmail(email));
        String hash = account.map(Account::getPasswordHash).orElse(dummyHash);
        boolean matches = passwordEncoder.matches(rawPassword, hash);
        if (account.isEmpty() || !matches) {
            throw new InvalidCredentialsException();
        }
        return issue(account.get(), refreshTokenService.create(account.get(), UUID.randomUUID()));
    }

    public TokenResponse refresh(String rawRefreshToken) {
        Rotation rotation = refreshTokenService.rotate(rawRefreshToken);
        return issue(rotation.account(), rotation.newRawToken());
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeFamily(rawRefreshToken);
    }

    private TokenResponse issue(Account account, String rawRefreshToken) {
        return new TokenResponse(accessTokenService.issue(account).value(), rawRefreshToken, "Bearer", accessTokenSeconds);
    }
}
