package dev.jidnesh.arp.monitoring;

import org.springframework.stereotype.Component;

import javax.net.ssl.SSLException;
import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;

/** Runs one HTTP check. Never throws: every failure becomes a DOWN outcome. */
@Component
public class HttpCheckExecutor {

    private static final String USER_AGENT = "ARP-Monitor/0.1 (+https://github.com/jidnesh/api-reliability-platform)";

    private final HttpClient client;
    private final TargetGuard guard;

    public HttpCheckExecutor(HttpClient monitoringHttpClient, TargetGuard guard) {
        this.client = monitoringHttpClient;
        this.guard = guard;
    }

    public CheckOutcome check(DueEndpoint target) {
        URI uri;
        try {
            uri = URI.create(target.url());
            guard.checkBeforeRequest(uri);
        } catch (InvalidTargetException e) {
            return CheckOutcome.down(null, null, "Blocked: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return CheckOutcome.down(null, null, "Invalid URL");
        }

        HttpRequest request = HttpRequest.newBuilder(uri)
                .method(target.method().name(), HttpRequest.BodyPublishers.noBody())
                .timeout(Duration.ofMillis(target.timeoutMs()))
                .header("User-Agent", USER_AGENT)
                .build();

        long start = System.nanoTime();
        try {
            // Latency is time to response headers; the body is closed unread.
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            int elapsed = elapsedMs(start);
            try (InputStream ignored = response.body()) {
                return HealthRule.evaluate(target.expectedStatus(), response.statusCode(), elapsed);
            }
        } catch (HttpConnectTimeoutException e) {
            return CheckOutcome.down(elapsedMs(start), null, "Connection timed out");
        } catch (HttpTimeoutException e) {
            return CheckOutcome.down(elapsedMs(start), null, "Timed out after " + target.timeoutMs() + " ms");
        } catch (ConnectException e) {
            return CheckOutcome.down(elapsedMs(start), null, "Connection failed");
        } catch (SSLException e) {
            return CheckOutcome.down(elapsedMs(start), null, "TLS error: " + truncate(e.getMessage()));
        } catch (IOException e) {
            return CheckOutcome.down(elapsedMs(start), null, "I/O error: " + truncate(e.toString()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return CheckOutcome.down(null, null, "Check interrupted");
        }
    }

    private static int elapsedMs(long startNanos) {
        return (int) Duration.ofNanos(System.nanoTime() - startNanos).toMillis();
    }

    private static String truncate(String s) {
        if (s == null) {
            return "unknown";
        }
        return s.length() > 200 ? s.substring(0, 200) : s;
    }
}
