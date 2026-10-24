package dev.jidnesh.arp.metrics;

import dev.jidnesh.arp.endpoint.EndpointRepository;
import dev.jidnesh.arp.incident.IncidentService;
import dev.jidnesh.arp.kafka.CheckResultEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists a check result and drives incident detection, in one transaction. Duplicate deliveries
 * are detected by the event id and dropped before any side effects.
 */
@Service
public class ResultIngestionService {

    private static final Logger log = LoggerFactory.getLogger(ResultIngestionService.class);

    private final ResultWriter writer;
    private final EndpointRepository endpoints;
    private final IncidentService incidents;

    public ResultIngestionService(ResultWriter writer, EndpointRepository endpoints, IncidentService incidents) {
        this.writer = writer;
        this.endpoints = endpoints;
        this.incidents = incidents;
    }

    @Transactional
    public void ingest(CheckResultEvent event) {
        if (!endpoints.existsById(event.endpointId())) {
            log.debug("Dropping result {} for deleted endpoint {}", event.eventId(), event.endpointId());
            return;
        }
        if (!writer.insertIfAbsent(event)) {
            log.debug("Duplicate result {} ignored", event.eventId());
            return;
        }
        endpoints.applyCheckResult(event.endpointId(), event.status().name(), event.checkedAt());
        incidents.evaluate(event);
    }
}
