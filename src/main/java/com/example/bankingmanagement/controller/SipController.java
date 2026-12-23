package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.PlanStatusUpdateDTO;
import com.example.bankingmanagement.dto.SipRequestDTO;
import com.example.bankingmanagement.dto.SipResponseDTO;
import com.example.bankingmanagement.service.SipService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/sips")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "SIP Plans", description = "Systematic Investment Plans (SIP): create, execute installments, pause/resume")
public class SipController {

    private final SipService sipService;

    @PostMapping
    @Operation(summary = "Start a new SIP plan (executes first installment)")
    public ResponseEntity<SipResponseDTO> createSip(@Valid @RequestBody SipRequestDTO request) {
        return new ResponseEntity<>(sipService.createSip(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated SIP plans")
    public ResponseEntity<PagedResponseDTO<SipResponseDTO>> getSips(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(sipService.getSips(page, size));
    }

    @PostMapping("/{sipNumber}/installment")
    @Operation(summary = "Execute next SIP monthly installment")
    public ResponseEntity<SipResponseDTO> executeInstallment(@PathVariable String sipNumber) {
        return ResponseEntity.ok(sipService.executeInstallment(sipNumber));
    }

    @PatchMapping("/{sipNumber}/status")
    @Operation(summary = "Pause, resume, or cancel a SIP plan")
    public ResponseEntity<SipResponseDTO> updateStatus(
            @PathVariable String sipNumber,
            @Valid @RequestBody PlanStatusUpdateDTO request
    ) {
        return ResponseEntity.ok(sipService.updateStatus(sipNumber, request.getStatus()));
    }
}
