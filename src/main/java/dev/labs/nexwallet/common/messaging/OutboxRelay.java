package dev.labs.nexwallet.common.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Sends committed outbox events to RabbitMQ with publisher confirms and returns, then marks
 * the delivered ones sent.
 *
 * <p>Runs in every role (each one writes events) and in every replica: rows are claimed
 * with {@code FOR UPDATE SKIP LOCKED}, so relays never send the same row at the same time.
 * Delivery is at least once (a crash between the broker's confirm and the UPDATE resends
 * the batch), which {@link IdempotentConsumer} absorbs on the consuming side.
 *
 * <p>It uses its own thread instead of {@code @Scheduled}: scheduling is only enabled in
 * the api role, and enabling it in workers would also start the banking jobs there.
 */
@Component
@ConditionalOnProperty(name = "app.outbox.relay.enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private static final String CLAIM_SQL = """
            SELECT id, exchange, routing_key, event_type, payload::text AS payload
            FROM outbox_events
            WHERE published_at IS NULL
            ORDER BY created_at
            LIMIT ?
            FOR UPDATE SKIP LOCKED
            """;
    private static final String MARK_SENT_SQL =
            "UPDATE outbox_events SET published_at = now(), attempts = attempts + 1 WHERE id IN (:ids)";
    private static final String MARK_FAILED_SQL =
            "UPDATE outbox_events SET attempts = attempts + 1, last_error = left(:error, 1000) WHERE id IN (:ids)";
    private static final String PURGE_OUTBOX_SQL =
            "DELETE FROM outbox_events WHERE published_at < now() - make_interval(days => ?)";
    private static final String PURGE_PROCESSED_SQL =
            "DELETE FROM processed_events WHERE processed_at < now() - make_interval(days => ?)";

    private final JdbcTemplate jdbcTemplate;
    private final NamedParameterJdbcTemplate namedJdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final NexWalletMetrics metrics;

    private final int batchSize;
    private final Duration pollInterval;
    private final Duration maxBackoff;
    private final Duration confirmTimeout;
    private final int retentionDays;

    private ScheduledExecutorService executor;
    private volatile boolean running;
    private Duration currentDelay;
    private Instant nextPurge = Instant.EPOCH;

    public OutboxRelay(JdbcTemplate jdbcTemplate,
                       NamedParameterJdbcTemplate namedJdbcTemplate,
                       TransactionTemplate transactionTemplate,
                       RabbitTemplate rabbitTemplate,
                       NexWalletMetrics metrics,
                       @Value("${app.outbox.relay.batch-size:100}") int batchSize,
                       @Value("${app.outbox.relay.poll-interval:500ms}") Duration pollInterval,
                       @Value("${app.outbox.relay.max-backoff:30s}") Duration maxBackoff,
                       @Value("${app.outbox.relay.confirm-timeout:5s}") Duration confirmTimeout,
                       @Value("${app.outbox.retention-days:7}") int retentionDays) {
        this.jdbcTemplate = jdbcTemplate;
        this.namedJdbcTemplate = namedJdbcTemplate;
        this.transactionTemplate = transactionTemplate;
        this.rabbitTemplate = rabbitTemplate;
        this.metrics = metrics;
        this.batchSize = batchSize;
        this.pollInterval = pollInterval;
        this.maxBackoff = maxBackoff;
        this.confirmTimeout = confirmTimeout;
        this.retentionDays = retentionDays;
        this.currentDelay = pollInterval;
    }

    @Override
    public void start() {
        executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "outbox-relay");
            thread.setDaemon(true);
            return thread;
        });
        running = true;
        executor.schedule(this::tick, pollInterval.toMillis(), TimeUnit.MILLISECONDS);
        log.info("Outbox relay started: batchSize={} pollInterval={}", batchSize, pollInterval);
    }

    @Override
    public void stop() {
        running = false;
        if (executor != null) {
            executor.shutdown();
            try {
                executor.awaitTermination(confirmTimeout.toMillis() + 1000, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    // Stop after the listener containers (default phase) are stopped: their last
    // handlers may still be enqueuing events.
    @Override
    public int getPhase() {
        return SmartLifecycle.DEFAULT_PHASE - 1000;
    }

    private void tick() {
        try {
            int sent;
            do {
                sent = relayBatch();
            } while (running && sent == batchSize);
            currentDelay = pollInterval;
            purgeIfDue();
        } catch (Exception e) {
            currentDelay = min(currentDelay.multipliedBy(2), maxBackoff);
            log.warn("Outbox relay failed, retrying in {}: {}", currentDelay, e.getMessage());
        } finally {
            if (running) {
                executor.schedule(this::tick, currentDelay.toMillis(), TimeUnit.MILLISECONDS);
            }
        }
    }

    /**
     * Claims, sends and marks one batch. Returns how many events were sent; throws (after
     * committing the bookkeeping) when any event could not be delivered, so the relay backs off.
     *
     * <p>An event counts as sent only when the broker confirmed it (ack) and did not return
     * it as unroutable. A plain ack is not enough: right after a broker restart the queues may
     * not be bound yet, and the broker acks a message it then drops.
     */
    int relayBatch() {
        RuntimeException[] failure = new RuntimeException[1];
        int[] failedCount = new int[1];
        Integer sent = transactionTemplate.execute(status -> {
            List<OutboxRow> rows = jdbcTemplate.query(CLAIM_SQL, (rs, i) -> new OutboxRow(
                    rs.getObject("id", UUID.class),
                    rs.getString("exchange"),
                    rs.getString("routing_key"),
                    rs.getString("event_type"),
                    rs.getString("payload")), batchSize);
            if (rows.isEmpty()) return 0;

            List<UUID> delivered = new ArrayList<>();
            Map<UUID, String> undelivered = new LinkedHashMap<>();
            try {
                List<CorrelationData> confirms = new ArrayList<>(rows.size());
                for (OutboxRow row : rows) {
                    CorrelationData correlation = new CorrelationData(row.id().toString());
                    rabbitTemplate.send(row.exchange(), row.routingKey(), toMessage(row), correlation);
                    confirms.add(correlation);
                }
                long deadline = System.nanoTime() + confirmTimeout.toNanos();
                for (int i = 0; i < rows.size(); i++) {
                    UUID id = rows.get(i).id();
                    String problem = deliveryProblem(confirms.get(i), deadline);
                    if (problem == null) delivered.add(id);
                    else undelivered.put(id, problem);
                }
            } catch (RuntimeException e) {
                // Connection lost mid-batch: nothing in it is known to be delivered.
                delivered.clear();
                rows.forEach(row -> undelivered.put(row.id(), String.valueOf(e.getMessage())));
            }

            if (!delivered.isEmpty()) {
                namedJdbcTemplate.update(MARK_SENT_SQL, Map.of("ids", delivered));
            }
            // Commit the failure notes but leave those rows unsent, so the next tick retries them.
            undelivered.forEach((id, problem) ->
                    namedJdbcTemplate.update(MARK_FAILED_SQL, Map.of("ids", List.of(id), "error", problem)));
            if (!undelivered.isEmpty()) {
                failedCount[0] = undelivered.size();
                failure[0] = new IllegalStateException("%d of %d outbox events not delivered, first: %s"
                        .formatted(undelivered.size(), rows.size(), undelivered.values().iterator().next()));
            }
            return delivered.size();
        });
        int delivered = sent == null ? 0 : sent;
        metrics.outboxPublished(delivered);
        if (failure[0] != null) {
            metrics.outboxFailed(failedCount[0]);
            throw failure[0];
        }
        return delivered;
    }

    /** Null when the broker confirmed the message and did not return it; otherwise why not. */
    private static String deliveryProblem(CorrelationData correlation, long deadlineNanos) {
        CorrelationData.Confirm confirm;
        try {
            long waitNanos = Math.max(0, deadlineNanos - System.nanoTime());
            confirm = correlation.getFuture().get(waitNanos, TimeUnit.NANOSECONDS);
        } catch (TimeoutException e) {
            return "no publisher confirm within the timeout";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "interrupted while waiting for the publisher confirm";
        } catch (ExecutionException e) {
            return "publisher confirm failed: " + e.getCause();
        }
        if (!confirm.isAck()) {
            return "broker nacked the message: " + confirm.getReason();
        }
        ReturnedMessage returned = correlation.getReturned();
        if (returned != null) {
            return "unroutable, returned by the broker: %d %s (exchange=%s, routingKey=%s)".formatted(
                    returned.getReplyCode(), returned.getReplyText(), returned.getExchange(), returned.getRoutingKey());
        }
        return null;
    }

    private void purgeIfDue() {
        if (Instant.now().isBefore(nextPurge)) return;
        nextPurge = Instant.now().plus(Duration.ofHours(1));
        int outbox = jdbcTemplate.update(PURGE_OUTBOX_SQL, retentionDays);
        int processed = jdbcTemplate.update(PURGE_PROCESSED_SQL, retentionDays);
        if (outbox + processed > 0) {
            log.info("Purged {} sent outbox events and {} processed-event records older than {} days",
                    outbox, processed, retentionDays);
        }
    }

    private static Message toMessage(OutboxRow row) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setMessageId(row.id().toString());
        properties.setType(row.eventType());
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        return new Message(row.payload().getBytes(StandardCharsets.UTF_8), properties);
    }

    private static Duration min(Duration a, Duration b) {
        return a.compareTo(b) <= 0 ? a : b;
    }

    private record OutboxRow(UUID id, String exchange, String routingKey, String eventType, String payload) {
    }
}
