package dev.jidnesh.arp.metrics;

import dev.jidnesh.arp.kafka.CheckResultEvent;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.sql.Types;
import java.util.List;
import java.util.UUID;

@Repository
public class ResultWriter {

    private final NamedParameterJdbcTemplate jdbc;

    public ResultWriter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** @return {@code true} if inserted, {@code false} if this event id was already stored. */
    public boolean insertIfAbsent(CheckResultEvent e) {
        var params = new MapSqlParameterSource()
                .addValue("eventId", e.eventId())
                .addValue("endpointId", e.endpointId())
                .addValue("checkedAt", Timestamp.from(e.checkedAt()))
                .addValue("status", e.status().name())
                .addValue("responseTimeMs", e.responseTimeMs(), Types.INTEGER)
                .addValue("statusCode", e.statusCode(), Types.INTEGER)
                .addValue("error", truncate(e.error()), Types.VARCHAR);
        return jdbc.update("""
                INSERT INTO monitoring_results
                       (event_id, endpoint_id, checked_at, status, response_time_ms, status_code, error_message)
                VALUES (:eventId, :endpointId, :checkedAt, :status, :responseTimeMs, :statusCode, :error)
                ON CONFLICT (event_id) DO NOTHING
                """, params) == 1;
    }

    /** Statuses of the latest {@code n} results for an endpoint, newest first. */
    public List<String> recentStatuses(UUID endpointId, int n) {
        return jdbc.queryForList("""
                SELECT status FROM monitoring_results
                 WHERE endpoint_id = :id
                 ORDER BY checked_at DESC
                 LIMIT :n
                """, new MapSqlParameterSource().addValue("id", endpointId).addValue("n", n), String.class);
    }

    private static String truncate(String s) {
        return s == null || s.length() <= 500 ? s : s.substring(0, 500);
    }
}
