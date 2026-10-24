package dev.jidnesh.arp.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.jidnesh.arp.kafka.IncidentEvent;
import dev.jidnesh.arp.monitoring.TargetGuard;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Posts incident alerts to the user's webhook. Slack and Discord URLs get their native payload
 * ({@code text} / {@code content}); anything else receives a generic JSON document.
 * <p>
 * The URL is user-supplied, so it goes through the same SSRF guard as monitored endpoints, and
 * redirects are not followed.
 */
@Component
public class WebhookNotifier implements AlertNotifier {

    enum Flavor { SLACK, DISCORD, GENERIC }

    private static final Duration TIMEOUT = Duration.ofSeconds(5);

    private final HttpClient client;
    private final TargetGuard guard;
    private final ObjectMapper mapper;

    public WebhookNotifier(HttpClient monitoringHttpClient, TargetGuard guard, ObjectMapper mapper) {
        this.client = monitoringHttpClient;
        this.guard = guard;
        this.mapper = mapper;
    }

    @Override
    public AlertChannel channel() {
        return AlertChannel.WEBHOOK;
    }

    @Override
    public boolean appliesTo(AlertMessage message) {
        return message.webhookUrl() != null && !message.webhookUrl().isBlank();
    }

    @Override
    public void send(AlertMessage m) throws IOException, InterruptedException {
        String emoji = m.type() == IncidentEvent.Type.OPENED ? "🔴" : "✅";
        StringBuilder text = new StringBuilder()
                .append(emoji).append(' ').append(m.subject()).append('\n')
                .append(m.endpointUrl());
        if (m.reason() != null) {
            text.append('\n').append(m.reason());
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("event", m.type().name());
        details.put("incidentId", m.incidentId().toString());
        details.put("endpoint", m.endpointName());
        details.put("url", m.endpointUrl());
        details.put("occurredAt", m.occurredAt().toString());
        details.put("reason", m.reason());
        post(m.webhookUrl(), text.toString(), details);
    }

    /** Sends a test notification so a user can verify their webhook from the settings page. */
    public void sendTest(String webhookUrl) throws IOException, InterruptedException {
        post(webhookUrl, "✅ Test alert from API Reliability Platform. Your webhook is working.",
                Map.of("event", "TEST"));
    }

    private void post(String url, String text, Map<String, Object> details) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        guard.checkBeforeRequest(uri);
        Map<String, Object> payload = switch (flavor(uri)) {
            case SLACK -> Map.of("text", text);
            case DISCORD -> Map.of("content", text);
            case GENERIC -> {
                Map<String, Object> p = new LinkedHashMap<>(details);
                p.put("text", text);
                yield p;
            }
        };
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(TIMEOUT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(payload)))
                .build();
        HttpResponse<Void> response = client.send(request, HttpResponse.BodyHandlers.discarding());
        if (response.statusCode() / 100 != 2) {
            throw new IOException("Webhook returned HTTP " + response.statusCode());
        }
    }

    static Flavor flavor(URI uri) {
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath() == null ? "" : uri.getPath();
        if (host.equals("hooks.slack.com")) {
            return Flavor.SLACK;
        }
        if ((host.equals("discord.com") || host.endsWith(".discord.com") || host.equals("discordapp.com"))
                && path.startsWith("/api/webhooks/")) {
            return Flavor.DISCORD;
        }
        return Flavor.GENERIC;
    }
}
