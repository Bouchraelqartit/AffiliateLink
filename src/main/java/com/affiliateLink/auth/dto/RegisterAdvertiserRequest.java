package com.affiliateLink.auth.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterAdvertiserRequest(

        @NotBlank
        @Email
        @Size(max = 255)
        String email,

        @NotBlank
        @Size(min = 12, max = 72)
        String password,

        @NotBlank
        @Size(max = 255)
        String companyName,

        @NotBlank
        @Size(max = 255)
        String sector,

        @NotBlank
        @Size(max = 255)
        String website

) {
    @Override
    public String toString() {
        return "RegisterAdvertiserRequest[redacted]";
    }
}