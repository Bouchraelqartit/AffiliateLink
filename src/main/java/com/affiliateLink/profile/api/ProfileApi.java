package com.affiliateLink.profile.api;

public interface ProfileApi {
    boolean isAdvertiserActive(Long advertiserId);

    CreatedProfile createAdvertiserProfile(CreateAdvertiserProfileCommand command);

    CreatedProfile createPublisherProfile(CreatePublisherProfileCommand command);
}
