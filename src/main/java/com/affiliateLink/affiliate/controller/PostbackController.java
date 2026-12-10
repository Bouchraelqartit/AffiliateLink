package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.ConversionResponse;
import com.affiliateLink.affiliate.dto.PostbackRequest;
import com.affiliateLink.affiliate.service.ConversionResult;
import com.affiliateLink.affiliate.service.ConversionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/postbacks")
public class PostbackController {

    private final ConversionService conversionService;

    public PostbackController(ConversionService conversionService) {
        this.conversionService = conversionService;
    }

    @PostMapping
    public ResponseEntity<ConversionResponse> register(
            @Valid @RequestBody PostbackRequest request
    ) {
        ConversionResult result = conversionService.register(request);

        HttpStatus status = result.created()
                ? HttpStatus.CREATED
                : HttpStatus.OK;

        return ResponseEntity
                .status(status)
                .body(result.response());
    }
}