package dev.jidnesh.arp.alert;

/** A delivery channel. Implementations throw on failure so the attempt is recorded and retried. */
public interface AlertNotifier {

    AlertChannel channel();

    void send(AlertMessage message) throws Exception;
}
