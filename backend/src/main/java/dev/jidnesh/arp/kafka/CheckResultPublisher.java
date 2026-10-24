package dev.jidnesh.arp.kafka;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class CheckResultPublisher {

    private static final Logger log = LoggerFactory.getLogger(CheckResultPublisher.class);

    private final KafkaTemplate<Object, Object> kafka;
    private final Counter failures;

    public CheckResultPublisher(KafkaTemplate<Object, Object> kafka, MeterRegistry meters) {
        this.kafka = kafka;
        this.failures = meters.counter("arp.kafka.publish.failures", "topic", KafkaTopics.CHECK_RESULTS);
    }

    public void publish(CheckResultEvent event) {
        kafka.send(KafkaTopics.CHECK_RESULTS, event.endpointId().toString(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        failures.increment();
                        log.warn("Publishing check result {} failed: {}", event.eventId(), ex.toString());
                    }
                });
    }
}
