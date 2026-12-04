package com.affiliateLink.auth.repository;

import com.affiliateLink.auth.entity.AuthSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.UUID;

public interface AuthSessionRepository extends JpaRepository<AuthSession, UUID> {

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
