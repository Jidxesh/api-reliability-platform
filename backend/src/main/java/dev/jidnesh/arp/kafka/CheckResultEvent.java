package dev.jidnesh.arp.kafka;

import dev.jidnesh.arp.endpoint.EndpointStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * One completed check. {@code eventId} is assigned by the worker and is the idempotency key for
 * persistence, so redelivered events are ignored.
 */
public record CheckResultEvent(
        UUID eventId,
        UUID endpointId,
        Instant checkedAt,
        EndpointStatus status,
        Integer responseTimeMs,
        Integer statusCode,
        String error
) {
}
