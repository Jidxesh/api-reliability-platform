package dev.jidnesh.arp.metrics.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MetricsResponse(
        UUID endpointId,
        Instant from,
        Instant to,
        long bucketSeconds,
        Summary summary,
        List<Point> series,
        List<Result> recent
) {

    public record Summary(long checks, long failures, Double uptimePercent, Integer avgResponseMs,
                          Integer p95ResponseMs) {
    }

    public record Point(Instant bucket, int checks, int failures, Integer avgResponseMs, Integer maxResponseMs) {
    }

    public record Result(Instant checkedAt, String status, Integer responseTimeMs, Integer statusCode,
                         String error) {
    }
}
