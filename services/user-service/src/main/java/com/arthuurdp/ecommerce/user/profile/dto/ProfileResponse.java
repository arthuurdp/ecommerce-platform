package com.arthuurdp.ecommerce.user.profile.dto;

import java.time.Instant;
import java.util.UUID;

public record ProfileResponse(UUID userId, String fullName, String phone, Instant createdAt, Instant updatedAt) {
}
