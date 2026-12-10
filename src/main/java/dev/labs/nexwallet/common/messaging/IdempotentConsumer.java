package dev.labs.nexwallet.common.messaging;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Runs a handler at most once per (consumer, eventId).
 *
 * <p>The event id is recorded in {@code processed_events} in the handler's own database
 * transaction: if the handler fails, the record rolls back with it and a redelivery is
 * processed again; if it commits, every later copy of the event is skipped. Two copies
 * delivered at the same time serialize on the primary key, and the second one is skipped.
 */
@Component
@RequiredArgsConstructor
public class IdempotentConsumer {

    private static final Logger log = LoggerFactory.getLogger(IdempotentConsumer.class);

    private static final String MARK_SQL = """
            INSERT INTO processed_events (consumer, event_id, processed_at)
            VALUES (?, ?, now())
            ON CONFLICT DO NOTHING
            """;

    private final JdbcTemplate jdbcTemplate;

    @Transactional(propagation = Propagation.MANDATORY)
    public void handle(String consumer, EventEnvelope event, String expectedType, Runnable handler) {
        handle(consumer, event, Set.of(expectedType), handler);
    }

    /** Same, for a consumer that accepts several event types. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void handle(String consumer, EventEnvelope event, Set<String> expectedTypes, Runnable handler) {
        // A message that can never be handled goes straight to the dead-letter queue.
        if (event == null || event.eventId() == null) {
            throw new AmqpRejectAndDontRequeueException(consumer + ": message is not an event envelope");
        }
        if (!expectedTypes.contains(event.eventType()) || event.version() != EventTypes.CURRENT_VERSION) {
            throw new AmqpRejectAndDontRequeueException("%s: unsupported event %s v%d (expected %s v%d)"
                    .formatted(consumer, event.eventType(), event.version(), expectedTypes, EventTypes.CURRENT_VERSION));
        }

        if (jdbcTemplate.update(MARK_SQL, consumer, event.eventId()) == 0) {
            log.info("{}: event {} already processed, skipping duplicate", consumer, event.eventId());
            return;
        }

        EventEnvelope previous = EventContext.set(event);
        try {
            handler.run();
        } finally {
            EventContext.restore(previous);
        }
    }
}
