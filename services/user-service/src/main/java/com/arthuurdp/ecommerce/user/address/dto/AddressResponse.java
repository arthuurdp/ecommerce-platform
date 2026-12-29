package com.arthuurdp.ecommerce.user.address.dto;

import java.time.Instant;
import java.util.UUID;

public record AddressResponse(UUID id, String recipient, String line1, String line2, String city, String region, String postalCode, String country, Instant createdAt, Instant updatedAt) {
}
