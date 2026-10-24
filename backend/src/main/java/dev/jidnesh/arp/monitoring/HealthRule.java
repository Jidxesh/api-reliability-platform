package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.endpoint.EndpointStatus;

/**
 * An endpoint is UP only when it answers within its timeout with a status matching its expected
 * spec. Any other status (including 5xx), timeouts, TLS and connection failures are DOWN.
 */
public final class HealthRule {

    private HealthRule() {
    }

    public static CheckOutcome evaluate(StatusMatcher expected, int actualStatus, int responseTimeMs) {
        if (expected.matches(actualStatus)) {
            return new CheckOutcome(EndpointStatus.UP, responseTimeMs, actualStatus, null);
        }
        return CheckOutcome.down(responseTimeMs, actualStatus,
                "Expected HTTP " + expected.spec() + " but got " + actualStatus);
    }
}
