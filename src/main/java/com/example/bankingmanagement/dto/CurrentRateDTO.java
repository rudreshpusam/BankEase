package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.RateCode;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/** The rate in force today for one product, plus the next approved change if one is scheduled. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CurrentRateDTO {
    private RateCode rateCode;
    private String label;
    private String group;
    private String detail;
    private BigDecimal annualRate;
    private LocalDate effectiveFrom;
    private BigDecimal upcomingRate;
    private LocalDate upcomingFrom;
}
