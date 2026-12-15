package com.affiliateLink.common.event;

import java.math.BigDecimal;
import java.time.Instant;

public record BudgetEpuise(
        Long campaignId,
        BigDecimal remainingBudget,
        Instant occurredAt
) {
}