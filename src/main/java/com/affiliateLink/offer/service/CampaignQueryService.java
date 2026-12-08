package com.affiliateLink.offer.service;

import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.CampaignStatus;
import com.affiliateLink.offer.repository.CampaignRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class CampaignQueryService implements CampaignApi {

    private final CampaignRepository campaignRepository;

    public CampaignQueryService(CampaignRepository campaignRepository) {
        this.campaignRepository = campaignRepository;
    }

    @Override
    public boolean isCampaignActive(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found with id: " + campaignId
                ));

        return campaign.getStatus() == CampaignStatus.ACTIVE;
    }
}