package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class StandingInstructionResponseDTO {
    private Long id;
    private String instructionNumber;
    private String sourceAccountNumber;
    private String targetAccountNumber;
    private BigDecimal amount;
    private String frequency;
    private LocalDate nextRunDate;
    private boolean active;
    private Integer executionsCount;
    private String description;
    private LocalDateTime createdAt;
}
