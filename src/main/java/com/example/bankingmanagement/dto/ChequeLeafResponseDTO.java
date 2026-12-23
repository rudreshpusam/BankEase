package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.ChequeStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChequeLeafResponseDTO {
    private Long id;
    private String chequeNumber;
    private String payeeName;
    private BigDecimal amount;
    private ChequeStatus status;
    private LocalDateTime updatedAt;
}
