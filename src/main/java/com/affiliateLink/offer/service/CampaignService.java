package com.affiliateLink.offer.service;

import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.common.AfterCommit;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.InvalidStatusTransitionException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.dto.CampaignResponse;
import com.affiliateLink.offer.api.CampaignStopped;
import org.springframework.context.ApplicationEventPublisher;
import java.time.Clock;
import com.affiliateLink.offer.dto.CreateCampaignRequest;
import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.CampaignStatus;
import com.affiliateLink.offer.entity.Offer;
import com.affiliateLink.offer.mapper.CampaignMapper;
import com.affiliateLink.offer.repository.CampaignRepository;
import com.affiliateLink.offer.repository.OfferRepository;
import com.affiliateLink.profile.api.ProfileApi;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional
public class CampaignService {

    private static final Logger log = LoggerFactory.getLogger(CampaignService.class);

    private final CampaignRepository campaignRepository;
    private final OfferRepository offerRepository;
    private final CampaignMapper campaignMapper;
    private final ProfileApi profileApi;
    private final CurrentUserApi currentUser;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public CampaignService(CampaignRepository campaignRepository, OfferRepository offerRepository,
                           CampaignMapper campaignMapper, ProfileApi profileApi,
                           CurrentUserApi currentUser, ApplicationEventPublisher eventPublisher, Clock clock) {
        this.campaignRepository = campaignRepository;
        this.offerRepository = offerRepository;
        this.campaignMapper = campaignMapper;
        this.profileApi = profileApi;
        this.currentUser = currentUser;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public CampaignResponse create(Long offerId, CreateCampaignRequest request) {
        Long advertiserId = currentUser.requireAdvertiserProfileId();
        Offer offer = offerRepository.findById(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found with id: " + offerId));
        requireOwnership(offer, advertiserId);

        if (!profileApi.isAdvertiserActive(offer.getAdvertiserId())) {
            throw new BusinessConflictException("Offer advertiser does not exist or is not ACTIVE");
        }

        Campaign campaign = campaignMapper.toEntity(request);
        offer.addCampaign(campaign);
        Campaign saved = campaignRepository.save(campaign);
        log.info("Campaign created: campaignId={}, offerId={}", saved.getId(), offerId);
        return campaignMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<CampaignResponse> findByStatus(CampaignStatus status) {
        List<Campaign> campaigns;
        if (currentUser.isAdministrator()) {
            campaigns = status == null
                    ? campaignRepository.findAll()
                    : campaignRepository.findByStatus(status);
        } else {
            Long advertiserId = currentUser.requireAdvertiserProfileId();
            campaigns = status == null
                    ? campaignRepository.findByOffer_AdvertiserId(advertiserId)
                    : campaignRepository.findByOffer_AdvertiserIdAndStatus(advertiserId, status);
        }
        return campaigns.stream().map(campaignMapper::toResponse).toList();
    }

    public void updateStatus(Long campaignId, CampaignStatus requestedStatus) {
        Long advertiserId = currentUser.requireAdvertiserProfileId();
        Campaign campaign = (requestedStatus == CampaignStatus.ACTIVE
                ? campaignRepository.findById(campaignId)
                : campaignRepository.findByIdForBudgetUpdate(campaignId))
                .orElseThrow(() -> new ResourceNotFoundException("Campaign not found with id: " + campaignId));
        requireOwnership(campaign.getOffer(), advertiserId);
        if (!profileApi.isAdvertiserActive(advertiserId)) {
            throw new BusinessConflictException("Offer advertiser does not exist or is not ACTIVE");
        }
        if (requestedStatus == null) {
            throw new IllegalArgumentException("Campaign status is required");
        }

        try {
            if (requestedStatus == CampaignStatus.ACTIVE) {
                activateAtomically(campaign);
                return;
            }
            switch (requestedStatus) {
                case PAUSED -> campaign.pause();
                case ENDED -> campaign.end();
                case DRAFT -> throw new BusinessConflictException("A campaign cannot return to DRAFT");
                case ACTIVE -> throw new IllegalStateException("Handled above");
            }
            publishStopped(campaign);
            log.info("Campaign status changed: campaignId={}, status={}", campaignId, requestedStatus);
        } catch (InvalidStatusTransitionException | BusinessConflictException ex) {
            log.warn("Campaign status rejected: id={}, requested={}, reason={}",
                    campaignId, requestedStatus, ex.getMessage());
            throw ex;
        }
    }

    private void requireOwnership(Offer offer, Long advertiserId) {
        if (offer == null || !advertiserId.equals(offer.getAdvertiserId())) {
            throw new AccessDeniedException("Access denied");
        }
    }

    private void activateAtomically(Campaign campaign) {
        Long offerId = campaign.getOffer().getId();
        offerRepository.findByIdForUpdate(offerId)
                .orElseThrow(() -> new ResourceNotFoundException("Offer not found with id: " + offerId));

        List<Campaign> activeCampaigns =
                campaignRepository.findByOffer_IdAndStatus(offerId, CampaignStatus.ACTIVE);

        for (Campaign active : activeCampaigns) {
            if (!active.getId().equals(campaign.getId())) {
                active.pause();
                publishStopped(active);
                log.info("Existing campaign paused before activation: campaignId={}", active.getId());
            }
        }

        campaignRepository.flush();
        campaign.activate();
        log.info("Campaign activated successfully: campaignId={}, offerId={}", campaign.getId(), offerId);
    }

    // Internal suspension event handling also runs without an HTTP security context.
    // This operation is not exposed by a controller.
    public void pauseActiveCampaignsForAdvertiser(Long advertiserId) {
        List<Campaign> activeCampaigns =
                campaignRepository.findAdvertiserCampaignsForUpdate(advertiserId, CampaignStatus.ACTIVE);

        for (Campaign campaign : activeCampaigns) {
            campaign.pause();
            publishStopped(campaign);
            logAutomaticPause("advertiser_suspendu");
        }
    }

    public void pauseForExhaustedBudget(Long campaignId) {
        Campaign campaign = campaignRepository.findByIdForBudgetUpdate(campaignId)
                .orElseThrow(() -> new ResourceNotFoundException("Campaign not found with id: " + campaignId));
        if (campaign.getStatus() == CampaignStatus.ACTIVE) {
            campaign.pause();
            logAutomaticPause("budget_epuise");
        }
        if (campaign.getStatus() != CampaignStatus.ACTIVE) publishStopped(campaign);
    }

    private void logAutomaticPause(String cause) {
        AfterCommit.run(() -> log.atInfo()
                .addKeyValue("event", "campaign_paused")
                .addKeyValue("cause", cause)
                .log("Campaign paused automatically"));
    }

    private void publishStopped(Campaign campaign) {
        eventPublisher.publishEvent(new CampaignStopped(campaign.getId(),
                campaign.getStatus().name(), clock.instant()));
    }
}
