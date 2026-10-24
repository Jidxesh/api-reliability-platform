package dev.jidnesh.arp.kafka;

public final class KafkaTopics {

    /** Every check outcome, keyed by endpoint id so one endpoint's results stay ordered. */
    public static final String CHECK_RESULTS = "arp.check-results";

    /** Incident opened/resolved, keyed by endpoint id. */
    public static final String INCIDENT_EVENTS = "arp.incident-events";

    /** Suffix {@code DeadLetterPublishingRecoverer} appends by default. */
    public static final String DLT_SUFFIX = ".DLT";

    private KafkaTopics() {
    }
}
