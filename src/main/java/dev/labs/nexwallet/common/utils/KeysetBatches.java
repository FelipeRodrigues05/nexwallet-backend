package dev.labs.nexwallet.common.utils;

import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.LongFunction;
import java.util.function.ToLongFunction;

/**
 * Walks a table in id order, a bounded batch at a time, so scheduled jobs never hold
 * the whole result set (or one persistence context with all of it) in memory.
 *
 * <p>The loader receives the last id already seen and must return the next rows with a
 * greater id, ordered by id ascending, at most {@code batchSize} of them. Keyset paging
 * stays correct when processing changes the columns the query filters on (for example
 * PENDING to EXECUTED), which offset paging would not.
 */
public final class KeysetBatches {

    public static final int DEFAULT_BATCH_SIZE = 500;

    private KeysetBatches() {
    }

    /**
     * Loads and processes each batch inside its own transaction. Entities are managed while
     * {@code processor} runs and the persistence context is released after each batch.
     *
     * @return number of rows processed
     */
    public static <T> int inTransactionPerBatch(TransactionTemplate transactionTemplate,
                                                int batchSize,
                                                LongFunction<List<T>> loader,
                                                ToLongFunction<T> idOf,
                                                Consumer<List<T>> processor) {
        int processed = 0;
        long lastId = 0L;
        while (true) {
            final long from = lastId;
            BatchResult result = transactionTemplate.execute(status -> {
                List<T> batch = loader.apply(from);
                if (batch.isEmpty()) {
                    return BatchResult.EMPTY;
                }
                processor.accept(batch);
                return new BatchResult(batch.size(), idOf.applyAsLong(batch.get(batch.size() - 1)));
            });
            if (result == null || result.size() == 0) {
                return processed;
            }
            processed += result.size();
            lastId = result.lastId();
            if (result.size() < batchSize) {
                return processed;
            }
        }
    }

    /**
     * Loads each batch and hands it to {@code processor} without an enclosing transaction,
     * for jobs that commit (or fail) item by item.
     *
     * @return number of rows processed
     */
    public static <T> int withoutTransaction(int batchSize,
                                             LongFunction<List<T>> loader,
                                             ToLongFunction<T> idOf,
                                             Consumer<List<T>> processor) {
        int processed = 0;
        long lastId = 0L;
        while (true) {
            List<T> batch = loader.apply(lastId);
            if (batch.isEmpty()) {
                return processed;
            }
            processor.accept(batch);
            processed += batch.size();
            lastId = idOf.applyAsLong(batch.get(batch.size() - 1));
            if (batch.size() < batchSize) {
                return processed;
            }
        }
    }

    private record BatchResult(int size, long lastId) {
        static final BatchResult EMPTY = new BatchResult(0, 0L);
    }
}
