package com.affiliateLink.auth.service;

import com.affiliateLink.auth.entity.AuthSession;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.AuthSessionRepository;
import com.affiliateLink.auth.security.AccountPrincipal;
import com.affiliateLink.profile.api.ProfileApi;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Objects;
import java.util.UUID;

@Service
public class JwtAuthenticationService {

    private final JwtService jwtService;
    private final AuthSessionRepository sessions;
    private final ProfileApi profiles;
    private final Clock clock;

    public JwtAuthenticationService(
            JwtService jwtService,
            AuthSessionRepository sessions,
            ProfileApi profiles,
            Clock clock
    ) {
        this.jwtService = jwtService;
        this.sessions = sessions;
        this.profiles = profiles;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Authentication authenticate(String rawToken) {
        Jwt jwt;
        Long accountId;
        UUID sessionId;
        try {
            jwt = jwtService.readAccessToken(rawToken);
            accountId = Long.valueOf(jwt.getSubject());
            sessionId = UUID.fromString(jwt.getClaimAsString("sid"));
        } catch (JwtException | IllegalArgumentException exception) {
            throw invalidToken();
        }

        AuthSession session = sessions.findById(sessionId)
                .orElseThrow(JwtAuthenticationService::invalidToken);
        UserAccount account = session.getUserAccount();

        if (!session.isActive(clock.instant())
                || !Objects.equals(accountId, account.getId())
                || !account.isEnabled()
                || !account.getRole().name().equals(jwt.getClaimAsString("role"))) {
            throw invalidToken();
        }

        String currentProfileId = account.getProfileId() == null
                ? null : account.getProfileId().toString();
        if (!Objects.equals(currentProfileId, jwt.getClaimAsString("profile_id"))) {
            throw invalidToken();
        }

        boolean profileAllowed =
                account.getRole() == Role.ADMIN
                        || profiles.isProfileActive(account.getProfileId())
                        || (
                        account.getRole() == Role.PUBLISHER
                                && profiles.isPublisherPending(account.getProfileId())
                );

        if (!profileAllowed) {
            throw invalidToken();
        }

        AccountPrincipal principal = new AccountPrincipal(account, true);
        principal.eraseCredentials();
        return UsernamePasswordAuthenticationToken.authenticated(
                principal, null, principal.getAuthorities()
        );
    }

    private static BadCredentialsException invalidToken() {
        return new BadCredentialsException("Invalid token");
    }
}
