package com.affiliateLink.offer.service;

import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignConversionPolicy;
import com.affiliateLink.offer.api.CampaignTrackingTarget;
import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.CampaignStatus;
import com.affiliateLink.offer.entity.PayoutModel;
import com.affiliateLink.offer.repository.CampaignRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.affiliateLink.offer.api.CampaignPayoutModel;
import com.affiliateLink.offer.api.CampaignPayoutTerms;
import org.springframework.transaction.annotation.Propagation;
import com.affiliateLink.offer.api.CampaignSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;


@Service
@Transactional(readOnly = true)
public class CampaignQueryService implements CampaignApi {

    private final CampaignRepository campaignRepository;

    public CampaignQueryService(CampaignRepository campaignRepository) {
        this.campaignRepository = campaignRepository;
    }

    @Override
    public boolean isCampaignActive(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);

        return campaign.getStatus() == CampaignStatus.ACTIVE;
    }

    @Override
    public CampaignTrackingTarget getTrackingTarget(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);

        return new CampaignTrackingTarget(
                campaign.getId(),
                campaign.getOffer().getLandingUrl(),
                campaign.getStatus() == CampaignStatus.ACTIVE
        );
    }

    @Override
    public CampaignConversionPolicy getConversionPolicy(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);
        PayoutModel model = campaign.getPayoutModel();

        boolean signupAllowed = model == PayoutModel.CPL;

        boolean saleAllowed = model == PayoutModel.CPA_FIXED
                || model == PayoutModel.CPA_PERCENT;

        return new CampaignConversionPolicy(
                campaign.getId(),
                campaign.getOffer().getAdvertiserId(),
                signupAllowed,
                saleAllowed
        );
    }

    @Override
    @Transactional(
            propagation = Propagation.MANDATORY,
            readOnly = false
    )
    public CampaignPayoutTerms getPayoutTermsForUpdate(Long campaignId) {
        Campaign campaign = campaignRepository
                .findByIdForBudgetUpdate(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found with id: " + campaignId
                ));

        CampaignPayoutModel model = switch (campaign.getPayoutModel()) {
            case CPC -> CampaignPayoutModel.CPC;
            case CPL -> CampaignPayoutModel.CPL;
            case CPA_FIXED -> CampaignPayoutModel.CPA_FIXED;
            case CPA_PERCENT -> CampaignPayoutModel.CPA_PERCENT;
        };

        return new CampaignPayoutTerms(
                campaign.getId(),
                campaign.getBudget(),
                model,
                campaign.getPayoutValue()
        );
    }


    @Override
    public Page<CampaignSummary> getAdvertiserCampaigns(
            Long advertiserId,
            Pageable pageable
    ) {
        return campaignRepository
                .findByOffer_AdvertiserId(advertiserId, pageable)
                .map(campaign -> new CampaignSummary(
                        campaign.getId(),
                        campaign.getName(),
                        campaign.getBudget()
                ));
    }


    @Override
    public CampaignSummary getCampaignSummary(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);
        return new CampaignSummary(campaign.getId(), campaign.getName(), campaign.getBudget());
    }

    private Campaign findCampaign(Long campaignId) {
        return campaignRepository.findById(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Campaign not found with id: " + campaignId
                ));
    }
}