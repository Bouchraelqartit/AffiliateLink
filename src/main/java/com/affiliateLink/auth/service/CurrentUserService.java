package com.affiliateLink.auth.service;

import com.affiliateLink.auth.api.CurrentUserApi;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.security.AccountPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService implements CurrentUserApi {

    @Override
    public Long requireAdvertiserProfileId() {
        AccountPrincipal principal = requirePrincipal();
        if (principal.getRole() != Role.ADVERTISER
                || principal.getProfileId() == null
                || principal.getProfileId() <= 0) {
            throw new AccessDeniedException("Access denied");
        }
        return principal.getProfileId();
    }

    @Override
    public Long requirePublisherProfileId() {
        AccountPrincipal principal = requirePrincipal();

        if (principal.getRole() != Role.PUBLISHER
                || principal.getProfileId() == null
                || principal.getProfileId() <= 0) {
            throw new AccessDeniedException("Access denied");
        }

        return principal.getProfileId();
    }

    @Override
    public void requireCatalogAccess() {
        Role role = requirePrincipal().getRole();
        if (role != Role.ADVERTISER && role != Role.PUBLISHER && role != Role.ADMIN) {
            throw new AccessDeniedException("Access denied");
        }
    }

    @Override
    public boolean isAdministrator() {
        return requirePrincipal().getRole() == Role.ADMIN;
    }

    private AccountPrincipal requirePrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof AccountPrincipal principal)) {
            throw new AuthenticationCredentialsNotFoundException("Authentication required");
        }
        if (!principal.isEnabled()) {
            throw new DisabledException("Authentication required");
        }
        return principal;
    }
}
