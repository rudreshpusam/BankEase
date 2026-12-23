package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChequeBookResponseDTO {
    private Long id;
    private String bookNumber;
    private String accountNumber;
    private Long startLeafNumber;
    private Long endLeafNumber;
    private Integer totalLeaves;
    private LocalDateTime issuedAt;
}
