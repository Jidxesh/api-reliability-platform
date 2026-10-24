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
        server.createContext("/hop", ex -> {
            ex.getResponseHeaders().add("Location", "/ok");
            ex.sendResponseHeaders(301, -1);
            ex.close();
        });
        server.createContext("/loop", ex -> {
            ex.getResponseHeaders().add("Location", "/loop");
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
        return target(path, String.valueOf(expected), timeoutMs, false);
    }

    private static DueEndpoint target(String path, String expected, int timeoutMs, boolean followRedirects) {
        return new DueEndpoint(UUID.randomUUID(), base + path, CheckMethod.GET, timeoutMs,
                StatusMatcher.parse(expected), followRedirects, 60);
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
    void followsRelativeRedirectWhenEnabled() {
        CheckOutcome o = executor.check(target("/hop", "200", 1000, true));
        assertThat(o.status()).isEqualTo(EndpointStatus.UP);
        assertThat(o.statusCode()).isEqualTo(200);
    }

    @Test
    void stopsAfterTooManyRedirects() {
        CheckOutcome o = executor.check(target("/loop", "200", 2000, true));
        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.error()).contains("Too many redirects");
    }

    @Test
    void redirectToPrivateAddressIsBlockedEvenWhenFollowing() {
        // Start URL is "public" (resolver says so), the Location points at cloud metadata.
        var guard = new TargetGuard(false, h -> new java.net.InetAddress[]{
                java.net.InetAddress.getByName(h.equals("public.test") ? "93.184.216.34" : h)});
        HttpClient fake = new FakeRedirectClient("http://169.254.169.254/latest/meta-data");
        var strict = new HttpCheckExecutor(fake, guard);
        var t = new DueEndpoint(UUID.randomUUID(), "http://public.test/", CheckMethod.GET, 1000,
                StatusMatcher.parse("200"), true, 60);

        CheckOutcome o = strict.check(t);

        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.error()).startsWith("Blocked redirect");
        assertThat(((FakeRedirectClient) fake).calls).isEqualTo(1);
    }

    @Test
    void statusRangeAcceptsAnyMatchingCode() {
        assertThat(executor.check(target("/error", "2xx,500", 1000, false)).status()).isEqualTo(EndpointStatus.UP);
        assertThat(executor.check(target("/error", "200-499", 1000, false)).status()).isEqualTo(EndpointStatus.DOWN);
    }

    @Test
    void methodRewriteFollowsBrowserSemantics() {
        assertThat(HttpCheckExecutor.methodAfterRedirect(303, "POST")).isEqualTo("GET");
        assertThat(HttpCheckExecutor.methodAfterRedirect(302, "POST")).isEqualTo("GET");
        assertThat(HttpCheckExecutor.methodAfterRedirect(307, "POST")).isEqualTo("POST");
        assertThat(HttpCheckExecutor.methodAfterRedirect(303, "HEAD")).isEqualTo("HEAD");
        assertThat(HttpCheckExecutor.methodAfterRedirect(301, "PUT")).isEqualTo("PUT");
    }

    @Test
    void downOnTimeout() {
        CheckOutcome o = executor.check(target("/slow", 200, 200));
        assertThat(o.status()).isEqualTo(EndpointStatus.DOWN);
        assertThat(o.error()).contains("Timed out");
    }

    @Test
    void downOnConnectionRefused() {
        var dead = new DueEndpoint(UUID.randomUUID(), "http://127.0.0.1:1/", CheckMethod.GET, 1000,
                StatusMatcher.parse("200"), false, 60);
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
