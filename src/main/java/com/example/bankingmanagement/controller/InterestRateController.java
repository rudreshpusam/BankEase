package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.CurrentRateDTO;
import com.example.bankingmanagement.dto.InterestRateDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.RateProposalDTO;
import com.example.bankingmanagement.dto.RateReviewDTO;
import com.example.bankingmanagement.model.RateChangeStatus;
import com.example.bankingmanagement.service.InterestRateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/rates")
@RequiredArgsConstructor
@Tag(name = "Interest rates", description = "Published rates, rate history and maker-checker rate changes")
public class InterestRateController {

    private final InterestRateService rateService;

    @GetMapping("/current")
    @Operation(summary = "Today's interest rates for savings, deposits and loans (public)")
    public ResponseEntity<List<CurrentRateDTO>> currentRates() {
        return ResponseEntity.ok(rateService.currentRates());
    }

    @GetMapping("/history")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Rate change history, optionally filtered by status (Treasury / Branch Manager)")
    public ResponseEntity<PagedResponseDTO<InterestRateDTO>> history(
            @RequestParam(required = false) RateChangeStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(rateService.history(status, page, size));
    }

    @PostMapping("/proposals")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Propose a rate change (needs PROPOSE_RATES)")
    public ResponseEntity<InterestRateDTO> propose(@Valid @RequestBody RateProposalDTO request) {
        return new ResponseEntity<>(rateService.propose(request), HttpStatus.CREATED);
    }

    @PatchMapping("/proposals/{id}/review")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Approve or reject a proposed rate change (needs APPROVE_RATES; not the proposer)")
    public ResponseEntity<InterestRateDTO> review(@PathVariable Long id, @Valid @RequestBody RateReviewDTO request) {
        return ResponseEntity.ok(rateService.review(id, request));
    }
}
