package dev.jidnesh.arp.metrics;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MetricsQueriesTest {

    @Test
    void uptimeIsRoundedToTwoDecimalsAndNullWithoutData() {
        assertThat(MetricsQueries.uptime(0, 0)).isNull();
        assertThat(MetricsQueries.uptime(200, 1)).isEqualTo(99.5);
        assertThat(MetricsQueries.uptime(3, 1)).isEqualTo(66.67);
        assertThat(MetricsQueries.uptime(10, 0)).isEqualTo(100.0);
    }
}
