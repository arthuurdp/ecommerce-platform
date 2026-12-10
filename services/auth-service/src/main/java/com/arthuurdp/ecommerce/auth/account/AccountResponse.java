package com.arthuurdp.ecommerce.auth.account;

import java.util.UUID;

public record AccountResponse(UUID id, String email, Role role) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getEmail(), account.getRole());
    }
}
