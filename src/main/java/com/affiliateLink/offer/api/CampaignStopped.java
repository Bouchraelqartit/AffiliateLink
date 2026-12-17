package com.affiliateLink.offer.api;

import java.time.Instant;

public record CampaignStopped(Long campaignId, String status, Instant occurredAt) {
}
