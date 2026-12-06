package com.affiliateLink.auth.entity;

import jakarta.persistence.*;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "auth_sessions")
public class AuthSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_account_id", nullable = false, updatable = false)
    private UserAccount userAccount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "absolute_expires_at", nullable = false, updatable = false)
    private Instant absoluteExpiresAt;

    @Column(name = "idle_expires_at", nullable = false)
    private Instant idleExpiresAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected AuthSession() {
    }

    public AuthSession(
            UserAccount userAccount,
            Instant absoluteExpiresAt,
            Instant idleExpiresAt
    ) {
        this.userAccount = Objects.requireNonNull(userAccount);
        this.absoluteExpiresAt = Objects.requireNonNull(absoluteExpiresAt);
        this.idleExpiresAt = Objects.requireNonNull(idleExpiresAt);

        if (idleExpiresAt.isAfter(absoluteExpiresAt)) {
            throw new IllegalArgumentException(
                    "Idle expiration cannot exceed absolute expiration"
            );
        }
    }

    public boolean isActive(Instant now) {
        return revokedAt == null
                && now.isBefore(absoluteExpiresAt)
                && now.isBefore(idleExpiresAt);
    }

    public void renewIdleExpiration(Instant now, Duration idleTtl) {
        Objects.requireNonNull(now);
        Objects.requireNonNull(idleTtl);
        if (idleTtl.isZero() || idleTtl.isNegative()) {
            throw new IllegalArgumentException("Idle duration must be positive");
        }
        if (!isActive(now)) {
            throw new IllegalStateException("Session is expired or revoked");
        }

        Instant candidate = now.plus(idleTtl);
        this.idleExpiresAt = candidate.isBefore(absoluteExpiresAt)
                ? candidate : absoluteExpiresAt;
    }

    public void revoke(Instant now) {
        if (revokedAt == null) {
            revokedAt = Objects.requireNonNull(now);
        }
    }

    public UUID getId() {
        return id;
    }

    public UserAccount getUserAccount() {
        return userAccount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getAbsoluteExpiresAt() {
        return absoluteExpiresAt;
    }

    public Instant getIdleExpiresAt() {
        return idleExpiresAt;
    }

    public Instant getRevokedAt() {
        return revokedAt;
    }
}
