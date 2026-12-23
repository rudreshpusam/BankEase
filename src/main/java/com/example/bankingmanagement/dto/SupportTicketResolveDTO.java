package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.TicketStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class SupportTicketResolveDTO {

    @NotNull(message = "Status is required")
    private TicketStatus status;

    private String resolutionNotes;
    private BigDecimal refundAmount;
}
