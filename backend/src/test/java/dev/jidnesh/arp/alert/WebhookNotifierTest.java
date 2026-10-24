package dev.jidnesh.arp.alert;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.sun.net.httpserver.HttpServer;
import dev.jidnesh.arp.kafka.IncidentEvent;
import dev.jidnesh.arp.monitoring.InvalidTargetException;
import dev.jidnesh.arp.monitoring.TargetGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebhookNotifierTest {

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private HttpServer server;
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicInteger status = new AtomicInteger(204);

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", ex -> {
            body.set(new String(ex.getRequestBody().readAllBytes()));
            ex.sendResponseHeaders(status.get(), -1);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private WebhookNotifier notifier(boolean allowPrivate) {
        return new WebhookNotifier(HttpClient.newHttpClient(),
                new TargetGuard(allowPrivate, InetAddress::getAllByName), mapper);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
    }

    private AlertMessage message(String webhook) {
        return new AlertMessage(UUID.randomUUID(), IncidentEvent.Type.OPENED, "Ada", "a@x", "Payments",
                "https://pay.example.com", Instant.parse("2026-10-24T12:00:00Z"), "Expected HTTP 200 but got 503",
                webhook);
    }

    @Test
    void genericWebhookReceivesStructuredJson() throws Exception {
        notifier(true).send(message(url()));

        JsonNode json = mapper.readTree(body.get());
        assertThat(json.get("event").asText()).isEqualTo("OPENED");
        assertThat(json.get("endpoint").asText()).isEqualTo("Payments");
        assertThat(json.get("text").asText()).contains("DOWN: Payments").contains("503");
    }

    @Test
    void non2xxResponseFailsTheAttempt() {
        status.set(500);
        assertThatThrownBy(() -> notifier(true).send(message(url()))).hasMessageContaining("HTTP 500");
    }

    @Test
    void privateWebhookIsBlocked() {
        assertThatThrownBy(() -> notifier(false).send(message(url()))).isInstanceOf(InvalidTargetException.class);
        assertThat(body.get()).isNull();
    }

    @Test
    void appliesOnlyWhenConfigured() {
        assertThat(notifier(true).appliesTo(message(null))).isFalse();
        assertThat(notifier(true).appliesTo(message(" "))).isFalse();
        assertThat(notifier(true).appliesTo(message(url()))).isTrue();
    }

    @Test
    void detectsSlackAndDiscord() {
        assertThat(WebhookNotifier.flavor(URI.create("https://hooks.slack.com/services/T/B/X")))
                .isEqualTo(WebhookNotifier.Flavor.SLACK);
        assertThat(WebhookNotifier.flavor(URI.create("https://discord.com/api/webhooks/1/abc")))
                .isEqualTo(WebhookNotifier.Flavor.DISCORD);
        assertThat(WebhookNotifier.flavor(URI.create("https://discord.com/channels/1")))
                .isEqualTo(WebhookNotifier.Flavor.GENERIC);
        assertThat(WebhookNotifier.flavor(URI.create("https://example.com/hook")))
                .isEqualTo(WebhookNotifier.Flavor.GENERIC);
    }
}
