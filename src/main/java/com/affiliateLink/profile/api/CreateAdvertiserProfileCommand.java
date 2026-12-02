package com.affiliateLink.profile.api;

public record CreateAdvertiserProfileCommand(
        String email,
        String companyName,
        String sector,
        String website
) {
}