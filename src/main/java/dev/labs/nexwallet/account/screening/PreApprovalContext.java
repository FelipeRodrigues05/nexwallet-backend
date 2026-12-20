package dev.labs.nexwallet.account.screening;

import java.util.UUID;
import java.util.function.Supplier;

/**
 * The compliance case whose analyst approval the movement on this thread is executing.
 * {@link ComplianceScreeningClient} sends it as {@code preApprovalId}, so the engine consumes
 * that case's pre-approval and not one left by an identical movement in the meantime.
 */
public final class PreApprovalContext {

    private static final ThreadLocal<UUID> CURRENT = new ThreadLocal<>();

    private PreApprovalContext() {
    }

    public static UUID current() {
        return CURRENT.get();
    }

    /** Runs {@code action} with {@code screeningId} as the pre-approval to use; null runs it without. */
    public static <T> T with(UUID screeningId, Supplier<T> action) {
        UUID previous = CURRENT.get();
        if (screeningId == null) CURRENT.remove();
        else CURRENT.set(screeningId);
        try {
            return action.get();
        } finally {
            if (previous == null) CURRENT.remove();
            else CURRENT.set(previous);
        }
    }
}
