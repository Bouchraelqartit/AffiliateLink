package com.affiliateLink.auth.service;

import com.affiliateLink.auth.config.JwtConfig;
import com.affiliateLink.auth.config.JwtProperties;
import com.affiliateLink.auth.dto.LoginRequest;
import com.affiliateLink.auth.dto.TokenResponse;
import com.affiliateLink.auth.entity.AuthSession;
import com.affiliateLink.auth.entity.RefreshToken;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.AuthSessionRepository;
import com.affiliateLink.auth.repository.RefreshTokenRepository;
import com.affiliateLink.auth.repository.UserAccountRepository;
import com.affiliateLink.auth.security.AccountPrincipal;
import com.affiliateLink.auth.security.TokenHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.*;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoginServiceTest {

    private static final String EMAIL = "account@example.test";
    private static final String PASSWORD = "Test-password-123!";
    private static final Instant NOW =
            Instant.parse("2026-12-03T12:00:00Z");
    private static final UUID SESSION_ID =
            UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Mock private AuthenticationManager authenticationManager;
    @Mock private UserAccountRepository accountRepository;
    @Mock private AuthSessionRepository sessionRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;

    private final TokenHasher tokenHasher = new TokenHasher();
    private JwtService jwtService;
    private LoginService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        JwtProperties properties = new JwtProperties(
                Base64.getEncoder().encodeToString(new byte[32]),
                "affiliatelink",
                Duration.ofMinutes(5),
                Duration.ofMinutes(30),
                Duration.ofDays(7)
        );

        JwtConfig config = new JwtConfig();
        SecretKey key = config.jwtSigningKey(properties);
        jwtService = new JwtService(
                config.jwtEncoder(key), key, properties, clock
        );

        service = new LoginService(
                authenticationManager, accountRepository,
                sessionRepository, refreshTokenRepository,
                jwtService, tokenHasher, properties, clock
        );
    }

    @Test
    void logsInAndStoresOnlyRefreshTokenHash() {
        UserAccount account = prepareSuccessfulLogin();

        TokenResponse response = service.login(
                new LoginRequest(EMAIL, PASSWORD)
        );

        assertEquals("Bearer", response.tokenType());
        Jwt access = jwtService.readAccessToken(response.accessToken());
        Jwt refresh = jwtService.readRefreshToken(response.refreshToken());

        assertEquals("7", access.getSubject());
        assertEquals("7", refresh.getSubject());
        assertEquals(NOW.plusSeconds(300), response.accessExpiresAt());
        assertEquals(NOW.plusSeconds(1800), response.refreshExpiresAt());

        ArgumentCaptor<AuthSession> sessionCaptor =
                ArgumentCaptor.forClass(AuthSession.class);
        verify(sessionRepository).save(sessionCaptor.capture());
        AuthSession session = sessionCaptor.getValue();

        assertSame(account, session.getUserAccount());
        assertEquals(NOW.plus(Duration.ofDays(7)),
                session.getAbsoluteExpiresAt());
        assertEquals(NOW.plusSeconds(1800),
                session.getIdleExpiresAt());

        ArgumentCaptor<RefreshToken> refreshCaptor =
                ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(refreshCaptor.capture());
        RefreshToken stored = refreshCaptor.getValue();

        assertSame(session, stored.getSession());
        assertEquals(UUID.fromString(refresh.getId()), stored.getJti());
        assertEquals(response.refreshExpiresAt(), stored.getExpiresAt());
        assertEquals(tokenHasher.hash(response.refreshToken()),
                stored.getTokenHash());
        assertNotEquals(response.refreshToken(), stored.getTokenHash());
        assertNull(stored.getConsumedAt());
    }

    @ParameterizedTest
    @MethodSource("authenticationFailures")
    void doesNotPersistAnythingWhenAuthenticationFails(
            AuthenticationException failure
    ) {
        when(authenticationManager.authenticate(any())).thenThrow(failure);

        assertSame(failure, assertThrows(
                AuthenticationException.class,
                () -> service.login(new LoginRequest(EMAIL, PASSWORD))
        ));

        verifyNoInteractions(
                accountRepository, sessionRepository, refreshTokenRepository
        );
    }

    @ParameterizedTest
    @MethodSource("invalidPasswords")
    void rejectsInvalidPasswordBeforeAuthentication(String password) {
        assertThrows(
                BadCredentialsException.class,
                () -> service.login(new LoginRequest(EMAIL, password))
        );

        verifyNoInteractions(
                authenticationManager, accountRepository,
                sessionRepository, refreshTokenRepository
        );
    }

    @Test
    void rejectsAccountThatDisappearedAfterAuthentication() {
        authenticateAs(account());
        when(accountRepository.findById(7L)).thenReturn(Optional.empty());

        assertThrows(
                BadCredentialsException.class,
                () -> service.login(new LoginRequest(EMAIL, PASSWORD))
        );
        verifyNoInteractions(sessionRepository, refreshTokenRepository);
    }

    @Test
    void rejectsAccountDisabledAfterAuthentication() {
        UserAccount account = account();
        authenticateAs(account);
        account.disable();
        when(accountRepository.findById(7L))
                .thenReturn(Optional.of(account));

        assertThrows(
                BadCredentialsException.class,
                () -> service.login(new LoginRequest(EMAIL, PASSWORD))
        );
        verifyNoInteractions(sessionRepository, refreshTokenRepository);
    }

    @Test
    void propagatesRefreshPersistenceFailure() {
        prepareSuccessfulLogin();
        when(refreshTokenRepository.save(any(RefreshToken.class)))
                .thenThrow(new DataIntegrityViolationException(
                        "Test persistence failure"
                ));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> service.login(new LoginRequest(EMAIL, PASSWORD))
        );
    }

    private UserAccount prepareSuccessfulLogin() {
        UserAccount account = account();
        authenticateAs(account);
        when(accountRepository.findById(7L))
                .thenReturn(Optional.of(account));

        when(sessionRepository.save(any(AuthSession.class)))
                .thenAnswer(invocation -> {
                    AuthSession session = invocation.getArgument(0);
                    ReflectionTestUtils.setField(session, "id", SESSION_ID);
                    return session;
                });
        return account;
    }

    private void authenticateAs(UserAccount account) {
        AccountPrincipal principal = new AccountPrincipal(account, true);
        when(authenticationManager.authenticate(any()))
                .thenReturn(
                        UsernamePasswordAuthenticationToken.authenticated(
                                principal, null, principal.getAuthorities()
                        )
                );
    }

    private UserAccount account() {
        UserAccount account = new UserAccount(
                EMAIL, "unused-test-hash", Role.ADVERTISER, 11L
        );
        ReflectionTestUtils.setField(account, "id", 7L);
        return account;
    }

    private static Stream<AuthenticationException> authenticationFailures() {
        return Stream.of(
                new BadCredentialsException("Test failure"),
                new DisabledException("Test failure"),
                new LockedException("Test failure"),
                new AuthenticationServiceException("Test failure")
        );
    }

    private static Stream<String> invalidPasswords() {
        return Stream.of(
                null, "", " ", "a".repeat(73), "\u00e9".repeat(37)
        );
    }
}
