package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.RdRequestDTO;
import com.example.bankingmanagement.dto.RdResponseDTO;
import com.example.bankingmanagement.service.RdService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/rds")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Recurring Deposits (RD)", description = "Open Recurring Deposits, pay monthly installments, and withdraw")
public class RdController {

    private final RdService rdService;

    @PostMapping
    @Operation(summary = "Open a new Recurring Deposit")
    public ResponseEntity<RdResponseDTO> create(@Valid @RequestBody RdRequestDTO request) {
        return new ResponseEntity<>(rdService.createRd(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated Recurring Deposits")
    public ResponseEntity<PagedResponseDTO<RdResponseDTO>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(rdService.getRds(page, size));
    }

    @PostMapping("/{rdNumber}/installment")
    @Operation(summary = "Pay next monthly RD installment")
    public ResponseEntity<RdResponseDTO> payInstallment(@PathVariable String rdNumber) {
        return ResponseEntity.ok(rdService.payInstallment(rdNumber));
    }

    @PostMapping("/{rdNumber}/withdraw")
    @Operation(summary = "Withdraw / mature a Recurring Deposit")
    public ResponseEntity<RdResponseDTO> withdraw(@PathVariable String rdNumber) {
        return ResponseEntity.ok(rdService.withdrawRd(rdNumber));
    }
}
