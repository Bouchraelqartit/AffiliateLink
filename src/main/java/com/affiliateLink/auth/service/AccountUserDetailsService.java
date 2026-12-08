package com.affiliateLink.auth.service;

import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.UserAccountRepository;
import com.affiliateLink.auth.security.AccountPrincipal;
import com.affiliateLink.profile.api.ProfileApi;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AccountUserDetailsService implements UserDetailsService {

    private final UserAccountRepository userAccountRepository;
    private final ProfileApi profileApi;

    public AccountUserDetailsService(
            UserAccountRepository userAccountRepository,
            ProfileApi profileApi
    ) {
        this.userAccountRepository = userAccountRepository;
        this.profileApi = profileApi;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        UserAccount account = userAccountRepository.findByEmail(email)
                .orElseThrow(() ->
                        new UsernameNotFoundException("Invalid credentials")
                );

        boolean enabled = account.isEnabled()
                && (
                account.getRole() == Role.ADMIN
                        || profileApi.isProfileActive(account.getProfileId())
                        || (
                        account.getRole() == Role.PUBLISHER
                                && profileApi.isPublisherPending(account.getProfileId())
                )
        );

        return new AccountPrincipal(account, enabled);
    }
}