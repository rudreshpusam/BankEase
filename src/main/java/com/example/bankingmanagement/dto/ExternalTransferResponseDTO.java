package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.ClearingStatus;
import com.example.bankingmanagement.model.TransferRail;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExternalTransferResponseDTO {
    private Long id;
    private String referenceNumber;
    private String sourceAccountNumber;
    private String beneficiaryName;
    private String destinationAccountNumber;
    private String destinationBankName;
    private String routingCode;
    private TransferRail rail;
    private String currency;
    private BigDecimal amount;
    private BigDecimal fee;
    private ClearingStatus clearingStatus;
    private String remarks;
    private LocalDateTime createdAt;
    private LocalDateTime settledAt;
}
