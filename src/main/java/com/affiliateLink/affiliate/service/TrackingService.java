package com.affiliateLink.affiliate.service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.Participation;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ParticipationRepository;
import com.affiliateLink.affiliate.security.IpHasher;
import com.affiliateLink.common.AfterCommit;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.common.event.BudgetEpuise;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignTrackingTarget;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;
import com.affiliateLink.affiliate.config.AffiliateProperties;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class TrackingService {

    private static final Logger log = LoggerFactory.getLogger(TrackingService.class);

    private final AffiliateProperties properties;

    private final ParticipationRepository participationRepository;
    private final ClickRepository clickRepository;
    private final CampaignApi campaignApi;
    private final IpHasher ipHasher;
    private final Clock clock;
    private final BudgetService budgetService;
    private final CommissionRepository commissionRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final Counter billableClicks;
    private final Counter nonBillableClicks;

    public TrackingService(
            ParticipationRepository participationRepository,
            ClickRepository clickRepository,
            CampaignApi campaignApi,
            IpHasher ipHasher,
            Clock clock,
            BudgetService budgetService,
            CommissionRepository commissionRepository,
            ApplicationEventPublisher eventPublisher,
            AffiliateProperties properties,
            MeterRegistry meterRegistry
    ) {
        this.participationRepository = participationRepository;
        this.clickRepository = clickRepository;
        this.campaignApi = campaignApi;
        this.ipHasher = ipHasher;
        this.clock = clock;
        this.budgetService = budgetService;
        this.commissionRepository = commissionRepository;
        this.eventPublisher = eventPublisher;
        this.billableClicks = meterRegistry.counter("affiliate.clics", "facturable", "true");
        this.nonBillableClicks = meterRegistry.counter("affiliate.clics", "facturable", "false");
        this.properties = properties;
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
        Instant cutoff = now.minus(properties.billableClickDelay());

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

        AfterCommit.run(() ->
                (savedClick.isBillable() ? billableClicks : nonBillableClicks).increment());

        boolean billable = savedClick.isBillable();
        AfterCommit.run(() -> log.atInfo()
                .addKeyValue("event", "click_recorded")
                .addKeyValue("facturable", billable)
                .log("Click recorded"));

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
        AfterCommit.run(() -> log.atInfo()
                .addKeyValue("event", "commission_created")
                .addKeyValue("modele", "CPC")
                .log("Commission created"));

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