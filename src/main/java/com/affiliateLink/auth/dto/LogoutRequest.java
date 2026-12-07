package com.affiliateLink.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LogoutRequest(
        @NotBlank
        @Size(max = 4096)
        String refreshToken
) {
    @Override
    public String toString() {
        return "LogoutRequest[redacted]";
    }
}
