package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.OtpResponseDTO;
import com.example.bankingmanagement.dto.OtpSendRequestDTO;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.security.CurrentUserService;
import com.example.bankingmanagement.service.OtpService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/otp")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "2FA / OTP", description = "Send OTP alerts via Email or SMS for sensitive actions")
public class OtpController {

    private final OtpService otpService;
    private final CurrentUserService currentUserService;

    @PostMapping("/send")
    @Operation(summary = "Send OTP for beneficiary creation or high-value transfer")
    public ResponseEntity<OtpResponseDTO> sendAuthenticatedOtp(@Valid @RequestBody OtpSendRequestDTO request) {
        User current = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(otpService.sendOtp(current.getEmail(), request.getPurpose(), request.getChannel()));
    }
}
