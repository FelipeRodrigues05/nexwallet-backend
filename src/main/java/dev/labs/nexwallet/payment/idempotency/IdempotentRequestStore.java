package dev.labs.nexwallet.payment.idempotency;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * {@code idempotent_requests} through plain JDBC. Each call commits on its own unless the
 * caller has a transaction: the executor writes its bookkeeping outside the payment's
 * transaction on purpose, so a rolled-back payment still leaves its outcome recorded.
 *
 * <p>Status changes are guarded by the expected current status, so two processes racing on
 * the same row (a release and a replay, two releases) cannot both win.
 */
@Repository
public class IdempotentRequestStore {

    private static final String INSERT_SQL = """
            INSERT INTO idempotent_requests
                (client_id, idempotency_key, operation, request_hash, request_payload, status, correlation_id)
            VALUES (?, ?, ?, ?, ?::jsonb, 'PROCESSING', ?)
            ON CONFLICT (client_id, idempotency_key) DO NOTHING
            RETURNING id
            """;
    private static final String SELECT = "SELECT * FROM idempotent_requests ";

    private final JdbcTemplate jdbcTemplate;

    public IdempotentRequestStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Claims the key for a new request; empty if the client already used it. */
    public Optional<Long> claim(String clientId, String key, String operation, String hash, String payload,
                                String correlationId) {
        List<Long> ids = jdbcTemplate.queryForList(INSERT_SQL, Long.class,
                clientId, key, operation, hash, payload, correlationId);
        return ids.stream().findFirst();
    }

    public Optional<IdempotentRequest> find(String clientId, String key) {
        return jdbcTemplate.query(SELECT + "WHERE client_id = ? AND idempotency_key = ?", MAPPER, clientId, key)
                .stream().findFirst();
    }

    /** Ids of the requests held on this compliance case. */
    public List<Long> findHeldIds(UUID screeningId) {
        return jdbcTemplate.queryForList(
                "SELECT id FROM idempotent_requests WHERE screening_id = ? AND status = 'HELD' ORDER BY id",
                Long.class, screeningId);
    }

    /** The request if it is still HELD, locked until the caller's transaction ends. */
    public Optional<IdempotentRequest> lockHeld(long id) {
        return jdbcTemplate.query(SELECT + "WHERE id = ? AND status = 'HELD' FOR UPDATE", MAPPER, id)
                .stream().findFirst();
    }

    public boolean complete(long id, IdempotentRequestStatus from, int httpStatus, String responseJson) {
        return jdbcTemplate.update("""
                UPDATE idempotent_requests
                   SET status = 'COMPLETED', http_status = ?, response_body = ?::jsonb, updated_at = now()
                 WHERE id = ? AND status = ?""", httpStatus, responseJson, id, from.name()) == 1;
    }

    public boolean hold(long id, UUID screeningId) {
        return jdbcTemplate.update("""
                UPDATE idempotent_requests
                   SET status = 'HELD', screening_id = ?, http_status = 202, updated_at = now()
                 WHERE id = ? AND status = 'PROCESSING'""", screeningId, id) == 1;
    }

    public boolean close(long id, IdempotentRequestStatus from, IdempotentRequestStatus to, int httpStatus,
                         String responseJson, String reason) {
        return jdbcTemplate.update("""
                UPDATE idempotent_requests
                   SET status = ?, http_status = ?, response_body = ?::jsonb, failure_reason = left(?, 500),
                       updated_at = now()
                 WHERE id = ? AND status = ?""", to.name(), httpStatus, responseJson, reason, id, from.name()) == 1;
    }

    /** Frees the key of a request that failed validation, so the client can fix and resend it. */
    public void release(long id) {
        jdbcTemplate.update("DELETE FROM idempotent_requests WHERE id = ? AND status = 'PROCESSING'", id);
    }

    private static final RowMapper<IdempotentRequest> MAPPER = (rs, i) -> new IdempotentRequest(
            rs.getLong("id"),
            rs.getString("client_id"),
            rs.getString("idempotency_key"),
            rs.getString("operation"),
            rs.getString("request_hash"),
            rs.getString("request_payload"),
            IdempotentRequestStatus.valueOf(rs.getString("status")),
            (Integer) rs.getObject("http_status"),
            rs.getString("response_body"),
            rs.getObject("screening_id", UUID.class),
            rs.getString("failure_reason"),
            rs.getString("correlation_id"),
            toInstant(rs.getTimestamp("created_at")),
            toInstant(rs.getTimestamp("updated_at")));

    private static java.time.Instant toInstant(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }
}
