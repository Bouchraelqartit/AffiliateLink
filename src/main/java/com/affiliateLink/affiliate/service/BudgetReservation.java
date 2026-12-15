package com.affiliateLink.affiliate.service;

import java.math.BigDecimal;

public record BudgetReservation(
        Long campaignId,
        BigDecimal amount,
        BigDecimal remainingBudget,
        boolean exhausted
) {
}