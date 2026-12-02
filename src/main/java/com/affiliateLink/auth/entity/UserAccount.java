package com.affiliateLink.auth.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(
        name = "auth_user_accounts",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_auth_accounts_email",
                        columnNames = "email"
                ),
                @UniqueConstraint(
                        name = "uk_auth_accounts_profile",
                        columnNames = "profile_id"
                )
        }
)
public class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    // Référence au module profile, sans association JPA entre modules.
    @Column(name = "profile_id")
    private Long profileId;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected UserAccount() {
    }

    public UserAccount(
            String email,
            String passwordHash,
            Role role,
            Long profileId
    ) {
        this.email = Objects.requireNonNull(email);
        this.passwordHash = Objects.requireNonNull(passwordHash);
        this.role = Objects.requireNonNull(role);

        if (role != Role.ADMIN && profileId == null) {
            throw new IllegalArgumentException(
                    "An advertiser or publisher must have a profile"
            );
        }

        this.profileId = profileId;
    }

    public void disable() {
        this.enabled = false;
    }

    public void enable() {
        this.enabled = true;
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Long getProfileId() {
        return profileId;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}