package com.affiliateLink.auth;

import com.affiliateLink.auth.config.AuthenticationConfig;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.UserAccountRepository;
import com.affiliateLink.auth.security.AccountPrincipal;
import com.affiliateLink.auth.service.AccountUserDetailsService;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthenticationManagerTest {

    private static final String EMAIL = "account@example.test";
    private static final String PASSWORD = "Test-password-123!";

    @Mock
    private UserAccountRepository userAccountRepository;

    @Mock
    private ProfileApi profileApi;

    private PasswordEncoder passwordEncoder;
    private AuthenticationManager authenticationManager;

    @BeforeEach
    void setUp() {
        // Coût réduit uniquement pour accélérer les tests.
        passwordEncoder = new BCryptPasswordEncoder(4);

        AccountUserDetailsService userDetailsService =
                new AccountUserDetailsService(
                        userAccountRepository,
                        profileApi
                );

        authenticationManager = new AuthenticationConfig()
                .authenticationManager(
                        userDetailsService,
                        passwordEncoder
                );
    }

    @ParameterizedTest
    @EnumSource(
            value = Role.class,
            names = {"ADVERTISER", "PUBLISHER"}
    )
    void authenticatesActiveAccountWithCorrectPassword(Role role) {
        UserAccount account = givenAccount(role, true);
        when(profileApi.isProfileActive(11L)).thenReturn(true);

        Authentication result = authenticate(PASSWORD);

        assertTrue(result.isAuthenticated());

        AccountPrincipal principal = assertInstanceOf(
                AccountPrincipal.class,
                result.getPrincipal()
        );

        assertEquals(7L, principal.getAccountId());
        assertEquals(11L, principal.getProfileId());
        assertEquals(role, principal.getRole());

        assertTrue(result.getAuthorities().stream()
                .anyMatch(authority ->
                        authority.getAuthority()
                                .equals("ROLE_" + role.name())
                ));

        // Les credentials sont effacés du résultat après authentification.
        assertNull(result.getCredentials());
        assertNull(principal.getPassword());

        // Le hash conservé dans l'entité reste intact.
        assertTrue(passwordEncoder.matches(
                PASSWORD,
                account.getPasswordHash()
        ));
    }

    @Test
    void rejectsIncorrectPassword() {
        givenAccount(Role.ADVERTISER, true);
        when(profileApi.isProfileActive(11L)).thenReturn(true);

        assertThrows(
                BadCredentialsException.class,
                () -> authenticate("Incorrect-password-123!")
        );
    }

    @Test
    void rejectsUnknownEmail() {
        when(userAccountRepository.findByEmail(EMAIL))
                .thenReturn(Optional.empty());

        assertThrows(
                BadCredentialsException.class,
                () -> authenticate(PASSWORD)
        );

        verifyNoInteractions(profileApi);
    }

    @Test
    void rejectsInactiveProfile() {
        givenAccount(Role.PUBLISHER, true);
        when(profileApi.isProfileActive(11L)).thenReturn(false);

        assertThrows(
                DisabledException.class,
                () -> authenticate(PASSWORD)
        );
    }

    @Test
    void rejectsDisabledAccount() {
        givenAccount(Role.ADVERTISER, false);

        assertThrows(
                DisabledException.class,
                () -> authenticate(PASSWORD)
        );

        verifyNoInteractions(profileApi);
    }

    @Test
    void authenticatesEnabledAdminWithoutCommercialProfile() {
        givenAccount(Role.ADMIN, true);

        Authentication result = authenticate(PASSWORD);

        assertTrue(result.isAuthenticated());

        AccountPrincipal principal = assertInstanceOf(
                AccountPrincipal.class,
                result.getPrincipal()
        );

        assertEquals(Role.ADMIN, principal.getRole());
        assertNull(principal.getProfileId());

        verifyNoInteractions(profileApi);
    }

    private Authentication authenticate(String password) {
        return authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        EMAIL,
                        password
                )
        );
    }

    private UserAccount givenAccount(Role role, boolean enabled) {
        UserAccount account = new UserAccount(
                EMAIL,
                passwordEncoder.encode(PASSWORD),
                role,
                role == Role.ADMIN ? null : 11L
        );

        ReflectionTestUtils.setField(account, "id", 7L);

        if (!enabled) {
            account.disable();
        }

        when(userAccountRepository.findByEmail(EMAIL))
                .thenReturn(Optional.of(account));

        return account;
    }
}