package com.example.bankingmanagement.service;

import com.example.bankingmanagement.dto.NotificationResponseDTO;
import com.example.bankingmanagement.dto.PagedResponseDTO;
import com.example.bankingmanagement.exception.ResourceNotFoundException;
import com.example.bankingmanagement.exception.UnauthorizedActionException;
import com.example.bankingmanagement.model.Customer;
import com.example.bankingmanagement.model.Notification;
import com.example.bankingmanagement.model.NotificationType;
import com.example.bankingmanagement.model.User;
import com.example.bankingmanagement.repository.NotificationRepository;
import com.example.bankingmanagement.repository.UserRepository;
import com.example.bankingmanagement.security.CurrentUserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final DeliveryChannelService deliveryChannelService;

    @Transactional
    public void notifyUser(User user, String title, String message, NotificationType type, String channel) {
        if (user == null) return;
        String resolvedChannel = channel != null ? channel.toUpperCase() : "IN_APP";
        Notification n = new Notification();
        n.setUser(user);
        n.setTitle(title);
        n.setMessage(message);
        n.setType(type);
        n.setChannel(resolvedChannel);
        n.setReadFlag(false);
        n.setCreatedAt(LocalDateTime.now());
        notificationRepository.save(n);

        if ("EMAIL".equals(resolvedChannel)) {
            deliveryChannelService.sendEmail(user.getEmail(), title, message);
        } else if ("SMS".equals(resolvedChannel)) {
            String phone = user.getCustomer() != null && user.getCustomer().getPhone() != null
                    ? user.getCustomer().getPhone()
                    : user.getEmail();
            deliveryChannelService.sendSms(phone, title + ": " + message);
        }
        log.info("[{} ALERT -> {}] {}: {}", resolvedChannel, user.getEmail(), title, message);
    }

    @Transactional
    public void notifyCustomer(Customer customer, String title, String message, NotificationType type, String channel) {
        if (customer == null) return;
        userRepository.findByCustomerId(customer.getId())
                .ifPresent(user -> notifyUser(user, title, message, type, channel));
    }

    public PagedResponseDTO<NotificationResponseDTO> getMyNotifications(int page, int size) {
        User user = currentUserService.requireCurrentUser();
        return PagedResponseDTO.from(
                notificationRepository.findByUserIdOrderByCreatedAtDesc(user.getId(), PageRequest.of(page, size))
                        .map(this::toDTO)
        );
    }

    public long getUnreadCount() {
        User user = currentUserService.requireCurrentUser();
        return notificationRepository.countByUserIdAndReadFlagFalse(user.getId());
    }

    @Transactional
    public NotificationResponseDTO markAsRead(Long id) {
        User user = currentUserService.requireCurrentUser();
        Notification n = notificationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found: " + id));
        if (!n.getUser().getId().equals(user.getId())) {
            throw new UnauthorizedActionException("Cannot modify another user's notification");
        }
        n.setReadFlag(true);
        return toDTO(notificationRepository.save(n));
    }

    @Transactional
    public void markAllAsRead() {
        User user = currentUserService.requireCurrentUser();
        List<Notification> unread = notificationRepository.findByUserIdAndReadFlagFalse(user.getId());
        unread.forEach(n -> n.setReadFlag(true));
        notificationRepository.saveAll(unread);
    }

    private NotificationResponseDTO toDTO(Notification n) {
        return new NotificationResponseDTO(
                n.getId(), n.getTitle(), n.getMessage(),
                n.getType(), n.getChannel(), n.isReadFlag(), n.getCreatedAt()
        );
    }
}
