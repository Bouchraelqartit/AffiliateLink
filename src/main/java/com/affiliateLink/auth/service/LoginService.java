package com.affiliateLink.auth.service;

import com.affiliateLink.auth.config.JwtProperties;
import com.affiliateLink.auth.dto.LoginRequest;
import com.affiliateLink.auth.dto.TokenResponse;
import com.affiliateLink.auth.entity.AuthSession;
import com.affiliateLink.auth.entity.RefreshToken;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.AuthSessionRepository;
import com.affiliateLink.auth.repository.RefreshTokenRepository;
import com.affiliateLink.auth.repository.UserAccountRepository;
import com.affiliateLink.auth.security.AccountPrincipal;
import com.affiliateLink.auth.security.TokenHasher;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Service
@Transactional
public class LoginService {

    private final AuthenticationManager authenticationManager;
    private final UserAccountRepository accountRepository;
    private final AuthSessionRepository sessionRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtService jwtService;
    private final TokenHasher tokenHasher;
    private final JwtProperties properties;
    private final Clock clock;

    public LoginService(
            AuthenticationManager authenticationManager,
            UserAccountRepository accountRepository,
            AuthSessionRepository sessionRepository,
            RefreshTokenRepository refreshTokenRepository,
            JwtService jwtService,
            TokenHasher tokenHasher,
            JwtProperties properties,
            Clock clock
    ) {
        this.authenticationManager = authenticationManager;
        this.accountRepository = accountRepository;
        this.sessionRepository = sessionRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtService = jwtService;
        this.tokenHasher = tokenHasher;
        this.properties = properties;
        this.clock = clock;
    }

    public TokenResponse login(LoginRequest request) {
        validateCredentials(request);

        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        request.email(), request.password()
                )
        );

        if (!(authentication.getPrincipal() instanceof AccountPrincipal principal)) {
            throw new AuthenticationServiceException(
                    "Authentication service unavailable"
            );
        }

        UserAccount account = accountRepository
                .findById(principal.getAccountId())
                .orElseThrow(() ->
                        new BadCredentialsException("Invalid credentials")
                );

        if (!account.isEnabled()) {
            throw new BadCredentialsException("Invalid credentials");
        }

        Instant now = clock.instant().truncatedTo(ChronoUnit.SECONDS);

        AuthSession session = sessionRepository.save(
                new AuthSession(
                        account,
                        now.plus(properties.sessionAbsoluteTtl()),
                        now.plus(properties.sessionIdleTtl())
                )
        );

        Jwt accessToken = jwtService.createAccessToken(
                account, session.getId(), session.getIdleExpiresAt()
        );

        UUID refreshId = UUID.randomUUID();

        Jwt refreshToken = jwtService.createRefreshToken(
                account.getId(), session.getId(), refreshId,
                session.getIdleExpiresAt()
        );

        refreshTokenRepository.save(
                new RefreshToken(
                        refreshId,
                        session,
                        tokenHasher.hash(refreshToken.getTokenValue()),
                        refreshToken.getExpiresAt()
                )
        );

        return new TokenResponse(
                "Bearer",
                accessToken.getTokenValue(),
                accessToken.getExpiresAt(),
                refreshToken.getTokenValue(),
                refreshToken.getExpiresAt()
        );
    }

    private void validateCredentials(LoginRequest request) {
        if (request == null
                || request.email() == null
                || request.email().isBlank()
                || request.password() == null
                || request.password().isBlank()
                || request.password()
                        .getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BadCredentialsException("Invalid credentials");
        }
    }
}
