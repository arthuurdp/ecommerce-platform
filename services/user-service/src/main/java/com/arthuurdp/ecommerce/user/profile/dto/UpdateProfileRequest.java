package com.arthuurdp.ecommerce.user.profile.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateProfileRequest(@NotBlank @Size(max = 120) @Pattern(regexp = "\\P{Cntrl}*") String fullName, @Pattern(regexp = "\\+[1-9]\\d{6,14}") String phone) {
    public UpdateProfileRequest {
        fullName = fullName == null ? null : fullName.trim();
    }
}