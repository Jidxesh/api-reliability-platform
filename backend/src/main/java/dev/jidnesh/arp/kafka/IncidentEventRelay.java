package dev.jidnesh.arp.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Forwards incident events to Kafka only after the transaction that opened or resolved the
 * incident commits, so consumers never see an incident the database rolled back.
 */
@Component
public class IncidentEventRelay {

    private static final Logger log = LoggerFactory.getLogger(IncidentEventRelay.class);

    private final KafkaTemplate<Object, Object> kafka;

    public IncidentEventRelay(KafkaTemplate<Object, Object> kafka) {
        this.kafka = kafka;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void relay(IncidentEvent event) {
        kafka.send(KafkaTopics.INCIDENT_EVENTS, event.endpointId().toString(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Publishing incident event {} {} failed: {}",
                                event.type(), event.incidentId(), ex.toString());
                    }
                });
    }
}
