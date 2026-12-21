-- BacklogMetrics counts rows still PENDING every 30 s. Partial indexes keep that a scan of
-- the few in-flight rows instead of the whole history.
CREATE INDEX IF NOT EXISTS ix_transactions_pending_created_at
    ON transactions (created_at) WHERE status = 'PENDING';
CREATE INDEX IF NOT EXISTS ix_transfers_pending_created_at
    ON transfers (created_at) WHERE status = 'PENDING';
