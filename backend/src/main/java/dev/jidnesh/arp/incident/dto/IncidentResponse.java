package dev.jidnesh.arp.incident.dto;

import dev.jidnesh.arp.incident.IncidentResolution;
import dev.jidnesh.arp.incident.IncidentStatus;

import java.time.Instant;
import java.util.UUID;

public record IncidentResponse(
        UUID id,
        UUID endpointId,
        String endpointName,
        String endpointUrl,
        IncidentStatus status,
        Instant startedAt,
        Instant resolvedAt,
        String failureReason,
        IncidentResolution resolution
) {
}
