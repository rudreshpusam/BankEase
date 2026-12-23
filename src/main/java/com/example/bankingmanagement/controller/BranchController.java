package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.BranchRequestDTO;
import com.example.bankingmanagement.dto.BranchResponseDTO;
import com.example.bankingmanagement.service.BranchService;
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
@RequestMapping("/api/branches")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Branches", description = "Admin-only management of the bank's branches")
public class BranchController {

    private final BranchService branchService;

    @GetMapping
    @Operation(summary = "List every branch with its customer and employee counts (Admin)")
    public ResponseEntity<List<BranchResponseDTO>> getAllBranches() {
        return ResponseEntity.ok(branchService.getAllBranches());
    }

    @PostMapping
    @Operation(summary = "Add a branch with its own IFSC code (Admin)")
    public ResponseEntity<BranchResponseDTO> createBranch(@Valid @RequestBody BranchRequestDTO request) {
        return new ResponseEntity<>(branchService.createBranch(request), HttpStatus.CREATED);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change a branch's details, or close or reopen it (Admin)")
    public ResponseEntity<BranchResponseDTO> updateBranch(@PathVariable Long id, @Valid @RequestBody BranchRequestDTO request) {
        return ResponseEntity.ok(branchService.updateBranch(id, request));
    }
}
