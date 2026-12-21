package com.affiliateLink.affiliate.config;

import java.time.Duration;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.affiliate")
public record AffiliateProperties(
        @NotNull
        @DurationMin(nanos = 1, message = "Attribution window must be greater than zero")
        Duration attributionWindow,

        @NotNull
        @DurationMin(nanos = 1, message = "Billable click delay must be greater than zero")
        Duration billableClickDelay,

        @NotNull @Valid Postback postback
) {
    public record Postback(
            @Positive(message = "Postback limit must be greater than zero")
            int maxPerMinute
    ) {}
}