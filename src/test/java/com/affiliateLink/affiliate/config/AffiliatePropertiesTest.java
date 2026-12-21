package com.affiliateLink.affiliate.config;

import com.affiliateLink.affiliate.security.PostbackRateLimitException;
import com.affiliateLink.affiliate.security.PostbackRateLimiter;
import com.affiliateLink.auth.api.CurrentUserApi;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class AffiliatePropertiesTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(PostbackWebConfiguration.class, PostbackRateLimiter.class)
            .withBean(CurrentUserApi.class, () -> mock(CurrentUserApi.class))
            .withBean(Clock.class, () -> Clock.fixed(
                    Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));

    @Test
    void bindsConfiguredValuesAndUsesTheConfiguredPostbackLimit() {
        configuration("7d", "3m", 2).run(context -> {
            assertThat(context).hasSingleBean(AffiliateProperties.class);
            var properties = context.getBean(AffiliateProperties.class);
            assertThat(properties.attributionWindow()).isEqualTo(Duration.ofDays(7));
            assertThat(properties.billableClickDelay()).isEqualTo(Duration.ofMinutes(3));

            var limiter = context.getBean(PostbackRateLimiter.class);
            limiter.check(15L);
            limiter.check(15L);
            assertThatThrownBy(() -> limiter.check(15L))
                    .isInstanceOf(PostbackRateLimitException.class);
        });
    }

    @Test
    void rejectsANegativeAttributionWindow() {
        configuration("-1d", "3m", 2).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasStackTraceContaining("Attribution window must be greater than zero");
        });
    }

    @Test
    void rejectsAZeroBillableClickDelay() {
        configuration("7d", "0s", 2).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasStackTraceContaining("Billable click delay must be greater than zero");
        });
    }

    @Test
    void rejectsAZeroPostbackLimit() {
        configuration("7d", "3m", 0).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .hasStackTraceContaining("Postback limit must be greater than zero");
        });
    }

    private ApplicationContextRunner configuration(String window, String clickDelay, int limit) {
        return contextRunner.withPropertyValues(
                "app.affiliate.attribution-window=" + window,
                "app.affiliate.billable-click-delay=" + clickDelay,
                "app.affiliate.postback.max-per-minute=" + limit
        );
    }
}
