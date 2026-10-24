package dev.jidnesh.arp.dashboard;

import dev.jidnesh.arp.endpoint.dto.EndpointResponse;

import java.util.List;

/** Everything the dashboard renders, in one response. */
public record DashboardSummary(
        int totalEndpoints,
        int activeEndpoints,
        int up,
        int down,
        int unknown,
        long openIncidents,
        long checks24h,
        Double uptimePercent24h,
        Integer avgResponseMs24h,
        Integer p95ResponseMs24h,
        List<Row> endpoints
) {

    public record Row(EndpointResponse endpoint, Double uptimePercent24h, Integer avgResponseMs24h, long checks24h) {
    }
}
