package com.affiliateLink.affiliate.config;

import com.affiliateLink.affiliate.security.PostbackRateLimitInterceptor;
import com.affiliateLink.affiliate.security.PostbackRateLimiter;
import com.affiliateLink.auth.api.CurrentUserApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.handler.MappedInterceptor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@Configuration
@EnableConfigurationProperties(AffiliateProperties.class)

public class PostbackWebConfiguration {
    @Bean
    public MappedInterceptor postbackRateLimitMapping(CurrentUserApi currentUser,
                                                     PostbackRateLimiter limiter) {
        return new MappedInterceptor(new String[]{"/api/v1/postbacks"},
                new PostbackRateLimitInterceptor(currentUser, limiter));
    }
}
