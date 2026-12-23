package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.BranchOptionDTO;
import com.example.bankingmanagement.service.BranchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/public")
@Slf4j
@RequiredArgsConstructor
@Tag(name = "Public Bank Info", description = "Public bank contact form and branch information")
public class PublicController {

    private final BranchService branchService;

    @GetMapping("/branches")
    @Operation(summary = "List the open branches a new customer can choose from")
    public ResponseEntity<List<BranchOptionDTO>> getBranches() {
        return ResponseEntity.ok(branchService.getOpenBranches());
    }

    @PostMapping("/contact")
    @Operation(summary = "Submit a public Contact Us inquiry")
    public ResponseEntity<Map<String, Object>> submitContact(@Valid @RequestBody ContactRequest request) {
        String ref = "INQ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        log.info("[CONTACT INQUIRY {}] From: {} <{}> | Subject: {} | Message: {}",
                ref, request.getName(), request.getEmail(), request.getSubject(), request.getMessage());

        return ResponseEntity.ok(Map.of(
                "referenceNumber", ref,
                "message", "Thank you, " + request.getName() + "! Our support team will contact you within 24 hours.",
                "submittedAt", LocalDateTime.now().toString()
        ));
    }

    @Data
    public static class ContactRequest {
        @NotBlank(message = "Name is required")
        private String name;

        @Email(message = "Enter a valid email")
        @NotBlank(message = "Email is required")
        private String email;

        @NotBlank(message = "Subject is required")
        private String subject;

        @NotBlank(message = "Message is required")
        private String message;
    }
}
