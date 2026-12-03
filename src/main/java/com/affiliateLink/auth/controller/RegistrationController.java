package com.affiliateLink.auth.controller;

import com.affiliateLink.auth.dto.RegisterAdvertiserRequest;
import com.affiliateLink.auth.dto.RegisterPublisherRequest;
import com.affiliateLink.auth.dto.RegistrationResponse;
import com.affiliateLink.auth.service.RegistrationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth/register")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(
            RegistrationService registrationService
    ) {
        this.registrationService = registrationService;
    }

    @PostMapping("/advertiser")
    public ResponseEntity<RegistrationResponse> registerAdvertiser(
            @Valid @RequestBody RegisterAdvertiserRequest request
    ) {
        RegistrationResponse response =
                registrationService.registerAdvertiser(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/publisher")
    public ResponseEntity<RegistrationResponse> registerPublisher(
            @Valid @RequestBody RegisterPublisherRequest request
    ) {
        RegistrationResponse response =
                registrationService.registerPublisher(request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}