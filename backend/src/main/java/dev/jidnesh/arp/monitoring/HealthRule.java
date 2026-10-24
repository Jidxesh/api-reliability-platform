package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.endpoint.EndpointStatus;

/**
 * An endpoint is UP only when it answers within its timeout with exactly the expected status.
 * Any other status (including 5xx), timeouts, TLS and connection failures are DOWN.
 */
public final class HealthRule {

    private HealthRule() {
    }

    public static CheckOutcome evaluate(int expectedStatus, int actualStatus, int responseTimeMs) {
        if (actualStatus == expectedStatus) {
            return new CheckOutcome(EndpointStatus.UP, responseTimeMs, actualStatus, null);
        }
        return CheckOutcome.down(responseTimeMs, actualStatus,
                "Expected HTTP " + expectedStatus + " but got " + actualStatus);
    }
}
