package com.arthuurdp.ecommerce.auth.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final RegistrationService registrationService;
    private final AccountRepository accounts;
    private final String email;
    private final String password;

    public AdminBootstrap(RegistrationService registrationService, AccountRepository accounts, @Value("${auth.admin.email:}") String email, @Value("${auth.admin.password:}") String password) {
        this.registrationService = registrationService;
        this.accounts = accounts;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (email.isBlank() || password.isBlank()) {
            return;
        }
        String normalized = RegistrationService.normalizeEmail(email);
        if (accounts.existsByEmail(normalized)) {
            return;
        }
        registrationService.register(normalized, password, Role.ADMIN);
        log.info("Created admin account {}", normalized);
    }
}
