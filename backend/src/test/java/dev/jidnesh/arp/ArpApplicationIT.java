package dev.jidnesh.arp;

import dev.jidnesh.arp.support.IntegrationTest;
import org.junit.jupiter.api.Test;

/**
 * Proves the full stack wires up: Flyway migrates against a real Postgres,
 * Redis and Kafka connections are established, and the context starts.
 */
class ArpApplicationIT extends IntegrationTest {

    @Test
    void contextLoads() {
    }
}
