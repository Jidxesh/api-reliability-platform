package dev.jidnesh.arp.retention;

import dev.jidnesh.arp.config.ArpProperties;
import dev.jidnesh.arp.config.ConditionalOnRole;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.scheduling.config.FixedDelayTask;
import org.springframework.scheduling.config.ScheduledTaskRegistrar;
import org.springframework.stereotype.Component;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Purges raw check results past the retention window in small batches, so no single statement
 * holds locks or bloats WAL for long. {@code SKIP LOCKED} lets several processors run it at
 * once without contending.
 */
@Component
@ConditionalOnRole(ConditionalOnRole.PROCESSOR)
public class ResultRetentionJob implements SchedulingConfigurer {

    private static final Logger log = LoggerFactory.getLogger(ResultRetentionJob.class);
    static final int BATCH = 5_000;
    private static final Duration INITIAL_DELAY = Duration.ofMinutes(1);

    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;
    private final Duration retention;
    private final Duration interval;

    public ResultRetentionJob(NamedParameterJdbcTemplate jdbc, Clock clock, ArpProperties props) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.retention = Duration.ofDays(props.retention().resultsDays());
        this.interval = props.retention().interval();
    }

    @Override
    public void configureTasks(ScheduledTaskRegistrar registrar) {
        registrar.addFixedDelayTask(new FixedDelayTask(this::runSafely, interval, INITIAL_DELAY));
    }

    void runSafely() {
        try {
            int purged = purge();
            if (purged > 0) {
                log.info("Purged {} check results older than {} days", purged, retention.toDays());
            }
        } catch (Exception e) {
            log.warn("Result retention run failed: {}", e.toString());
        }
    }

    /** @return number of rows deleted */
    public int purge() {
        Instant cutoff = clock.instant().minus(retention);
        var params = new MapSqlParameterSource()
                .addValue("cutoff", Timestamp.from(cutoff))
                .addValue("batch", BATCH);
        int total = 0;
        int deleted;
        do {
            deleted = jdbc.update("""
                    DELETE FROM monitoring_results
                     WHERE id IN (SELECT id FROM monitoring_results
                                   WHERE checked_at < :cutoff
                                   LIMIT :batch
                                   FOR UPDATE SKIP LOCKED)
                    """, params);
            total += deleted;
        } while (deleted == BATCH);
        return total;
    }
}
