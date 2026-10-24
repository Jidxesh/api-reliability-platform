package dev.jidnesh.arp.metrics;

import dev.jidnesh.arp.config.ConditionalOnRole;
import dev.jidnesh.arp.metrics.dto.MetricsResponse;
import dev.jidnesh.arp.security.AuthenticatedUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

@RestController
@ConditionalOnRole(ConditionalOnRole.API)
public class MetricsController {

    private final MetricsService metrics;

    public MetricsController(MetricsService metrics) {
        this.metrics = metrics;
    }

    @GetMapping("/api/endpoints/{id}/metrics")
    public MetricsResponse metrics(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id,
                                   @RequestParam(defaultValue = "24") @Min(1) @Max(720) int hours) {
        return metrics.forEndpoint(user.id(), id, Duration.ofHours(hours));
    }
}
