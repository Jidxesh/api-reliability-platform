package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.endpoint.CheckMethod;

import java.util.UUID;

/** The slice of an endpoint the worker needs to run one check. */
public record DueEndpoint(
        UUID id,
        String url,
        CheckMethod method,
        int timeoutMs,
        StatusMatcher expectedStatus,
        boolean followRedirects,
        int intervalSeconds
) {
}
