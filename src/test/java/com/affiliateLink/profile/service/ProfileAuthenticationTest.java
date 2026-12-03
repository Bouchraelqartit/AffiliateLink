package com.affiliateLink.profile.service;

import com.affiliateLink.profile.entity.Advertiser;
import com.affiliateLink.profile.entity.Niche;
import com.affiliateLink.profile.entity.ProfileStatus;
import com.affiliateLink.profile.entity.Publisher;
import com.affiliateLink.profile.repository.ProfileRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProfileAuthenticationTest {

    @Mock
    private ProfileRepository profileRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ProfileService profileService;

    @Test
    void acceptsActiveAdvertiser() {
        Advertiser advertiser = advertiser();
        advertiser.changeStatus(ProfileStatus.ACTIVE);

        when(profileRepository.findById(11L))
                .thenReturn(Optional.of(advertiser));

        assertTrue(profileService.isProfileActive(11L));
    }

    @Test
    void acceptsActivePublisher() {
        Publisher publisher = new Publisher(
                "publisher@example.test",
                "Demo",
                "Publisher",
                Niche.TECH,
                "Test profile",
                "MA"
        );
        publisher.changeStatus(ProfileStatus.ACTIVE);

        when(profileRepository.findById(12L))
                .thenReturn(Optional.of(publisher));

        assertTrue(profileService.isProfileActive(12L));
    }

    @Test
    void rejectsPendingProfile() {
        Advertiser advertiser = advertiser();

        when(profileRepository.findById(11L))
                .thenReturn(Optional.of(advertiser));

        assertFalse(profileService.isProfileActive(11L));
    }

    @Test
    void rejectsSuspendedProfile() {
        Advertiser advertiser = advertiser();
        advertiser.changeStatus(ProfileStatus.ACTIVE);
        advertiser.changeStatus(ProfileStatus.SUSPENDED);

        when(profileRepository.findById(11L))
                .thenReturn(Optional.of(advertiser));

        assertFalse(profileService.isProfileActive(11L));
    }

    @Test
    void rejectsMissingProfile() {
        when(profileRepository.findById(99L))
                .thenReturn(Optional.empty());

        assertFalse(profileService.isProfileActive(99L));
    }

    @Test
    void rejectsNullProfileId() {
        assertFalse(profileService.isProfileActive(null));

        verifyNoInteractions(profileRepository);
    }

    private Advertiser advertiser() {
        return new Advertiser(
                "advertiser@example.test",
                "Demo Brand",
                "TECH",
                "https://example.test"
        );
    }
}