package com.affiliateLink.affiliate.controller;

import com.affiliateLink.affiliate.dto.CommissionResponse;
import com.affiliateLink.affiliate.dto.RejectCommissionRequest;
import com.affiliateLink.affiliate.service.CommissionDecisionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/commissions")
public class CommissionController {

    private final CommissionDecisionService decisionService;

    public CommissionController(
            CommissionDecisionService decisionService
    ) {
        this.decisionService = decisionService;
    }

    @PatchMapping("/{commissionId}/validate")
    public ResponseEntity<CommissionResponse> approve(
            @PathVariable("commissionId") Long commissionId
    ) {
        return ResponseEntity.ok(
                decisionService.approve(commissionId)
        );
    }

    @PatchMapping("/{commissionId}/reject")
    public ResponseEntity<CommissionResponse> reject(
            @PathVariable("commissionId") Long commissionId,
            @Valid @RequestBody RejectCommissionRequest request
    ) {
        return ResponseEntity.ok(
                decisionService.reject(commissionId, request)
        );
    }
}