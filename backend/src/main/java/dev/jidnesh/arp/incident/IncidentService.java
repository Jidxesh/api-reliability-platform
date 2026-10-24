package dev.jidnesh.arp.incident;

import dev.jidnesh.arp.common.PageResponse;
import dev.jidnesh.arp.config.ArpProperties;
import dev.jidnesh.arp.endpoint.EndpointStatus;
import dev.jidnesh.arp.exception.ConflictException;
import dev.jidnesh.arp.exception.NotFoundException;
import dev.jidnesh.arp.incident.dto.IncidentResponse;
import dev.jidnesh.arp.kafka.CheckResultEvent;
import dev.jidnesh.arp.kafka.IncidentEvent;
import dev.jidnesh.arp.metrics.ResultWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.UUID;

/**
 * Incident lifecycle. An incident opens after {@code failureThreshold} consecutive DOWN results
 * and auto-resolves on the next UP result. Results arrive in order per endpoint because Kafka
 * partitions by endpoint id.
 */
@Service
public class IncidentService {

    private static final Logger log = LoggerFactory.getLogger(IncidentService.class);

    private final IncidentRepository incidents;
    private final ResultWriter results;
    private final ApplicationEventPublisher events;
    private final Clock clock;
    private final int failureThreshold;

    public IncidentService(IncidentRepository incidents, ResultWriter results, ApplicationEventPublisher events,
                           Clock clock, ArpProperties props) {
        this.incidents = incidents;
        this.results = results;
        this.events = events;
        this.clock = clock;
        this.failureThreshold = props.incidents().failureThreshold();
    }

    /** Called inside the ingestion transaction, after the result row is written. */
    @Transactional
    public void evaluate(CheckResultEvent result) {
        var open = incidents.findByEndpointIdAndStatus(result.endpointId(), IncidentStatus.OPEN);
        if (result.status() == EndpointStatus.UP) {
            open.ifPresent(i -> {
                if (incidents.resolve(i.getId(), result.checkedAt(), IncidentResolution.AUTO) == 1) {
                    log.info("Incident {} auto-resolved for endpoint {}", i.getId(), i.getEndpointId());
                    events.publishEvent(new IncidentEvent(i.getId(), i.getEndpointId(), IncidentEvent.Type.RESOLVED,
                            result.checkedAt(), null));
                }
            });
            return;
        }
        if (open.isPresent() || !thresholdReached(result.endpointId())) {
            return;
        }
        Incident incident = incidents.save(Incident.open(result.endpointId(), result.checkedAt(), result.error()));
        log.info("Incident {} opened for endpoint {}: {}", incident.getId(), result.endpointId(), result.error());
        events.publishEvent(new IncidentEvent(incident.getId(), result.endpointId(), IncidentEvent.Type.OPENED,
                result.checkedAt(), result.error()));
    }

    private boolean thresholdReached(UUID endpointId) {
        List<String> recent = results.recentStatuses(endpointId, failureThreshold);
        return recent.size() >= failureThreshold && recent.stream().allMatch(EndpointStatus.DOWN.name()::equals);
    }

    @Transactional(readOnly = true)
    public PageResponse<IncidentResponse> list(UUID userId, IncidentStatus status, UUID endpointId, int page,
                                               int size) {
        return PageResponse.of(incidents.search(userId, status, endpointId, PageRequest.of(page, size)));
    }

    @Transactional
    public void resolveManually(UUID userId, UUID incidentId) {
        Incident incident = incidents.findOwned(incidentId, userId)
                .orElseThrow(() -> new NotFoundException("Incident not found"));
        var now = clock.instant();
        if (incidents.resolve(incident.getId(), now, IncidentResolution.MANUAL) == 0) {
            throw new ConflictException("Incident is already resolved");
        }
        events.publishEvent(new IncidentEvent(incident.getId(), incident.getEndpointId(), IncidentEvent.Type.RESOLVED,
                now, "Resolved manually"));
    }

    @Transactional(readOnly = true)
    public long countOpen(UUID userId) {
        return incidents.countOpen(userId);
    }
}
