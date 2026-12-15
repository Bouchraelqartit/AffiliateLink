package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Commission;
import com.affiliateLink.affiliate.entity.CommissionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Optional;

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

    @Query("""
            select c.click.participation.campaignId
            from Commission c
            where c.id = :commissionId
            """)
    Optional<Long> findCampaignIdByCommissionId(
            @Param("commissionId") Long commissionId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Commission c where c.id = :commissionId")
    Optional<Commission> findByIdForDecision(
            @Param("commissionId") Long commissionId
    );
}