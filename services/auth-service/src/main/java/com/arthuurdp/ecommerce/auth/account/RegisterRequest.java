package com.arthuurdp.ecommerce.auth.account;

import com.arthuurdp.ecommerce.auth.security.PasswordBytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record RegisterRequest(
        @NotBlank @Email String email,
        @NotBlank @PasswordBytes String password) {

    public RegisterRequest {
        email = email == null ? null : email.trim();
    }
}
