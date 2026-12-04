package com.affiliateLink.auth.security;

import com.affiliateLink.auth.service.JwtAuthenticationService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.TransactionException;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

// Instantiated only inside SecurityConfig: no Servlet auto-registration.
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Pattern BEARER = Pattern.compile(
            "^Bearer +([A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+)$",
            Pattern.CASE_INSENSITIVE
    );

    private final JwtAuthenticationService authenticationService;
    private final SecurityProblemHandler problemHandler;

    public JwtAuthenticationFilter(
            JwtAuthenticationService authenticationService,
            SecurityProblemHandler problemHandler
    ) {
        this.authenticationService = authenticationService;
        this.problemHandler = problemHandler;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain chain
    ) throws ServletException, IOException {
        List<String> headers = Collections.list(
                request.getHeaders(HttpHeaders.AUTHORIZATION)
        );

        if (headers.isEmpty()) {
            // AuthorizationFilter decides whether this route is public.
            chain.doFilter(request, response);
            return;
        }

        try {
            if (headers.size() != 1) {
                throw new BadCredentialsException("Invalid token");
            }
            Matcher matcher = BEARER.matcher(headers.get(0));
            if (!matcher.matches()) {
                throw new BadCredentialsException("Invalid token");
            }

            Authentication authentication = authenticationService.authenticate(
                    matcher.group(1)
            );
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
        } catch (AuthenticationException exception) {
            SecurityContextHolder.clearContext();
            problemHandler.commence(request, response, exception);
            return;
        } catch (DataAccessException | TransactionException exception) {
            SecurityContextHolder.clearContext();
            problemHandler.commence(request, response,
                    new AuthenticationServiceException(
                            "Authentication service unavailable"
                    ));
            return;
        }

        // Deliberately outside the catch: controller errors are not login errors.
        // SecurityContextHolderFilter clears the context when the request ends.
        chain.doFilter(request, response);
    }
}
