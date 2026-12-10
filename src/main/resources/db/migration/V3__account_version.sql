-- Optimistic-lock version for accounts (see Account.version).
ALTER TABLE accounts ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
