package com.affiliateLink.affiliate.dto;

public record PublisherPerformanceResponse(
        Long participationId,
        Long campaignId,
        boolean active,
        String affiliateLink,
        PerformanceMetrics metrics
) {
}
