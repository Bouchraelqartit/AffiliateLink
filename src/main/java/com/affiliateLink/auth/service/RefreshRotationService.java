package com.affiliateLink.auth.service;

import com.affiliateLink.auth.config.JwtProperties;
import com.affiliateLink.auth.dto.TokenResponse;
import com.affiliateLink.auth.entity.AuthSession;
import com.affiliateLink.auth.entity.RefreshToken;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.AuthSessionRepository;
import com.affiliateLink.auth.repository.RefreshTokenRepository;
import com.affiliateLink.auth.security.TokenHasher;
import com.affiliateLink.profile.api.ProfileApi;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Service
public class RefreshRotationService {

    private final AuthSessionRepository sessions;
    private final RefreshTokenRepository refreshTokens;
    private final ProfileApi profiles;
    private final JwtService jwtService;
    private final TokenHasher tokenHasher;
    private final JwtProperties properties;
    private final Clock clock;

    public RefreshRotationService(
            AuthSessionRepository sessions,
            RefreshTokenRepository refreshTokens,
            ProfileApi profiles,
            JwtService jwtService,
            TokenHasher tokenHasher,
            JwtProperties properties,
            Clock clock
    ) {
        this.sessions = sessions;
        this.refreshTokens = refreshTokens;
        this.profiles = profiles;
        this.jwtService = jwtService;
        this.tokenHasher = tokenHasher;
        this.properties = properties;
        this.clock = clock;
    }


    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Optional<TokenResponse> rotate(Jwt verifiedJwt, String rawToken) {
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

        AuthSession session = sessions.findByIdForUpdate(sessionId)
                .orElseThrow(RefreshRotationService::invalidCredentials);

        Instant now = clock.instant();
        UserAccount account = session.getUserAccount();
        if (!Objects.equals(accountId, account.getId())
                || !session.isActive(now)
                || verifiedJwt.getExpiresAt() == null
                || !now.isBefore(verifiedJwt.getExpiresAt())
                || verifiedJwt.getIssuedAt() == null
                || verifiedJwt.getIssuedAt().isAfter(now)
                || verifiedJwt.getNotBefore() == null
                || verifiedJwt.getNotBefore().isAfter(now)) {
            throw invalidCredentials();
        }

        RefreshToken previous = refreshTokens.findById(tokenId)
                .orElseThrow(RefreshRotationService::invalidCredentials);
        if (!sessionId.equals(previous.getSession().getId())
                || !Objects.equals(previous.getExpiresAt(), verifiedJwt.getExpiresAt())) {
            throw invalidCredentials();
        }

        // Use validated jti/session state before comparing fingerprints. A different
        // textual representation must not hide reuse of an already consumed token.
        if (previous.getConsumedAt() != null) {
            session.revoke(now);
            // Managed entity: JPA commits revokedAt on a normal method return.
            return Optional.empty();
        }

        if (!previous.isUsable(now)
                || !tokenHasher.matches(rawToken, previous.getTokenHash())
                || !account.isEnabled()) {
            throw invalidCredentials();
        }

        boolean profileAllowed =
                account.getRole() == Role.ADMIN
                        || profiles.isProfileActive(account.getProfileId())
                        || (
                        account.getRole() == Role.PUBLISHER
                                && profiles.isPublisherPending(account.getProfileId())
                );

        if (!profileAllowed) {
            throw invalidCredentials();
        }

        previous.consume(now);
        session.renewIdleExpiration(now, properties.sessionIdleTtl());

        Jwt access;
        Jwt refresh;
        UUID nextId = UUID.randomUUID();
        try {
            access = jwtService.createAccessToken(
                    account, sessionId, session.getIdleExpiresAt()
            );
            refresh = jwtService.createRefreshToken(
                    accountId, sessionId, nextId, session.getIdleExpiresAt()
            );
        } catch (IllegalArgumentException exception) {
            // For example, the absolute deadline passed while generating the pair.
            // This runtime exception rolls back consumption and the idle update.
            throw invalidCredentials();
        }

        refreshTokens.save(new RefreshToken(
                nextId, session, tokenHasher.hash(refresh.getTokenValue()),
                refresh.getExpiresAt()
        ));

        return Optional.of(new TokenResponse(
                "Bearer", access.getTokenValue(), access.getExpiresAt(),
                refresh.getTokenValue(), refresh.getExpiresAt()
        ));
    }

    private static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Invalid credentials");
    }
}
