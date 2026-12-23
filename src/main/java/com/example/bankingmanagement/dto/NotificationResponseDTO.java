package com.example.bankingmanagement.dto;

import com.example.bankingmanagement.model.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponseDTO {
    private Long id;
    private String title;
    private String message;
    private NotificationType type;
    private String channel;
    private boolean readFlag;
    private LocalDateTime createdAt;
}
