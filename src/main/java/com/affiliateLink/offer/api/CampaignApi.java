package com.affiliateLink.offer.api;

public interface CampaignApi {

    boolean isCampaignActive(Long campaignId);

    CampaignTrackingTarget getTrackingTarget(Long campaignId);

    CampaignConversionPolicy getConversionPolicy(Long campaignId);

    CampaignPayoutTerms getPayoutTermsForUpdate(Long campaignId);
}