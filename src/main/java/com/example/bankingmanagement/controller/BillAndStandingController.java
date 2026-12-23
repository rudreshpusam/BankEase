package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.service.BillAndStandingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Bill Payments & Standing Instructions", description = "Utility bill payments and recurring auto-transfer instructions")
public class BillAndStandingController {

    private final BillAndStandingService service;

    @PostMapping("/api/bills/pay")
    @Operation(summary = "Pay a utility/mobile/DTH/credit-card bill")
    public ResponseEntity<BillPayResponseDTO> payBill(@Valid @RequestBody BillPayRequestDTO request) {
        return new ResponseEntity<>(service.payBill(request), HttpStatus.CREATED);
    }

    @GetMapping("/api/bills")
    @Operation(summary = "Get paginated bill payment receipts")
    public ResponseEntity<PagedResponseDTO<BillPayResponseDTO>> getBills(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(service.getBills(page, size));
    }

    @PostMapping("/api/standing-instructions")
    @Operation(summary = "Create a recurring standing transfer instruction")
    public ResponseEntity<StandingInstructionResponseDTO> createStanding(@Valid @RequestBody StandingInstructionRequestDTO request) {
        return new ResponseEntity<>(service.createStandingInstruction(request), HttpStatus.CREATED);
    }

    @GetMapping("/api/standing-instructions")
    @Operation(summary = "Get paginated standing instructions")
    public ResponseEntity<PagedResponseDTO<StandingInstructionResponseDTO>> getStandings(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(service.getStandingInstructions(page, size));
    }

    @PatchMapping("/api/standing-instructions/{id}/toggle")
    @Operation(summary = "Pause or resume a standing instruction")
    public ResponseEntity<StandingInstructionResponseDTO> toggle(@PathVariable Long id) {
        return ResponseEntity.ok(service.toggleStandingInstruction(id));
    }
}
