package dev.labs.nexwallet.common.messaging;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

/**
 * The stable shape of every message on the broker (see docs/microservices-migration.md).
 *
 * @param eventId       unique per event; consumers use it to drop duplicates
 * @param eventType     what happened, such as {@code transaction.requested}
 * @param version       payload schema version for this event type
 * @param occurredAt    when the producer recorded the event
 * @param correlationId shared by every event of one business flow
 * @param causationId   the event that caused this one, or null for a flow's first event
 * @param payload       the event body, read by the consumer that owns the event type
 */
public record EventEnvelope(
        UUID eventId,
        String eventType,
        int version,
        Instant occurredAt,
        String correlationId,
        String causationId,
        JsonNode payload) {

    public long requiredLong(String field) {
        JsonNode value = payload == null ? null : payload.get(field);
        if (value == null || !value.canConvertToLong()) {
            throw new IllegalArgumentException(
                    "Event %s (%s) has no numeric payload field '%s'".formatted(eventId, eventType, field));
        }
        return value.asLong();
    }
}
