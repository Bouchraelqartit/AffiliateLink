package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.mapper.ParticipationMapper;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.profile.api.ProfileApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@Transactional
public class ParticipationService {

    private final CurrentUserApi currentUser;
    private final ProfileApi profileApi;
    private final CampaignApi campaignApi;
    private final ParticipationRepository participationRepository;
    private final ParticipationMapper participationMapper;
    private final String publicBaseUrl;

    public ParticipationService(
            CurrentUserApi currentUser,
            ProfileApi profileApi,
            CampaignApi campaignApi,
            ParticipationRepository participationRepository,
            ParticipationMapper participationMapper,
            @Value("${app.affiliate.public-base-url:http://localhost:8080}")
            String publicBaseUrl
    ) {
        this.currentUser = currentUser;
        this.profileApi = profileApi;
        this.campaignApi = campaignApi;
        this.participationRepository = participationRepository;
        this.participationMapper = participationMapper;
        this.publicBaseUrl = publicBaseUrl;
    }

    public ParticipationResponse joinCampaign(Long campaignId) {
        Long publisherId = currentUser.requirePublisherProfileId();

        if (!profileApi.isProfileActive(publisherId)) {
            throw new BusinessConflictException(
                    "Only an ACTIVE publisher can join a campaign"
            );
        }

        if (!campaignApi.isCampaignActive(campaignId)) {
            throw new BusinessConflictException(
                    "The campaign is not ACTIVE"
            );
        }

        if (participationRepository.existsByPublisherIdAndCampaignId(publisherId, campaignId)) {
            throw new BusinessConflictException(
                    "The publisher already participates in this campaign"
            );
        }

        Participation participation =
                new Participation(publisherId, campaignId);

        Participation saved =
                participationRepository.saveAndFlush(participation);

        String affiliateLink = UriComponentsBuilder
                .fromUriString(publicBaseUrl)
                .pathSegment("r", saved.getCode())
                .build()
                .toUriString();

        return participationMapper.toResponse(saved, affiliateLink);
    }
}