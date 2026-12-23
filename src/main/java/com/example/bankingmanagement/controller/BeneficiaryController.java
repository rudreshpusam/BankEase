package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.BeneficiaryRequestDTO;
import com.example.bankingmanagement.dto.BeneficiaryResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.BeneficiaryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/beneficiaries")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Beneficiaries", description = "Manage saved transfer payees / beneficiaries")
public class BeneficiaryController {

    private final BeneficiaryService beneficiaryService;

    @PostMapping
    @Operation(summary = "Save a new transfer beneficiary")
    public ResponseEntity<BeneficiaryResponseDTO> addBeneficiary(@Valid @RequestBody BeneficiaryRequestDTO request) {
        return new ResponseEntity<>(beneficiaryService.addBeneficiary(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated saved beneficiaries")
    public ResponseEntity<PagedResponseDTO<BeneficiaryResponseDTO>> getBeneficiaries(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(beneficiaryService.getBeneficiaries(page, size));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Remove a saved beneficiary")
    public ResponseEntity<Void> deleteBeneficiary(@PathVariable Long id) {
        beneficiaryService.deleteBeneficiary(id);
        return ResponseEntity.noContent().build();
    }
}
