package dev.labs.nexwallet.common.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import dev.labs.nexwallet.common.observability.CorrelationId;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Transactional outbox: an event is stored in {@code outbox_events} in the same database
 * transaction as the change it describes, and {@link OutboxRelay} sends it to RabbitMQ
 * after commit. A rolled-back change therefore never emits an event, and a committed one
 * is never lost if the broker is down.
 */
@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private static final String INSERT_SQL = """
            INSERT INTO outbox_events (id, exchange, routing_key, event_type, payload, created_at)
            VALUES (?, ?, ?, ?, ?::jsonb, now())
            """;

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.MANDATORY)
    public EventEnvelope enqueue(String exchange, String routingKey, String eventType, Object payload) {
        UUID eventId = UUID.randomUUID();
        EventEnvelope cause = EventContext.current();
        EventEnvelope event = new EventEnvelope(
                eventId,
                eventType,
                EventTypes.CURRENT_VERSION,
                Instant.now(),
                // Outside a consumer, join the HTTP request's flow when there is one.
                cause != null ? cause.correlationId() : CorrelationId.currentOr(eventId.toString()),
                cause != null ? cause.eventId().toString() : null,
                objectMapper.valueToTree(payload));

        jdbcTemplate.update(INSERT_SQL, eventId, exchange, routingKey, eventType, toJson(event));
        log.debug("Event stored in outbox: id={} type={} correlationId={}", eventId, eventType, event.correlationId());
        return event;
    }

    private String toJson(EventEnvelope event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize event " + event.eventType(), e);
        }
    }
}
