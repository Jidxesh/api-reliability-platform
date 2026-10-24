package dev.jidnesh.arp.monitoring;

import com.sun.net.httpserver.HttpServer;
import dev.jidnesh.arp.endpoint.CheckMethod;
import dev.jidnesh.arp.endpoint.EndpointStatus;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;

class HttpCheckExecutorTest {

    private static HttpServer server;
    private static String base;

    private final HttpCheckExecutor executor = new HttpCheckExecutor(
            HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build(),
            new TargetGuard(true, h -> new java.net.InetAddress[0]));

    @BeforeAll
    static void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/ok", ex -> {
            ex.sendResponseHeaders(200, -1);
            ex.close();
        });
        server.createContext("/error", ex -> {
            ex.sendResponseHeaders(500, -1);
            ex.close();
        });
        server.createContext("/redirect", ex -> {
            ex.getResponseHeaders().add("Location", "http://169.254.169.254/");
            ex.sendResponseHeaders(302, -1);
            ex.close();
        });
        server.createContext("/slow", ex -> {
            try {
                Thread.sleep(2_000);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
            ex.sendResponseHeaders(200, -1);
            ex.close();
        });
        server.start();
        base = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterAll
    static void stop() {
        server.stop(0);
    }

    private static DueEndpoint target(String path, int expected, int timeoutMs) {
        return new DueEndpoint(UUID.randomUUID(), base + path, CheckMethod.GET, timeoutMs, expected, 60);
    }

    @Test
    void upWhenExpectedStatus() {
        CheckOutcome o = executor.check(target("/ok", 200, 1000));
        assertThat(o.status()).isEqualTo(EndpointStatus.UP);
        assertThat(o.statusCode()).isEqualTo(200);
        assertThat(o.responseTimeMs()).isNotNull().isGreaterThanOrEqualTo(0);
    }

    @Test
    void downOnServerError() {
        CheckOutcome o = executor.check(target("/error", 200, 1000));
        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.statusCode()).isEqualTo(500);
        assertThat(o.error()).contains("500");
    }

    @Test
    void expectedNon2xxCountsAsUp() {
        assertThat(executor.check(target("/error", 500, 1000)).status()).isEqualTo(EndpointStatus.UP);
    }

    @Test
    void doesNotFollowRedirects() {
        CheckOutcome o = executor.check(target("/redirect", 200, 1000));
        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.statusCode()).isEqualTo(302);
    }

    @Test
    void downOnTimeout() {
        CheckOutcome o = executor.check(target("/slow", 200, 200));
        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.error()).contains("Timed out");
    }

    @Test
    void downOnConnectionRefused() {
        var dead = new DueEndpoint(UUID.randomUUID(), "http://127.0.0.1:1/", CheckMethod.GET, 1000, 200, 60);
        CheckOutcome o = executor.check(dead);
        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.statusCode()).isNull();
    }

    @Test
    void downWhenGuardBlocks() {
        var strict = new HttpCheckExecutor(HttpClient.newHttpClient(), new TargetGuard(false,
                h -> new java.net.InetAddress[]{java.net.InetAddress.getByName("127.0.0.1")}));
        CheckOutcome o = strict.check(target("/ok", 200, 1000));
        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.error()).startsWith("Blocked");
    }
}
