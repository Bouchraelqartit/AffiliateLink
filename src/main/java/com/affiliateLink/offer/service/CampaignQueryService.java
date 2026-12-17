package com.affiliateLink.offer.service;

import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.profile.api.ProfileApi;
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

    private final ProfileApi profileApi;

    public CampaignQueryService(CampaignRepository campaignRepository, ProfileApi profileApi) {
        this.campaignRepository = campaignRepository;
        this.profileApi = profileApi;
    }

    @Override
    public boolean isCampaignActive(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);

        return spendAllowed(campaign);
    }

    @Override
    public CampaignTrackingTarget getTrackingTarget(Long campaignId) {
        Campaign campaign = findCampaign(campaignId);

        return new CampaignTrackingTarget(
                campaign.getId(),
                campaign.getOffer().getLandingUrl(),
                spendAllowed(campaign)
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

        return payoutTerms(campaign);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, readOnly = false)
    public CampaignPayoutTerms getActivePayoutTermsForUpdate(Long campaignId) {
        Campaign campaign = campaignRepository.findByIdForBudgetUpdate(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campaign not found with id: " + campaignId));
        if (!spendAllowed(campaign)) {
            throw new BusinessConflictException("The campaign or its advertiser is not ACTIVE");
        }
        return payoutTerms(campaign);
    }

    private boolean spendAllowed(Campaign campaign) {
        return campaign.getStatus() == CampaignStatus.ACTIVE
                && profileApi.isAdvertiserActive(campaign.getOffer().getAdvertiserId());
    }

    private CampaignPayoutTerms payoutTerms(Campaign campaign) {
        CampaignPayoutModel model = CampaignPayoutModel.valueOf(campaign.getPayoutModel().name());
        return new CampaignPayoutTerms(campaign.getId(), campaign.getBudget(), model, campaign.getPayoutValue());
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