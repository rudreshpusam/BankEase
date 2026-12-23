package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.service.MakerCheckerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/approvals")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Maker-Checker (Dual Control)", description = "Initiate high-value requests as Maker and approve as a different Checker")
public class MakerCheckerController {

    private final MakerCheckerService makerCheckerService;

    @PostMapping("/transfers")
    @Operation(summary = "Maker: Submit a high-value transfer for dual approval")
    public ResponseEntity<ApprovalResponseDTO> submitTransfer(@Valid @RequestBody MakerTransferRequestDTO request) {
        return new ResponseEntity<>(makerCheckerService.submitHighValueTransfer(request), HttpStatus.CREATED);
    }

    @PostMapping("/loans/{loanNumber}")
    @Operation(summary = "Maker: Submit a pending loan for dual-control disbursement approval")
    public ResponseEntity<ApprovalResponseDTO> submitLoan(@PathVariable String loanNumber) {
        return new ResponseEntity<>(makerCheckerService.submitLoanApprovalRequest(loanNumber), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "View paginated Maker-Checker approval queue (Staff)")
    public ResponseEntity<PagedResponseDTO<ApprovalResponseDTO>> getApprovals(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(makerCheckerService.getApprovals(page, size));
    }

    @PatchMapping("/{requestNumber}/review")
    @Operation(summary = "Checker: Approve or reject a pending Maker request (cannot be same user)")
    public ResponseEntity<ApprovalResponseDTO> review(
            @PathVariable String requestNumber,
            @Valid @RequestBody ApprovalReviewDTO request
    ) {
        return ResponseEntity.ok(makerCheckerService.reviewRequest(requestNumber, request));
    }
}
