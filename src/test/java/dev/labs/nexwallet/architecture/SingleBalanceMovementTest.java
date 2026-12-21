package dev.labs.nexwallet.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A balance must change exactly once per movement. There are two ways to change it:
 * <ul>
 *   <li>call {@code AccountFundsService} directly and then {@code CreateTransactionService.record}
 *       (statement entry only), or</li>
 *   <li>call only {@code CreateTransactionService.create}, which queues the movement for the
 *       transaction-worker to apply.</li>
 * </ul>
 * A class that does both moves the money twice. This scans the sources for that mix.
 */
class SingleBalanceMovementTest {

    private static final Path SOURCES = Path.of("src/main/java");

    @Test
    void noClassMovesFundsDirectlyAndAlsoQueuesTheMovement() throws IOException {
        List<String> offenders;
        try (Stream<Path> files = Files.walk(SOURCES)) {
            offenders = files
                    .filter(p -> p.toString().endsWith(".java"))
                    .filter(SingleBalanceMovementTest::movesFundsAndQueues)
                    .map(p -> SOURCES.relativize(p).toString())
                    .toList();
        }
        assertThat(offenders)
                .as("these classes change the balance through AccountFundsService and also call "
                        + "CreateTransactionService.create(), which makes the transaction-worker apply it again; "
                        + "use record() instead")
                .isEmpty();
    }

    private static boolean movesFundsAndQueues(Path file) {
        try {
            String source = Files.readString(file);
            return source.contains("accountFundsService.") && source.contains("createTransactionService.create(");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
