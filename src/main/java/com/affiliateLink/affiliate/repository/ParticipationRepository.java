package com.affiliateLink.affiliate.repository;

import com.affiliateLink.affiliate.entity.Participation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ParticipationRepository
        extends JpaRepository<Participation, Long> {

    boolean existsByPublisherIdAndCampaignId(
            Long publisherId,
            Long campaignId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Participation p where p.code = :code")
    Optional<Participation> findByCodeForTracking(
            @Param("code") String code
    );
}