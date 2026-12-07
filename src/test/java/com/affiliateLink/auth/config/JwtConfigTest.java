package com.affiliateLink.auth.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

import javax.crypto.SecretKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class JwtConfigTest {

    private final JwtConfig config = new JwtConfig();

    @Test
    void signsJwtThatCanBeVerifiedWithTheSameKey() {
        SecretKey key = config.jwtSigningKey(
                properties(testSecret((byte) 0))
        );

        String token = signToken(key);

        Jwt jwt = decoder(key).decode(token);

        assertEquals("7", jwt.getSubject());
        assertEquals("HS256", jwt.getHeaders().get("alg"));
    }

    @Test
    void rejectsMissingSecret() {
        assertThrows(
                IllegalStateException.class,
                () -> config.jwtSigningKey(properties(null))
        );
    }

    @Test
    void rejectsInvalidBase64Secret() {
        assertThrows(
                IllegalStateException.class,
                () -> config.jwtSigningKey(properties("%%%"))
        );
    }

    @Test
    void rejectsKeyShorterThan32Bytes() {
        String shortSecret = Base64.getEncoder()
                .encodeToString(new byte[16]);

        assertThrows(
                IllegalStateException.class,
                () -> config.jwtSigningKey(properties(shortSecret))
        );
    }

    @Test
    void rejectsJwtVerifiedWithAnotherKey() {
        SecretKey signingKey = config.jwtSigningKey(
                properties(testSecret((byte) 0))
        );

        SecretKey anotherKey = config.jwtSigningKey(
                properties(testSecret((byte) 1))
        );

        String token = signToken(signingKey);

        assertThrows(
                JwtException.class,
                () -> decoder(anotherKey).decode(token)
        );
    }

    private String signToken(SecretKey key) {
        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("affiliatelink")
                .subject("7")
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256)
                .build();

        return config.jwtEncoder(key)
                .encode(JwtEncoderParameters.from(header, claims))
                .getTokenValue();
    }

    private NimbusJwtDecoder decoder(SecretKey key) {
        return NimbusJwtDecoder.withSecretKey(key)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    private JwtProperties properties(String secret) {
        return new JwtProperties(
                secret,
                "affiliatelink",
                Duration.ofMinutes(5),
                Duration.ofMinutes(30),
                Duration.ofDays(7)
        );
    }

    private String testSecret(byte value) {
        // Clés fictives réservées aux tests.
        byte[] bytes = new byte[32];
        Arrays.fill(bytes, value);

        return Base64.getEncoder().encodeToString(bytes);
    }
}