package com.affiliateLink.auth.dto;

import com.affiliateLink.auth.entity.Role;

import java.time.Instant;

public record RegistrationResponse(
        Long accountId,
        Long profileId,
        String email,
        Role role,
        String profileStatus,
        Instant createdAt
) {
}