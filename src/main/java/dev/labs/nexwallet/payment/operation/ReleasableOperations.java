package dev.labs.nexwallet.payment.operation;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Every {@link ReleasableOperation}, by name. */
@Component
public class ReleasableOperations {

    private final Map<String, ReleasableOperation<?>> byName;

    public ReleasableOperations(List<ReleasableOperation<?>> operations) {
        this.byName = operations.stream().collect(Collectors.toUnmodifiableMap(ReleasableOperation::name, Function.identity()));
    }

    @SuppressWarnings("unchecked")
    public <P> ReleasableOperation<P> get(String name) {
        ReleasableOperation<?> operation = byName.get(name);
        if (operation == null) {
            throw new IllegalStateException("No releasable operation named " + name);
        }
        return (ReleasableOperation<P>) operation;
    }
}
