package dev.jidnesh.arp.incident;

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

/** Created through JPA; state transitions go through {@link IncidentRepository#resolve} only. */
@Entity
@Table(name = "incidents")
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "endpoint_id", nullable = false, updatable = false)
    private UUID endpointId;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private IncidentStatus status;

    @Column(name = "failure_reason", length = 500)
    private String failureReason;

    @Enumerated(EnumType.STRING)
    @Column(length = 10)
    private IncidentResolution resolution;

    protected Incident() {
    }

    public static Incident open(UUID endpointId, Instant startedAt, String failureReason) {
        Incident i = new Incident();
        i.endpointId = endpointId;
        i.startedAt = startedAt;
        i.status = IncidentStatus.OPEN;
        i.failureReason = failureReason == null || failureReason.length() <= 500
                ? failureReason : failureReason.substring(0, 500);
        return i;
    }

    public UUID getId() {
        return id;
    }

    public UUID getEndpointId() {
        return endpointId;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public IncidentStatus getStatus() {
        return status;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public IncidentResolution getResolution() {
        return resolution;
    }
}
