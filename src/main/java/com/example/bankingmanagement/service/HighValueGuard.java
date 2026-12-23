package com.example.bankingmanagement.service;

import com.example.bankingmanagement.model.OtpPurpose;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.TransactionRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * One rule for every channel that sends a customer's money out (transfer, UPI, other banks,
 * repeat payments): a payment needs a one-time code when it is ₹50,000 or more on its own, or when
 * it brings the customer's payments for today to ₹50,000 or more. This stops both a single large
 * payment and many payments of ₹49,999 going through without a code.
 */
@Component
@RequiredArgsConstructor
public class HighValueGuard {

    public static final BigDecimal THRESHOLD = new BigDecimal("50000.00");

    private final TransactionRepository transactionRepository;
    private final CurrentUserService currentUserService;
    private final OtpService otpService;

    public void check(BigDecimal amount, String otpCode) {
        User user = currentUserService.getCurrentUserOrNull();
        if (user == null || user.getCustomer() == null || amount == null) {
            return; // bank-side jobs and staff flows have their own controls
        }
        BigDecimal sentToday = transactionRepository.sumOutgoingSince(
                user.getCustomer().getId(), LocalDate.now().atStartOfDay());
        BigDecimal total = (sentToday != null ? sentToday : BigDecimal.ZERO).add(amount);
        if (amount.compareTo(THRESHOLD) >= 0 || total.compareTo(THRESHOLD) >= 0) {
            if (otpCode == null || otpCode.isBlank()) {
                throw new com.example.bankingmanagement.exception.UnauthorizedActionException(
                        "This payment needs a one-time code because it brings today's payments to ₹50,000 or more. "
                                + "Request a code (HIGH_VALUE_TRANSFER) and enter it.");
            }
            otpService.verifyOtp(user.getEmail(), OtpPurpose.HIGH_VALUE_TRANSFER, otpCode);
        }
    }
}
