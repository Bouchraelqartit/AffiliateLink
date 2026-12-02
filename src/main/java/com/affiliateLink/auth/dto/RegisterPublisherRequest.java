package com.affiliateLink.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterPublisherRequest(

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotBlank
        @Size(min = 12, max = 72)
        String password,

        @NotBlank
        @Size(max = 255)
        String firstName,

        @NotBlank
        @Size(max = 255)
        String lastName,

        @NotBlank
        @Size(max = 255)
        String niche,

        @Size(max = 500)
        String bio,

        @NotBlank
        @Size(max = 255)
        String country

) {
    @Override
    public String toString() {
        return "RegisterPublisherRequest[redacted]";
    }
}