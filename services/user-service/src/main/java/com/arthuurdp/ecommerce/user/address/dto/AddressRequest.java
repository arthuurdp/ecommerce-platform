package com.arthuurdp.ecommerce.user.address.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AddressRequest(@NotBlank @Size(max = 120) @Pattern(regexp = "\\P{Cntrl}*") String recipient, @NotBlank @Size(max = 200) @Pattern(regexp = "\\P{Cntrl}*") String line1, @Size(max = 200) @Pattern(regexp = "\\P{Cntrl}*") String line2, @NotBlank @Size(max = 100) @Pattern(regexp = "\\P{Cntrl}*") String city, @Size(max = 100) @Pattern(regexp = "\\P{Cntrl}*") String region, @NotBlank @Size(max = 20) @Pattern(regexp = "\\P{Cntrl}*") String postalCode, @NotBlank @Pattern(regexp = "[A-Z]{2}") String country) {
    public AddressRequest {
        recipient = trim(recipient);
        line1 = trim(line1);
        line2 = trim(line2);
        city = trim(city);
        region = trim(region);
        postalCode = trim(postalCode);
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }
}
