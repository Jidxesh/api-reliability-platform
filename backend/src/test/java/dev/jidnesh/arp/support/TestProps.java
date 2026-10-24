package dev.jidnesh.arp.support;

import dev.jidnesh.arp.config.ArpProperties;

import java.time.Duration;
import java.util.List;

public final class TestProps {

    public static final String JWT_SECRET = "test-secret-test-secret-test-secret-0123";

    private TestProps() {
    }

    public static ArpProperties withFailureThreshold(int threshold) {
        return new ArpProperties("all",
                new ArpProperties.Jwt(JWT_SECRET, Duration.ofHours(1)),
                new ArpProperties.Monitoring(Duration.ofSeconds(1), 10, 10, true),
                new ArpProperties.Incidents(threshold),
                new ArpProperties.Alerts("alerts@test"),
                new ArpProperties.Retention(35, Duration.ofMinutes(15)),
                List.of("http://localhost:3000"));
    }

    public static ArpProperties defaults() {
        return withFailureThreshold(2);
    }
}
