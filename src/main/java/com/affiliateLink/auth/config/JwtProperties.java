package com.affiliateLink.auth.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(
        String secretBase64,
        String issuer,
        Duration accessTtl,
        Duration sessionIdleTtl,
        Duration sessionAbsoluteTtl
) {

    public JwtProperties {
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalArgumentException(
                    "JWT issuer must be configured"
            );
        }

        requirePositive(accessTtl, "accessTtl");
        requirePositive(sessionIdleTtl, "sessionIdleTtl");
        requirePositive(sessionAbsoluteTtl, "sessionAbsoluteTtl");

        if (accessTtl.compareTo(sessionIdleTtl) > 0
                || sessionIdleTtl.compareTo(sessionAbsoluteTtl) > 0) {
            throw new IllegalArgumentException(
                    "JWT durations must respect: access <= idle <= absolute"
            );
        }
    }

    private static void requirePositive(Duration duration, String name) {
        if (duration == null
                || duration.isZero()
                || duration.isNegative()) {
            throw new IllegalArgumentException(
                    name + " must be a positive duration"
            );
        }
    }

    @Override
    public String toString() {
        return "JwtProperties[redacted]";
    }
}