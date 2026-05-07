package org.sc.notificationservice.repository;

import lombok.RequiredArgsConstructor;
import org.sc.notificationservice.domain.StoredNotification;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class NotificationJdbcRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static final RowMapper<StoredNotification> ROW_MAPPER = (rs, i) -> new StoredNotification(
            rs.getObject("id", UUID.class),
            rs.getObject("user_id", UUID.class),
            rs.getObject("order_id", UUID.class),
            rs.getString("channel"),
            rs.getString("subject"),
            rs.getString("body"),
            rs.getString("status"),
            rs.getObject("template_id") != null ? rs.getInt("template_id") : null,
            rs.getString("error_message"),
            rs.getInt("retry_count"),
            toOffset(rs.getTimestamp("read_at")),
            rs.getString("source_event"),
            toOffset(rs.getTimestamp("created_at")),
            toOffset(rs.getTimestamp("updated_at")));

    private static OffsetDateTime toOffset(Timestamp ts) {
        return ts == null ? null : ts.toInstant().atOffset(ZoneOffset.UTC);
    }

    public void insert(StoredNotification n) {
        jdbc.update(
                """
                INSERT INTO notification (id, user_id, order_id, channel, subject, body, status, template_id,
                    error_message, retry_count, read_at, source_event, created_at, updated_at)
                VALUES (:id, :userId, :orderId, :channel, :subject, :body, :status, :templateId,
                    :errorMessage, :retryCount, :readAt, :sourceEvent, :createdAt, :updatedAt)
                """,
                new MapSqlParameterSource()
                        .addValue("id", n.id())
                        .addValue("userId", n.userId())
                        .addValue("orderId", n.orderId())
                        .addValue("channel", n.channel())
                        .addValue("subject", n.subject())
                        .addValue("body", n.body())
                        .addValue("status", n.status())
                        .addValue("templateId", n.templateId())
                        .addValue("errorMessage", n.errorMessage())
                        .addValue("retryCount", n.retryCount())
                        .addValue("readAt", n.readAt() != null ? Timestamp.from(n.readAt().toInstant()) : null)
                        .addValue("sourceEvent", n.sourceEvent())
                        .addValue("createdAt", Timestamp.from(n.createdAt().toInstant()))
                        .addValue("updatedAt", Timestamp.from(n.updatedAt().toInstant())));
    }

    public Optional<StoredNotification> findById(UUID id) {
        List<StoredNotification> list = jdbc.query(
                "SELECT * FROM notification WHERE id = :id",
                new MapSqlParameterSource("id", id),
                ROW_MAPPER);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public long countUnreadForUser(UUID userId) {
        Long c = jdbc.queryForObject(
                "SELECT COUNT(*) FROM notification WHERE user_id = :userId AND read_at IS NULL",
                new MapSqlParameterSource("userId", userId),
                Long.class);
        return c == null ? 0 : c;
    }

    public int markReadForUser(UUID id, UUID userId) {
        return jdbc.update(
                """
                UPDATE notification SET read_at = NOW(), updated_at = NOW()
                WHERE id = :id AND user_id = :userId AND read_at IS NULL
                """,
                new MapSqlParameterSource().addValue("id", id).addValue("userId", userId));
    }

    public void updateDispatchResult(UUID id, String status, String errorMessage) {
        jdbc.update(
                """
                UPDATE notification SET status = :status, error_message = :err, updated_at = NOW()
                WHERE id = :id
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("status", status)
                        .addValue("err", errorMessage));
    }

    public long countAll() {
        Long c = jdbc.getJdbcTemplate().queryForObject("SELECT COUNT(*) FROM notification", Long.class);
        return c == null ? 0 : c;
    }

    public long countByUserId(UUID userId) {
        Long c = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM notification WHERE user_id = ?",
                Long.class,
                userId);
        return c == null ? 0 : c;
    }

    public List<StoredNotification> findAllPage(int limit, int offset) {
        return jdbc.getJdbcTemplate().query(
                "SELECT * FROM notification ORDER BY created_at DESC LIMIT ? OFFSET ?",
                ROW_MAPPER,
                limit,
                offset);
    }

    public List<StoredNotification> findByUserIdPage(UUID userId, int limit, int offset) {
        return jdbc.getJdbcTemplate().query(
                "SELECT * FROM notification WHERE user_id = ? ORDER BY created_at DESC LIMIT ? OFFSET ?",
                ROW_MAPPER,
                userId,
                limit,
                offset);
    }

    public Optional<StoredNotification> findLatestByUserIdAndOrderId(UUID userId, UUID orderId) {
        List<StoredNotification> list = jdbc.query(
                """
                SELECT * FROM notification
                WHERE user_id = :userId AND order_id = :orderId
                ORDER BY created_at DESC
                LIMIT 1
                """,
                new MapSqlParameterSource().addValue("userId", userId).addValue("orderId", orderId),
                ROW_MAPPER);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public long countByUserIdAndOrderId(UUID userId, UUID orderId) {
        Long c = jdbc.getJdbcTemplate()
                .queryForObject(
                        "SELECT COUNT(*) FROM notification WHERE user_id = ? AND order_id = ?",
                        Long.class,
                        userId,
                        orderId);
        return c == null ? 0 : c;
    }

    public List<StoredNotification> findByUserIdAndOrderIdOrderByCreatedDesc(
            UUID userId, UUID orderId, int limit, int offset) {
        return jdbc.getJdbcTemplate()
                .query(
                        """
                        SELECT * FROM notification
                        WHERE user_id = ? AND order_id = ?
                        ORDER BY created_at DESC
                        LIMIT ? OFFSET ?
                        """,
                        ROW_MAPPER,
                        userId,
                        orderId,
                        limit,
                        offset);
    }

    public long countByOrderId(UUID orderId) {
        Long c = jdbc.getJdbcTemplate()
                .queryForObject("SELECT COUNT(*) FROM notification WHERE order_id = ?", Long.class, orderId);
        return c == null ? 0 : c;
    }

    public List<StoredNotification> findByOrderIdOrderByCreatedDesc(UUID orderId, int limit, int offset) {
        return jdbc.getJdbcTemplate()
                .query(
                        """
                        SELECT * FROM notification
                        WHERE order_id = ?
                        ORDER BY created_at DESC
                        LIMIT ? OFFSET ?
                        """,
                        ROW_MAPPER,
                        orderId,
                        limit,
                        offset);
    }
}
