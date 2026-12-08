package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.ParticipationResponse;
import com.affiliateLink.affiliate.service.ParticipationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/campaigns")
public class ParticipationController {

    private final ParticipationService participationService;

    public ParticipationController(
            ParticipationService participationService
    ) {
        this.participationService = participationService;
    }

    @PostMapping("/{campaignId}/participations")
    public ResponseEntity<ParticipationResponse> joinCampaign(
            @PathVariable("campaignId") Long campaignId
    ) {
        ParticipationResponse response =
                participationService.joinCampaign(campaignId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}