package dev.labs.nexwallet.shared.notification.dto;

import dev.labs.nexwallet.shared.notification.NotificationChannel;

public record NotificationRequest(
        String recipient,
        String subject,
        String message,
        NotificationChannel channel
) {}
