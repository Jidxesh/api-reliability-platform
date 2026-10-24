package dev.jidnesh.arp.dashboard;

import java.util.UUID;
import java.util.List;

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
        List<EndpointStat> endpoints
) {

    public record EndpointStat(UUID endpointId, Double uptimePercent24h, Integer avgResponseMs24h, long checks24h) {
    }
}
