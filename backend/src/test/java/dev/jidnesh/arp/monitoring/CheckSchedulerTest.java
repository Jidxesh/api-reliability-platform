package dev.jidnesh.arp.monitoring;

import dev.jidnesh.arp.endpoint.CheckMethod;
import dev.jidnesh.arp.endpoint.EndpointStatus;
import dev.jidnesh.arp.kafka.CheckResultEvent;
import dev.jidnesh.arp.kafka.CheckResultPublisher;
import dev.jidnesh.arp.redis.LatestStatus;
import dev.jidnesh.arp.redis.StatusCache;
import dev.jidnesh.arp.support.TestProps;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CheckSchedulerTest {

    @Test
    void checkTimestampIsTruncatedToMicrosecondsForCacheAndEvent() {
        // Linux clocks have nanosecond precision; Postgres keeps microseconds.
        Instant nanos = Instant.parse("2026-10-24T12:00:00.123456789Z");
        DueEndpoint target = new DueEndpoint(UUID.randomUUID(), "https://example.com/", CheckMethod.GET, 1000,
                StatusMatcher.parse("200"), false, 60);
        HttpCheckExecutor executor = mock(HttpCheckExecutor.class);
        when(executor.check(target)).thenReturn(new CheckOutcome(EndpointStatus.UP, 42, 200, null));
        StatusCache cache = mock(StatusCache.class);
        CheckResultPublisher publisher = mock(CheckResultPublisher.class);

        var scheduler = new CheckScheduler(mock(DueEndpointClaimer.class), executor, cache, publisher,
                Clock.fixed(nanos, ZoneOffset.UTC), TestProps.defaults(), new SimpleMeterRegistry());
        scheduler.run(target);

        Instant expected = Instant.parse("2026-10-24T12:00:00.123456Z");
        ArgumentCaptor<CheckResultEvent> event = ArgumentCaptor.forClass(CheckResultEvent.class);
        verify(publisher).publish(event.capture());
        assertThat(event.getValue().checkedAt()).isEqualTo(expected);

        ArgumentCaptor<LatestStatus> cached = ArgumentCaptor.forClass(LatestStatus.class);
        verify(cache).put(eq(target.id()), cached.capture(), anyInt());
        assertThat(cached.getValue().checkedAt()).isEqualTo(expected);
    }
}
