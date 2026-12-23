package com.arthuurdp.ecommerce.auth.account;

import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.arthuurdp.ecommerce.auth.account.event.UserRegistered;
import com.arthuurdp.ecommerce.auth.outbox.Outbox;
import com.arthuurdp.ecommerce.auth.shared.exceptions.EmailAlreadyRegisteredException;

@Service
public class RegistrationService {
    private final AccountRepository accountRepository;
    private final PasswordEncoder passwordEncoder;
    private final Outbox outbox;

    public RegistrationService(AccountRepository accountRepository, PasswordEncoder passwordEncoder, Outbox outbox) {
        this.accountRepository = accountRepository;
        this.passwordEncoder = passwordEncoder;
        this.outbox = outbox;
    }

    public static String normalizeEmail(String raw) {
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    @Transactional
    public Account register(String email, String rawPassword, Role role) {
        String normalized = normalizeEmail(email);
        if (accountRepository.existsByEmail(normalized)) {
            throw new EmailAlreadyRegisteredException(normalized);
        }
        Account account = new Account(normalized, passwordEncoder.encode(rawPassword), role);
        try {
            accountRepository.saveAndFlush(account);
        } catch (DataIntegrityViolationException e) {
            throw new EmailAlreadyRegisteredException(normalized);
        }
        outbox.publish("auth.events", account.getId().toString(), "UserRegistered", new UserRegistered(account.getId(), account.getEmail()));
        return account;
    }
}
