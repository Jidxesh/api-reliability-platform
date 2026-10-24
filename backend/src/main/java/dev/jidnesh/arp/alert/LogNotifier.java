package dev.jidnesh.arp.alert;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Always-on channel; useful locally and as an audit trail in logs. */
@Component
public class LogNotifier implements AlertNotifier {

    private static final Logger log = LoggerFactory.getLogger("arp.alerts");

    @Override
    public AlertChannel channel() {
        return AlertChannel.LOG;
    }

    @Override
    public void send(AlertMessage m) {
        log.warn("{} -> {} | {} | {}", m.subject(), m.recipientEmail(), m.endpointUrl(),
                m.reason() == null ? "-" : m.reason());
    }
}
