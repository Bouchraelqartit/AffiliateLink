package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Click;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface ClickRepository extends JpaRepository<Click, UUID> {

    boolean existsByParticipation_IdAndIpHashAndBillableTrueAndCreatedAtAfter(
            Long participationId,
            String ipHash,
            Instant cutoff
    );
}