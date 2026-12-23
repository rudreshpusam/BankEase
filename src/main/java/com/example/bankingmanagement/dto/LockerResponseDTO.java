package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.LockerSize;
import com.example.bankingmanagement.model.LockerStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LockerResponseDTO {
    private Long id;
    private String lockerNumber;
    private String customerName;
    private String linkedAccountNumber;
    private LockerSize size;
    private BigDecimal annualRent;
    private LockerStatus status;
    private LocalDate allocatedDate;
    private LocalDate nextRentDueDate;
    private LocalDateTime createdAt;
    private LocalDateTime surrenderRequestedAt;
    private String surrenderReviewedBy;
    private LocalDateTime surrenderReviewedAt;
    /** Why the latest surrender request was rejected. */
    private String surrenderRemarks;
}
