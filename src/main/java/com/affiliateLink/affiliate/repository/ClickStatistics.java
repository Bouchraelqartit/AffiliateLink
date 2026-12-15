package com.affiliateLink.affiliate.repository;

public interface ClickStatistics {

    Long getGroupId();

    long getTotalClicks();

    long getBillableClicks();
}