package com.affiliateLink.auth.security;

import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.List;

public class AccountPrincipal extends User {

    private static final long serialVersionUID = 1L;

    private final Long accountId;
    private final Long profileId;
    private final Role role;

    public AccountPrincipal(UserAccount account, boolean enabled) {
        super(
                account.getEmail(),
                account.getPasswordHash(),
                enabled,
                true,
                true,
                true,
                List.of(new SimpleGrantedAuthority(
                        "ROLE_" + account.getRole().name()
                ))
        );

        this.accountId = account.getId();
        this.profileId = account.getProfileId();
        this.role = account.getRole();
    }

    public Long getAccountId() {
        return accountId;
    }

    public Long getProfileId() {
        return profileId;
    }

    public Role getRole() {
        return role;
    }

    @Override
    public String toString() {
        return "AccountPrincipal[redacted]";
    }
}