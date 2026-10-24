package dev.jidnesh.arp.alert;

/** A delivery channel. Implementations throw on failure so the attempt is recorded and retried. */
public interface AlertNotifier {

    AlertChannel channel();

    /** Whether this channel is configured for the message's recipient. Unconfigured channels are skipped silently. */
    default boolean appliesTo(AlertMessage message) {
        return true;
    }

    void send(AlertMessage message) throws Exception;
}
