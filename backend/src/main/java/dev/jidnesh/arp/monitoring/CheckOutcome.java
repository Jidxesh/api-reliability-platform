package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.endpoint.EndpointStatus;

public record CheckOutcome(EndpointStatus status, Integer responseTimeMs, Integer statusCode, String error) {

    public static CheckOutcome down(Integer responseTimeMs, Integer statusCode, String error) {
        return new CheckOutcome(EndpointStatus.DOWN, responseTimeMs, statusCode, error);
    }
}
