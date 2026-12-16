package com.affiliateLink.affiliate.security;

import com.affiliateLink.auth.api.CurrentUserApi;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
public class PostbackRateLimitInterceptor implements HandlerInterceptor {
    private final CurrentUserApi currentUser;
    private final PostbackRateLimiter limiter;

    public PostbackRateLimitInterceptor(CurrentUserApi currentUser, PostbackRateLimiter limiter) {
        this.currentUser = currentUser;
        this.limiter = limiter;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("POST".equals(request.getMethod())) {
            limiter.check(currentUser.requireAdvertiserProfileId());
        }
        return true;
    }
}
