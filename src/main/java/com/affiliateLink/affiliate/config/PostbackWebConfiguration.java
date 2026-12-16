package com.affiliateLink.affiliate.config;

import com.affiliateLink.affiliate.security.PostbackRateLimitInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.handler.MappedInterceptor;

@Configuration
public class PostbackWebConfiguration {
    @Bean
    public MappedInterceptor postbackRateLimitMapping(PostbackRateLimitInterceptor interceptor) {
        return new MappedInterceptor(new String[]{"/api/v1/postbacks"}, interceptor);
    }
}
