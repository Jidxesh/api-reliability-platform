package dev.jidnesh.arp.kafka;

import dev.jidnesh.arp.alert.AlertService;
import dev.jidnesh.arp.config.ConditionalOnRole;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnRole(ConditionalOnRole.PROCESSOR)
public class IncidentEventConsumer {

    private final AlertService alerts;

    public IncidentEventConsumer(AlertService alerts) {
        this.alerts = alerts;
    }

    @KafkaListener(topics = KafkaTopics.INCIDENT_EVENTS, groupId = "arp-alerts")
    public void onIncident(IncidentEvent event) {
        alerts.handle(event);
    }
}
