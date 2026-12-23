package com.arthuurdp.ecommerce.auth.account.event;

import java.util.UUID;

public record UserRegistered(UUID userId, String email) {
}
