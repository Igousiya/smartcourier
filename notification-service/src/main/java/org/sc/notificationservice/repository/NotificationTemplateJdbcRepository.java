package org.sc.notificationservice.repository;

import lombok.RequiredArgsConstructor;
import org.sc.notificationservice.domain.StoredTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class NotificationTemplateJdbcRepository {

    private final NamedParameterJdbcTemplate jdbc;

    private static final RowMapper<StoredTemplate> ROW_MAPPER = (rs, i) -> new StoredTemplate(
            rs.getInt("id"),
            rs.getString("code"),
            rs.getString("name"),
            rs.getString("channel"),
            rs.getString("subject_template"),
            rs.getString("body_template"),
            toOffset(rs.getTimestamp("created_at")),
            toOffset(rs.getTimestamp("updated_at")));

    private static OffsetDateTime toOffset(Timestamp ts) {
        return ts == null ? null : ts.toInstant().atOffset(ZoneOffset.UTC);
    }

    public Optional<StoredTemplate> findById(int id) {
        List<StoredTemplate> list = jdbc.query(
                "SELECT * FROM notification_template WHERE id = :id",
                new MapSqlParameterSource("id", id),
                ROW_MAPPER);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public Optional<StoredTemplate> findByCode(String code) {
        List<StoredTemplate> list = jdbc.query(
                "SELECT * FROM notification_template WHERE code = :code",
                new MapSqlParameterSource("code", code),
                ROW_MAPPER);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    public List<StoredTemplate> findAll() {
        return jdbc.query("SELECT * FROM notification_template ORDER BY id", ROW_MAPPER);
    }

    public boolean existsByCode(String code) {
        Long c = jdbc.getJdbcTemplate().queryForObject(
                "SELECT COUNT(*) FROM notification_template WHERE code = ?",
                Long.class,
                code);
        return c != null && c > 0;
    }

    public int insert(String code, String name, String channel, String subjectTemplate, String bodyTemplate) {
        GeneratedKeyHolder kh = new GeneratedKeyHolder();
        jdbc.update(
                """
                INSERT INTO notification_template (code, name, channel, subject_template, body_template, created_at, updated_at)
                VALUES (:code, :name, :channel, :subjectTemplate, :bodyTemplate, NOW(), NOW())
                """,
                new MapSqlParameterSource()
                        .addValue("code", code)
                        .addValue("name", name)
                        .addValue("channel", channel)
                        .addValue("subjectTemplate", subjectTemplate)
                        .addValue("bodyTemplate", bodyTemplate),
                kh,
                new String[] {"id"});
        return Objects.requireNonNull(kh.getKey()).intValue();
    }

    public int update(
            int id, String name, String channel, String subjectTemplate, String bodyTemplate) {
        return jdbc.update(
                """
                UPDATE notification_template SET name = :name, channel = :channel,
                    subject_template = :subjectTemplate, body_template = :bodyTemplate, updated_at = NOW()
                WHERE id = :id
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("name", name)
                        .addValue("channel", channel)
                        .addValue("subjectTemplate", subjectTemplate)
                        .addValue("bodyTemplate", bodyTemplate));
    }
}
