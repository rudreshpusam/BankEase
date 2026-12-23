package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.BillerCategory;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class BillPayResponseDTO {
    private Long id;
    private String receiptNumber;
    private String accountNumber;
    private BillerCategory category;
    private String billerName;
    private String consumerNumber;
    private BigDecimal amount;
    private LocalDateTime paidAt;
}
