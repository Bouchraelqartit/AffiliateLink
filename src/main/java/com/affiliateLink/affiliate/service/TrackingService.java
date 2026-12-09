package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.affiliate.security.IpHasher;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignTrackingTarget;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
@Transactional
public class TrackingService {

    private static final Duration DEDUP_WINDOW = Duration.ofMinutes(10);

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final CampaignApi campaignApi;
    private final IpHasher ipHasher;
    private final Clock clock;

    public TrackingService(
            ParticipationRepository participationRepository,
            ClickRepository clickRepository,
            CampaignApi campaignApi,
            IpHasher ipHasher,
            Clock clock
    ) {
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.campaignApi = campaignApi;
        this.ipHasher = ipHasher;
        this.clock = clock;
    }

    public URI track(String code, String ipAddress) {
        Participation participation = participationRepository
                .findByCodeForTracking(code)
                .filter(Participation::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Affiliate link not found or inactive"
                ));

        CampaignTrackingTarget target = campaignApi.getTrackingTarget(
                participation.getCampaignId()
        );

        if (!target.active()) {
            throw new ResourceNotFoundException(
                    "The campaign is not active"
            );
        }

        URI landingUri = parseLandingUrl(target.landingUrl());

        String ipHash = ipHasher.hash(ipAddress);
        Instant now = clock.instant();
        Instant cutoff = now.minus(DEDUP_WINDOW);

        boolean recentBillableClick = clickRepository
                .existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
                        participation.getId(),
                        ipHash,
                        cutoff
                );

        boolean billable = !recentBillableClick;

        Click click = new Click(
                participation,
                ipHash,
                billable,
                now
        );

        Click savedClick = clickRepository.saveAndFlush(click);

        return UriComponentsBuilder.fromUri(landingUri)
                .replaceQueryParam(
                        "aff_click_id",
                        savedClick.getId().toString()
                )
                .build(true)
                .toUri();
    }

    private URI parseLandingUrl(String landingUrl) {
        if (landingUrl == null || landingUrl.isBlank()) {
            throw new BusinessConflictException(
                    "The offer landing URL is missing"
            );
        }

        final URI uri;

        try {
            uri = URI.create(landingUrl);
        } catch (IllegalArgumentException exception) {
            throw new BusinessConflictException(
                    "The offer landing URL is invalid"
            );
        }

        boolean httpUrl = "http".equalsIgnoreCase(uri.getScheme())
                || "https".equalsIgnoreCase(uri.getScheme());

        if (!httpUrl || uri.getHost() == null) {
            throw new BusinessConflictException(
                    "The offer landing URL must be an absolute HTTP or HTTPS URL"
            );
        }

        return URI.create(uri.toASCIIString());
    }
}