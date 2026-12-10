package dev.labs.nexwallet.common.utils;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.LongStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class KeysetBatchesTest {

    /** Ids 1..total, served in id order after the given id, at most batchSize per call. */
    private static List<Long> page(long total, long afterId, int batchSize) {
        return LongStream.rangeClosed(afterId + 1, Math.min(total, afterId + batchSize)).boxed().toList();
    }

    @Test
    void inTransactionPerBatch_walksAllRowsWithOneTransactionPerBatch() {
        PlatformTransactionManager transactionManager = mock(PlatformTransactionManager.class);
        List<Long> requestedAfter = new ArrayList<>();
        List<Long> seen = new ArrayList<>();

        int processed = KeysetBatches.inTransactionPerBatch(
                new TransactionTemplate(transactionManager), 3,
                lastId -> { requestedAfter.add(lastId); return page(7, lastId, 3); },
                id -> id,
                seen::addAll);

        assertThat(processed).isEqualTo(7);
        assertThat(seen).containsExactly(1L, 2L, 3L, 4L, 5L, 6L, 7L);
        assertThat(requestedAfter).containsExactly(0L, 3L, 6L);
        verify(transactionManager, times(3)).getTransaction(any());
    }

    @Test
    void inTransactionPerBatch_fullLastBatchTriggersOneEmptyRead() {
        List<Long> requestedAfter = new ArrayList<>();

        int processed = KeysetBatches.inTransactionPerBatch(
                new TransactionTemplate(mock(PlatformTransactionManager.class)), 3,
                lastId -> { requestedAfter.add(lastId); return page(6, lastId, 3); },
                id -> id,
                batch -> { });

        assertThat(processed).isEqualTo(6);
        assertThat(requestedAfter).containsExactly(0L, 3L, 6L);
    }

    @Test
    void withoutTransaction_stopsOnEmptyFirstBatch() {
        List<List<Long>> batches = new ArrayList<>();

        int processed = KeysetBatches.withoutTransaction(3, lastId -> List.<Long>of(), id -> id, batches::add);

        assertThat(processed).isZero();
        assertThat(batches).isEmpty();
    }

    @Test
    void withoutTransaction_advancesByLastIdOfEachBatch() {
        List<Long> requestedAfter = new ArrayList<>();

        int processed = KeysetBatches.withoutTransaction(
                2,
                lastId -> { requestedAfter.add(lastId); return page(5, lastId, 2); },
                id -> id,
                batch -> { });

        assertThat(processed).isEqualTo(5);
        assertThat(requestedAfter).containsExactly(0L, 2L, 4L);
    }
}
