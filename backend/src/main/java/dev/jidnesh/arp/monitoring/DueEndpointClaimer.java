package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.endpoint.CheckMethod;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Claims due endpoints by pushing {@code next_check_at} forward one interval in the same statement
 * that selects them. {@code SKIP LOCKED} lets any number of workers poll concurrently without
 * double-checking an endpoint.
 */
@Repository
public class DueEndpointClaimer {

    private static final String CLAIM = """
            UPDATE monitored_endpoints e
               SET next_check_at = now() + make_interval(secs => e.interval_seconds)
             WHERE e.id IN (
                   SELECT id FROM monitored_endpoints
                    WHERE active AND next_check_at <= now()
                    ORDER BY next_check_at
                    LIMIT :limit
                    FOR UPDATE SKIP LOCKED)
            RETURNING e.id, e.url, e.http_method, e.timeout_ms, e.expected_status, e.follow_redirects, e.interval_seconds
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public DueEndpointClaimer(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public List<DueEndpoint> claim(int limit) {
        return jdbc.query(CLAIM, new MapSqlParameterSource("limit", limit), (rs, i) -> new DueEndpoint(
                rs.getObject("id", UUID.class),
                rs.getString("url"),
                CheckMethod.valueOf(rs.getString("http_method")),
                rs.getInt("timeout_ms"),
                StatusMatcher.parse(rs.getString("expected_status")),
                rs.getBoolean("follow_redirects"),
                rs.getInt("interval_seconds")));
    }
}
