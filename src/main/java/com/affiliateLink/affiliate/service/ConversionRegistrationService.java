package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.entity.Click;
import com.affiliateLink.affiliate.entity.Conversion;
import com.affiliateLink.affiliate.mapper.ConversionMapper;
import com.affiliateLink.affiliate.repository.ClickRepository;
import com.affiliateLink.affiliate.repository.ConversionRepository;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignConversionPolicy;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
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

    public ConversionRegistrationService(
            ConversionRepository conversionRepository,
            ClickRepository clickRepository,
            CampaignApi campaignApi,
            ConversionMapper conversionMapper,
            Clock clock
    ) {
        this.conversionRepository = conversionRepository;
        this.clickRepository = clickRepository;
        this.campaignApi = campaignApi;
        this.conversionMapper = conversionMapper;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public ConversionResult register(
            Long advertiserId,
            String orderId,
            PostbackRequest request
    ) {
        // 1. Chercher le doublon avant les autres contrôles.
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

        // 2. Retrouver le clic.
        Click click = clickRepository.findById(request.clickId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Click not found"
                ));

        // 3. Vérifier à quel advertiser appartient sa campagne.
        CampaignConversionPolicy policy =
                campaignApi.getConversionPolicy(
                        click.getParticipation().getCampaignId()
                );

        if (!Objects.equals(policy.advertiserId(), advertiserId)) {
            throw new AccessDeniedException(
                    "The click does not belong to your campaigns"
            );
        }

        // 4. Vérifier la fenêtre d'attribution de trente jours.
        Instant now = clock.instant();

        if (click.getCreatedAt()
                .plus(ATTRIBUTION_WINDOW)
                .isBefore(now)) {
            throw new BusinessConflictException(
                    "The click attribution window has expired"
            );
        }

        // 5. Vérifier la compatibilité du type de conversion.
        boolean allowed = switch (request.type()) {
            case SIGNUP -> policy.signupAllowed();
            case SALE -> policy.saleAllowed();
        };

        if (!allowed) {
            throw new BusinessConflictException(
                    "Conversion type is not compatible with the campaign"
            );
        }

        // 6. Enregistrer la nouvelle conversion.
        Conversion conversion = new Conversion(
                click,
                advertiserId,
                orderId,
                request.type(),
                now
        );

        Conversion saved =
                conversionRepository.saveAndFlush(conversion);

        return new ConversionResult(
                conversionMapper.toResponse(saved),
                true
        );
    }
}