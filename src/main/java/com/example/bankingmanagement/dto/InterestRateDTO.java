package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.RateChangeStatus;
import com.example.bankingmanagement.model.RateCode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** One rate change, as shown in the history and the approval queue. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class InterestRateDTO {
    private Long id;
    private RateCode rateCode;
    private String label;
    private String group;
    private BigDecimal annualRate;
    private BigDecimal previousRate;
    private LocalDate effectiveFrom;
    private RateChangeStatus status;
    private String reason;
    private String proposedBy;
    private LocalDateTime proposedAt;
    private String reviewedBy;
    private LocalDateTime reviewedAt;
    private String remarks;
}
