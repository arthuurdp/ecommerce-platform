package com.arthuurdp.ecommerce.auth.account.dto;

import java.util.UUID;

import com.arthuurdp.ecommerce.auth.account.Role;

public record AccountResponse(UUID id, String email, Role role) {
}
