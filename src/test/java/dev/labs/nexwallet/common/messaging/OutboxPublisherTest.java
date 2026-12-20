package dev.labs.nexwallet.common.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock private JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private OutboxPublisher outboxPublisher;

    @BeforeEach
    void setUp() {
        outboxPublisher = new OutboxPublisher(jdbcTemplate, objectMapper);
    }

    @Test
    void aFlowsFirstEventStartsItsOwnCorrelation() throws Exception {
        EventEnvelope event = outboxPublisher.enqueue("ex", "rk", EventTypes.TRANSFER_REQUESTED, Map.of("transferId", 3));

        assertThat(event.correlationId()).isEqualTo(event.eventId().toString());
        assertThat(event.causationId()).isNull();
        assertThat(event.version()).isEqualTo(EventTypes.CURRENT_VERSION);

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(jdbcTemplate).update(anyString(), eq(event.eventId()), eq("ex"), eq("rk"),
                eq(EventTypes.TRANSFER_REQUESTED), json.capture());
        EventEnvelope stored = objectMapper.readValue(json.getValue(), EventEnvelope.class);
        assertThat(stored).isEqualTo(event);
    }

    @Test
    void anEventEnqueuedWhileHandlingAnotherIsCausedByIt() {
        EventEnvelope cause = IdempotentConsumerTest.event(EventTypes.TRANSFER_REQUESTED, 1);
        EventEnvelope previous = EventContext.set(cause);
        try {
            EventEnvelope event = outboxPublisher.enqueue("ex", "rk", EventTypes.TRANSACTION_REQUESTED, Map.of("transactionId", 9));

            assertThat(event.correlationId()).isEqualTo(cause.correlationId());
            assertThat(event.causationId()).isEqualTo(cause.eventId().toString());
        } finally {
            EventContext.restore(previous);
        }
    }

    @Test
    void anEventEnqueuedDuringAnHttpRequestJoinsTheRequestsFlow() {
        org.slf4j.MDC.put(dev.labs.nexwallet.common.observability.CorrelationId.MDC_KEY, "req-42");
        try {
            EventEnvelope event = outboxPublisher.enqueue("ex", "rk", EventTypes.TRANSFER_REQUESTED, Map.of("transferId", 3));

            assertThat(event.correlationId()).isEqualTo("req-42");
            assertThat(event.causationId()).isNull();
        } finally {
            org.slf4j.MDC.clear();
        }
    }
}
