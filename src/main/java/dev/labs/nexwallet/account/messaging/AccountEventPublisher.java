package dev.labs.nexwallet.account.messaging;

import dev.labs.nexwallet.account.model.Account;
import dev.labs.nexwallet.account.screening.ComplianceScreeningClient;
import dev.labs.nexwallet.common.config.messaging.RabbitMQConfig;
import dev.labs.nexwallet.common.messaging.EventContext;
import dev.labs.nexwallet.common.messaging.EventEnvelope;
import dev.labs.nexwallet.common.messaging.EventTypes;
import dev.labs.nexwallet.common.messaging.OutboxPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Account integration events, written to the outbox with the change. The compliance-engine
 * builds each customer's transaction history from them. Call inside a transaction.
 */
@Component
@RequiredArgsConstructor
public class AccountEventPublisher {

    private final OutboxPublisher outboxPublisher;

    /** {@code account.opened}, after the account was saved (it has an id and version). */
    public void opened(Account account) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("accountId", account.getId());
        payload.put("userId", account.getUser().getId());
        payload.put("openedAt", ComplianceScreeningClient.openedAt(account));
        payload.put("balance", account.getBalance());
        payload.put("version", account.getVersion() == null ? 0L : account.getVersion());
        publish(EventTypes.ACCOUNT_OPENED, payload);
    }

    /**
     * {@code account.balance-changed}, after the change was flushed: {@code version} must be
     * the row's new version, so the consumer can drop events that arrive out of order.
     */
    public void balanceChanged(Account account, BigDecimal signedAmount) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("accountId", account.getId());
        payload.put("userId", account.getUser().getId());
        payload.put("accountOpenedAt", ComplianceScreeningClient.openedAt(account));
        payload.put("amount", signedAmount);
        payload.put("balance", account.getBalance());
        payload.put("version", account.getVersion());
        payload.put("transactionId", causingTransactionId());
        publish(EventTypes.ACCOUNT_BALANCE_CHANGED, payload);
    }

    private void publish(String eventType, Map<String, Object> payload) {
        outboxPublisher.enqueue(RabbitMQConfig.EVENTS_EXCHANGE, eventType, eventType, payload);
    }

    /** The transaction being processed, when the change comes from the transaction-worker. */
    private static Long causingTransactionId() {
        EventEnvelope cause = EventContext.current();
        if (cause == null || !EventTypes.TRANSACTION_REQUESTED.equals(cause.eventType())) return null;
        return cause.requiredLong("transactionId");
    }
}
