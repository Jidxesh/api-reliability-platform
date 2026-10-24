package dev.jidnesh.arp.alert;

import dev.jidnesh.arp.kafka.IncidentEvent;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

/** One row per (incident, event type, channel); repeated attempts update it. */
@Entity
@Table(name = "alert_logs")
public class AlertLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "incident_id", nullable = false, updatable = false)
    private UUID incidentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 10, updatable = false)
    private IncidentEvent.Type eventType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10, updatable = false)
    private AlertChannel channel;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private AlertStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "sent_at")
    private Instant sentAt;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AlertLog() {
    }

    public AlertLog(UUID incidentId, IncidentEvent.Type eventType, AlertChannel channel, Instant now) {
        this.incidentId = incidentId;
        this.eventType = eventType;
        this.channel = channel;
        this.status = AlertStatus.FAILED;
        this.createdAt = now;
    }

    public void recordSuccess(Instant at) {
        attempts++;
        status = AlertStatus.SENT;
        sentAt = at;
        errorMessage = null;
    }

    public void recordFailure(String error) {
        attempts++;
        status = AlertStatus.FAILED;
        errorMessage = error == null || error.length() <= 500 ? error : error.substring(0, 500);
    }

    public AlertStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public AlertChannel getChannel() {
        return channel;
    }
}
