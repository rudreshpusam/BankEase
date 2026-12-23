package com.example.bankingmanagement.controller;

import com.example.bankingmanagement.dto.*;
import com.example.bankingmanagement.model.LoginPortal;
import com.example.bankingmanagement.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Register, Login (with optional 2FA OTP), Password Reset, and 2FA settings")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @Operation(summary = "Register a new customer account and return a JWT token")
    public ResponseEntity<AuthResponseDTO> register(@Valid @RequestBody RegisterRequestDTO request) {
        return new ResponseEntity<>(authService.register(request), HttpStatus.CREATED);
    }

    @PostMapping("/login")
    @Operation(summary = "Customer internet banking login (email, password, and 2FA OTP if enabled). Staff accounts are refused.")
    public ResponseEntity<AuthResponseDTO> login(@Valid @RequestBody LoginRequestDTO request) {
        return ResponseEntity.ok(authService.login(request));
    }

    @PostMapping("/staff/login")
    @Operation(summary = "Staff portal login for bank employees and the admin. Customer accounts are refused.")
    public ResponseEntity<AuthResponseDTO> staffLogin(@Valid @RequestBody LoginRequestDTO request) {
        return ResponseEntity.ok(authService.login(request, LoginPortal.STAFF));
    }

    @PostMapping("/otp/send")
    @Operation(summary = "Send OTP for LOGIN or PASSWORD_RESET")
    public ResponseEntity<OtpResponseDTO> sendOtp(@Valid @RequestBody OtpSendRequestDTO request) {
        return ResponseEntity.ok(authService.sendPublicOtp(request));
    }

    @PostMapping("/password-reset")
    @Operation(summary = "Reset password after verifying PASSWORD_RESET OTP")
    public ResponseEntity<Map<String, String>> resetPassword(@Valid @RequestBody PasswordResetRequestDTO request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(Map.of("message", "Password updated successfully"));
    }

    @PatchMapping("/2fa")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "Enable or disable 2FA OTP check on login for current user")
    public ResponseEntity<Map<String, Boolean>> toggle2FA(@Valid @RequestBody TwoFactorToggleDTO request) {
        return ResponseEntity.ok(Map.of("twoFactorEnabled", authService.toggleTwoFactor(request.getEnabled(), request.getCurrentPassword())));
    }
}
