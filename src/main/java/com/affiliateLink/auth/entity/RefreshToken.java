package com.affiliateLink.auth.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "auth_refresh_tokens")
public class RefreshToken {

    // Même identifiant que le claim jti du refresh JWT.
    @Id
    @Column(nullable = false, updatable = false)
    private UUID jti;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "session_id", nullable = false, updatable = false)
    private AuthSession session;

    // Empreinte du token, pas le bearer brut.
    @Column(name = "token_hash", nullable = false, updatable = false, length = 64)
    private String tokenHash;

    @Column(name = "expires_at", nullable = false, updatable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    protected RefreshToken() {
    }

    public RefreshToken(
            UUID jti,
            AuthSession session,
            String tokenHash,
            Instant expiresAt
    ) {
        this.jti = Objects.requireNonNull(jti);
        this.session = Objects.requireNonNull(session);
        this.tokenHash = Objects.requireNonNull(tokenHash);
        this.expiresAt = Objects.requireNonNull(expiresAt);
    }

    public boolean isUsable(Instant now) {
        return consumedAt == null
                && now.isBefore(expiresAt)
                && session.isActive(now);
    }

    public void consume(Instant now) {
        if (!isUsable(now)) {
            throw new IllegalStateException(
                    "Refresh token is expired, consumed or revoked"
            );
        }

        this.consumedAt = now;
    }

    public UUID getJti() {
        return jti;
    }

    public AuthSession getSession() {
        return session;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getConsumedAt() {
        return consumedAt;
    }
}