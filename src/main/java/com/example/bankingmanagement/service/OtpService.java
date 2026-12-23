package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.OtpResponseDTO;
import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.NotificationType;
import com.example.bankingmanagement.model.OtpCode;
import com.example.bankingmanagement.model.OtpPurpose;
import com.example.bankingmanagement.repository.OtpCodeRepository;
import com.example.bankingmanagement.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;

/**
 * One-time codes for login 2FA, password reset, high-value transfers and new payees.
 * Codes are stored only as a hash, expire after 5 minutes and are burnt after 5 wrong tries.
 * The code itself is only delivered to the user (email, SMS or in-app alert); it is returned in the
 * API response only when {@code app.otp.demo-mode=true}, which is meant for local demos without email.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class OtpService {

    public static final int MAX_ATTEMPTS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final OtpCodeRepository otpCodeRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    @Value("${app.otp.demo-mode:false}")
    private boolean demoMode;

    public boolean isDemoMode() {
        return demoMode;
    }

    static String hash(String email, OtpPurpose purpose, String code) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] out = digest.digest((email.toLowerCase() + "|" + purpose + "|" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(out);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    @Transactional
    public OtpResponseDTO sendOtp(String email, OtpPurpose purpose, String channel) {
        String code = String.valueOf(100000 + RANDOM.nextInt(900000));
        String resolvedChannel = (channel != null && !channel.isBlank()) ? channel.toUpperCase() : "EMAIL";
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = now.plusMinutes(5);

        OtpCode otp = new OtpCode();
        otp.setEmail(email);
        otp.setCode(hash(email, purpose, code));
        otp.setAttempts(0);
        otp.setPurpose(purpose);
        otp.setChannel(resolvedChannel);
        otp.setUsed(false);
        otp.setCreatedAt(now);
        otp.setExpiresAt(expiresAt);
        otpCodeRepository.save(otp);

        userRepository.findByEmail(email).ifPresent(user ->
                notificationService.notifyUser(
                        user,
                        "OTP Verification (" + purpose + ")",
                        "Your 6-digit OTP is " + code + ". Valid for 5 minutes.",
                        NotificationType.OTP,
                        resolvedChannel
                )
        );

        if (demoMode) {
            log.info("[OTP demo mode] {} code for {} -> {}", purpose, email, code);
        }
        return new OtpResponseDTO(
                "We sent a 6-digit code via " + resolvedChannel + ". It is valid for 5 minutes.",
                purpose,
                resolvedChannel,
                expiresAt,
                demoMode ? code : null
        );
    }

    /**
     * Runs in its own transaction so a wrong try is counted even when the caller's transaction rolls back.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW, noRollbackFor = UnauthorizedActionException.class)
    public void verifyOtp(String email, OtpPurpose purpose, String code) {
        if (code == null || code.isBlank()) {
            throw new UnauthorizedActionException("OTP code is required for " + purpose);
        }

        OtpCode otp = otpCodeRepository.findTopByEmailAndPurposeAndUsedFalseOrderByCreatedAtDesc(email, purpose)
                .orElseThrow(() -> new UnauthorizedActionException("No active OTP found for " + purpose));

        if (LocalDateTime.now().isAfter(otp.getExpiresAt())) {
            throw new UnauthorizedActionException("OTP has expired. Please request a new one.");
        }
        byte[] expected = otp.getCode().getBytes(StandardCharsets.UTF_8);
        byte[] given = hash(email, purpose, code.trim()).getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, given)) {
            int attempts = otp.getAttempts() + 1;
            otp.setAttempts(attempts);
            if (attempts >= MAX_ATTEMPTS) {
                otp.setUsed(true);
                otpCodeRepository.save(otp);
                throw new UnauthorizedActionException("Too many wrong codes. Request a new OTP.");
            }
            otpCodeRepository.save(otp);
            throw new UnauthorizedActionException("Invalid OTP code. " + (MAX_ATTEMPTS - attempts) + " tries left.");
        }

        otp.setUsed(true);
        otpCodeRepository.save(otp);
    }
}
