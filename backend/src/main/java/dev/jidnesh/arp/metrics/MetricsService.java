package dev.jidnesh.arp.metrics;

import dev.jidnesh.arp.endpoint.EndpointService;
import dev.jidnesh.arp.metrics.dto.MetricsResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class MetricsService {

    /** Roughly how many points a chart gets regardless of window length. */
    private static final int TARGET_POINTS = 120;
    private static final int RECENT_LIMIT = 50;

    private final MetricsQueries queries;
    private final EndpointService endpoints;
    private final Clock clock;

    public MetricsService(MetricsQueries queries, EndpointService endpoints, Clock clock) {
        this.queries = queries;
        this.endpoints = endpoints;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MetricsResponse forEndpoint(UUID userId, UUID endpointId, Duration window) {
        endpoints.requireOwned(userId, endpointId);
        Instant to = clock.instant();
        Instant from = to.minus(window);
        long bucket = Math.max(60, window.toSeconds() / TARGET_POINTS);
        return new MetricsResponse(endpointId, from, to, bucket,
                queries.summary(endpointId, from),
                queries.series(endpointId, from, bucket),
                queries.recent(endpointId, RECENT_LIMIT));
    }
}
