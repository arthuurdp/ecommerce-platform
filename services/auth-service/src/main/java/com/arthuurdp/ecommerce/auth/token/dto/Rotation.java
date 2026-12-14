package com.arthuurdp.ecommerce.auth.token.dto;

import com.arthuurdp.ecommerce.auth.account.Account;

public record Rotation(Account account, String newRawToken) {
}
