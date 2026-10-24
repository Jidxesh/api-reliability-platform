package dev.jidnesh.arp.incident;

import dev.jidnesh.arp.common.PageResponse;
import dev.jidnesh.arp.config.ConditionalOnRole;
import dev.jidnesh.arp.incident.dto.IncidentResponse;
import dev.jidnesh.arp.security.AuthenticatedUser;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/incidents")
@ConditionalOnRole(ConditionalOnRole.API)
public class IncidentController {

    private final IncidentService incidents;

    public IncidentController(IncidentService incidents) {
        this.incidents = incidents;
    }

    @GetMapping
    public PageResponse<IncidentResponse> list(@AuthenticationPrincipal AuthenticatedUser user,
                                               @RequestParam(required = false) IncidentStatus status,
                                               @RequestParam(required = false) UUID endpointId,
                                               @RequestParam(defaultValue = "0") @Min(0) int page,
                                               @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return incidents.list(user.id(), status, endpointId, page, size);
    }

    @PostMapping("/{id}/resolve")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resolve(@AuthenticationPrincipal AuthenticatedUser user, @PathVariable UUID id) {
        incidents.resolveManually(user.id(), id);
    }
}
