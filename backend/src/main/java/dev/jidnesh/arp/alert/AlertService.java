package dev.jidnesh.arp.alert;

import dev.jidnesh.arp.kafka.IncidentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * Delivers an incident event on every enabled channel, recording each attempt in alert_logs.
 * Channels already marked SENT are skipped, so Kafka redelivery or a retry after a partial
 * failure never sends a duplicate notification. If any channel fails, the exception propagates
 * and the Kafka error handler retries (then dead-letters) the event.
 */
@Service
public class AlertService {

    private static final Logger log = LoggerFactory.getLogger(AlertService.class);

    private final List<AlertNotifier> notifiers;
    private final AlertLogRepository alertLogs;
    private final NamedParameterJdbcTemplate jdbc;
    private final Clock clock;

    public AlertService(List<AlertNotifier> notifiers, AlertLogRepository alertLogs, NamedParameterJdbcTemplate jdbc,
                        Clock clock) {
        this.notifiers = notifiers;
        this.alertLogs = alertLogs;
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public void handle(IncidentEvent event) {
        Optional<AlertMessage> message = buildMessage(event);
        if (message.isEmpty()) {
            log.debug("Incident {} no longer exists; skipping alerts", event.incidentId());
            return;
        }
        RuntimeException failure = null;
        for (AlertNotifier notifier : notifiers) {
            if (!notifier.appliesTo(message.get())) {
                continue;
            }
            AlertLog entry = alertLogs
                    .findByIncidentIdAndEventTypeAndChannel(event.incidentId(), event.type(), notifier.channel())
                    .orElseGet(() -> new AlertLog(event.incidentId(), event.type(), notifier.channel(),
                            clock.instant()));
            if (entry.getStatus() == AlertStatus.SENT) {
                continue;
            }
            try {
                notifier.send(message.get());
                entry.recordSuccess(clock.instant());
            } catch (Exception e) {
                entry.recordFailure(e.toString());
                log.warn("Alert via {} for incident {} failed: {}", notifier.channel(), event.incidentId(),
                        e.toString());
                failure = new AlertDeliveryException("Alert delivery failed via " + notifier.channel(), e);
            }
            alertLogs.save(entry);
        }
        if (failure != null) {
            throw failure;
        }
    }

    private Optional<AlertMessage> buildMessage(IncidentEvent event) {
        return jdbc.query("""
                SELECT u.name AS user_name, u.email, u.webhook_url, e.name AS endpoint_name, e.url
                  FROM incidents i
                  JOIN monitored_endpoints e ON e.id = i.endpoint_id
                  JOIN users u ON u.id = e.user_id
                 WHERE i.id = :id
                """, new MapSqlParameterSource("id", event.incidentId()), (rs, n) -> new AlertMessage(
                event.incidentId(), event.type(), rs.getString("user_name"), rs.getString("email"),
                rs.getString("endpoint_name"), rs.getString("url"), event.occurredAt(), event.reason(),
                rs.getString("webhook_url")))
                .stream().findFirst();
    }
}
