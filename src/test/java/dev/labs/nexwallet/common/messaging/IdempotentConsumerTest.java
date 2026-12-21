package dev.labs.nexwallet.common.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labs.nexwallet.common.observability.CorrelationId;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotentConsumerTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private NexWalletMetrics metrics;
    @InjectMocks private IdempotentConsumer idempotentConsumer;

    static EventEnvelope event(String type, int version) {
        return new EventEnvelope(UUID.randomUUID(), type, version, Instant.now(), "corr-1", null,
                new ObjectMapper().valueToTree(Map.of("transactionId", 7)));
    }

    @Test
    void runsTheHandlerOnceWithTheEventAsContext() {
        EventEnvelope event = event(EventTypes.TRANSACTION_REQUESTED, 1);
        when(jdbcTemplate.update(anyString(), eq("c"), eq(event.eventId()))).thenReturn(1);
        AtomicReference<EventEnvelope> seen = new AtomicReference<>();

        idempotentConsumer.handle("c", event, EventTypes.TRANSACTION_REQUESTED, () -> seen.set(EventContext.current()));

        assertThat(seen.get()).isSameAs(event);
        assertThat(EventContext.current()).isNull();
        assertThat(event.requiredLong("transactionId")).isEqualTo(7L);
    }

    @Test
    void putsTheFlowInTheLoggingContextWhileHandlingAndRestoresItAfter() {
        EventEnvelope event = event(EventTypes.TRANSACTION_REQUESTED, 1);
        when(jdbcTemplate.update(anyString(), eq("c"), eq(event.eventId()))).thenReturn(1);
        AtomicReference<String> correlation = new AtomicReference<>();
        AtomicReference<String> eventId = new AtomicReference<>();
        MDC.put("unrelated", "kept");
        try {
            idempotentConsumer.handle("c", event, EventTypes.TRANSACTION_REQUESTED, () -> {
                correlation.set(MDC.get(CorrelationId.MDC_KEY));
                eventId.set(MDC.get(CorrelationId.MDC_EVENT_ID));
            });

            assertThat(correlation.get()).isEqualTo("corr-1");
            assertThat(eventId.get()).isEqualTo(event.eventId().toString());
            assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();
            assertThat(MDC.get("unrelated")).isEqualTo("kept");
            verify(metrics).eventConsumed("c", "processed");
        } finally {
            MDC.clear();
        }
    }

    @Test
    void countsAFailedHandlerAndRethrows() {
        EventEnvelope event = event(EventTypes.TRANSACTION_REQUESTED, 1);
        when(jdbcTemplate.update(anyString(), eq("c"), eq(event.eventId()))).thenReturn(1);

        assertThatThrownBy(() -> idempotentConsumer.handle("c", event, EventTypes.TRANSACTION_REQUESTED, () -> {
            throw new IllegalStateException("boom");
        })).isInstanceOf(IllegalStateException.class);

        verify(metrics).eventConsumed("c", "error");
        assertThat(MDC.get(CorrelationId.MDC_KEY)).isNull();
    }

    @Test
    void skipsAnEventAlreadyProcessed() {
        EventEnvelope event = event(EventTypes.TRANSACTION_REQUESTED, 1);
        when(jdbcTemplate.update(anyString(), eq("c"), eq(event.eventId()))).thenReturn(0);
        AtomicReference<Boolean> ran = new AtomicReference<>(false);

        idempotentConsumer.handle("c", event, EventTypes.TRANSACTION_REQUESTED, () -> ran.set(true));

        assertThat(ran.get()).isFalse();
    }

    @Test
    void sendsAnUnexpectedTypeOrVersionToTheDeadLetterQueue() {
        assertThatThrownBy(() -> idempotentConsumer.handle("c", event(EventTypes.TRANSFER_REQUESTED, 1),
                EventTypes.TRANSACTION_REQUESTED, () -> { }))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        assertThatThrownBy(() -> idempotentConsumer.handle("c", event(EventTypes.TRANSACTION_REQUESTED, 2),
                EventTypes.TRANSACTION_REQUESTED, () -> { }))
                .isInstanceOf(AmqpRejectAndDontRequeueException.class);
        verifyNoInteractions(jdbcTemplate);
    }

    @Test
    void clearsTheContextWhenTheHandlerFails() {
        EventEnvelope event = event(EventTypes.TRANSACTION_REQUESTED, 1);
        when(jdbcTemplate.update(anyString(), eq("c"), eq(event.eventId()))).thenReturn(1);

        assertThatThrownBy(() -> idempotentConsumer.handle("c", event, EventTypes.TRANSACTION_REQUESTED,
                () -> { throw new IllegalStateException("boom"); }))
                .isInstanceOf(IllegalStateException.class);
        assertThat(EventContext.current()).isNull();
    }
}
