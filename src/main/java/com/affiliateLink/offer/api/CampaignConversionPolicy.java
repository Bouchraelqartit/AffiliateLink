package com.affiliateLink.offer.api;

public record CampaignConversionPolicy(
        Long campaignId,
        Long advertiserId,
        boolean signupAllowed,
        boolean saleAllowed
) {
}