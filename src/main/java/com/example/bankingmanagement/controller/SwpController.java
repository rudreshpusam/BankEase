package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.dto.PlanStatusUpdateDTO;
import com.example.bankingmanagement.dto.SwpRequestDTO;
import com.example.bankingmanagement.dto.SwpResponseDTO;
import com.example.bankingmanagement.service.SwpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/swps")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "SWP Plans", description = "Systematic Withdrawal Plans (SWP): fund corpus, execute payouts, pause/resume")
public class SwpController {

    private final SwpService swpService;

    @PostMapping
    @Operation(summary = "Start a new SWP plan (debits initial corpus from linked account)")
    public ResponseEntity<SwpResponseDTO> createSwp(@Valid @RequestBody SwpRequestDTO request) {
        return new ResponseEntity<>(swpService.createSwp(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "Get paginated SWP plans")
    public ResponseEntity<PagedResponseDTO<SwpResponseDTO>> getSwps(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(swpService.getSwps(page, size));
    }

    @PostMapping("/{swpNumber}/payout")
    @Operation(summary = "Execute scheduled SWP payout back to linked account")
    public ResponseEntity<SwpResponseDTO> executePayout(@PathVariable String swpNumber) {
        return ResponseEntity.ok(swpService.executePayout(swpNumber));
    }

    @PatchMapping("/{swpNumber}/status")
    @Operation(summary = "Pause, resume, or cancel an SWP plan")
    public ResponseEntity<SwpResponseDTO> updateStatus(
            @PathVariable String swpNumber,
            @Valid @RequestBody PlanStatusUpdateDTO request
    ) {
        return ResponseEntity.ok(swpService.updateStatus(swpNumber, request.getStatus()));
    }
}
