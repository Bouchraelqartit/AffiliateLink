package com.affiliateLink.affiliate.service;

import com.affiliateLink.affiliate.entity.CommissionStatus;
import com.affiliateLink.affiliate.entity.ConversionType;
import com.affiliateLink.affiliate.repository.CommissionRepository;
import com.affiliateLink.common.BusinessConflictException;
import com.affiliateLink.offer.api.CampaignApi;
import com.affiliateLink.offer.api.CampaignPayoutModel;
import com.affiliateLink.offer.api.CampaignPayoutTerms;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class BudgetService {

    private static final BigDecimal HUNDRED =
            new BigDecimal("100");

    private final CampaignApi campaignApi;
    private final CommissionRepository commissionRepository;

    public BudgetService(
            CampaignApi campaignApi,
            CommissionRepository commissionRepository
    ) {
        this.campaignApi = campaignApi;
        this.commissionRepository = commissionRepository;
    }

    public Optional<BudgetReservation> reserveForClick(
            Long campaignId
    ) {
        CampaignPayoutTerms terms =
                campaignApi.getActivePayoutTermsForUpdate(campaignId);

        if (terms.payoutModel() != CampaignPayoutModel.CPC) {
            return Optional.empty();
        }

        return Optional.of(
                reserve(terms, terms.payoutValue())
        );
    }

    public BudgetReservation reserveForConversion(
            Long campaignId,
            ConversionType type,
            BigDecimal saleAmount
    ) {
        CampaignPayoutTerms terms =
                campaignApi.getActivePayoutTermsForUpdate(campaignId);

        boolean compatible = switch (terms.payoutModel()) {
            case CPC -> false;
            case CPL -> type == ConversionType.SIGNUP;
            case CPA_FIXED, CPA_PERCENT ->
                    type == ConversionType.SALE;
        };

        if (!compatible) {
            throw new PostbackRejection.Conflict(
                    PostbackRejection.Reason.TYPE_INCOMPATIBLE,
                    "Conversion type is not compatible with the campaign"
            );
        }

        BigDecimal amount = terms.payoutValue();

        if (terms.payoutModel() == CampaignPayoutModel.CPA_PERCENT) {
            if (saleAmount == null || saleAmount.signum() <= 0) {
                throw new IllegalArgumentException(
                        "A positive sale amount is required for CPA_PERCENT"
                );
            }

            amount = saleAmount
                    .multiply(terms.payoutValue())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
        }

        return reserve(terms, amount);
    }

    private BudgetReservation reserve(
            CampaignPayoutTerms terms,
            BigDecimal calculatedAmount
    ) {
        BigDecimal amount = calculatedAmount.setScale(
                2, RoundingMode.HALF_UP
        );

        boolean percentage =
                terms.payoutModel() == CampaignPayoutModel.CPA_PERCENT;

        if (amount.signum() < 0
                || (!percentage && amount.signum() == 0)) {
            throw new BusinessConflictException(
                    "Campaign payout amount is invalid"
            );
        }

        BigDecimal committed =
                commissionRepository.sumCommittedAmount(
                        terms.campaignId(),
                        CommissionStatus.REFUSEE
                );

        BigDecimal available =
                terms.budget().subtract(committed);

        if (available.compareTo(amount) < 0) {
            throw new PostbackRejection.Conflict(
                    PostbackRejection.Reason.BUDGET_EPUISE,
                    "Campaign budget is insufficient"
            );
        }

        BigDecimal remaining = available.subtract(amount);

        boolean exhausted = percentage
                ? remaining.signum() == 0
                : remaining.compareTo(amount) < 0;

        return new BudgetReservation(
                terms.campaignId(),
                amount,
                remaining,
                exhausted
        );
    }
}