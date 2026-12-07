package com.affiliateLink.auth.dto;

import java.time.Instant;

public record TokenResponse(
        String tokenType,
        String accessToken,
        Instant accessExpiresAt,
        String refreshToken,
        Instant refreshExpiresAt
) {
    @Override
    public String toString() {
        return "TokenResponse[redacted]";
    }
}
