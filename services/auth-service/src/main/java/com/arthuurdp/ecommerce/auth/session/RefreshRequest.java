package com.arthuurdp.ecommerce.auth.session;

import jakarta.validation.constraints.NotBlank;

public record RefreshRequest(@NotBlank String refreshToken) {
}
