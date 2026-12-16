package com.affiliateLink.affiliate.dto;

import java.math.BigDecimal;

public record AdvertiserPerformanceResponse(
        Long campaignId,
        String campaignName,
        BigDecimal budget,
        BigDecimal committedBudget,
        BigDecimal remainingBudget,
        PerformanceMetrics metrics
) {
}
