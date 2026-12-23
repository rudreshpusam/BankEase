package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.ExternalTransferRequestDTO;
import com.example.bankingmanagement.dto.ExternalTransferResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.ExternalTransferService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/external-transfers")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "External Transfers (NEFT / RTGS / IMPS / SWIFT)", description = "Domestic and international interbank rails with clearing statuses")
public class ExternalTransferController {

    private final ExternalTransferService externalTransferService;

    @PostMapping
    @Operation(summary = "Initiate NEFT, RTGS, IMPS, or SWIFT wire transfer")
    public ResponseEntity<ExternalTransferResponseDTO> initiate(@Valid @RequestBody ExternalTransferRequestDTO request) {
        return new ResponseEntity<>(externalTransferService.initiateTransfer(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated external transfers")
    public ResponseEntity<PagedResponseDTO<ExternalTransferResponseDTO>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(externalTransferService.getTransfers(page, size));
    }

    @PatchMapping("/{referenceNumber}/settle")
    @Operation(summary = "Settle a pending NEFT/RTGS/SWIFT transfer (Staff)")
    public ResponseEntity<ExternalTransferResponseDTO> settle(@PathVariable String referenceNumber) {
        return ResponseEntity.ok(externalTransferService.settleTransfer(referenceNumber));
    }
}
