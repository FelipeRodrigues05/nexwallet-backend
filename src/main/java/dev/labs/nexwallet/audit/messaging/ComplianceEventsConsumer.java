package dev.labs.nexwallet.audit.messaging;

import com.fasterxml.jackson.databind.JsonNode;
import dev.labs.nexwallet.audit.enums.AuditAction;
import dev.labs.nexwallet.audit.service.AuditService;
import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.messaging.EventEnvelope;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.IdempotentConsumer;
import dev.labs.nexwallet.payment.release.ComplianceReleaseService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

/**
 * Records the compliance-engine's decisions in the bank's audit log, once per event, and hands
 * an analyst's review decision to {@link ComplianceReleaseService}, which executes or closes the
 * movements the bank kept for that case.
 */
@Component
@ConditionalOnProperty(name = "nexwallet.runtime.role", havingValue = "api", matchIfMissing = true)
@RequiredArgsConstructor
public class ComplianceEventsConsumer {

    static final String CONSUMER = "compliance-audit";
    static final Set<String> TYPES = Set.of(
            EventTypes.COMPLIANCE_KYC_COMPLETED,
            EventTypes.COMPLIANCE_AML_FLAGGED,
            EventTypes.COMPLIANCE_AML_FLAG_REVIEWED,
            EventTypes.COMPLIANCE_TRANSACTION_HELD,
            EventTypes.COMPLIANCE_TRANSACTION_REJECTED,
            EventTypes.COMPLIANCE_REVIEW_DECIDED);
    private static final String SOURCE = "compliance-engine";
    private static final int MAX_DESCRIPTION = 500;

    private final AuditService auditService;
    private final IdempotentConsumer idempotentConsumer;
    private final ComplianceReleaseService releaseService;

    @RabbitListener(queues = RabbitMQConfig.COMPLIANCE_EVENTS_QUEUE)
    @Transactional
    public void consume(EventEnvelope event) {
        idempotentConsumer.handle(CONSUMER, event, TYPES, () -> record(event));
    }

    private void record(EventEnvelope event) {
        JsonNode p = event.payload();
        switch (event.eventType()) {
            case EventTypes.COMPLIANCE_KYC_COMPLETED -> log(users(p, "userId"), AuditAction.KYC_COMPLETED,
                    "KYC %s (%s)".formatted(text(p, "status"), text(p, "documentType")));
            case EventTypes.COMPLIANCE_AML_FLAGGED -> log(users(p, "userId"), AuditAction.AML_FLAGGED,
                    "AML flag %s on account %s: %s".formatted(text(p, "flagId"), text(p, "accountId"), text(p, "reason")));
            case EventTypes.COMPLIANCE_AML_FLAG_REVIEWED -> log(users(p, "userId"), AuditAction.AML_FLAG_REVIEWED,
                    "AML flag %s %s by %s".formatted(text(p, "flagId"), text(p, "status"), text(p, "reviewedBy")));
            case EventTypes.COMPLIANCE_TRANSACTION_HELD -> log(users(p, "debitUserId", "creditUserId"),
                    AuditAction.TRANSACTION_HELD, screening("held for review", p));
            case EventTypes.COMPLIANCE_TRANSACTION_REJECTED -> log(users(p, "debitUserId", "creditUserId"),
                    AuditAction.TRANSACTION_REJECTED, screening("rejected", p));
            case EventTypes.COMPLIANCE_REVIEW_DECIDED -> {
                log(users(p, "debitUserId", "creditUserId"),
                        AuditAction.COMPLIANCE_REVIEW_DECIDED, "Case %s %s by %s".formatted(
                                text(p, "screeningId"), text(p, "decision"), text(p, "reviewedBy")));
                releaseService.onReviewDecided(uuid(p, "screeningId"), text(p, "decision"),
                        instant(p, "preApprovalExpiresAt"));
            }
            default -> throw new IllegalStateException("unhandled " + event.eventType());
        }
    }

    private static String screening(String outcome, JsonNode p) {
        String reasons = StreamSupport.stream(p.path("reasons").spliterator(), false)
                .map(r -> r.path("code").asText())
                .collect(Collectors.joining(", "));
        return "R$ %s %s (risk score %s, case %s): %s".formatted(
                text(p, "amount"), outcome, text(p, "score"), text(p, "screeningId"), reasons);
    }

    private void log(Set<Long> userIds, AuditAction action, String description) {
        String trimmed = description.length() > MAX_DESCRIPTION ? description.substring(0, MAX_DESCRIPTION) : description;
        for (Long userId : userIds) {
            auditService.log(userId, action, trimmed, SOURCE);
        }
    }

    /** The distinct users named by the fields; a movement can involve two. */
    private static Set<Long> users(JsonNode p, String... fields) {
        Set<Long> ids = new LinkedHashSet<>();
        for (String field : fields) {
            JsonNode value = p.path(field);
            if (value.canConvertToLong()) ids.add(value.asLong());
        }
        if (ids.isEmpty()) ids.add(null); // still audited, without a user
        return ids;
    }

    private static java.util.UUID uuid(JsonNode p, String field) {
        JsonNode value = p.path(field);
        return value.isTextual() ? java.util.UUID.fromString(value.asText()) : null;
    }

    private static java.time.Instant instant(JsonNode p, String field) {
        JsonNode value = p.path(field);
        return value.isTextual() ? java.time.Instant.parse(value.asText()) : null;
    }

    private static String text(JsonNode p, String field) {
        JsonNode value = p.path(field);
        return value.isMissingNode() || value.isNull() ? "-" : value.asText();
    }
}
