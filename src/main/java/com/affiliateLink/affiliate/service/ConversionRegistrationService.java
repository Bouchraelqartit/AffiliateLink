package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.Conversion;
import com.affiliateLink.affiliate.mapper.ConversionMapper;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.common.event.BudgetEpuise;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignConversionPolicy;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

@Service
public class ConversionRegistrationService {

    private static final Duration ATTRIBUTION_WINDOW =
            Duration.ofDays(30);

    private final ConversionRepository conversionRepository;
    private final ClickRepository clickRepository;
    private final CampaignApi campaignApi;
    private final ConversionMapper conversionMapper;
    private final Clock clock;
    private final BudgetService budgetService;
    private final CommissionRepository commissionRepository;
    private final ApplicationEventPublisher eventPublisher;

    public ConversionRegistrationService(
            ConversionRepository conversionRepository,
            ClickRepository clickRepository,
            CampaignApi campaignApi,
            ConversionMapper conversionMapper,
            Clock clock,
            BudgetService budgetService,
            CommissionRepository commissionRepository,
            ApplicationEventPublisher eventPublisher
    ) {
        this.conversionRepository = conversionRepository;
        this.clickRepository = clickRepository;
        this.campaignApi = campaignApi;
        this.conversionMapper = conversionMapper;
        this.clock = clock;
        this.budgetService = budgetService;
        this.commissionRepository = commissionRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(
            propagation = Propagation.REQUIRES_NEW,
            isolation = Isolation.READ_COMMITTED
    )
    public ConversionResult register(
            Long advertiserId,
            String orderId,
            PostbackRequest request
    ) {
        // Étapes 5–6 : idempotence avant les autres contrôles.
        Optional<Conversion> existing =
                conversionRepository.findByAdvertiserIdAndOrderId(
                        advertiserId,
                        orderId
                );

        if (existing.isPresent()) {
            return new ConversionResult(
                    conversionMapper.toResponse(existing.get()),
                    false
            );
        }

        // Étapes 7–8 : retrouver le clic.
        Click click = clickRepository.findById(request.clickId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Click not found"
                ));

        Long campaignId =
                click.getParticipation().getCampaignId();

        // Étape 9 : contrôler le propriétaire.
        CampaignConversionPolicy policy =
                campaignApi.getConversionPolicy(campaignId);

        if (!Objects.equals(policy.advertiserId(), advertiserId)) {
            throw new AccessDeniedException(
                    "The click does not belong to your campaigns"
            );
        }

        // Étape 10 : vérifier les trente jours.
        Instant now = clock.instant();

        if (click.getCreatedAt()
                .plus(ATTRIBUTION_WINDOW)
                .isBefore(now)) {
            throw new BusinessConflictException(
                    "The click attribution window has expired"
            );
        }

        // Étape 11 : vérifier le type de conversion.
        boolean allowed = switch (request.type()) {
            case SIGNUP -> policy.signupAllowed();
            case SALE -> policy.saleAllowed();
        };

        if (!allowed) {
            throw new BusinessConflictException(
                    "Conversion type is not compatible with the campaign"
            );
        }

        // Étapes 12–14 : calcul et contrôle du budget sous verrou.
        BudgetReservation reservation =
                budgetService.reserveForConversion(
                        campaignId,
                        request.type(),
                        request.saleAmount()
                );

        // Étape 15 : enregistrer conversion et commission.
        Conversion conversion = new Conversion(
                click,
                advertiserId,
                orderId,
                request.type(),
                request.saleAmount(),
                now
        );

        Conversion saved =
                conversionRepository.saveAndFlush(conversion);

        Commission commission = Commission.forConversion(
                saved,
                reservation.amount(),
                now
        );

        commissionRepository.saveAndFlush(commission);

        // Étape 16 : signaler l'épuisement du budget.
        if (reservation.exhausted()) {
            eventPublisher.publishEvent(new BudgetEpuise(
                    campaignId,
                    reservation.remainingBudget(),
                    clock.instant()
            ));
        }

        return new ConversionResult(
                conversionMapper.toResponse(saved),
                true
        );
    }
}