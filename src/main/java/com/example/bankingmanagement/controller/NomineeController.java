package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.NomineeRequestDTO;
import com.example.bankingmanagement.dto.NomineeResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.NomineeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/nominees")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Nominees", description = "Register and manage legal nominees for accounts, FDs, and insurance policies")
public class NomineeController {

    private final NomineeService nomineeService;

    @PostMapping
    @Operation(summary = "Add a legal nominee for an account, FD, or insurance policy")
    public ResponseEntity<NomineeResponseDTO> add(@Valid @RequestBody NomineeRequestDTO request) {
        return new ResponseEntity<>(nomineeService.addNominee(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "List paginated nominees")
    public ResponseEntity<PagedResponseDTO<NomineeResponseDTO>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(nomineeService.getNominees(page, size));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a nominee")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        nomineeService.deleteNominee(id);
        return ResponseEntity.noContent().build();
    }
}
