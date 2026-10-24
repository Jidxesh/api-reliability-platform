package dev.jidnesh.arp.incident;

import dev.jidnesh.arp.endpoint.EndpointStatus;
import dev.jidnesh.arp.exception.ConflictException;
import dev.jidnesh.arp.exception.NotFoundException;
import dev.jidnesh.arp.kafka.CheckResultEvent;
import dev.jidnesh.arp.kafka.IncidentEvent;
import dev.jidnesh.arp.metrics.ResultWriter;
import dev.jidnesh.arp.support.TestProps;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IncidentServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-24T12:00:00Z");
    private final UUID endpointId = UUID.randomUUID();

    @Mock
    IncidentRepository incidents;
    @Mock
    ResultWriter results;
    @Mock
    ApplicationEventPublisher events;

    IncidentService service;

    @BeforeEach
    void setUp() {
        service = new IncidentService(incidents, results, events, Clock.fixed(NOW, ZoneOffset.UTC),
                TestProps.withFailureThreshold(2));
    }

    private CheckResultEvent result(EndpointStatus status) {
        return new CheckResultEvent(UUID.randomUUID(), endpointId, NOW, status, 120,
                status == EndpointStatus.UP ? 200 : 503, status == EndpointStatus.UP ? null : "Expected 200 but got 503");
    }

    private Incident openIncident() {
        Incident i = Incident.open(endpointId, NOW.minusSeconds(120), "boom");
        ReflectionTestUtils.setField(i, "id", UUID.randomUUID());
        return i;
    }

    @Test
    void singleFailureBelowThresholdDoesNotOpen() {
        when(incidents.findByEndpointIdAndStatus(endpointId, IncidentStatus.OPEN)).thenReturn(Optional.empty());
        when(results.recentStatuses(endpointId, 2)).thenReturn(List.of("DOWN", "UP"));

        service.evaluate(result(EndpointStatus.DOWN));

        verify(incidents, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void consecutiveFailuresOpenIncidentAndPublish() {
        when(incidents.findByEndpointIdAndStatus(endpointId, IncidentStatus.OPEN)).thenReturn(Optional.empty());
        when(results.recentStatuses(endpointId, 2)).thenReturn(List.of("DOWN", "DOWN"));
        when(incidents.save(any())).thenAnswer(inv -> {
            Incident i = inv.getArgument(0);
            ReflectionTestUtils.setField(i, "id", UUID.randomUUID());
            return i;
        });

        service.evaluate(result(EndpointStatus.DOWN));

        ArgumentCaptor<Incident> saved = ArgumentCaptor.forClass(Incident.class);
        verify(incidents).save(saved.capture());
        assertThat(saved.getValue().getStatus()).isEqualTo(IncidentStatus.OPEN);
        assertThat(saved.getValue().getFailureReason()).contains("503");

        ArgumentCaptor<IncidentEvent> event = ArgumentCaptor.forClass(IncidentEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().type()).isEqualTo(IncidentEvent.Type.OPENED);
    }

    @Test
    void failureWithOpenIncidentDoesNothing() {
        when(incidents.findByEndpointIdAndStatus(endpointId, IncidentStatus.OPEN)).thenReturn(Optional.of(openIncident()));

        service.evaluate(result(EndpointStatus.DOWN));

        verify(incidents, never()).save(any());
        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void successResolvesOpenIncident() {
        Incident open = openIncident();
        when(incidents.findByEndpointIdAndStatus(endpointId, IncidentStatus.OPEN)).thenReturn(Optional.of(open));
        when(incidents.resolve(open.getId(), NOW, IncidentResolution.AUTO)).thenReturn(1);

        service.evaluate(result(EndpointStatus.UP));

        ArgumentCaptor<IncidentEvent> event = ArgumentCaptor.forClass(IncidentEvent.class);
        verify(events).publishEvent(event.capture());
        assertThat(event.getValue().type()).isEqualTo(IncidentEvent.Type.RESOLVED);
        assertThat(event.getValue().incidentId()).isEqualTo(open.getId());
    }

    @Test
    void lostResolveRaceDoesNotPublishTwice() {
        Incident open = openIncident();
        when(incidents.findByEndpointIdAndStatus(endpointId, IncidentStatus.OPEN)).thenReturn(Optional.of(open));
        when(incidents.resolve(open.getId(), NOW, IncidentResolution.AUTO)).thenReturn(0);

        service.evaluate(result(EndpointStatus.UP));

        verify(events, never()).publishEvent(any(Object.class));
    }

    @Test
    void manualResolveOfOtherUsersIncidentIs404() {
        UUID user = UUID.randomUUID();
        UUID incident = UUID.randomUUID();
        when(incidents.findOwned(incident, user)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resolveManually(user, incident)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void manualResolveOfResolvedIncidentIs409() {
        UUID user = UUID.randomUUID();
        Incident open = openIncident();
        when(incidents.findOwned(open.getId(), user)).thenReturn(Optional.of(open));
        when(incidents.resolve(eq(open.getId()), any(), eq(IncidentResolution.MANUAL))).thenReturn(0);

        assertThatThrownBy(() -> service.resolveManually(user, open.getId())).isInstanceOf(ConflictException.class);
        verify(events, never()).publishEvent(any(Object.class));
    }
}
