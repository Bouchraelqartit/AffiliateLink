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
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.util.Objects;

@Entity
@Table(
        name = "affiliate_conversions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_affiliate_conversions_advertiser_order",
                        columnNames = {"advertiser_id", "order_id"}
                )
        }
)
public class Conversion {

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

    @Column(name = "advertiser_id", nullable = false, updatable = false)
    private Long advertiserId;

    @Column(
            name = "order_id",
            nullable = false,
            length = 100,
            updatable = false
    )
    private String orderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private ConversionType type;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Conversion() {
    }

    public Conversion(
            Click click,
            Long advertiserId,
            String orderId,
            ConversionType type,
            Instant createdAt
    ) {
        this.click = Objects.requireNonNull(
                click, "Click is required"
        );

        if (advertiserId == null || advertiserId <= 0) {
            throw new IllegalArgumentException(
                    "Advertiser id must be positive"
            );
        }

        if (orderId == null
                || orderId.isBlank()
                || orderId.strip().length() > 100) {
            throw new IllegalArgumentException(
                    "Order id is required and must not exceed 100 characters"
            );
        }

        this.advertiserId = advertiserId;
        this.orderId = orderId.strip();
        this.type = Objects.requireNonNull(
                type, "Conversion type is required"
        );
        this.createdAt = Objects.requireNonNull(
                createdAt, "Creation time is required"
        );
    }

    public Long getId() {
        return id;
    }

    public Click getClick() {
        return click;
    }

    public Long getAdvertiserId() {
        return advertiserId;
    }

    public String getOrderId() {
        return orderId;
    }

    public ConversionType getType() {
        return type;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}