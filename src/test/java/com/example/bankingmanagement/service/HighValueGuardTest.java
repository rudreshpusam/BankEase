package com.example.bankingmanagement.service;

import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.Customer;
import com.example.bankingmanagement.model.OtpPurpose;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.TransactionRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HighValueGuardTest {

    private TransactionRepository transactions;
    private CurrentUserService currentUser;
    private OtpService otpService;
    private HighValueGuard guard;
    private User customerUser;

    @BeforeEach
    void setUp() {
        transactions = mock(TransactionRepository.class);
        currentUser = mock(CurrentUserService.class);
        otpService = mock(OtpService.class);
        guard = new HighValueGuard(transactions, currentUser, otpService);

        Customer customer = new Customer();
        customer.setId(7L);
        customerUser = new User();
        customerUser.setEmail("asha@example.com");
        customerUser.setCustomer(customer);
        when(currentUser.getCurrentUserOrNull()).thenReturn(customerUser);
    }

    private void sentToday(String amount) {
        when(transactions.sumOutgoingSince(anyLong(), any())).thenReturn(new BigDecimal(amount));
    }

    @Test
    void smallPaymentNeedsNoCode() {
        sentToday("10000");
        guard.check(new BigDecimal("39999.99"), null);
        verify(otpService, never()).verifyOtp(any(), any(), any());
    }

    @Test
    void singleLargePaymentNeedsACode() {
        sentToday("0");
        assertThatThrownBy(() -> guard.check(new BigDecimal("50000"), null))
                .isInstanceOf(UnauthorizedActionException.class)
                .hasMessageContaining("one-time code");
    }

    @Test
    void manySmallPaymentsAddUp() {
        sentToday("49999");
        assertThatThrownBy(() -> guard.check(new BigDecimal("1"), " "))
                .isInstanceOf(UnauthorizedActionException.class);
    }

    @Test
    void codeIsCheckedWhenGiven() {
        sentToday("45000");
        guard.check(new BigDecimal("6000"), "123456");
        verify(otpService).verifyOtp("asha@example.com", OtpPurpose.HIGH_VALUE_TRANSFER, "123456");
    }

    @Test
    void staffAndBatchJobsAreNotAsked() {
        User staff = new User();
        staff.setEmail("teller@bank.com");
        when(currentUser.getCurrentUserOrNull()).thenReturn(staff);
        guard.check(new BigDecimal("900000"), null);

        when(currentUser.getCurrentUserOrNull()).thenReturn(null);
        guard.check(new BigDecimal("900000"), null);
        verify(otpService, never()).verifyOtp(any(), any(), any());
    }
}
