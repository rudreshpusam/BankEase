package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.AccountType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** An account waiting for approval, with the customer details the employee has to check. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccountApplicationDTO {
    private Long id;
    private String accountNumber;
    private AccountType accountType;
    private BigDecimal openingAmount;
    private String openingFromAccount;
    private LocalDateTime appliedAt;
    private Long customerId;
    private String customerName;
    private String customerEmail;
    private String customerPhone;
    private String customerPan;
    private LocalDate customerDateOfBirth;
    private String customerAddress;
}
