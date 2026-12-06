package com.affiliateLink.auth.service;

import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

@Service
public class LogoutService {

    private final JwtService jwtService;
    private final SessionRevocationService revocationService;

    public LogoutService(JwtService jwtService, SessionRevocationService revocationService) {
        this.jwtService = jwtService;
        this.revocationService = revocationService;
    }

    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 4096) {
            throw invalidCredentials();
        }

        Jwt jwt;
        try {
            jwt = jwtService.readRefreshToken(rawToken);
        } catch (JwtException | IllegalArgumentException exception) {
            throw invalidCredentials();
        }

        try {
            // The dedicated transaction completes before HTTP 204 is returned.
            revocationService.revoke(jwt, rawToken);
        } catch (DataAccessException | TransactionException exception) {
            throw new AuthenticationServiceException(
                    "Authentication service unavailable"
            );
        }
    }

    private static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Invalid credentials");
    }
}
