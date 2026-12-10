package com.arthuurdp.ecommerce.auth.account;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class RegistrationService {

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(AccountRepository accounts, PasswordEncoder passwordEncoder) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
    }

    public static String normalizeEmail(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public Account register(String email, String rawPassword, Role role) {
        String normalized = normalizeEmail(email);
        if (accounts.existsByEmail(normalized)) {
            throw new EmailAlreadyRegisteredException(normalized);
        }
        Account account = new Account(normalized, passwordEncoder.encode(rawPassword), role);
        try {
            return accounts.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            throw new EmailAlreadyRegisteredException(normalized);
        }
    }
}
