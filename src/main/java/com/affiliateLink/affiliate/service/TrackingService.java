package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.affiliate.security.IpHasher;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.common.event.BudgetEpuise;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignTrackingTarget;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class TrackingService {

    private static final Duration DEDUP_WINDOW =
            Duration.ofMinutes(10);

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final CampaignApi campaignApi;
    private final IpHasher ipHasher;
    private final Clock clock;
    private final BudgetService budgetService;
    private final CommissionRepository commissionRepository;
    private final ApplicationEventPublisher eventPublisher;

    public TrackingService(
            ParticipationRepository participationRepository,
            ClickRepository clickRepository,
            CampaignApi campaignApi,
            IpHasher ipHasher,
            Clock clock,
            BudgetService budgetService,
            CommissionRepository commissionRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.campaignApi = campaignApi;
        this.ipHasher = ipHasher;
        this.clock = clock;
        this.budgetService = budgetService;
        this.commissionRepository = commissionRepository;
        this.eventPublisher = eventPublisher;
    }

    public URI track(String code, String ipAddress) {
        Long campaignId = participationRepository.findCampaignIdByCode(code)
                .orElseThrow(() -> new ResourceNotFoundException("Affiliate link not found or inactive"));
        // Every writer locks the campaign before locking a participation.
        try {
            campaignApi.getActivePayoutTermsForUpdate(campaignId);
        } catch (BusinessConflictException exception) {
            throw new ResourceNotFoundException("The campaign is not active");
        }

        Participation participation = participationRepository
                .findByCodeForTracking(code)
                .filter(Participation::isActive)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Affiliate link not found or inactive"
                ));

        CampaignTrackingTarget target =
                campaignApi.getTrackingTarget(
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

        Click click = new Click(
                participation,
                ipHash,
                !recentBillableClick,
                now
        );

        Click savedClick = clickRepository.saveAndFlush(click);

        registerCpcCommission(savedClick, now);

        return UriComponentsBuilder.fromUri(landingUri)
                .replaceQueryParam(
                        "aff_click_id",
                        savedClick.getId().toString()
                )
                .build(true)
                .toUri();
    }

    private void registerCpcCommission(
            Click click,
            Instant createdAt
    ) {
        if (!click.isBillable()) {
            return;
        }

        Long campaignId =
                click.getParticipation().getCampaignId();

        Optional<BudgetReservation> prepared;

        try {
            prepared = budgetService.reserveForClick(campaignId);
        } catch (BusinessConflictException exception) {
            throw new ResourceNotFoundException(
                    "The campaign cannot fund another click"
            );
        }

        if (prepared.isEmpty()) {
            return;
        }

        BudgetReservation reservation = prepared.get();

        Commission commission = Commission.forClick(
                click,
                reservation.amount(),
                createdAt
        );

        commissionRepository.saveAndFlush(commission);

        if (reservation.exhausted()) {
            eventPublisher.publishEvent(new BudgetEpuise(
                    campaignId,
                    reservation.remainingBudget(),
                    clock.instant()
            ));
        }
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

        boolean httpUrl =
                "http".equalsIgnoreCase(uri.getScheme())
                        || "https".equalsIgnoreCase(uri.getScheme());

        if (!httpUrl || uri.getHost() == null) {
            throw new BusinessConflictException(
                    "The offer landing URL must be an absolute HTTP or HTTPS URL"
            );
        }

        return URI.create(uri.toASCIIString());
    }
}