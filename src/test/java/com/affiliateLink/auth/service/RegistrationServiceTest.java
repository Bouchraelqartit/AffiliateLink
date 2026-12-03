package com.affiliateLink.auth.service;

import com.affiliateLink.auth.dto.RegisterAdvertiserRequest;
import com.affiliateLink.auth.dto.RegisterPublisherRequest;
import com.affiliateLink.auth.dto.RegistrationResponse;
import com.affiliateLink.auth.entity.Role;
import com.affiliateLink.auth.entity.UserAccount;
import com.affiliateLink.auth.repository.UserAccountRepository;
import com.affiliateLink.common.EmailAlreadyExistsException;
import com.affiliateLink.profile.api.CreateAdvertiserProfileCommand;
import com.affiliateLink.profile.api.CreatePublisherProfileCommand;
import com.affiliateLink.profile.api.CreatedProfile;
import com.affiliateLink.profile.api.ProfileApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RegistrationServiceTest {

    private static final String PASSWORD = "Test-password-123!";

    @Mock
    private UserAccountRepository accountRepository;

    @Mock
    private ProfileApi profileApi;

    private PasswordEncoder passwordEncoder;
    private RegistrationService service;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder(4);

        service = new RegistrationService(
                accountRepository,
                profileApi,
                passwordEncoder
        );
    }

    @Test
    void registersAdvertiserWithHashedPasswordAndPendingProfile() {
        RegisterAdvertiserRequest request =
                advertiserRequest(PASSWORD);

        CreateAdvertiserProfileCommand command =
                new CreateAdvertiserProfileCommand(
                        request.email(),
                        request.companyName(),
                        request.sector(),
                        request.website()
                );

        when(profileApi.createAdvertiserProfile(command))
                .thenReturn(new CreatedProfile(
                        41L, request.email(), "PENDING"
                ));

        simulateAccountSave();

        RegistrationResponse response =
                service.registerAdvertiser(request);

        UserAccount account = capturedAccount();

        assertAll(
                () -> assertEquals(7L, response.accountId()),
                () -> assertEquals(41L, response.profileId()),
                () -> assertEquals(request.email(), response.email()),
                () -> assertEquals(Role.ADVERTISER, response.role()),
                () -> assertEquals("PENDING", response.profileStatus()),
                () -> assertNotNull(response.createdAt()),
                () -> assertEquals(Role.ADVERTISER, account.getRole()),
                () -> assertEquals(41L, account.getProfileId()),
                () -> assertNotEquals(
                        PASSWORD, account.getPasswordHash()
                ),
                () -> assertTrue(passwordEncoder.matches(
                        PASSWORD, account.getPasswordHash()
                )),
                () -> assertFalse(passwordEncoder.matches(
                        "Wrong-password-123!", account.getPasswordHash()
                ))
        );
    }

    @Test
    void registersPublisherWithPublisherRole() {
        RegisterPublisherRequest request =
                new RegisterPublisherRequest(
                        "publisher@example.test",
                        PASSWORD,
                        "Demo",
                        "Publisher",
                        "TECH",
                        "Test profile",
                        "MA"
                );

        CreatePublisherProfileCommand command =
                new CreatePublisherProfileCommand(
                        request.email(),
                        request.firstName(),
                        request.lastName(),
                        request.niche(),
                        request.bio(),
                        request.country()
                );

        when(profileApi.createPublisherProfile(command))
                .thenReturn(new CreatedProfile(
                        42L, request.email(), "PENDING"
                ));

        simulateAccountSave();

        RegistrationResponse response =
                service.registerPublisher(request);

        UserAccount account = capturedAccount();

        assertAll(
                () -> assertEquals(7L, response.accountId()),
                () -> assertEquals(42L, response.profileId()),
                () -> assertEquals(Role.PUBLISHER, response.role()),
                () -> assertEquals("PENDING", response.profileStatus()),
                () -> assertEquals(Role.PUBLISHER, account.getRole()),
                () -> assertTrue(passwordEncoder.matches(
                        PASSWORD, account.getPasswordHash()
                ))
        );
    }

    @Test
    void rejectsAnEmailAlreadyUsedByAnAccount() {
        RegisterAdvertiserRequest request =
                advertiserRequest(PASSWORD);

        when(accountRepository.existsByEmail(request.email()))
                .thenReturn(true);

        assertThrows(
                EmailAlreadyExistsException.class,
                () -> service.registerAdvertiser(request)
        );

        verifyNoInteractions(profileApi);
        verify(accountRepository, never()).save(any(UserAccount.class));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "court"})
    void rejectsMissingBlankOrShortPassword(String password) {
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerAdvertiser(
                        advertiserRequest(password)
                )
        );

        verifyNoInteractions(profileApi);
        verify(accountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void rejectsPasswordExceeding72Utf8Bytes() {
        // 37 caractères "é" occupent 74 octets en UTF-8.
        String password = "\u00e9".repeat(37);

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registerAdvertiser(
                        advertiserRequest(password)
                )
        );

        verifyNoInteractions(profileApi);
        verify(accountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void doesNotSaveAccountWhenProfileCreationFails() {
        EmailAlreadyExistsException failure =
                new EmailAlreadyExistsException("brand@example.test");

        when(profileApi.createAdvertiserProfile(any()))
                .thenThrow(failure);

        EmailAlreadyExistsException thrown = assertThrows(
                EmailAlreadyExistsException.class,
                () -> service.registerAdvertiser(
                        advertiserRequest(PASSWORD)
                )
        );

        assertSame(failure, thrown);
        verify(accountRepository, never()).save(any(UserAccount.class));
    }

    @Test
    void propagatesAccountPersistenceFailure() {
        when(profileApi.createAdvertiserProfile(any()))
                .thenReturn(new CreatedProfile(
                        41L, "brand@example.test", "PENDING"
                ));

        when(accountRepository.save(any(UserAccount.class)))
                .thenThrow(new DataIntegrityViolationException(
                        "Unique constraint violation"
                ));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> service.registerAdvertiser(
                        advertiserRequest(PASSWORD)
                )
        );
    }

    private RegisterAdvertiserRequest advertiserRequest(String password) {
        return new RegisterAdvertiserRequest(
                "brand@example.test",
                password,
                "Demo Brand",
                "TECH",
                "https://example.test"
        );
    }

    private void simulateAccountSave() {
        when(accountRepository.save(any(UserAccount.class)))
                .thenAnswer(invocation -> {
                    UserAccount account = invocation.getArgument(0);

                    // Simule l'identifiant normalement attribué par JPA.
                    ReflectionTestUtils.setField(account, "id", 7L);

                    return account;
                });
    }

    private UserAccount capturedAccount() {
        ArgumentCaptor<UserAccount> captor =
                ArgumentCaptor.forClass(UserAccount.class);

        verify(accountRepository).save(captor.capture());

        return captor.getValue();
    }
}