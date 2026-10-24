package dev.jidnesh.arp.dashboard;

import dev.jidnesh.arp.endpoint.EndpointService;
import dev.jidnesh.arp.endpoint.dto.EndpointResponse;
import dev.jidnesh.arp.incident.IncidentService;
import dev.jidnesh.arp.metrics.MetricsQueries;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class DashboardService {

    private final EndpointService endpoints;
    private final IncidentService incidents;
    private final MetricsQueries metrics;
    private final Clock clock;

    public DashboardService(EndpointService endpoints, IncidentService incidents, MetricsQueries metrics,
                            Clock clock) {
        this.endpoints = endpoints;
        this.incidents = incidents;
        this.metrics = metrics;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public DashboardSummary summary(UUID userId) {
        // Status counts come from the endpoint list, which already prefers fresh Redis values.
        List<EndpointResponse> all = endpoints.list(userId);
        List<EndpointResponse> active = all.stream().filter(EndpointResponse::active).toList();
        int up = 0;
        int down = 0;
        int unknown = 0;
        for (EndpointResponse e : active) {
            switch (e.status()) {
                case UP -> up++;
                case DOWN -> down++;
                case UNKNOWN -> unknown++;
            }
        }
        Instant from = clock.instant().minus(Duration.ofHours(24));
        var totals = metrics.userSummary(userId, from);
        var perEndpoint = metrics.perEndpoint(userId, from).stream()
                .map(s -> new DashboardSummary.EndpointStat(s.endpointId(), s.uptimePercent(), s.avgResponseMs(),
                        s.checks()))
                .toList();
        return new DashboardSummary(all.size(), active.size(), up, down, unknown, incidents.countOpen(userId),
                totals.checks(), totals.uptimePercent(), totals.avgResponseMs(), totals.p95ResponseMs(), perEndpoint);
    }
}
