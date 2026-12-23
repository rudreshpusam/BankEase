package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.service.UpiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/upi")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "UPI & QR Payments", description = "Register @novabank VPAs, generate QR payment URIs, and pay via UPI")
public class UpiController {

    private final UpiService upiService;

    @PostMapping("/register")
    @Operation(summary = "Register a @novabank UPI ID linked to an account")
    public ResponseEntity<UpiResponseDTO> register(@Valid @RequestBody UpiRegisterRequestDTO request) {
        return new ResponseEntity<>(upiService.registerVpa(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "List paginated UPI IDs")
    public ResponseEntity<PagedResponseDTO<UpiResponseDTO>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(upiService.getUpiProfiles(page, size));
    }

    @GetMapping("/resolve")
    @Operation(summary = "Resolve a UPI VPA and get its QR payment payload")
    public ResponseEntity<UpiResponseDTO> resolve(@RequestParam String vpa) {
        return ResponseEntity.ok(upiService.resolveVpa(vpa));
    }

    @PostMapping("/pay")
    @Operation(summary = "Pay instantly via UPI VPA")
    public ResponseEntity<TransactionResponseDTO> pay(@Valid @RequestBody UpiPayRequestDTO request) {
        return new ResponseEntity<>(upiService.payByUpi(request), HttpStatus.CREATED);
    }
}
