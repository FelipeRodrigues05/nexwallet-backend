package dev.labs.nexwallet.common.observability;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Gauges read from the database: work that should have moved on and has not. Rising values
 * mean a stuck relay, a stopped worker or a bug, before any customer reports it.
 *
 * <p>Refreshed on a schedule rather than on every scrape, so Prometheus never waits on the
 * database. Runs in the api role only (scheduling is enabled there); every api replica reports
 * the same figures, so alert on {@code max()} across instances, not {@code sum()}.
 */
@Component
@ConditionalOnProperty(name = "nexwallet.runtime.role", havingValue = "api", matchIfMissing = true)
public class BacklogMetrics {

    private static final Logger log = LoggerFactory.getLogger(BacklogMetrics.class);

    private static final String OUTBOX_SQL = """
            SELECT count(*), coalesce(extract(epoch FROM now() - min(created_at)), 0)
            FROM outbox_events WHERE published_at IS NULL
            """;
    private static final String STALE_TRANSACTIONS_SQL =
            "SELECT count(*) FROM transactions WHERE status = 'PENDING' AND created_at < ?";
    private static final String HELD_SQL = """
            SELECT (SELECT count(*) FROM idempotent_requests WHERE status = 'HELD')
                 + (SELECT count(*) FROM transfers WHERE status = 'HELD_FOR_REVIEW')
            """;
    private static final String STALE_TRANSFERS_SQL =
            "SELECT count(*) FROM transfers WHERE status = 'PENDING' AND created_at < ?";

    private final JdbcTemplate jdbcTemplate;
    private final Duration staleAfter;
    private final ZoneId storageZone;

    private final AtomicLong outboxUnpublished = new AtomicLong();
    private final AtomicLong outboxOldestAgeSeconds = new AtomicLong();
    private final AtomicLong staleTransactions = new AtomicLong();
    private final AtomicLong staleTransfers = new AtomicLong();
    private final AtomicLong heldPayments = new AtomicLong();

    public BacklogMetrics(JdbcTemplate jdbcTemplate, MeterRegistry registry,
                          @Value("${app.metrics.backlog.stale-after:5m}") Duration staleAfter,
                          @Value("${spring.jpa.properties.hibernate.jdbc.time_zone:}") String jdbcTimeZone) {
        this.jdbcTemplate = jdbcTemplate;
        this.staleAfter = staleAfter;
        // Hibernate writes LocalDateTime columns as wall-clock time in hibernate.jdbc.time_zone
        // (the JVM zone when unset); the threshold must be in the same zone to compare.
        this.storageZone = jdbcTimeZone == null || jdbcTimeZone.isBlank() ? ZoneId.systemDefault() : ZoneId.of(jdbcTimeZone);
        Gauge.builder("nexwallet.outbox.unpublished", outboxUnpublished, AtomicLong::get)
                .description("Outbox events not yet confirmed by RabbitMQ").register(registry);
        Gauge.builder("nexwallet.outbox.oldest.unpublished.age", outboxOldestAgeSeconds, AtomicLong::get)
                .description("Age of the oldest unsent outbox event").baseUnit("seconds").register(registry);
        Gauge.builder("nexwallet.transactions.pending.stale", staleTransactions, AtomicLong::get)
                .description("Transactions still PENDING after app.metrics.backlog.stale-after").register(registry);
        Gauge.builder("nexwallet.transfers.pending.stale", staleTransfers, AtomicLong::get)
                .description("Transfers still PENDING after app.metrics.backlog.stale-after").register(registry);
        Gauge.builder("nexwallet.payments.held", heldPayments, AtomicLong::get)
                .description("Payments and transfers waiting on a compliance analyst").register(registry);
    }

    @Scheduled(initialDelayString = "${app.metrics.backlog.initial-delay:10s}",
            fixedDelayString = "${app.metrics.backlog.refresh:30s}")
    public void refresh() {
        try {
            jdbcTemplate.query(OUTBOX_SQL, rs -> {
                outboxUnpublished.set(rs.getLong(1));
                outboxOldestAgeSeconds.set(rs.getLong(2));
            });
            LocalDateTime threshold = LocalDateTime.now(storageZone).minus(staleAfter);
            staleTransactions.set(count(STALE_TRANSACTIONS_SQL, threshold));
            staleTransfers.set(count(STALE_TRANSFERS_SQL, threshold));
            Long held = jdbcTemplate.queryForObject(HELD_SQL, Long.class);
            heldPayments.set(held == null ? 0 : held);
        } catch (RuntimeException e) {
            // Keep the last values; a failing metrics query must not disturb the api.
            log.warn("Backlog metrics refresh failed: {}", e.getMessage());
        }
    }

    private long count(String sql, LocalDateTime threshold) {
        Long count = jdbcTemplate.queryForObject(sql, Long.class, threshold);
        return count == null ? 0 : count;
    }
}
