package dev.jidnesh.arp.alert;

import dev.jidnesh.arp.kafka.IncidentEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AlertServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-24T12:00:00Z");

    @Mock
    AlertLogRepository logs;
    @Mock
    NamedParameterJdbcTemplate jdbc;

    AlertNotifier log = mock(AlertNotifier.class);
    AlertNotifier email = mock(AlertNotifier.class);
    AlertService service;

    private final IncidentEvent event = new IncidentEvent(UUID.randomUUID(), UUID.randomUUID(),
            IncidentEvent.Type.OPENED, NOW, "Timed out");

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        when(log.channel()).thenReturn(AlertChannel.LOG);
        when(email.channel()).thenReturn(AlertChannel.EMAIL);
        when(log.appliesTo(any())).thenReturn(true);
        when(email.appliesTo(any())).thenReturn(true);
        service = new AlertService(List.of(log, email), logs, jdbc, Clock.fixed(NOW, ZoneOffset.UTC));
        AlertMessage msg = new AlertMessage(event.incidentId(), event.type(), "Ada", "ada@example.com", "Payments",
                "https://pay.example.com", NOW, "Timed out", null);
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenReturn(List.of(msg));
        when(logs.findByIncidentIdAndEventTypeAndChannel(any(), any(), any())).thenReturn(Optional.empty());
    }

    @Test
    void sendsOnEveryChannelAndRecordsSuccess() throws Exception {
        service.handle(event);

        verify(log).send(any());
        verify(email).send(any());
        verify(logs, org.mockito.Mockito.times(2)).save(org.mockito.ArgumentMatchers.argThat(
                l -> l.getStatus() == AlertStatus.SENT && l.getAttempts() == 1));
    }

    @Test
    void skipsUnconfiguredChannelsWithoutLogging() throws Exception {
        when(email.appliesTo(any())).thenReturn(false);

        service.handle(event);

        verify(email, never()).send(any());
        verify(logs, never()).findByIncidentIdAndEventTypeAndChannel(any(), any(), org.mockito.ArgumentMatchers.eq(AlertChannel.EMAIL));
    }

    @Test
    void skipsChannelsAlreadySent() throws Exception {
        AlertLog sent = new AlertLog(event.incidentId(), event.type(), AlertChannel.EMAIL, NOW);
        sent.recordSuccess(NOW);
        when(logs.findByIncidentIdAndEventTypeAndChannel(event.incidentId(), event.type(), AlertChannel.EMAIL))
                .thenReturn(Optional.of(sent));

        service.handle(event);

        verify(log).send(any());
        verify(email, never()).send(any());
    }

    @Test
    void recordsFailureAndRethrowsSoKafkaRetries() throws Exception {
        doThrow(new RuntimeException("smtp down")).when(email).send(any());

        assertThatThrownBy(() -> service.handle(event)).isInstanceOf(AlertDeliveryException.class);

        verify(log).send(any());
        verify(logs).save(org.mockito.ArgumentMatchers.argThat(
                l -> l.getChannel() == AlertChannel.EMAIL && l.getStatus() == AlertStatus.FAILED));
    }

    @Test
    @SuppressWarnings("unchecked")
    void ignoresDeletedIncident() throws Exception {
        when(jdbc.query(anyString(), any(SqlParameterSource.class), any(RowMapper.class))).thenReturn(List.of());

        service.handle(event);

        verify(log, never()).send(any());
        verify(logs, never()).save(any());
    }

    @Test
    void messageMentionsEndpointAndReason() {
        var m = new AlertMessage(UUID.randomUUID(), IncidentEvent.Type.OPENED, "Ada", "a@x", "Payments",
                "https://pay", NOW, "Timed out", null);
        assertThat(m.subject()).isEqualTo("[ARP] DOWN: Payments");
        assertThat(m.body()).contains("https://pay").contains("Timed out");
    }
}
