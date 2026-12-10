package dev.labs.nexwallet.user.messaging;

import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.OutboxPublisher;
import dev.labs.nexwallet.user.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;

/** User integration events, written to the outbox with the change. Call inside a transaction. */
@Component
@RequiredArgsConstructor
public class UserEventPublisher {

    private final OutboxPublisher outboxPublisher;

    /** {@code user.created}. Carries no personal data: other services only need the id. */
    public void created(User user) {
        Instant createdAt = user.getCreatedAt() == null
                ? Instant.now()
                : user.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant();
        outboxPublisher.enqueue(RabbitMQConfig.EVENTS_EXCHANGE, EventTypes.USER_CREATED, EventTypes.USER_CREATED,
                Map.of("userId", user.getId(), "createdAt", createdAt));
    }
}
