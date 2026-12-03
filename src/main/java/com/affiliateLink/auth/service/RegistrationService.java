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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.nio.charset.StandardCharsets;

@Service
@Transactional
public class RegistrationService {

    private final UserAccountRepository accountRepository;
    private final ProfileApi profileApi;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(
            UserAccountRepository accountRepository,
            ProfileApi profileApi,
            PasswordEncoder passwordEncoder
    ) {
        this.accountRepository = accountRepository;
        this.profileApi = profileApi;
        this.passwordEncoder = passwordEncoder;
    }

    public RegistrationResponse registerAdvertiser(
            RegisterAdvertiserRequest request
    ) {
        ensureEmailAvailable(request.email());
        String passwordHash = hashPassword(request.password());

        CreatedProfile profile = profileApi.createAdvertiserProfile(
                new CreateAdvertiserProfileCommand(
                        request.email(),
                        request.companyName(),
                        request.sector(),
                        request.website()
                )
        );

        return createAccount(profile, passwordHash, Role.ADVERTISER);
    }

    public RegistrationResponse registerPublisher(
            RegisterPublisherRequest request
    ) {
        ensureEmailAvailable(request.email());
        String passwordHash = hashPassword(request.password());

        CreatedProfile profile = profileApi.createPublisherProfile(
                new CreatePublisherProfileCommand(
                        request.email(),
                        request.firstName(),
                        request.lastName(),
                        request.niche(),
                        request.bio(),
                        request.country()
                )
        );

        return createAccount(profile, passwordHash, Role.PUBLISHER);
    }

    private void ensureEmailAvailable(String email) {
        if (accountRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(email);
        }
    }

    private String hashPassword(String password) {
        if (password == null
                || password.isBlank()
                || password.length() < 12) {
            throw new IllegalArgumentException(
                    "Password must contain at least 12 characters"
            );
        }

        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalArgumentException(
                    "Password must not exceed 72 UTF-8 bytes"
            );
        }

        return passwordEncoder.encode(password);
    }

    private RegistrationResponse createAccount(
            CreatedProfile profile,
            String passwordHash,
            Role role
    ) {
        UserAccount account = new UserAccount(
                profile.email(),
                passwordHash,
                role,
                profile.id()
        );

        UserAccount savedAccount = accountRepository.save(account);

        return new RegistrationResponse(
                savedAccount.getId(),
                savedAccount.getProfileId(),
                savedAccount.getEmail(),
                savedAccount.getRole(),
                profile.status(),
                savedAccount.getCreatedAt()
        );
    }
}