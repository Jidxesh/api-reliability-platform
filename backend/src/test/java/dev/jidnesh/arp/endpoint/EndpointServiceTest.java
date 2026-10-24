package dev.jidnesh.arp.endpoint;

import dev.jidnesh.arp.redis.LatestStatus;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class EndpointServiceTest {

    private static final Instant T = Instant.parse("2026-10-24T12:00:00.123456Z");

    private static Endpoint endpointCheckedAt(Instant lastCheckedAt) {
        Endpoint e = new Endpoint(UUID.randomUUID(), T.minusSeconds(3600));
        e.setCurrentStatus(EndpointStatus.DOWN);
        ReflectionTestUtils.setField(e, "lastCheckedAt", lastCheckedAt);
        return e;
    }

    @Test
    void usesCacheWhenAsFreshAsDatabase() {
        var cached = new LatestStatus(EndpointStatus.UP, 116, 200, null, T);
        var res = EndpointService.toResponse(endpointCheckedAt(T), cached);
        assertThat(res.status()).isEqualTo(EndpointStatus.UP);
        assertThat(res.lastResponseTimeMs()).isEqualTo(116);
    }

    @Test
    void fallsBackToDatabaseWhenCacheIsStale() {
        var cached = new LatestStatus(EndpointStatus.UP, 116, 200, null, T.minusSeconds(30));
        var res = EndpointService.toResponse(endpointCheckedAt(T), cached);
        assertThat(res.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(res.lastResponseTimeMs()).isNull();
        assertThat(res.lastCheckedAt()).isEqualTo(T);
    }
}
