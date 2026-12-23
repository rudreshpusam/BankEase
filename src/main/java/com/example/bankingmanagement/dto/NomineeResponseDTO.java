package com.example.bankingmanagement.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NomineeResponseDTO {
    private Long id;
    private String assetType;
    private String assetReference;
    private String nomineeName;
    private String relationship;
    private LocalDate dateOfBirth;
    private Integer sharePercentage;
    private LocalDateTime createdAt;
}
