package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.LockerAllocateRequestDTO;
import com.example.bankingmanagement.dto.LockerResponseDTO;
import com.example.bankingmanagement.dto.LockerReviewDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.service.LockerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/lockers")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Safe Deposit Lockers", description = "Allocate lockers, track annual rent, log vault visits, and surrender")
public class LockerController {

    private final LockerService lockerService;

    @PostMapping("/allocate")
    @Operation(summary = "Allocate a safe deposit locker (debits annual rent)")
    public ResponseEntity<LockerResponseDTO> allocate(@Valid @RequestBody LockerAllocateRequestDTO request) {
        return new ResponseEntity<>(lockerService.allocateLocker(request), HttpStatus.CREATED);
    }

    @GetMapping
    @Operation(summary = "List paginated lockers")
    public ResponseEntity<PagedResponseDTO<LockerResponseDTO>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(lockerService.getLockers(page, size));
    }

    @PostMapping("/{lockerNumber}/access")
    @Operation(summary = "Log a vault visit / locker access")
    public ResponseEntity<Map<String, Object>> access(
            @PathVariable String lockerNumber,
            @RequestBody(required = false) Map<String, String> body
    ) {
        String remarks = body != null ? body.get("remarks") : null;
        return ResponseEntity.ok(lockerService.recordAccess(lockerNumber, remarks));
    }

    @GetMapping("/{lockerNumber}/logs")
    @Operation(summary = "Get access logs for a locker")
    public ResponseEntity<List<Map<String, Object>>> logs(@PathVariable String lockerNumber) {
        return ResponseEntity.ok(lockerService.getAccessLogs(lockerNumber));
    }

    @PostMapping("/{lockerNumber}/surrender")
    @Operation(summary = "Surrender a locker. Done at once for staff; a customer's request waits until an employee approves it")
    public ResponseEntity<LockerResponseDTO> surrender(@PathVariable String lockerNumber) {
        return ResponseEntity.ok(lockerService.surrenderLocker(lockerNumber));
    }

    @GetMapping("/surrender-requests")
    @Operation(summary = "List surrender requests waiting for approval, oldest first (MANAGE_ACCOUNTS)")
    public ResponseEntity<PagedResponseDTO<LockerResponseDTO>> surrenderRequests(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(lockerService.getSurrenderRequests(page, size));
    }

    @PatchMapping("/{lockerNumber}/surrender/review")
    @Operation(summary = "Approve or reject a customer's surrender request (MANAGE_ACCOUNTS)")
    public ResponseEntity<LockerResponseDTO> reviewSurrender(
            @PathVariable String lockerNumber,
            @Valid @RequestBody LockerReviewDTO request
    ) {
        return ResponseEntity.ok(lockerService.reviewSurrender(lockerNumber, request));
    }
}
