package dev.jidnesh.arp.kafka;

import java.time.Instant;
import java.util.UUID;

public record IncidentEvent(
        UUID incidentId,
        UUID endpointId,
        Type type,
        Instant occurredAt,
        String reason
) {

    public enum Type {
        OPENED,
        RESOLVED
    }
}
