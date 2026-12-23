package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.DisputeCategory;
import com.example.bankingmanagement.model.TicketStatus;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SupportTicketResponseDTO {
    private Long id;
    private String ticketNumber;
    private String customerName;
    private DisputeCategory category;
    private String referenceNumber;
    private BigDecimal disputedAmount;
    private String subject;
    private String description;
    private TicketStatus status;
    private String resolutionNotes;
    private String assignedStaffEmail;
    private LocalDateTime createdAt;
    private LocalDateTime resolvedAt;
}
