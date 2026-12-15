package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;

public interface CommissionRepository
        extends JpaRepository<Commission, Long> {

    @Query("""
            select coalesce(sum(c.amount), 0)
            from Commission c
            where c.click.participation.campaignId = :campaignId
              and c.status <> :excludedStatus
            """)
    BigDecimal sumCommittedAmount(
            @Param("campaignId") Long campaignId,
            @Param("excludedStatus") CommissionStatus excludedStatus
    );
}