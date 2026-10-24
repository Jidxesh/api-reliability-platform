package dev.jidnesh.arp.metrics;

import dev.jidnesh.arp.metrics.dto.MetricsResponse;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Aggregations over monitoring_results. SQL does the maths; nothing large is pulled into memory. */
@Repository
public class MetricsQueries {

    private final NamedParameterJdbcTemplate jdbc;

    public MetricsQueries(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public MetricsResponse.Summary summary(UUID endpointId, Instant from) {
        return jdbc.queryForObject("""
                SELECT count(*)                                              AS checks,
                       count(*) FILTER (WHERE status = 'DOWN')               AS failures,
                       avg(response_time_ms) FILTER (WHERE status = 'UP')::float8    AS avg_ms,
                       percentile_cont(0.95) WITHIN GROUP (ORDER BY response_time_ms)
                           FILTER (WHERE status = 'UP')                      AS p95_ms
                  FROM monitoring_results
                 WHERE endpoint_id = :id AND checked_at >= :from
                """, params(endpointId, from), (rs, i) -> toSummary(rs));
    }

    /** Fixed-width buckets across the window, for charting. Empty buckets are omitted. */
    public List<MetricsResponse.Point> series(UUID endpointId, Instant from, long bucketSeconds) {
        var p = params(endpointId, from).addValue("bucket", bucketSeconds);
        return jdbc.query("""
                SELECT date_bin(make_interval(secs => :bucket), checked_at, :from)        AS bucket,
                       count(*)                                                           AS checks,
                       count(*) FILTER (WHERE status = 'DOWN')                            AS failures,
                       avg(response_time_ms) FILTER (WHERE status = 'UP')::float8                 AS avg_ms,
                       max(response_time_ms) FILTER (WHERE status = 'UP')                 AS max_ms
                  FROM monitoring_results
                 WHERE endpoint_id = :id AND checked_at >= :from
                 GROUP BY 1
                 ORDER BY 1
                """, p, (rs, i) -> new MetricsResponse.Point(
                rs.getTimestamp("bucket").toInstant(),
                rs.getInt("checks"),
                rs.getInt("failures"),
                round(rs.getObject("avg_ms", Double.class)),
                (Integer) rs.getObject("max_ms")));
    }

    public List<MetricsResponse.Result> recent(UUID endpointId, int limit) {
        return jdbc.query("""
                SELECT checked_at, status, response_time_ms, status_code, error_message
                  FROM monitoring_results
                 WHERE endpoint_id = :id
                 ORDER BY checked_at DESC
                 LIMIT :limit
                """, new MapSqlParameterSource().addValue("id", endpointId).addValue("limit", limit),
                (rs, i) -> new MetricsResponse.Result(
                        rs.getTimestamp("checked_at").toInstant(),
                        rs.getString("status"),
                        (Integer) rs.getObject("response_time_ms"),
                        (Integer) rs.getObject("status_code"),
                        rs.getString("error_message")));
    }

    /** Totals across all of a user's endpoints since {@code from}. */
    public MetricsResponse.Summary userSummary(UUID userId, Instant from) {
        return jdbc.queryForObject("""
                SELECT count(*)                                              AS checks,
                       count(*) FILTER (WHERE r.status = 'DOWN')             AS failures,
                       avg(r.response_time_ms) FILTER (WHERE r.status = 'UP')::float8 AS avg_ms,
                       percentile_cont(0.95) WITHIN GROUP (ORDER BY r.response_time_ms)
                           FILTER (WHERE r.status = 'UP')                    AS p95_ms
                  FROM monitoring_results r
                  JOIN monitored_endpoints e ON e.id = r.endpoint_id
                 WHERE e.user_id = :id AND r.checked_at >= :from
                """, params(userId, from), (rs, i) -> toSummary(rs));
    }

    /** Per-endpoint uptime and latency since {@code from} for every endpoint the user owns. */
    public List<EndpointStats> perEndpoint(UUID userId, Instant from) {
        return jdbc.query("""
                SELECT e.id                                                      AS endpoint_id,
                       count(r.id)                                               AS checks,
                       count(r.id) FILTER (WHERE r.status = 'DOWN')              AS failures,
                       avg(r.response_time_ms) FILTER (WHERE r.status = 'UP')::float8    AS avg_ms
                  FROM monitored_endpoints e
                  LEFT JOIN monitoring_results r ON r.endpoint_id = e.id AND r.checked_at >= :from
                 WHERE e.user_id = :id
                 GROUP BY e.id
                """, params(userId, from), (rs, i) -> {
            long checks = rs.getLong("checks");
            long failures = rs.getLong("failures");
            return new EndpointStats(rs.getObject("endpoint_id", UUID.class), checks,
                    uptime(checks, failures), round(rs.getObject("avg_ms", Double.class)));
        });
    }

    public record EndpointStats(UUID endpointId, long checks, Double uptimePercent, Integer avgResponseMs) {
    }

    private static MetricsResponse.Summary toSummary(ResultSet rs) throws SQLException {
        long checks = rs.getLong("checks");
        long failures = rs.getLong("failures");
        return new MetricsResponse.Summary(checks, failures, uptime(checks, failures),
                round(rs.getObject("avg_ms", Double.class)), round(rs.getObject("p95_ms", Double.class)));
    }

    static Double uptime(long checks, long failures) {
        if (checks == 0) {
            return null;
        }
        return Math.round((checks - failures) * 10000.0 / checks) / 100.0;
    }

    private static Integer round(Double d) {
        return d == null ? null : (int) Math.round(d);
    }

    private static MapSqlParameterSource params(UUID id, Instant from) {
        return new MapSqlParameterSource().addValue("id", id).addValue("from", Timestamp.from(from));
    }
}
