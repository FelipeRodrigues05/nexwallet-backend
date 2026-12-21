package dev.labs.nexwallet.common.messaging;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import dev.labs.nexwallet.common.observability.CorrelationId;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;

/**
 * Runs a handler at most once per (consumer, eventId).
 *
 * <p>The event id is recorded in {@code processed_events} in the handler's own database
 * transaction: if the handler fails, the record rolls back with it and a redelivery is
 * processed again; if it commits, every later copy of the event is skipped. Two copies
 * delivered at the same time serialize on the primary key, and the second one is skipped.
 *
 * <p>While the handler runs, the event's correlation id, id, type and the consumer name are in
 * the logging MDC, so every log line it writes can be tied to the flow that caused it.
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
    private final NexWalletMetrics metrics;

    @Transactional(propagation = Propagation.MANDATORY)
    public void handle(String consumer, EventEnvelope event, String expectedType, Runnable handler) {
        handle(consumer, event, Set.of(expectedType), handler);
    }

    /** Same, for a consumer that accepts several event types. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void handle(String consumer, EventEnvelope event, Set<String> expectedTypes, Runnable handler) {
        // A message that can never be handled goes straight to the dead-letter queue.
        if (event == null || event.eventId() == null) {
            metrics.eventConsumed(consumer, "rejected");
            throw new AmqpRejectAndDontRequeueException(consumer + ": message is not an event envelope");
        }
        if (!expectedTypes.contains(event.eventType()) || event.version() != EventTypes.CURRENT_VERSION) {
            metrics.eventConsumed(consumer, "rejected");
            throw new AmqpRejectAndDontRequeueException("%s: unsupported event %s v%d (expected %s v%d)"
                    .formatted(consumer, event.eventType(), event.version(), expectedTypes, EventTypes.CURRENT_VERSION));
        }

        Map<String, String> previousMdc = MDC.getCopyOfContextMap();
        MDC.put(CorrelationId.MDC_KEY, event.correlationId());
        MDC.put(CorrelationId.MDC_EVENT_ID, event.eventId().toString());
        MDC.put(CorrelationId.MDC_EVENT_TYPE, event.eventType());
        MDC.put(CorrelationId.MDC_CONSUMER, consumer);
        EventEnvelope previous = EventContext.set(event);
        try {
            if (jdbcTemplate.update(MARK_SQL, consumer, event.eventId()) == 0) {
                log.info("{}: event {} already processed, skipping duplicate", consumer, event.eventId());
                metrics.eventConsumed(consumer, "duplicate");
                return;
            }
            if (event.occurredAt() != null) {
                metrics.eventLag(consumer, java.time.Duration.between(event.occurredAt(), java.time.Instant.now()));
            }
            handler.run();
            metrics.eventConsumed(consumer, "processed");
        } catch (RuntimeException e) {
            metrics.eventConsumed(consumer, "error");
            throw e;
        } finally {
            EventContext.restore(previous);
            if (previousMdc == null) MDC.clear();
            else MDC.setContextMap(previousMdc);
        }
    }
}
