package com.affiliateLink.auth.repository;

import com.affiliateLink.auth.entity.AuthSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;
import java.util.Optional;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select session from AuthSession session where session.id = :id")
    Optional<AuthSession> findByIdForUpdate(@Param("id") UUID id);


    @Modifying(flushAutomatically = true)
    @Query("""
            update AuthSession session
               set session.revokedAt = :now
             where session.revokedAt is null
               and session.userAccount.id in (
                   select account.id from UserAccount account
                    where account.profileId = :profileId
               )
            """)
    int revokeByProfileId(
            @Param("profileId") Long profileId,
            @Param("now") Instant now
    );
}
