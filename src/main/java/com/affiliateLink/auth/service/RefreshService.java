package com.affiliateLink.auth.service;

import com.affiliateLink.auth.dto.TokenResponse;
import org.springframework.dao.DataAccessException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;

import java.util.Optional;

@Service
public class RefreshService {

    private final JwtService jwtService;
    private final RefreshRotationService rotationService;

    public RefreshService(JwtService jwtService, RefreshRotationService rotationService) {
        this.jwtService = jwtService;
        this.rotationService = rotationService;
    }

    public TokenResponse refresh(String rawToken) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > 4096) {
            throw invalidCredentials();
        }

        Jwt jwt;
        try {
            // Reject bad signatures, wrong usage and expiration before locking a row.
            jwt = jwtService.readRefreshToken(rawToken);
        } catch (JwtException | IllegalArgumentException exception) {
            throw invalidCredentials();
        }

        Optional<TokenResponse> response;
        try {
            // A separate Spring bean makes the transactional proxy effective.
            // Its transaction commits before a replay becomes HTTP 401 below.
            response = rotationService.rotate(jwt, rawToken);
        } catch (DataAccessException | TransactionException | JwtException exception) {
            throw new AuthenticationServiceException(
                    "Authentication service unavailable"
            );
        }

        return response.orElseThrow(RefreshService::invalidCredentials);
    }

    private static BadCredentialsException invalidCredentials() {
        return new BadCredentialsException("Invalid credentials");
    }
}
