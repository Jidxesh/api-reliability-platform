package dev.jidnesh.arp.dashboard;

import dev.jidnesh.arp.config.ConditionalOnRole;
import dev.jidnesh.arp.security.AuthenticatedUser;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ConditionalOnRole(ConditionalOnRole.API)
public class DashboardController {

    private final DashboardService dashboard;

    public DashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping("/api/dashboard/summary")
    public DashboardSummary summary(@AuthenticationPrincipal AuthenticatedUser user) {
        return dashboard.summary(user.id());
    }
}
