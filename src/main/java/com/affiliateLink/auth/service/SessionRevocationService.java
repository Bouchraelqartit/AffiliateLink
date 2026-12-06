package com.affiliateLink.auth.service;

import com.affiliateLink.auth.entity.AuthSession;
import com.affiliateLink.auth.entity.RefreshToken;
import com.affiliateLink.auth.repository.AuthSessionRepository;
import com.affiliateLink.auth.repository.RefreshTokenRepository;
import com.affiliateLink.auth.security.TokenHasher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Service
public class SessionRevocationService {

    private final AuthSessionRepository sessions;
    private final RefreshTokenRepository refreshTokens;
    private final TokenHasher tokenHasher;
    private final Clock clock;

    public SessionRevocationService(
            AuthSessionRepository sessions,
            RefreshTokenRepository refreshTokens,
            TokenHasher tokenHasher,
            Clock clock
    ) {
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.tokenHasher = tokenHasher;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void revoke(Jwt verifiedJwt, String rawToken) {
        Long accountId;
        UUID sessionId;
        UUID tokenId;
        try {
            accountId = Long.valueOf(verifiedJwt.getSubject());
            sessionId = UUID.fromString(verifiedJwt.getClaimAsString("sid"));
            tokenId = UUID.fromString(verifiedJwt.getId());
        } catch (IllegalArgumentException exception) {
            throw invalidCredentials();
        }

        // Same row lock as refresh: logout and rotation are serialized per session.
        AuthSession session = sessions.findByIdForUpdate(sessionId)
                .orElseThrow(SessionRevocationService::invalidCredentials);
        Instant now = clock.instant();

        if (!Objects.equals(accountId, session.getUserAccount().getId())
                || verifiedJwt.getExpiresAt() == null
                || !now.isBefore(verifiedJwt.getExpiresAt())
                || verifiedJwt.getIssuedAt() == null
                || verifiedJwt.getIssuedAt().isAfter(now)
                || verifiedJwt.getNotBefore() == null
                || verifiedJwt.getNotBefore().isAfter(now)) {
            throw invalidCredentials();
        }

        RefreshToken proof = refreshTokens.findById(tokenId)
                .orElseThrow(SessionRevocationService::invalidCredentials);
        if (!sessionId.equals(proof.getSession().getId())
                || !Objects.equals(proof.getExpiresAt(), verifiedJwt.getExpiresAt())
                || !tokenHasher.matches(rawToken, proof.getTokenHash())) {
            throw invalidCredentials();
        }

        // A consumed proof can only close this session, never obtain new tokens.
        // This also lets a logout concurrent with refresh close the resulting pair.
        // A known, unexpired proof remains accepted after revocation for idempotency.
        // Disabled or inactive accounts are allowed to close their own connection.
        session.revoke(now);
        // JPA dirty checking persists revokedAt when this transaction commits.
        // No other session is loaded or modified.
    }

    private static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Invalid credentials");
    }
}
