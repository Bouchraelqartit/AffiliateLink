package com.affiliateLink.offer.api;

import java.math.BigDecimal;

public record CampaignSummary(
        Long campaignId,
        String name,
        BigDecimal budget
) {
}