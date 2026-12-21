package dev.labs.nexwallet.account.screening;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.exception.ComplianceUnavailableException;
import dev.labs.nexwallet.common.exception.MovementRejectedException;
import dev.labs.nexwallet.common.exception.MovementUnderReviewException;
import dev.labs.nexwallet.common.messaging.EventContext;
import dev.labs.nexwallet.common.messaging.EventEnvelope;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.observability.CorrelationId;
import dev.labs.nexwallet.common.observability.NexWalletMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Asks the compliance-engine, over RabbitMQ request/reply, whether money may move.
 *
 * <p>Fails closed: if the engine does not answer within the timeout, is not running (the
 * request is returned as unroutable), or answers something unreadable, the movement is
 * refused with {@link ComplianceUnavailableException}. A REVIEW decision refuses it too
 * ({@link MovementUnderReviewException}); once an analyst approves the case, the bank runs the
 * held movement again with the case id as {@code preApprovalId} ({@link PreApprovalContext})
 * and the engine lets it through.
 *
 * <p>The request is not written to the outbox: it changes nothing in the bank and the
 * caller needs the answer now. The engine stores every decision, so a redelivered request
 * gets the same answer.
 */
@Component
public class ComplianceScreeningClient {

    private static final Logger log = LoggerFactory.getLogger(ComplianceScreeningClient.class);

    private final RabbitTemplate rpcTemplate;
    private final ObjectMapper objectMapper;
    private final boolean enabled;
    private final Duration timeout;
    private final NexWalletMetrics metrics;

    public ComplianceScreeningClient(ConnectionFactory connectionFactory,
                                     ObjectMapper objectMapper,
                                     NexWalletMetrics metrics,
                                     @Value("${app.compliance.screening.enabled:true}") boolean enabled,
                                     @Value("${app.compliance.screening.timeout:2s}") Duration timeout) {
        this.objectMapper = objectMapper;
        this.metrics = metrics;
        this.enabled = enabled;
        this.timeout = timeout;
        // A template of its own: the shared one has other timeouts, and defining a
        // RabbitTemplate bean would replace Spring Boot's.
        this.rpcTemplate = new RabbitTemplate(connectionFactory);
        this.rpcTemplate.setReplyTimeout(timeout.toMillis());
        this.rpcTemplate.setMandatory(true);
        if (!enabled) {
            log.warn("Compliance screening is DISABLED (app.compliance.screening.enabled=false): "
                    + "every money movement is allowed without a risk decision");
        }
    }

    /** One recipient of a split payment and the part of the amount it receives. */
    public record SplitCredit(Account account, BigDecimal amount) {
    }

    /** Screens money leaving {@code debit} (or null) and arriving at {@code credit} (or null). */
    public ScreeningDecision screen(BigDecimal amount, Account debit, Account credit) {
        return screen(amount, debit, credit, List.of());
    }

    /**
     * Screens a split payment as one movement: the payer on the whole amount, each recipient
     * on its part. One decision, and one pre-approval if it is held, for the whole payment.
     */
    public ScreeningDecision screenSplit(BigDecimal amount, Account debit, List<SplitCredit> credits) {
        return screen(amount, debit, null, credits);
    }

    private ScreeningDecision screen(BigDecimal amount, Account debit, Account credit, List<SplitCredit> credits) {
        if (!enabled) {
            metrics.screening("SKIPPED", Duration.ZERO);
            return ScreeningDecision.SKIPPED;
        }
        long started = System.nanoTime();
        ScreeningDecision decision;
        try {
            decision = ask(amount, debit, credit, credits);
        } catch (ComplianceUnavailableException e) {
            metrics.screening("UNAVAILABLE", Duration.ofNanos(System.nanoTime() - started));
            throw e;
        }
        // A fixed tag set: an unexpected value from the engine must not create new series.
        String tag = switch (decision.decision()) {
            case "APPROVED", "REVIEW", "REJECTED" -> decision.decision();
            default -> "UNKNOWN";
        };
        metrics.screening(tag, Duration.ofNanos(System.nanoTime() - started));
        return check(decision);
    }

    private ScreeningDecision ask(BigDecimal amount, Account debit, Account credit, List<SplitCredit> credits) {
        EventEnvelope request = request(amount, debit, credit, credits);
        Message reply;
        try {
            reply = rpcTemplate.sendAndReceive("", RabbitMQConfig.COMPLIANCE_SCREENING_QUEUE, toMessage(request));
        } catch (AmqpException e) {
            // Includes AmqpMessageReturnedException: the engine's queue does not exist.
            log.error("Compliance screening failed for request {}: {}", request.eventId(), e.getMessage());
            throw new ComplianceUnavailableException("Compliance check unavailable, try again later", e);
        }
        if (reply == null) {
            log.error("Compliance screening timed out after {} for request {}", timeout, request.eventId());
            throw new ComplianceUnavailableException("Compliance check timed out, try again later", null);
        }

        ScreeningDecision decision = parse(reply, request.eventId());
        log.info("Movement screened: requestId={} screeningId={} amount={} score={} decision={}",
                request.eventId(), decision.screeningId(), amount, decision.score(), decision.decision());
        return decision;
    }

    private static ScreeningDecision check(ScreeningDecision decision) {
        return switch (decision.decision()) {
            case "APPROVED" -> decision;
            case "REVIEW" -> throw new MovementUnderReviewException(decision);
            case "REJECTED" -> throw new MovementRejectedException(decision);
            default -> throw new ComplianceUnavailableException(
                    "Unknown compliance decision " + decision.decision(), null);
        };
    }

    private EventEnvelope request(BigDecimal amount, Account debit, Account credit, List<SplitCredit> credits) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("amount", amount);
        payload.put("debit", party(debit));
        payload.put("credit", party(credit));
        if (!credits.isEmpty()) {
            payload.put("credits", credits.stream().map(c -> {
                Map<String, Object> leg = party(c.account());
                leg.put("amount", c.amount());
                return leg;
            }).toList());
        }
        UUID preApprovalId = PreApprovalContext.current();
        if (preApprovalId != null) {
            // Releasing a held movement: consume exactly that case's approval.
            payload.put("preApprovalId", preApprovalId);
        }

        UUID eventId = UUID.randomUUID();
        EventEnvelope cause = EventContext.current();
        return new EventEnvelope(
                eventId,
                EventTypes.COMPLIANCE_SCREENING_REQUESTED,
                EventTypes.CURRENT_VERSION,
                Instant.now(),
                cause != null ? cause.correlationId() : CorrelationId.currentOr(eventId.toString()),
                cause != null ? cause.eventId().toString() : null,
                objectMapper.valueToTree(payload));
    }

    private static Map<String, Object> party(Account account) {
        if (account == null) return null;
        Map<String, Object> party = new LinkedHashMap<>();
        party.put("accountId", account.getId());
        party.put("userId", account.getUser().getId());
        party.put("accountOpenedAt", openedAt(account));
        party.put("balance", account.getBalance());
        return party;
    }

    /** Account timestamps are LocalDateTime written in the JVM's zone. */
    public static Instant openedAt(Account account) {
        return account.getCreatedAt() == null
                ? Instant.now()
                : account.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant();
    }

    private Message toMessage(EventEnvelope request) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setMessageId(request.eventId().toString());
        properties.setType(request.eventType());
        properties.setDeliveryMode(MessageDeliveryMode.NON_PERSISTENT);
        // Not worth deciding once the bank has stopped waiting.
        properties.setExpiration(String.valueOf(timeout.toMillis()));
        try {
            return new Message(objectMapper.writeValueAsBytes(request), properties);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot serialize screening request", e);
        }
    }

    private ScreeningDecision parse(Message reply, UUID requestId) {
        try {
            EventEnvelope envelope = objectMapper.readValue(reply.getBody(), EventEnvelope.class);
            if (!EventTypes.COMPLIANCE_SCREENING_DECIDED.equals(envelope.eventType())) {
                throw new IOException("unexpected reply type " + envelope.eventType());
            }
            ScreeningDecision decision = objectMapper.treeToValue(envelope.payload(), ScreeningDecision.class);
            if (decision.decision() == null) {
                throw new IOException("reply without a decision");
            }
            return decision;
        } catch (IOException e) {
            log.error("Unreadable compliance reply to request {}: {}", requestId, e.getMessage());
            throw new ComplianceUnavailableException("Compliance check returned an unreadable answer", e);
        }
    }

    /** The engine's answer. Reasons explain the score, largest penalty first. */
    public record ScreeningDecision(UUID screeningId, int score, String decision, List<Reason> reasons) {

        static final ScreeningDecision SKIPPED = new ScreeningDecision(null, 100, "APPROVED", List.of());

        public record Reason(String side, String code, int points, String detail) {
        }
    }
}
