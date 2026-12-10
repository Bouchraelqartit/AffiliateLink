package com.affiliateLink.affiliate.dto;

import com.affiliateLink.affiliate.entity.ConversionType;

import java.time.Instant;
import java.util.UUID;

public record ConversionResponse(
        Long id,
        UUID clickId,
        Long advertiserId,
        String orderId,
        ConversionType type,
        Instant createdAt
) {
}