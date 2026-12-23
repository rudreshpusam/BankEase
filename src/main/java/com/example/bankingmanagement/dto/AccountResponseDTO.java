package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.AccountStatus;
import com.example.bankingmanagement.model.AccountType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AccountResponseDTO {
    private Long id;
    private String accountNumber;
    private AccountType accountType;
    private BigDecimal balance;
    private AccountStatus status;
    private Long customerId;
    private String customerName;
    private List<String> jointHolderNames;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    /** Opening balance asked for in the application; it moves only when the account is approved. */
    private BigDecimal openingAmount;
    private String openingFromAccount;
    private String reviewedBy;
    private LocalDateTime reviewedAt;
    private String reviewRemarks;

    /** The main holder's home branch. Its IFSC code is what other banks need to send money here. */
    private String branchName;
    private String ifscCode;
}
