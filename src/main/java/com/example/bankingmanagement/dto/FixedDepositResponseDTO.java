package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.FdStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class FixedDepositResponseDTO {
    private Long id;
    private String fdNumber;
    private Long customerId;
    private String customerName;
    private String linkedAccountNumber;
    private BigDecimal principalAmount;
    private BigDecimal interestRate;
    private Integer tenureMonths;
    private BigDecimal maturityAmount;
    private FdStatus status;
    private LocalDate startDate;
    private LocalDate maturityDate;
    private LocalDateTime createdAt;
}
