package dev.labs.nexwallet.common.observability;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;

/**
 * The bank's business metrics, in one place so their names and tags stay consistent.
 * Prometheus sees them with dots turned into underscores and {@code _total} on counters,
 * e.g. {@code nexwallet_transfers_processed_total{outcome="completed"}}.
 */
@Component
public class NexWalletMetrics {

    private final MeterRegistry registry;

    public NexWalletMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    /** One message seen by an idempotent consumer: processed, duplicate, rejected or error. */
    public void eventConsumed(String consumer, String result) {
        registry.counter("nexwallet.events.consumed", "consumer", consumer, "result", result).increment();
    }

    /** One compliance screening round trip; decision is APPROVED, REVIEW, REJECTED, UNKNOWN, UNAVAILABLE or SKIPPED. */
    public void screening(String decision, Duration elapsed) {
        Timer.builder("nexwallet.compliance.screening")
                .description("Compliance-engine screening round trips, by decision")
                .tag("decision", decision)
                .publishPercentileHistogram()
                .register(registry)
                .record(elapsed);
    }

    /** A queued transfer finished: completed, blocked, insufficient_funds or error. */
    public void transferProcessed(String outcome) {
        registry.counter("nexwallet.transfers.processed", "outcome", outcome).increment();
    }

    /** A queued transaction finished: completed, blocked or error. */
    public void transactionProcessed(String type, String outcome) {
        registry.counter("nexwallet.transactions.processed", "type", type, "outcome", outcome).increment();
    }

    /**
     * Money that changed hands, in BRL, once the database transaction commits.
     * kind is credit (money in), debit (money out), transfer (between two accounts), split
     * (one payer, several recipients) or refund (several accounts back to one payer).
     */
    public void moneyMoved(String kind, BigDecimal amount) {
        registry.counter("nexwallet.money.moved", "kind", kind).increment(amount.doubleValue());
        registry.counter("nexwallet.money.movements", "kind", kind).increment();
    }

    /** Time an event waited between being written and being handled: queueing plus relay delay. */
    public void eventLag(String consumer, Duration lag) {
        Timer.builder("nexwallet.events.lag")
                .description("Delay from an event's creation to its handling, by consumer")
                .tag("consumer", consumer)
                .publishPercentileHistogram()
                .register(registry)
                .record(lag.isNegative() ? Duration.ZERO : lag);
    }

    /**
     * A money-moving request through the payment executor or its later release: completed,
     * held, rejected, replayed, released, release_failed or release_rejected.
     */
    public void paymentRequest(String operation, String outcome) {
        registry.counter("nexwallet.payment.requests", "operation", operation, "outcome", outcome).increment();
    }

    public void outboxPublished(int count) {
        if (count > 0) registry.counter("nexwallet.outbox.published").increment(count);
    }

    public void outboxFailed(int count) {
        if (count > 0) registry.counter("nexwallet.outbox.failed").increment(count);
    }
}
