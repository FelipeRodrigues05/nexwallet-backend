package dev.labs.nexwallet.common.observability;

import org.slf4j.MDC;

import java.util.regex.Pattern;

/**
 * The id shared by every log line and event of one business flow: an HTTP request, the
 * events it writes to the outbox, the workers that handle them and the compliance-engine's
 * screening. It lives in the logging MDC, so the console pattern and structured (JSON) logs
 * carry it without any call site passing it around.
 */
public final class CorrelationId {

    public static final String HEADER = "X-Correlation-Id";

    /** MDC keys. */
    public static final String MDC_KEY = "correlationId";
    public static final String MDC_EVENT_ID = "eventId";
    public static final String MDC_EVENT_TYPE = "eventType";
    public static final String MDC_CONSUMER = "consumer";

    private static final Pattern ACCEPTED = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    private CorrelationId() {
    }

    /** The current flow's id, or null outside one (scheduled jobs, startup). */
    public static String current() {
        return MDC.get(MDC_KEY);
    }

    /** The current flow's id, or {@code fallback} when there is none. */
    public static String currentOr(String fallback) {
        String current = current();
        return current != null ? current : fallback;
    }

    /** Whether a client-supplied id is safe to log and propagate as is. */
    public static boolean isAcceptable(String candidate) {
        return candidate != null && ACCEPTED.matcher(candidate).matches();
    }
}
