package dev.labs.nexwallet.common.messaging;

/**
 * The event being handled on this thread, set by {@link IdempotentConsumer}. Events
 * enqueued while it is set inherit its correlation id and name it as their cause, so
 * one business flow can be traced across processes.
 */
public final class EventContext {

    private static final ThreadLocal<EventEnvelope> CURRENT = new ThreadLocal<>();

    private EventContext() {
    }

    public static EventEnvelope current() {
        return CURRENT.get();
    }

    static EventEnvelope set(EventEnvelope event) {
        EventEnvelope previous = CURRENT.get();
        CURRENT.set(event);
        return previous;
    }

    static void restore(EventEnvelope previous) {
        if (previous == null) CURRENT.remove();
        else CURRENT.set(previous);
    }
}
