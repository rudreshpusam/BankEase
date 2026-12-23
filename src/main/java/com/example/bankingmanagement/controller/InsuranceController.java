package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.service.InsuranceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/insurance")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Insurance", description = "Insurance policy purchase, premium payment, claim filing, and claim review (MANAGE_INSURANCE)")
public class InsuranceController {

    private final InsuranceService insuranceService;

    @PostMapping("/policies")
    @Operation(summary = "Purchase a new insurance policy")
    public ResponseEntity<InsurancePolicyResponseDTO> buyPolicy(@Valid @RequestBody InsurancePolicyRequestDTO request) {
        return new ResponseEntity<>(insuranceService.buyPolicy(request), HttpStatus.CREATED);
    }

    @GetMapping("/policies")
    @Operation(summary = "Get paginated insurance policies")
    public ResponseEntity<PagedResponseDTO<InsurancePolicyResponseDTO>> getPolicies(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(insuranceService.getPolicies(page, size));
    }

    @PostMapping("/policies/{policyNumber}/pay-premium")
    @Operation(summary = "Pay annual insurance premium")
    public ResponseEntity<InsurancePolicyResponseDTO> payPremium(@PathVariable String policyNumber) {
        return ResponseEntity.ok(insuranceService.payPremium(policyNumber));
    }

    @PostMapping("/policies/{policyNumber}/claims")
    @Operation(summary = "File a new insurance claim against a policy")
    public ResponseEntity<InsuranceClaimResponseDTO> fileClaim(
            @PathVariable String policyNumber,
            @Valid @RequestBody InsuranceClaimRequestDTO request
    ) {
        return new ResponseEntity<>(insuranceService.fileClaim(policyNumber, request), HttpStatus.CREATED);
    }

    @GetMapping("/claims")
    @Operation(summary = "Get paginated insurance claims")
    public ResponseEntity<PagedResponseDTO<InsuranceClaimResponseDTO>> getClaims(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(insuranceService.getClaims(page, size));
    }

    @PatchMapping("/claims/{claimNumber}/review")
    @Operation(summary = "Approve (with payout) or reject an insurance claim (Admin or MANAGE_INSURANCE)")
    public ResponseEntity<InsuranceClaimResponseDTO> reviewClaim(
            @PathVariable String claimNumber,
            @Valid @RequestBody InsuranceClaimReviewDTO request
    ) {
        return ResponseEntity.ok(insuranceService.reviewClaim(claimNumber, request));
    }
}
