package com.affiliateLink.profile.api;

public interface ProfileApi {

    boolean isAdvertiserActive(Long advertiserId);

    boolean isProfileActive(Long profileId);

    CreatedProfile createAdvertiserProfile(CreateAdvertiserProfileCommand command);

    CreatedProfile createPublisherProfile(CreatePublisherProfileCommand command);
}