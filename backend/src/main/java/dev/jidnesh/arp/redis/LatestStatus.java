package dev.jidnesh.arp.redis;

import dev.jidnesh.arp.endpoint.EndpointStatus;

import java.time.Instant;

/** Most recent check outcome for one endpoint. Reconstructible from monitoring_results. */
public record LatestStatus(
        EndpointStatus status,
        Integer responseTimeMs,
        Integer statusCode,
        String error,
        Instant checkedAt
) {
}
