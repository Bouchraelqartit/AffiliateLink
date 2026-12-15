package com.affiliateLink.affiliate.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Objects;

@Entity
@Table(name = "affiliate_commissions")
public class Commission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "click_id",
            nullable = false,
            updatable = false
    )
    private Click click;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "conversion_id",
            unique = true,
            updatable = false
    )
    private Conversion conversion;

    @Column(
            nullable = false,
            precision = 19,
            scale = 2,
            updatable = false
    )
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CommissionStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Commission() {
    }

    private Commission(
            Click click,
            Conversion conversion,
            BigDecimal amount,
            Instant createdAt
    ) {
        this.click = Objects.requireNonNull(
                click, "Click is required"
        );
        this.conversion = conversion;

        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException(
                    "Commission amount must not be negative"
            );
        }

        this.amount = amount.setScale(
                2, RoundingMode.UNNECESSARY
        );
        this.status = CommissionStatus.EN_ATTENTE;
        this.createdAt = Objects.requireNonNull(
                createdAt, "Creation time is required"
        );
    }

    public static Commission forClick(
            Click click,
            BigDecimal amount,
            Instant createdAt
    ) {
        Objects.requireNonNull(click, "Click is required");

        if (!click.isBillable()) {
            throw new IllegalArgumentException(
                    "A CPC commission requires a billable click"
            );
        }

        return new Commission(click, null, amount, createdAt);
    }

    public static Commission forConversion(
            Conversion conversion,
            BigDecimal amount,
            Instant createdAt
    ) {
        Objects.requireNonNull(
                conversion, "Conversion is required"
        );

        return new Commission(
                conversion.getClick(),
                conversion,
                amount,
                createdAt
        );
    }

    public Long getId() {
        return id;
    }

    public Click getClick() {
        return click;
    }

    public Conversion getConversion() {
        return conversion;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public CommissionStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}