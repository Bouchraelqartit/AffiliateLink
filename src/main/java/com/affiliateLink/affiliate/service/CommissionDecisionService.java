package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.dto.RejectCommissionRequest;
import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.mapper.CommissionMapper;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.common.AfterCommit;
import com.affiliateLink.common.ResourceNotFoundException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignConversionPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Objects;

@Service
@Transactional(isolation = Isolation.READ_COMMITTED)
public class CommissionDecisionService {

    private static final Logger log = LoggerFactory.getLogger(CommissionDecisionService.class);

    private final CommissionRepository commissionRepository;
    private final CurrentUserApi currentUserApi;
    private final CampaignApi campaignApi;
    private final CommissionMapper commissionMapper;
    private final Clock clock;

    public CommissionDecisionService(
            CommissionRepository commissionRepository,
            CurrentUserApi currentUserApi,
            CampaignApi campaignApi,
            CommissionMapper commissionMapper,
            Clock clock
    ) {
        this.commissionRepository = commissionRepository;
        this.currentUserApi = currentUserApi;
        this.campaignApi = campaignApi;
        this.commissionMapper = commissionMapper;
        this.clock = clock;
    }

    public CommissionResponse approve(Long commissionId) {
        Long advertiserId =
                currentUserApi.requireAdvertiserProfileId();

        Commission commission = findOwnedCommissionForDecision(
                commissionId,
                advertiserId
        );

        commission.approve(clock.instant());

        commissionRepository.flush();
        logDecision("validee");

        return commissionMapper.toResponse(commission);
    }

    public CommissionResponse reject(
            Long commissionId,
            RejectCommissionRequest request
    ) {
        Long advertiserId =
                currentUserApi.requireAdvertiserProfileId();

        Commission commission = findOwnedCommissionForDecision(
                commissionId,
                advertiserId
        );

        commission.reject(
                request.reason(),
                clock.instant()
        );

        commissionRepository.flush();
        logDecision("refusee");

        return commissionMapper.toResponse(commission);
    }

    private void logDecision(String decision) {
        AfterCommit.run(() -> log.atInfo()
                .addKeyValue("event", "commission_decision")
                .addKeyValue("decision", decision)
                .log("Commission decision recorded"));
    }

    private Commission findOwnedCommissionForDecision(
            Long commissionId,
            Long advertiserId
    ) {
        Long campaignId = commissionRepository
                .findCampaignIdByCommissionId(commissionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commission not found with id: " + commissionId
                ));

        CampaignConversionPolicy policy =
                campaignApi.getConversionPolicy(campaignId);

        if (!Objects.equals(policy.advertiserId(), advertiserId)) {
            throw new AccessDeniedException(
                    "The commission does not belong to your campaigns"
            );
        }

        // Verrouiller la campagne avant de modifier le budget engagé.
        campaignApi.getPayoutTermsForUpdate(campaignId);

        // Charger ensuite la commission sous verrou.
        return commissionRepository
                .findByIdForDecision(commissionId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Commission not found with id: " + commissionId
                ));
    }
}