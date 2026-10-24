package dev.jidnesh.arp.endpoint.dto;

import dev.jidnesh.arp.endpoint.CheckMethod;
import dev.jidnesh.arp.endpoint.EndpointStatus;

import java.time.Instant;
import java.util.UUID;

public record EndpointResponse(
        UUID id,
        String name,
        String url,
        CheckMethod httpMethod,
        int intervalSeconds,
        int timeoutMs,
        String expectedStatus,
        boolean followRedirects,
        boolean active,
        EndpointStatus status,
        Integer lastResponseTimeMs,
        Integer lastStatusCode,
        String lastError,
        Instant lastCheckedAt,
        Instant createdAt,
        Instant updatedAt
) {
}
