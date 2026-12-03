package com.affiliateLink.profile.api;

public record CreatePublisherProfileCommand(
        String email,
        String firstName,
        String lastName,
        String niche,
        String bio,
        String country
) {
}