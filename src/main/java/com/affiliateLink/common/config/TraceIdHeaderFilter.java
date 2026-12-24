package com.affiliateLink.common.config;

import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.Role;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Component
@Role(BeanDefinition.ROLE_INFRASTRUCTURE)
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class TraceIdHeaderFilter extends OncePerRequestFilter {

    private final ObjectProvider<Tracer> tracers;

    public TraceIdHeaderFilter(ObjectProvider<Tracer> tracers) {
        this.tracers = tracers;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        Tracer tracer = tracers.getIfAvailable();
        if (tracer != null) {
            var context = tracer.currentTraceContext().context();
            if (context != null) {
                response.setHeader("X-Trace-Id", context.traceId());
            }
        }
        filterChain.doFilter(request, response);
    }
}
