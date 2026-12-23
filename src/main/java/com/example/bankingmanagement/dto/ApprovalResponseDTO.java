package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.ApprovalActionType;
import com.example.bankingmanagement.model.ApprovalStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApprovalResponseDTO {
    private Long id;
    private String requestNumber;
    private ApprovalActionType actionType;
    private String sourceAccountNumber;
    private String targetAccountNumber;
    private String referenceId;
    private BigDecimal amount;
    private String summary;
    private String makerEmail;
    private String checkerEmail;
    private ApprovalStatus status;
    private String remarks;
    private LocalDateTime createdAt;
    private LocalDateTime reviewedAt;
}
