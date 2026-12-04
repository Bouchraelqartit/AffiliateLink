package com.affiliateLink.auth.service;

import com.affiliateLink.auth.config.JwtConfig;
import com.affiliateLink.auth.config.JwtProperties;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtServiceTest {

    private static final Instant NOW =
            Instant.parse("2026-12-03T12:00:00Z");

    private static final UUID SESSION_ID =
            UUID.fromString("00000000-0000-4000-8000-000000000001");

    private static final UUID REFRESH_ID =
            UUID.fromString("00000000-0000-4000-8000-000000000002");

    private JwtProperties properties;
    private SecretKey key;
    private JwtEncoder encoder;
    private JwtService service;

    @BeforeEach
    void setUp() {
        // Clé fictive réservée aux tests.
        String testSecret = Base64.getEncoder()
                .encodeToString(new byte[32]);

        properties = new JwtProperties(
                testSecret,
                "affiliatelink",
                Duration.ofMinutes(5),
                Duration.ofMinutes(30),
                Duration.ofDays(7)
        );

        JwtConfig config = new JwtConfig();
        key = config.jwtSigningKey(properties);
        encoder = config.jwtEncoder(key);
        service = serviceAt(NOW);
    }

    @Test
    void createsAndValidatesAccessToken() {
        Jwt created = createToken("access");

        Jwt jwt = service.readAccessToken(created.getTokenValue());

        assertEquals("7", jwt.getSubject());
        assertEquals(SESSION_ID.toString(), jwt.getClaimAsString("sid"));
        assertEquals("access", jwt.getClaimAsString("token_use"));
        assertEquals("ADVERTISER", jwt.getClaimAsString("role"));
        assertEquals("11", jwt.getClaimAsString("profile_id"));
        assertEquals(List.of("affiliatelink-api"), jwt.getAudience());
        assertEquals(NOW.plusSeconds(300), jwt.getExpiresAt());

        assertFalse(jwt.getClaims().containsKey("email"));
        assertFalse(jwt.getClaims().containsKey("password_hash"));
    }

    @Test
    void createsAndValidatesRefreshToken() {
        Jwt created = createToken("refresh");

        Jwt jwt = service.readRefreshToken(created.getTokenValue());

        assertEquals("7", jwt.getSubject());
        assertEquals(REFRESH_ID.toString(), jwt.getId());
        assertEquals(SESSION_ID.toString(), jwt.getClaimAsString("sid"));
        assertEquals("refresh", jwt.getClaimAsString("token_use"));
        assertEquals(List.of("affiliatelink-refresh"), jwt.getAudience());
        assertEquals(NOW.plusSeconds(1800), jwt.getExpiresAt());

        assertFalse(jwt.getClaims().containsKey("role"));
    }

    @Test
    void createsAdminAccessTokenWithoutCommercialProfile() {
        Jwt created = service.createAccessToken(
                account(Role.ADMIN),
                SESSION_ID,
                NOW.plusSeconds(1800)
        );

        Jwt jwt = service.readAccessToken(created.getTokenValue());

        assertEquals("ADMIN", jwt.getClaimAsString("role"));
        assertFalse(jwt.getClaims().containsKey("profile_id"));
    }

    @Test
    void limitsAccessTokenToSessionExpiration() {
        Jwt jwt = service.createAccessToken(
                account(Role.ADVERTISER),
                SESSION_ID,
                NOW.plusSeconds(60)
        );

        assertEquals(NOW.plusSeconds(60), jwt.getExpiresAt());
    }

    @Test
    void refusesToIssueTokenForExpiredSession() {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.createRefreshToken(
                        7L,
                        SESSION_ID,
                        REFRESH_ID,
                        NOW
                )
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"access", "refresh"})
    void rejectsTokenAtItsExactExpiration(String purpose) {
        Jwt token = createToken(purpose);
        JwtService verifier = serviceAt(token.getExpiresAt());

        assertThrows(
                JwtException.class,
                () -> read(verifier, purpose, token.getTokenValue())
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"access", "refresh"})
    void rejectsTokenUsedForAnotherPurpose(String purpose) {
        Jwt token = createToken(purpose);
        String otherPurpose = "access".equals(purpose)
                ? "refresh"
                : "access";

        assertThrows(
                JwtException.class,
                () -> read(service, otherPurpose, token.getTokenValue())
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "iss", "sub", "aud", "iat", "nbf", "exp",
            "jti", "sid", "token_use", "role", "profile_id"
    })
    void rejectsMissingRequiredClaim(String claim) {
        JwtClaimsSet claims = accessClaims()
                .claims(values -> values.remove(claim))
                .build();

        String token = sign(claims);

        assertThrows(
                JwtException.class,
                () -> service.readAccessToken(token)
        );
    }

    @ParameterizedTest
    @CsvSource({
            "iss, another-application",
            "aud, another-api",
            "token_use, refresh",
            "sub, invalid-id",
            "sub, 0",
            "sid, invalid-uuid",
            "jti, invalid-uuid",
            "role, SUPER_ADMIN",
            "profile_id, invalid-id",
            "profile_id, -1"
    })
    void rejectsInvalidClaims(String claim, String value) {
        String token = sign(accessClaims()
                .claim(claim, value)
                .build());

        assertThrows(
                JwtException.class,
                () -> service.readAccessToken(token)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"iat", "nbf"})
    void rejectsFutureToken(String claim) {
        String token = sign(accessClaims()
                .claim(claim, NOW.plusSeconds(10))
                .build());

        assertThrows(
                JwtException.class,
                () -> service.readAccessToken(token)
        );
    }

    @Test
    void rejectsAlteredSignature() {
        String token = createToken("access").getTokenValue();

        int signatureStart = token.lastIndexOf('.') + 1;
        char replacement = token.charAt(signatureStart) == 'A'
                ? 'B'
                : 'A';

        String altered = token.substring(0, signatureStart)
                + replacement
                + token.substring(signatureStart + 1);

        assertThrows(
                JwtException.class,
                () -> service.readAccessToken(altered)
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "not-a-jwt"})
    void rejectsMalformedToken(String token) {
        assertThrows(
                JwtException.class,
                () -> service.readAccessToken(token)
        );
    }

    private Jwt createToken(String purpose) {
        if ("access".equals(purpose)) {
            return service.createAccessToken(
                    account(Role.ADVERTISER),
                    SESSION_ID,
                    NOW.plusSeconds(1800)
            );
        }

        return service.createRefreshToken(
                7L,
                SESSION_ID,
                REFRESH_ID,
                NOW.plusSeconds(1800)
        );
    }

    private Jwt read(
            JwtService target,
            String purpose,
            String token
    ) {
        return "access".equals(purpose)
                ? target.readAccessToken(token)
                : target.readRefreshToken(token);
    }

    private JwtService serviceAt(Instant instant) {
        return new JwtService(
                encoder,
                key,
                properties,
                Clock.fixed(instant, ZoneOffset.UTC)
        );
    }

    private UserAccount account(Role role) {
        UserAccount account = new UserAccount(
                "account@example.test",
                "unused-test-hash",
                role,
                role == Role.ADMIN ? null : 11L
        );

        ReflectionTestUtils.setField(account, "id", 7L);
        return account;
    }

    private JwtClaimsSet.Builder accessClaims() {
        return JwtClaimsSet.builder()
                .issuer("affiliatelink")
                .subject("7")
                .audience(List.of("affiliatelink-api"))
                .issuedAt(NOW)
                .notBefore(NOW)
                .expiresAt(NOW.plusSeconds(300))
                .id(REFRESH_ID.toString())
                .claim("sid", SESSION_ID.toString())
                .claim("token_use", "access")
                .claim("role", "ADVERTISER")
                .claim("profile_id", "11");
    }

    private String sign(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }
}