package com.affiliateLink.offer.api;

public record CampaignTrackingTarget(
        Long campaignId,
        String landingUrl,
        boolean active
) {
}