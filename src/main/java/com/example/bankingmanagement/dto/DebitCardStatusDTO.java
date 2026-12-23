package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.CardStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DebitCardStatusDTO {

    @NotNull(message = "Card status is required")
    private CardStatus status;
}
