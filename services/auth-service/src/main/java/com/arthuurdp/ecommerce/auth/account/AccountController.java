package com.arthuurdp.ecommerce.auth.account;

import java.net.URI;
import java.util.Optional;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import com.arthuurdp.ecommerce.auth.account.dto.AccountResponse;
import com.arthuurdp.ecommerce.auth.account.dto.RegisterRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/v1/auth")
public class AccountController {
    private final RegistrationService registrationService;
    private final AccountRepository accountRepository;
    private final AccountMapper accountMapper;

    public AccountController(RegistrationService registrationService, AccountRepository accountRepository, AccountMapper accountMapper) {
        this.registrationService = registrationService;
        this.accountRepository = accountRepository;
        this.accountMapper = accountMapper;
    }

    @PostMapping("/register")
    public ResponseEntity<AccountResponse> register(@Valid @RequestBody RegisterRequest request) {
        Account account = registrationService.register(request.email(), request.password(), Role.CUSTOMER);
        return ResponseEntity.created(URI.create("/v1/auth/accounts/" + account.getId())).body(accountMapper.toResponse(account));
    }

    @GetMapping("/me")
    public AccountResponse me(@AuthenticationPrincipal Jwt jwt) {
        return accountId(jwt).flatMap(accountRepository::findById).map(accountMapper::toResponse).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private static Optional<UUID> accountId(Jwt jwt) {
        try {
            return Optional.of(UUID.fromString(jwt.getSubject()));
        } catch (IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }
}
