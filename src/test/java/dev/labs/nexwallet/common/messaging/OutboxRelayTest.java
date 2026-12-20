package dev.labs.nexwallet.common.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.ResultSet;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxRelayTest {

    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private NamedParameterJdbcTemplate namedJdbcTemplate;
    @Mock private RabbitTemplate rabbitTemplate;
    @Mock private PlatformTransactionManager transactionManager;

    private final UUID routed = UUID.randomUUID();
    private final UUID unroutable = UUID.randomUUID();
    private OutboxRelay relay;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        relay = new OutboxRelay(jdbcTemplate, namedJdbcTemplate, new TransactionTemplate(transactionManager),
                rabbitTemplate, new dev.labs.nexwallet.common.observability.NexWalletMetrics(
                        new io.micrometer.core.instrument.simple.SimpleMeterRegistry()), 100, Duration.ofMillis(500), Duration.ofSeconds(30), Duration.ofSeconds(1), 7);

        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(100))).thenAnswer(invocation -> {
            RowMapper<Object> mapper = invocation.getArgument(1);
            return List.of(mapper.mapRow(row(routed, "transfer.queue"), 0), mapper.mapRow(row(unroutable, "nowhere"), 1));
        });
    }

    private static ResultSet row(UUID id, String routingKey) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        when(rs.getObject("id", UUID.class)).thenReturn(id);
        when(rs.getString("exchange")).thenReturn("transfer.exchange");
        when(rs.getString("routing_key")).thenReturn(routingKey);
        when(rs.getString("event_type")).thenReturn(EventTypes.TRANSFER_REQUESTED);
        when(rs.getString("payload")).thenReturn("{}");
        return rs;
    }

    @Test
    void marksOnlyConfirmedAndRoutedEventsSentAndKeepsTheReturnedOneForRetry() {
        // The broker acks both, but returns the one it could not route (as after a restart,
        // before the queues are bound again).
        doAnswer(invocation -> {
            String routingKey = invocation.getArgument(1);
            Message message = invocation.getArgument(2);
            CorrelationData correlation = invocation.getArgument(3);
            if (routingKey.equals("nowhere")) {
                correlation.setReturned(new ReturnedMessage(message, 312, "NO_ROUTE", "transfer.exchange", routingKey));
            }
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        assertThatThrownBy(() -> relay.relayBatch())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("1 of 2")
                .hasMessageContaining("NO_ROUTE");

        verify(namedJdbcTemplate).update(argThat(sql -> sql.startsWith("UPDATE outbox_events SET published_at")),
                eq(Map.of("ids", List.of(routed))));
        verify(namedJdbcTemplate).update(argThat(sql -> sql.contains("last_error")),
                argThat((Map<String, ?> params) -> params.get("ids").equals(List.of(unroutable))
                        && params.get("error").toString().contains("NO_ROUTE")));
    }

    @Test
    void sendsNothingAsDeliveredWhenTheBrokerIsUnreachable() {
        doAnswer(invocation -> { throw new org.springframework.amqp.AmqpConnectException(new java.net.ConnectException("refused")); })
                .when(rabbitTemplate).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        assertThatThrownBy(() -> relay.relayBatch()).isInstanceOf(IllegalStateException.class);

        verify(namedJdbcTemplate, never()).update(argThat(sql -> sql.startsWith("UPDATE outbox_events SET published_at")),
                any(Map.class));
    }

    @Test
    void returnsTheBatchSizeWhenEverythingIsDelivered() {
        doAnswer(invocation -> {
            CorrelationData correlation = invocation.getArgument(3);
            correlation.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).send(anyString(), anyString(), any(Message.class), any(CorrelationData.class));

        assertThat(relay.relayBatch()).isEqualTo(2);
    }
}
