package dev.labs.nexwallet.payment.operation;

/**
 * A money-moving request that can be stored and executed again later from its payload alone:
 * when the client first sends it, and when the compliance-engine's analyst approves it after
 * it was held for review. {@link #execute} must therefore depend on nothing but the payload
 * (no request, no security context).
 */
public interface ReleasableOperation<P> {

    /** Stable name stored with the request, e.g. PIX_TRANSFER. Never rename one in use. */
    String name();

    Class<P> payloadType();

    OperationResult execute(P payload);
}
