package com.affiliateLink.offer.repository;

import com.affiliateLink.offer.entity.Campaign;
import com.affiliateLink.offer.entity.CampaignStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CampaignRepository extends JpaRepository<Campaign, Long> {

    List<Campaign> findByStatus(CampaignStatus status);

    List<Campaign> findByOffer_AdvertiserId(Long advertiserId);

    Page<Campaign> findByOffer_AdvertiserId(
            Long advertiserId,
            Pageable pageable
    );

    List<Campaign> findByOffer_IdAndStatus(
            Long offerId,
            CampaignStatus status
    );

    List<Campaign> findByOffer_AdvertiserIdAndStatus(
            Long advertiserId,
            CampaignStatus status
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Campaign c where c.id = :campaignId")
    Optional<Campaign> findByIdForBudgetUpdate(
            @Param("campaignId") Long campaignId
    );
}