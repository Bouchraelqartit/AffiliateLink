package com.affiliateLink.auth.config;

import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.security.AccountPrincipal;
import com.affiliateLink.auth.security.JwtAuthenticationFilter;
import com.affiliateLink.auth.security.SecurityProblemHandler;
import com.affiliateLink.auth.service.JwtAuthenticationService;
import jakarta.servlet.DispatcherType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationService authenticationService,
            SecurityProblemHandler problemHandler
    ) throws Exception {
        JwtAuthenticationFilter jwtFilter = new JwtAuthenticationFilter(
                authenticationService, problemHandler
        );

        SecurityFilterChain chain = http
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET,
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness").permitAll()
                        .requestMatchers("/actuator", "/actuator/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/auth/login",
                                "/api/auth/refresh",
                                "/api/auth/logout",
                                "/api/auth/register/advertiser",
                                "/api/auth/register/publisher").permitAll()
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/admin/profiles/{id}/status").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET,
                                "/api/advertisers", "/api/publishers").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/advertisers", "/api/publishers").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET,
                                "/api/advertisers/{id}").access(profileAccess(Role.ADVERTISER))
                        .requestMatchers(HttpMethod.GET,
                                "/api/publishers/{id}").access(profileAccess(Role.PUBLISHER))
                        .requestMatchers(HttpMethod.GET,
                                "/api/offres", "/api/offres/{id}")
                                .hasAnyRole("ADVERTISER", "PUBLISHER", "ADMIN")
                        .requestMatchers(HttpMethod.POST,
                                "/api/offres", "/api/offres/{offerId}/campaigns")
                                .hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.PUT,
                                "/api/offres/{id}").hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.PATCH,
                                "/api/campaigns/{id}/status").hasRole("ADVERTISER")
                        .requestMatchers(HttpMethod.GET,
                                "/api/campaigns").hasAnyRole("ADVERTISER", "ADMIN")
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/campaigns/{campaignId}/participations"
                        )
                        .hasRole("PUBLISHER")
                        .requestMatchers(HttpMethod.GET, "/r/{code}")
                        .permitAll()
                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/postbacks"
                        )
                        .hasRole("ADVERTISER")
                        .requestMatchers(
                                HttpMethod.PATCH,
                                "/api/v1/commissions/{commissionId}/validate",
                                "/api/v1/commissions/{commissionId}/reject"
                        )
                        .hasRole("ADVERTISER")

                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/publishers/me/performances",
                                "/api/v1/publishers/me/commissions").hasRole("PUBLISHER")
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/advertisers/me/performances",
                                "/api/v1/advertisers/me/campaigns/{campaignId}/performances",
                                "/api/v1/advertisers/me/campaigns/{campaignId}/commissions")
                                .hasRole("ADVERTISER")
                        .anyRequest().denyAll())
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();

        log.info("Security filters: {}", chain.getFilters().stream()
                .map(filter -> filter.getClass().getSimpleName()).toList());
        return chain;
    }

    private AuthorizationManager<RequestAuthorizationContext> profileAccess(Role role) {
        return (authentication, context) -> new AuthorizationDecision(
                mayReadProfile(authentication.get(), context, role)
        );
    }

    private boolean mayReadProfile(
            Authentication authentication,
            RequestAuthorizationContext context,
            Role role
    ) {
        if (!(authentication.getPrincipal() instanceof AccountPrincipal principal)) {
            return false;
        }
        if (principal.getRole() == Role.ADMIN) {
            return true;
        }
        if (principal.getRole() != role || principal.getProfileId() == null) {
            return false;
        }
        try {
            Long requestedId = Long.valueOf(context.getVariables().get("id"));
            return principal.getProfileId().equals(requestedId);
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
