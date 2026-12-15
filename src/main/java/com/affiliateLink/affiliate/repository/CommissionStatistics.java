package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.CommissionStatus;

import java.math.BigDecimal;

public interface CommissionStatistics {

    Long getGroupId();

    CommissionStatus getStatus();

    BigDecimal getTotalAmount();
}