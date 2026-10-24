package dev.jidnesh.arp.alert;

import dev.jidnesh.arp.kafka.IncidentEvent;

import java.time.Instant;
import java.util.UUID;

public record AlertMessage(
        UUID incidentId,
        IncidentEvent.Type type,
        String recipientName,
        String recipientEmail,
        String endpointName,
        String endpointUrl,
        Instant occurredAt,
        String reason,
        String webhookUrl
) {

    public String subject() {
        return switch (type) {
            case OPENED -> "[ARP] DOWN: " + endpointName;
            case RESOLVED -> "[ARP] RECOVERED: " + endpointName;
        };
    }

    public String body() {
        StringBuilder sb = new StringBuilder()
                .append("Hi ").append(recipientName).append(",\n\n")
                .append(type == IncidentEvent.Type.OPENED ? "An incident was opened for " : "The incident was resolved for ")
                .append(endpointName).append(" (").append(endpointUrl).append(").\n\n")
                .append("Time: ").append(occurredAt).append('\n');
        if (reason != null) {
            sb.append("Detail: ").append(reason).append('\n');
        }
        return sb.append("Incident: ").append(incidentId).append('\n').toString();
    }
}
