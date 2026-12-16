package com.arthuurdp.ecommerce.auth.account;

import org.springframework.stereotype.Component;

import com.arthuurdp.ecommerce.auth.account.dto.AccountResponse;

@Component
public class AccountMapper {
    public AccountResponse toResponse(Account account) {
        return new AccountResponse(account.getId(), account.getEmail(), account.getRole(), account.getCreatedAt(), account.getUpdatedAt());
    }
}
