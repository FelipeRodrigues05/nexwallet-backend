-- The compliance module moved to the compliance-engine service, which keeps its own
-- projection of users and accounts built from user.created / account.opened events.
-- Publish one event per existing user and account through the outbox so the engine
-- starts with everything the bank already has. The relay retries them (mandatory
-- routing) until the engine has declared and bound its queue.
--
-- kyc_records and aml_flags stay here, unused, until their rows are copied to the
-- engine (see the engine's README, "Moving the bank's existing compliance data");
-- a later migration drops them.

INSERT INTO outbox_events (id, exchange, routing_key, event_type, payload, created_at)
SELECT e.id, 'nexwallet.events', 'user.created', 'user.created',
       jsonb_build_object(
           'eventId', e.id,
           'eventType', 'user.created',
           'version', 1,
           'occurredAt', to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
           'correlationId', e.id::text,
           'causationId', NULL,
           'payload', jsonb_build_object(
               'userId', u.id,
               'createdAt', to_char(coalesce(u.created_at, now() AT TIME ZONE 'UTC'), 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'))),
       now()
-- The id is generated in a derived table, once per row (an uncorrelated LATERAL
-- subquery would be evaluated once and give every row the same id).
FROM (SELECT gen_random_uuid() AS id, users.id AS user_id FROM users) e
JOIN users u ON u.id = e.user_id;

INSERT INTO outbox_events (id, exchange, routing_key, event_type, payload, created_at)
SELECT e.id, 'nexwallet.events', 'account.opened', 'account.opened',
       jsonb_build_object(
           'eventId', e.id,
           'eventType', 'account.opened',
           'version', 1,
           'occurredAt', to_char(now() AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
           'correlationId', e.id::text,
           'causationId', NULL,
           'payload', jsonb_build_object(
               'accountId', a.id,
               'userId', a.user_id,
               'openedAt', to_char(coalesce(a.created_at, now() AT TIME ZONE 'UTC'), 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"'),
               'balance', a.balance,
               'version', a.version)),
       -- After the users, so the engine sees a user before its accounts.
       now() + interval '1 millisecond'
FROM (SELECT gen_random_uuid() AS id, accounts.id AS account_id FROM accounts) e
JOIN accounts a ON a.id = e.account_id;
