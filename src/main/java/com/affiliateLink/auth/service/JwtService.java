package com.affiliateLink.auth.service;

import com.affiliateLink.auth.config.JwtProperties;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Service
public class JwtService {

    private static final String ACCESS_AUDIENCE = "affiliatelink-api";
    private static final String REFRESH_AUDIENCE = "affiliatelink-refresh";

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final Clock clock;

    private final JwtDecoder accessDecoder;
    private final JwtDecoder refreshDecoder;

    public JwtService(
            JwtEncoder encoder,
            SecretKey jwtSigningKey,
            JwtProperties properties,
            Clock clock
    ) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;

        this.accessDecoder = createDecoder(
                jwtSigningKey, "access", ACCESS_AUDIENCE
        );

        this.refreshDecoder = createDecoder(
                jwtSigningKey, "refresh", REFRESH_AUDIENCE
        );
    }

    public Jwt createAccessToken(
            UserAccount account,
            UUID sessionId,
            Instant sessionExpiresAt
    ) {
        Instant expiresAt = earlier(
                clock.instant().plus(properties.accessTtl()),
                sessionExpiresAt
        );

        JwtClaimsSet.Builder claims = baseClaims(
                account.getId(),
                sessionId,
                UUID.randomUUID(),
                expiresAt,
                "access",
                ACCESS_AUDIENCE
        );

        claims.claim("role", account.getRole().name());

        if (account.getProfileId() != null) {
            claims.claim(
                    "profile_id",
                    account.getProfileId().toString()
            );
        }

        return encode(claims.build());
    }

    public Jwt createRefreshToken(
            Long accountId,
            UUID sessionId,
            UUID jti,
            Instant sessionExpiresAt
    ) {
        Instant expiresAt = earlier(
                clock.instant().plus(properties.sessionIdleTtl()),
                sessionExpiresAt
        );

        return encode(baseClaims(
                accountId,
                sessionId,
                jti,
                expiresAt,
                "refresh",
                REFRESH_AUDIENCE
        ).build());
    }

    public Jwt readAccessToken(String token) {
        return readToken(accessDecoder, token);
    }

    public Jwt readRefreshToken(String token) {
        return readToken(refreshDecoder, token);
    }

    private JwtClaimsSet.Builder baseClaims(
            Long accountId,
            UUID sessionId,
            UUID jti,
            Instant expiresAt,
            String purpose,
            String audience
    ) {
        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        Instant expiration = expiresAt.truncatedTo(ChronoUnit.SECONDS);

        if (accountId == null || accountId <= 0
                || sessionId == null || jti == null
                || !now.isBefore(expiration)) {
            throw new IllegalArgumentException("Invalid token data");
        }

        return JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(accountId.toString())
                .audience(List.of(audience))
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(expiration)
                .id(jti.toString())
                .claim("sid", sessionId.toString())
                .claim("token_use", purpose);
    }

    private Jwt encode(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(header, claims)
        );
    }

    private NimbusJwtDecoder createDecoder(
            SecretKey key,
            String purpose,
            String audience
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        JwtTimestampValidator timestamps =
                new JwtTimestampValidator(Duration.ZERO);

        timestamps.setClock(clock);
        timestamps.setAllowEmptyExpiryClaim(false);
        timestamps.setAllowEmptyNotBeforeClaim(false);

        OAuth2TokenValidator<Jwt> claimsValidator = jwt ->
                validClaims(jwt, purpose, audience)
                        ? OAuth2TokenValidatorResult.success()
                        : OAuth2TokenValidatorResult.failure(
                        new OAuth2Error(
                                "invalid_token",
                                "Invalid token",
                                null
                        )
                );

        decoder.setJwtValidator(
                new DelegatingOAuth2TokenValidator<>(
                        timestamps,
                        new JwtIssuerValidator(properties.issuer()),
                        claimsValidator
                )
        );

        return decoder;
    }

    private boolean validClaims(
            Jwt jwt,
            String purpose,
            String audience
    ) {
        try {
            if (!purpose.equals(jwt.getClaimAsString("token_use"))
                    || !List.of(audience).equals(jwt.getAudience())
                    || !positiveId(jwt.getSubject())
                    || !validUuid(jwt.getId())
                    || !validUuid(jwt.getClaimAsString("sid"))) {
                return false;
            }

            Instant now = clock.instant();
            Instant issuedAt = jwt.getIssuedAt();
            Instant expiresAt = jwt.getExpiresAt();

            if (issuedAt == null || expiresAt == null
                    || issuedAt.isAfter(now)
                    || !issuedAt.isBefore(expiresAt)
                    || !now.isBefore(expiresAt)) {
                return false;
            }

            if ("access".equals(purpose)) {
                String roleName = jwt.getClaimAsString("role");

                if (roleName == null) {
                    return false;
                }

                Role role = Role.valueOf(roleName);
                String profileId = jwt.getClaimAsString("profile_id");

                return profileId == null
                        ? role == Role.ADMIN
                        : positiveId(profileId);
            }

            return true;

        } catch (IllegalArgumentException | ClassCastException exception) {
            return false;
        }
    }

    private Jwt readToken(JwtDecoder decoder, String token) {
        if (token == null || token.isBlank()) {
            throw new BadJwtException("Invalid token");
        }

        try {
            return decoder.decode(token);
        } catch (JwtException exception) {
            throw new BadJwtException("Invalid token");
        }
    }

    private boolean positiveId(String value) {
        return value != null && Long.parseLong(value) > 0;
    }

    private boolean validUuid(String value) {
        return value != null
                && UUID.fromString(value).toString().equals(value);
    }

    private Instant earlier(Instant first, Instant second) {
        if (second == null) {
            throw new IllegalArgumentException(
                    "Session expiration is required"
            );
        }

        return first.isBefore(second) ? first : second;
    }
}